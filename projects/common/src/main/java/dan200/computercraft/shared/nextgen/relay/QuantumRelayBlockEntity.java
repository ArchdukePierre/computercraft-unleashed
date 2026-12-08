// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.nextgen.relay;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.network.Packet;
import dan200.computercraft.api.network.PacketNetwork;
import dan200.computercraft.api.network.PacketReceiver;
import dan200.computercraft.api.network.wired.WiredElement;
import dan200.computercraft.api.network.wired.WiredNode;
import dan200.computercraft.api.network.wired.WiredSender;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.core.util.ThreadUtils;
import dan200.computercraft.shared.platform.ComponentAccess;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.util.DirectionUtil;
import dan200.computercraft.shared.util.TickScheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

public class QuantumRelayBlockEntity extends BlockEntity {
    private final TickScheduler.Token tickToken = new TickScheduler.Token(this);
    private final Element element = new Element();
    private final WiredNode node = ComputerCraftAPI.createWiredNodeForElement(element);
    private final ComponentAccess<WiredElement> connectedElements = PlatformHelper.get().createWiredElementAccess(this, x -> scheduleConnectionsChanged());
    private final QuantumRelayPeripheral peripheral = new QuantumRelayPeripheral(this);

    private final RelaySender relaySender = new RelaySender();
    private final AtomicLong toWireless = new AtomicLong();
    private final AtomicLong toWired = new AtomicLong();
    private final AtomicLong dropped = new AtomicLong();

    private static final Logger LOG = LoggerFactory.getLogger(QuantumRelayBlockEntity.class);
    private static final int QUEUE_LIMIT = 10_000;
    private static final ThreadPoolExecutor FORWARDER = new ThreadPoolExecutor(
        1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(QUEUE_LIMIT), ThreadUtils.factory("Quantum Relay"),
        new ThreadPoolExecutor.AbortPolicy()
    );

    private volatile boolean enabled = true;
    private @Nullable PacketNetwork wireless;
    private boolean refreshConnections;

    private final PacketReceiver wiredReceiver = new Receiver() {
        @Override
        void receive(Packet packet) {
            var network = wireless;
            if (!enabled || network == null || packet.sender() instanceof RelaySender) return;
            var relayed = new Packet(packet.channel(), packet.replyChannel(), packet.payload(), relaySender);
            forward(() -> network.transmitInterdimensional(relayed), toWireless);
        }
    };

    private final PacketReceiver wirelessReceiver = new Receiver() {
        @Override
        void receive(Packet packet) {
            if (!enabled || packet.sender() instanceof RelaySender) return;
            var relayed = new Packet(packet.channel(), packet.replyChannel(), packet.payload(), relaySender);
            forward(() -> node.transmitSameDimension(relayed, Double.MAX_VALUE), toWired);
        }
    };

    private void forward(Runnable send, AtomicLong sent) {
        try {
            FORWARDER.execute(() -> {
                if (isRemoved()) return;
                try {
                    send.run();
                    sent.incrementAndGet();
                } catch (RuntimeException e) {
                    dropped.incrementAndGet();
                    LOG.debug("Quantum relay could not forward a packet", e);
                }
            });
        } catch (RejectedExecutionException e) {
            dropped.incrementAndGet();
        }
    }

    public QuantumRelayBlockEntity(BlockEntityType<? extends QuantumRelayBlockEntity> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        node.addReceiver(wiredReceiver);
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        refreshConnections = true;
        TickScheduler.schedule(tickToken);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level == null || level.isClientSide) return;
        node.remove();
        var network = wireless;
        wireless = null;
        if (network != null) network.removeReceiver(wirelessReceiver);
    }

    void neighborChanged() {
        scheduleConnectionsChanged();
    }

    private void scheduleConnectionsChanged() {
        refreshConnections = true;
        var level = getLevel();
        if (level != null && !level.isClientSide) level.scheduleTick(getBlockPos(), getBlockState().getBlock(), 0);
    }

    void blockTick() {
        if (!(getLevel() instanceof ServerLevel level)) return;

        if (wireless == null && !isRemoved()) {
            var network = wireless = ComputerCraftAPI.getWirelessNetwork(level.getServer());
            network.addReceiver(wirelessReceiver);
        }

        if (refreshConnections) {
            refreshConnections = false;
            for (var facing : DirectionUtil.FACINGS) {
                if (!level.isLoaded(getBlockPos().relative(facing))) continue;
                var other = connectedElements.get(facing);
                if (other != null) node.connectTo(other.getNode());
            }
        }

        var on = enabled;
        if (getBlockState().getValue(QuantumRelayBlock.ON) != on) {
            level.setBlockAndUpdate(getBlockPos(), getBlockState().setValue(QuantumRelayBlock.ON, on));
            setChanged();
        }
    }

    boolean isEnabled() {
        return enabled;
    }

    void setEnabled(boolean enabled) {
        if (this.enabled == enabled) return;
        this.enabled = enabled;
        TickScheduler.schedule(tickToken);
    }

    long getRelayedToWireless() {
        return toWireless.get();
    }

    long getRelayedToWired() {
        return toWired.get();
    }

    long getDropped() {
        return dropped.get();
    }

    public IPeripheral peripheral() {
        return peripheral;
    }

    public WiredElement getWiredElement(@Nullable Direction direction) {
        return element;
    }

    public WiredNode getNode() {
        return node;
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        enabled = !tag.contains("Enabled") || tag.getBoolean("Enabled");
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putBoolean("Enabled", enabled);
    }

    private Vec3 centre() {
        return Vec3.atCenterOf(getBlockPos());
    }

    private Level levelOrThrow() {
        var level = getLevel();
        if (level == null) throw new IllegalStateException("Relay has no level");
        return level;
    }

    final class RelaySender implements WiredSender {
        @Override
        public WiredNode getNode() {
            return node;
        }

        @Override
        public Level getLevel() {
            return levelOrThrow();
        }

        @Override
        public Vec3 getPosition() {
            return centre();
        }

        @Override
        public String getSenderID() {
            return "quantum_relay";
        }
    }

    private abstract class Receiver implements PacketReceiver {
        abstract void receive(Packet packet);

        @Override
        public Level getLevel() {
            return levelOrThrow();
        }

        @Override
        public Vec3 getPosition() {
            return centre();
        }

        @Override
        public double getRange() {
            return Double.MAX_VALUE;
        }

        @Override
        public boolean isInterdimensional() {
            return true;
        }

        @Override
        public void receiveSameDimension(Packet packet, double distance) {
            receive(packet);
        }

        @Override
        public void receiveDifferentDimension(Packet packet) {
            receive(packet);
        }
    }

    private final class Element implements WiredElement {
        @Override
        public WiredNode getNode() {
            return node;
        }

        @Override
        public String getSenderID() {
            return "quantum_relay";
        }

        @Override
        public Level getLevel() {
            return levelOrThrow();
        }

        @Override
        public Vec3 getPosition() {
            return centre();
        }
    }
}
