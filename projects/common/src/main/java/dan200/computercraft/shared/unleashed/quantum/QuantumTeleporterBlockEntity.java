// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.quantum;

import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.unleashed.ContainerMachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import dan200.computercraft.shared.unleashed.energy.EnergyBuffer;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * A Quantum Teleporter. With one crystal of an entangled pair in it, it sends whoever stands on it to the teleporter
 * holding the other crystal, at any distance and in any dimension: players, animals, mobs and dropped items.
 * <p>
 * Standing on it charges it for {@link #CHARGE_TICKS} ticks (dropped items alone go after {@link #ITEM_CHARGE_TICKS});
 * stepping off or sneaking stops the charge. A trip costs {@link #BASE_COST} FE a passenger plus 1 FE a block, or
 * {@link #DIMENSION_COST} FE to another dimension, and {@link #ITEM_COST} FE a stack of dropped items. Arrivals are not
 * sent back until they step off and on again. Teleporters keep their chunks loaded, so the other end is always there.
 */
public class QuantumTeleporterBlockEntity extends ContainerMachineBlockEntity implements EnergyNode {
    public static final int CRYSTAL_SLOT = 0;
    public static final int CHARGE_TICKS = 40;
    public static final int ITEM_CHARGE_TICKS = 10;
    public static final long BASE_COST = 1_000;
    public static final long DIMENSION_COST = 20_000;
    public static final long ITEM_COST = 100;

    public static final int EVENT_CHARGE = 1;
    public static final int EVENT_CANCEL = 2;
    public static final int EVENT_DEPART = 3;
    public static final int EVENT_ARRIVE = 4;

    private static final int PROBLEM_TICKS = 30;
    private static final int FLASH_TICKS = 16;
    private static final int ARRIVAL_GRACE = 20;

    static final EntangledRegistry<QuantumTeleporterBlockEntity> PADS = new EntangledRegistry<>();

    private static Consumer<QuantumTeleporterBlockEntity> arrivalListener = pad -> {
    };

    private final EnergyBuffer energy = new EnergyBuffer(250_000, 10_000, 0);
    private final Peripheral peripheral = new Peripheral();
    private @Nullable UUID registeredPair;
    private int charge;
    private final Map<UUID, Long> arrived = new HashMap<>();
    private long problemShownAt = -PROBLEM_TICKS;
    private int trips;

    private long chargeStartedAt = -1;
    private int chargeLength = CHARGE_TICKS;
    private long flashAt = -1000;
    private boolean flashArrival;

    public QuantumTeleporterBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, 1);
    }

    public static void setArrivalListener(Consumer<QuantumTeleporterBlockEntity> listener) {
        arrivalListener = listener;
    }

    public static void reset() {
        PADS.reset();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return stack.is(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get()) && EntangledCrystalItem.getPair(stack) != null;
    }

    @Override
    protected boolean canExtract(int slot) {
        return false;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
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
        if (registeredPair != null) PADS.remove(registeredPair, this);
        registeredPair = pair;
        if (pair != null) PADS.add(pair, this);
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
        if (registeredPair != null) PADS.remove(registeredPair, this);
        registeredPair = null;
    }

    public @Nullable QuantumTeleporterBlockEntity partner() {
        var pair = registeredPair;
        return pair == null ? null : PADS.partner(pair, this);
    }

    private List<Entity> onTop(Level level) {
        var pos = getBlockPos();
        var box = new AABB(pos.getX(), pos.getY() + 1, pos.getZ(), pos.getX() + 1, pos.getY() + 1.75, pos.getZ() + 1);
        return level.getEntities((Entity) null, box, entity -> !entity.isSpectator() && entity.isAlive()
            && entity.getX() >= pos.getX() && entity.getX() < pos.getX() + 1
            && entity.getZ() >= pos.getZ() && entity.getZ() < pos.getZ() + 1
            && entity.getY() >= pos.getY() + 0.99 && entity.getY() < pos.getY() + 1.6);
    }

    private static boolean canTravel(Entity entity) {
        if (entity.isPassenger() || entity.isVehicle() || !entity.canChangeDimensions()) return false;
        if (entity instanceof ItemEntity) return true;
        return !(entity instanceof ServerPlayer player) || !player.isShiftKeyDown();
    }

    public long cost(Entity entity, QuantumTeleporterBlockEntity target) {
        if (entity instanceof ItemEntity) return ITEM_COST;
        return costTo(target);
    }

    private long costTo(QuantumTeleporterBlockEntity target) {
        var here = getLevel();
        var there = target.getLevel();
        if (here == null || there == null || here.dimension() != there.dimension()) return DIMENSION_COST;
        return BASE_COST + (long) Math.sqrt(getBlockPos().distSqr(target.getBlockPos()));
    }

    private static boolean isClear(QuantumTeleporterBlockEntity pad) {
        var level = pad.getLevel();
        if (level == null) return false;
        var above = pad.getBlockPos().above();
        return level.getBlockState(above).getCollisionShape(level, above).isEmpty()
            && level.getBlockState(above.above()).getCollisionShape(level, above.above()).isEmpty();
    }

    @Override
    protected void serverTick(ServerLevel level) {
        if (registeredPair == null && pair() != null) updateRegistration();
        if (level.getGameTime() % 10 == 0) showState(QuantumTeleporterBlock.LINKED, isLinked());

        var now = level.getGameTime();
        var onTop = onTop(level);
        for (var entity : onTop) arrived.computeIfPresent(entity.getUUID(), (id, seen) -> now);
        arrived.values().removeIf(seen -> now - seen > ARRIVAL_GRACE);

        var passengers = new ArrayList<Entity>();
        for (var entity : onTop) {
            if (!arrived.containsKey(entity.getUUID()) && canTravel(entity)) passengers.add(entity);
        }
        passengers.sort((a, b) -> Boolean.compare(!(a instanceof ServerPlayer), !(b instanceof ServerPlayer)));

        if (passengers.isEmpty() || !isLinked()) {
            stopCharge(level);
            return;
        }

        var target = partner();
        var problem = target == null ? Component.translatable("gui.computercraft.unleashed.teleporter.no_partner")
            : !isClear(target) ? Component.translatable("gui.computercraft.unleashed.teleporter.blocked")
            : energy.stored() < cost(passengers.get(0), target)
            ? Component.translatable("gui.computercraft.unleashed.teleporter.no_power", EnergyHelper.format(cost(passengers.get(0), target)))
            : null;
        if (problem != null || target == null) {
            stopCharge(level);
            if (problem != null) tell(level, passengers, problem);
            return;
        }

        var needed = passengers.stream().allMatch(e -> e instanceof ItemEntity) ? ITEM_CHARGE_TICKS : CHARGE_TICKS;
        if (charge == 0) level.blockEvent(getBlockPos(), getBlockState().getBlock(), EVENT_CHARGE, needed);
        charge++;
        if (charge < needed) return;
        charge = 0;
        send(level, passengers, target);
    }

    private void stopCharge(ServerLevel level) {
        if (charge == 0) return;
        charge = 0;
        level.blockEvent(getBlockPos(), getBlockState().getBlock(), EVENT_CANCEL, 0);
    }

    private void tell(ServerLevel level, List<Entity> passengers, Component message) {
        if (level.getGameTime() - problemShownAt < PROBLEM_TICKS) return;
        problemShownAt = level.getGameTime();
        for (var entity : passengers) {
            if (entity instanceof ServerPlayer player) player.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), true);
        }
    }

    private void send(ServerLevel level, List<Entity> passengers, QuantumTeleporterBlockEntity target) {
        if (!(target.getLevel() instanceof ServerLevel there)) return;
        passengers.sort((a, b) -> Boolean.compare(!(a instanceof ServerPlayer), !(b instanceof ServerPlayer)));

        var dest = target.getBlockPos();
        var otherDimension = there.dimension() != level.dimension();
        var sent = 0;
        for (var entity : passengers) {
            if (!energy.spend(cost(entity, target))) continue;

            target.arrived.put(entity.getUUID(), there.getGameTime());
            var moved = teleport(entity, there, dest.getX() + 0.5, dest.getY() + 1.0, dest.getZ() + 0.5);
            if (moved == null) continue;
            moved.setDeltaMovement(Vec3.ZERO);
            moved.resetFallDistance();
            sent++;
            if (moved instanceof ServerPlayer player) {
                UnleashedTrigger.award(player, "quantum_teleport");
                if (otherDimension) UnleashedTrigger.award(player, "quantum_teleport_dimension");
            }
            var name = moved.getName().getString();
            peripheral.queueEvent("quantum_teleport", "depart", name);
            target.peripheral.queueEvent("quantum_teleport", "arrive", name);
        }
        if (sent == 0) return;

        trips += sent;
        target.trips += sent;
        setChanged();
        target.setChanged();
        level.blockEvent(getBlockPos(), getBlockState().getBlock(), EVENT_DEPART, sent);
        there.blockEvent(dest, target.getBlockState().getBlock(), EVENT_ARRIVE, sent);
    }

    private static @Nullable Entity teleport(Entity entity, ServerLevel to, double x, double y, double z) {
        if (entity instanceof ServerPlayer player) {
            player.teleportTo(to, x, y, z, player.getYRot(), player.getXRot());
            return player;
        }
        if (entity.level() == to) {
            entity.teleportTo(x, y, z);
            return entity;
        }
        var uuid = entity.getUUID();
        if (!entity.teleportTo(to, x, y, z, EnumSet.noneOf(RelativeMovement.class), entity.getYRot(), entity.getXRot())) return null;
        return to.getEntity(uuid);
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (id < EVENT_CHARGE || id > EVENT_ARRIVE) return super.triggerEvent(id, param);
        var level = getLevel();
        if (level != null && level.isClientSide) {
            var now = level.getGameTime();
            var x = getBlockPos().getX() + 0.5;
            var y = getBlockPos().getY() + 1.0;
            var z = getBlockPos().getZ() + 0.5;
            switch (id) {
                case EVENT_CHARGE -> {
                    chargeStartedAt = now;
                    chargeLength = Math.max(1, param);
                    level.playLocalSound(x, y, z, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.9f, 1.5f, false);
                    level.playLocalSound(x, y, z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 0.7f, 1.4f, false);
                }
                case EVENT_CANCEL -> {
                    chargeStartedAt = -1;
                    level.playLocalSound(x, y, z, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 0.5f, 1.6f, false);
                }
                case EVENT_DEPART -> {
                    chargeStartedAt = -1;
                    flashAt = now;
                    flashArrival = false;
                    burst(level, false);
                    level.playLocalSound(x, y, z, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.BLOCKS, 1.0f, 0.7f, false);
                    level.playLocalSound(x, y, z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.BLOCKS, 0.8f, 0.6f, false);
                    level.playLocalSound(x, y, z, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.6f, 1.9f, false);
                }
                default -> {
                    chargeStartedAt = -1;
                    flashAt = now;
                    flashArrival = true;
                    burst(level, true);
                    level.playLocalSound(x, y, z, SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.BLOCKS, 1.0f, 1.2f, false);
                    level.playLocalSound(x, y, z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0f, 0.7f, false);
                    level.playLocalSound(x, y, z, SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.BLOCKS, 0.6f, 1.4f, false);
                    arrivalListener.accept(this);
                }
            }
        }
        return true;
    }

    private void burst(Level level, boolean arrival) {
        var random = level.getRandom();
        var x = getBlockPos().getX() + 0.5;
        var y = getBlockPos().getY() + 1.05;
        var z = getBlockPos().getZ() + 0.5;
        level.addParticle(ParticleTypes.FLASH, x, y + 1.0, z, 0, 0, 0);
        for (var i = 0; i < 48; i++) {
            var angle = i * Math.PI * 2 / 48;
            var speed = 0.28 + random.nextDouble() * 0.06;
            level.addParticle(ParticleTypes.END_ROD, x, y + 0.05, z, Math.cos(angle) * speed, 0.01, Math.sin(angle) * speed);
        }
        for (var i = 0; i < 28; i++) {
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, x + (random.nextDouble() - 0.5) * 0.5, y + random.nextDouble() * 2.4, z + (random.nextDouble() - 0.5) * 0.5, 0, 0.15, 0);
        }
        for (var i = 0; i < 40; i++) {
            var dx = (random.nextDouble() - 0.5) * 1.6;
            var dz = (random.nextDouble() - 0.5) * 1.6;
            var dy = random.nextDouble() * 2.0;
            level.addParticle(arrival ? ParticleTypes.REVERSE_PORTAL : ParticleTypes.PORTAL, x + dx, y + dy, z + dz, arrival ? dx * 0.05 : -dx, arrival ? 0.05 : -dy * 0.5, arrival ? dz * 0.05 : -dz);
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, QuantumTeleporterBlockEntity pad) {
        var random = level.getRandom();
        var now = level.getGameTime();
        var x = pos.getX() + 0.5;
        var y = pos.getY() + 1.0;
        var z = pos.getZ() + 0.5;
        if (pad.chargeStartedAt >= 0) {
            var progress = Math.min(1.0, (now - pad.chargeStartedAt) / (double) pad.chargeLength);
            var count = 2 + (int) (progress * 6);
            for (var i = 0; i < count; i++) {
                var angle = now * 0.45 + i * Math.PI * 2 / count;
                var radius = 0.8 - 0.5 * progress;
                var px = x + Math.cos(angle) * radius;
                var pz = z + Math.sin(angle) * radius;
                var py = y + random.nextDouble() * (0.5 + 1.6 * progress);
                level.addParticle(i % 3 == 0 ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK, px, py, pz, (x - px) * 0.06, 0.03 + progress * 0.05, (z - pz) * 0.06);
            }
            if (random.nextDouble() < progress) {
                level.addParticle(ParticleTypes.REVERSE_PORTAL, x + (random.nextDouble() - 0.5), y + random.nextDouble() * 2, z + (random.nextDouble() - 0.5), 0, 0.04, 0);
            }
            if ((now - pad.chargeStartedAt) % 10 == 0) {
                level.playLocalSound(x, y, z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.5f, (float) (0.8 + progress * 1.2), false);
            }
            if (now - pad.chargeStartedAt > pad.chargeLength + 20) pad.chargeStartedAt = -1;
        } else if (state.getValue(QuantumTeleporterBlock.LINKED) && now % 5 == 0) {
            level.addParticle(ParticleTypes.PORTAL, x + (random.nextDouble() - 0.5) * 0.9, y + random.nextDouble() * 0.8, z + (random.nextDouble() - 0.5) * 0.9, 0, -0.3, 0);
        }
    }

    public float chargeProgress(float partialTicks) {
        var level = getLevel();
        if (level == null || chargeStartedAt < 0) return -1;
        return Math.min(1, (level.getGameTime() - chargeStartedAt + partialTicks) / chargeLength);
    }

    public float flashProgress(float partialTicks) {
        var level = getLevel();
        if (level == null) return -1;
        var t = (level.getGameTime() - flashAt + partialTicks) / FLASH_TICKS;
        return t < 0 || t > 1 ? -1 : t;
    }

    public boolean isFlashArrival() {
        return flashArrival;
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
            lines.add(Component.translatable("gui.computercraft.unleashed.teleporter.cost", EnergyHelper.format(costTo(target))));
        }
        lines.add(Component.translatable("gui.computercraft.unleashed.teleporter.trips", trips));
        lines.add(Component.translatable("gui.computercraft.unleashed.stored", EnergyHelper.format(energy.stored()), EnergyHelper.format(energy.capacity())));
        return lines;
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        saveItems(tag);
        energy.save(tag);
        tag.putInt("Trips", trips);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        loadItems(tag);
        energy.load(tag);
        trips = tag.getInt("Trips");
    }

    /**
     * A Quantum Teleporter. With one crystal of an entangled pair in it, it sends whoever stands on it to the
     * teleporter with the other crystal, at any distance and in any dimension. A {@code quantum_teleport} event comes
     * with {@code "depart"} or {@code "arrive"} and the name of who went.
     *
     * @cc.module quantum_teleporter
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(QuantumTeleporterBlockEntity.this);
        }

        @Override
        public String getType() {
            return "quantum_teleporter";
        }

        /**
         * Whether this teleporter holds a crystal of an entangled pair.
         *
         * @return Whether it is linked.
         */
        @LuaFunction
        public boolean isLinked() {
            return QuantumTeleporterBlockEntity.this.isLinked();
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
         * What it costs to send one player or mob to the other teleporter now.
         *
         * @return The cost in FE, or nothing if there is no partner.
         */
        @LuaFunction(mainThread = true)
        public @Nullable Long getCost() {
            var target = partner();
            return target == null ? null : costTo(target);
        }

        /**
         * How many trips have started or ended here.
         *
         * @return The count.
         */
        @LuaFunction
        public int getTrips() {
            return trips;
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
