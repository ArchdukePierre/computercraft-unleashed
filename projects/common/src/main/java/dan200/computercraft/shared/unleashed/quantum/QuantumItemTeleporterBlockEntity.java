// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.quantum;

import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.unleashed.ContainerMachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachineBlock;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import dan200.computercraft.shared.unleashed.energy.EnergyBuffer;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * A Quantum Item Teleporter. With one crystal of an entangled pair in it, items put in it (by a hopper, a pipe or a
 * player) appear in the teleporter holding the other crystal, at any distance and in any dimension, and go into the
 * container behind that one (or below it). Both directions work at once.
 * <p>
 * Every {@link #INTERVAL} ticks it sends up to {@link #BATCH} items, for {@link #ITEM_COST} FE an item, or
 * {@link #DIMENSION_ITEM_COST} FE an item to another dimension. Received items wait in its own slots until the
 * container behind takes them, and a hopper under it can take them too. Teleporters keep their chunks loaded.
 */
public class QuantumItemTeleporterBlockEntity extends ContainerMachineBlockEntity implements EnergyNode {
    public static final int CRYSTAL_SLOT = 0;
    public static final int SEND_FIRST = 1;
    public static final int SEND_SLOTS = 9;
    public static final int RECEIVED_FIRST = SEND_FIRST + SEND_SLOTS;
    public static final int RECEIVED_SLOTS = 9;
    public static final int ITEM_COST = 10;
    public static final int DIMENSION_ITEM_COST = 100;
    public static final int INTERVAL = 10;
    public static final int BATCH = 64;

    public static final int EVENT_SEND = 1;
    public static final int EVENT_RECEIVE = 2;

    private static final int FLASH_TICKS = 10;
    private static final int[] SEND = IntStream.range(SEND_FIRST, SEND_FIRST + SEND_SLOTS).toArray();
    private static final int[] RECEIVED = IntStream.range(RECEIVED_FIRST, RECEIVED_FIRST + RECEIVED_SLOTS).toArray();
    private static final int[] FACE_SLOTS = IntStream.range(SEND_FIRST, RECEIVED_FIRST + RECEIVED_SLOTS).toArray();

    static final EntangledRegistry<QuantumItemTeleporterBlockEntity> GATES = new EntangledRegistry<>();

    private final EnergyBuffer energy = new EnergyBuffer(100_000, 5_000, 0);
    private final Peripheral peripheral = new Peripheral();
    private @Nullable UUID registeredPair;
    private long sent;
    private long received;

    private long flashAt = -1000;
    private boolean flashReceive;

    public QuantumItemTeleporterBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, 1 + SEND_SLOTS + RECEIVED_SLOTS);
    }

    public static void reset() {
        GATES.reset();
    }

    private static boolean isSend(int slot) {
        return slot >= SEND_FIRST && slot < SEND_FIRST + SEND_SLOTS;
    }

    private static boolean isReceived(int slot) {
        return slot >= RECEIVED_FIRST && slot < RECEIVED_FIRST + RECEIVED_SLOTS;
    }

    private static boolean isCrystal(ItemStack stack) {
        return stack.is(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get()) && EntangledCrystalItem.getPair(stack) != null;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot == CRYSTAL_SLOT) return isCrystal(stack);
        return isSend(slot) && !(isCrystal(stack) && getItem(CRYSTAL_SLOT).isEmpty());
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return FACE_SLOTS;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return isSend(slot);
    }

    @Override
    protected boolean canExtract(int slot) {
        return isReceived(slot);
    }

    @Override
    protected boolean keepsChunk() {
        return true;
    }

    private @Nullable UUID pair() {
        return EntangledCrystalItem.getPair(getItem(CRYSTAL_SLOT));
    }

    public boolean isLinked() {
        return pair() != null;
    }

    private void updateRegistration() {
        if (level == null || level.isClientSide) return;
        var pair = isRemoved() ? null : pair();
        if (java.util.Objects.equals(pair, registeredPair)) return;
        if (registeredPair != null) GATES.remove(registeredPair, this);
        registeredPair = pair;
        if (pair != null) GATES.add(pair, this);
    }

    @Override
    public void setChanged() {
        super.setChanged();
        updateRegistration();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        updateRegistration();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (registeredPair != null) GATES.remove(registeredPair, this);
        registeredPair = null;
    }

    public @Nullable QuantumItemTeleporterBlockEntity partner() {
        var pair = registeredPair;
        return pair == null ? null : GATES.partner(pair, this);
    }

    private int costPerItem(QuantumItemTeleporterBlockEntity target) {
        var here = getLevel();
        var there = target.getLevel();
        return here != null && there != null && here.dimension() == there.dimension() ? ITEM_COST : DIMENSION_ITEM_COST;
    }

    public Direction output() {
        var state = getBlockState();
        return state.hasProperty(MachineBlock.FACING) ? state.getValue(MachineBlock.FACING).getOpposite() : Direction.DOWN;
    }

    @Override
    protected void serverTick(ServerLevel level) {
        if (registeredPair == null && pair() != null) updateRegistration();
        if (level.getGameTime() % 10 == 0) showState(QuantumItemTeleporterBlock.LINKED, isLinked());
        if (level.getGameTime() % INTERVAL != 0) return;

        pushReceived(level);

        var target = partner();
        if (target == null || !(target.getLevel() instanceof ServerLevel there)) return;
        var moved = sendTo(target);
        if (moved <= 0) return;

        sent += moved;
        target.received += moved;
        setChanged();
        target.setChanged();
        level.blockEvent(getBlockPos(), getBlockState().getBlock(), EVENT_SEND, moved);
        there.blockEvent(target.getBlockPos(), target.getBlockState().getBlock(), EVENT_RECEIVE, moved);
        peripheral.queueEvent("quantum_items", "sent", moved);
        target.peripheral.queueEvent("quantum_items", "received", moved);
        UnleashedTrigger.award(level, this, "quantum_items");
    }

    private int sendTo(QuantumItemTeleporterBlockEntity target) {
        var cost = costPerItem(target);
        var budget = (int) Math.min(BATCH, energy.stored() / cost);
        var moved = 0;
        for (var from : SEND) {
            if (budget <= 0) break;
            var stack = getItem(from);
            if (stack.isEmpty()) continue;
            var put = target.receive(stack, Math.min(budget, stack.getCount()));
            if (put <= 0) continue;
            removeItem(from, put);
            budget -= put;
            moved += put;
        }
        if (moved > 0) energy.spend((long) moved * cost);
        return moved;
    }

    private int receive(ItemStack stack, int limit) {
        var left = limit;
        for (var pass = 0; pass < 2 && left > 0; pass++) {
            for (var slot : RECEIVED) {
                if (left <= 0) break;
                var there = getItem(slot);
                if (pass == 0 && !there.isEmpty() && ItemStack.isSameItemSameTags(stack, there)) {
                    var room = Math.min(there.getMaxStackSize(), getMaxStackSize()) - there.getCount();
                    var put = Math.min(room, left);
                    if (put > 0) {
                        there.grow(put);
                        left -= put;
                    }
                } else if (pass == 1 && there.isEmpty()) {
                    var put = Math.min(Math.min(stack.getMaxStackSize(), getMaxStackSize()), left);
                    setItem(slot, stack.copyWithCount(put));
                    left -= put;
                }
            }
        }
        if (left != limit) setChanged();
        return limit - left;
    }

    private void pushReceived(ServerLevel level) {
        var side = output();
        var destination = PlatformHelper.get().getContainer(level, getBlockPos().relative(side), side.getOpposite());
        if (destination == null && side != Direction.DOWN) {
            destination = PlatformHelper.get().getContainer(level, getBlockPos().below(), Direction.UP);
        }
        if (destination == null) return;
        var self = PlatformHelper.get().wrapContainer(this);
        for (var slot : RECEIVED) {
            var stack = getItem(slot);
            if (stack.isEmpty()) continue;
            var source = self.singleSlot(slot);
            if (source == null) continue;
            source.moveTo(destination, stack.getCount());
        }
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (id != EVENT_SEND && id != EVENT_RECEIVE) return super.triggerEvent(id, param);
        var level = getLevel();
        if (level != null && level.isClientSide) {
            flashAt = level.getGameTime();
            flashReceive = id == EVENT_RECEIVE;
            var random = level.getRandom();
            var x = getBlockPos().getX() + 0.5;
            var y = getBlockPos().getY() + 1.0;
            var z = getBlockPos().getZ() + 0.5;
            var count = Math.min(24, 4 + param / 4);
            for (var i = 0; i < count; i++) {
                var dx = (random.nextDouble() - 0.5) * 0.6;
                var dz = (random.nextDouble() - 0.5) * 0.6;
                if (flashReceive) {
                    level.addParticle(ParticleTypes.REVERSE_PORTAL, x + dx, y + 0.2 + random.nextDouble() * 0.8, z + dz, dx * 0.1, 0.02, dz * 0.1);
                } else {
                    level.addParticle(ParticleTypes.END_ROD, x + dx * 0.5, y + 0.3, z + dz * 0.5, 0, 0.12 + random.nextDouble() * 0.1, 0);
                }
            }
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, y + 0.6, z, 0, 0.1, 0);
            level.playLocalSound(x, y, z, flashReceive ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.AMETHYST_CLUSTER_PLACE,
                SoundSource.BLOCKS, 0.6f, flashReceive ? 1.6f : 1.2f, false);
        }
        return true;
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, QuantumItemTeleporterBlockEntity gate) {
        if (!state.getValue(QuantumItemTeleporterBlock.LINKED) || level.getGameTime() % 8 != 0) return;
        var random = level.getRandom();
        level.addParticle(ParticleTypes.PORTAL, pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.5, pos.getY() + 1.1 + random.nextDouble() * 0.5,
            pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.5, 0, -0.2, 0);
    }

    public float flashProgress(float partialTicks) {
        var level = getLevel();
        if (level == null) return -1;
        var t = (level.getGameTime() - flashAt + partialTicks) / FLASH_TICKS;
        return t < 0 || t > 1 ? -1 : t;
    }

    public boolean isFlashReceive() {
        return flashReceive;
    }

    @Override
    public EnergyBuffer energy() {
        return energy;
    }

    @Override
    public boolean acceptsEnergy(@Nullable Direction side) {
        return true;
    }

    @Override
    public boolean providesEnergy(@Nullable Direction side) {
        return false;
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        var lines = new ArrayList<Component>();
        var target = partner();
        if (!isLinked()) {
            lines.add(Component.translatable("gui.computercraft.unleashed.teleporter.unlinked"));
        } else if (target == null || target.getLevel() == null) {
            lines.add(Component.translatable("gui.computercraft.unleashed.teleporter.no_partner"));
        } else {
            var pos = target.getBlockPos();
            lines.add(Component.translatable("gui.computercraft.unleashed.teleporter.partner", pos.getX(), pos.getY(), pos.getZ(),
                target.getLevel().dimension().location().toString()));
            lines.add(Component.translatable("gui.computercraft.unleashed.item_teleporter.cost", costPerItem(target)));
        }
        lines.add(Component.translatable("gui.computercraft.unleashed.item_teleporter.counts", sent, received));
        lines.add(Component.translatable("gui.computercraft.unleashed.stored", EnergyHelper.format(energy.stored()), EnergyHelper.format(energy.capacity())));
        return lines;
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        saveItems(tag);
        energy.save(tag);
        tag.putLong("Sent", sent);
        tag.putLong("Received", received);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        loadItems(tag);
        energy.load(tag);
        sent = tag.getLong("Sent");
        received = tag.getLong("Received");
    }

    /**
     * A Quantum Item Teleporter. Items put in it appear in the teleporter with the other crystal of its entangled
     * pair, and go into the container behind that one. A {@code quantum_items} event comes with {@code "sent"} or
     * {@code "received"} and how many items moved.
     *
     * @cc.module quantum_item_teleporter
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(QuantumItemTeleporterBlockEntity.this);
        }

        @Override
        public String getType() {
            return "quantum_item_teleporter";
        }

        /**
         * Whether this teleporter holds a crystal of an entangled pair.
         *
         * @return Whether it is linked.
         */
        @LuaFunction
        public boolean isLinked() {
            return QuantumItemTeleporterBlockEntity.this.isLinked();
        }

        /**
         * Where the other teleporter is.
         *
         * @return A table with {@code x}, {@code y}, {@code z} and {@code dimension}, or nothing if it is not loaded.
         */
        @LuaFunction(mainThread = true)
        public @Nullable Map<String, Object> getPartner() {
            var target = partner();
            if (target == null || target.getLevel() == null) return null;
            var pos = target.getBlockPos();
            var out = new HashMap<String, Object>();
            out.put("x", pos.getX());
            out.put("y", pos.getY());
            out.put("z", pos.getZ());
            out.put("dimension", target.getLevel().dimension().location().toString());
            return out;
        }

        /**
         * How many items have left from here.
         *
         * @return The count.
         */
        @LuaFunction
        public long getSent() {
            return sent;
        }

        /**
         * How many items have arrived here.
         *
         * @return The count.
         */
        @LuaFunction
        public long getReceived() {
            return received;
        }

        /**
         * The energy stored.
         *
         * @return In FE.
         */
        @LuaFunction
        public long getEnergy() {
            return energy.stored();
        }

        /**
         * The most energy it can store.
         *
         * @return In FE.
         */
        @LuaFunction
        public long getEnergyCapacity() {
            return energy.capacity();
        }
    }
}
