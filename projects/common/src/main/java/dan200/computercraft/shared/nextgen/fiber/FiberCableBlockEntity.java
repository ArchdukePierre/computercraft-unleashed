// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.nextgen.fiber;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.network.Packet;
import dan200.computercraft.api.network.PacketReceiver;
import dan200.computercraft.api.network.wired.WiredElement;
import dan200.computercraft.api.network.wired.WiredNode;
import dan200.computercraft.shared.platform.ComponentAccess;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.util.DirectionUtil;
import dan200.computercraft.shared.util.TickScheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public class FiberCableBlockEntity extends BlockEntity {
    private static final long ACTIVE_NANOS = TimeUnit.MILLISECONDS.toNanos(400);
    private static final int ACTIVE_CHECK_TICKS = 4;

    private final TickScheduler.Token tickToken = new TickScheduler.Token(this);
    private final Element element = new Element();
    private final WiredNode node = ComputerCraftAPI.createWiredNodeForElement(element);
    private final ComponentAccess<WiredElement> connectedElements = PlatformHelper.get().createWiredElementAccess(this, x -> scheduleConnectionsChanged());

    private final AtomicLong packetCount = new AtomicLong();
    private final AtomicLong lastPacketNanos = new AtomicLong(Long.MIN_VALUE / 2);
    private final AtomicBoolean activityQueued = new AtomicBoolean();
    private boolean refreshConnections = false;

    private long rateWindowStart = System.nanoTime();
    private long rateWindowCount = 0;
    private double packetsPerSecond = 0;

    private final PacketReceiver activity = new PacketReceiver() {
        @Override
        public Level getLevel() {
            return element.getLevel();
        }

        @Override
        public Vec3 getPosition() {
            return element.getPosition();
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
            onPacket();
        }

        @Override
        public void receiveDifferentDimension(Packet packet) {
            onPacket();
        }
    };

    public FiberCableBlockEntity(BlockEntityType<? extends FiberCableBlockEntity> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        node.addReceiver(activity);
    }

    private void onPacket() {
        packetCount.incrementAndGet();
        lastPacketNanos.set(System.nanoTime());
        if (!activityQueued.getAndSet(true)) TickScheduler.schedule(tickToken);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level == null || !level.isClientSide) node.remove();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        refreshConnections = true;
        TickScheduler.schedule(tickToken);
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
        var level = getLevel();
        if (level == null || level.isClientSide) return;

        if (refreshConnections) {
            refreshConnections = false;
            for (var facing : DirectionUtil.FACINGS) {
                if (!level.isLoaded(getBlockPos().relative(facing))) continue;
                var other = connectedElements.get(facing);
                if (other != null) node.connectTo(other.getNode());
            }
        }

        activityQueued.set(false);
        var active = System.nanoTime() - lastPacketNanos.get() < ACTIVE_NANOS;

        var current = getBlockState();
        var connected = FiberCableBlock.withConnections(current, level, getBlockPos());
        var state = connected.setValue(FiberCableBlock.ACTIVE, active);
        if (connected != current.setValue(FiberCableBlock.ACTIVE, connected.getValue(FiberCableBlock.ACTIVE))) {
            level.setBlockAndUpdate(getBlockPos(), state);
        } else if (state != current) {
            level.setBlock(getBlockPos(), state, Block.UPDATE_CLIENTS);
        }

        if (active) level.scheduleTick(getBlockPos(), state.getBlock(), ACTIVE_CHECK_TICKS);
    }

    public double getPacketsPerSecond() {
        var now = System.nanoTime();
        var count = packetCount.get();
        var elapsed = now - rateWindowStart;
        if (elapsed >= TimeUnit.SECONDS.toNanos(1)) {
            packetsPerSecond = (count - rateWindowCount) * 1e9 / elapsed;
            rateWindowStart = now;
            rateWindowCount = count;
        }
        return packetsPerSecond;
    }

    public long getPacketCount() {
        return packetCount.get();
    }

    public WiredNode getNode() {
        return node;
    }

    public @Nullable WiredElement getWiredElement(@Nullable Direction direction) {
        return element;
    }

    private final class Element implements WiredElement {
        @Override
        public WiredNode getNode() {
            return node;
        }

        @Override
        public String getSenderID() {
            return "fiber_cable";
        }

        @Override
        public Level getLevel() {
            var level = FiberCableBlockEntity.this.getLevel();
            if (level == null) throw new IllegalStateException("Cable has no level");
            return level;
        }

        @Override
        public Vec3 getPosition() {
            return Vec3.atCenterOf(getBlockPos());
        }
    }
}
