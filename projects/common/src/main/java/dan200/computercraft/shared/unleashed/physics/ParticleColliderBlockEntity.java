// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.physics;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.unleashed.ContainerMachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import dan200.computercraft.shared.unleashed.energy.EnergyBuffer;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * The particle collider. A closed ring of beam pipe lets it accelerate a beam: a longer ring reaches a higher energy
 * (a quarter of a TeV per pipe). A collision takes two seconds to spin up, costs energy that grows with the square of
 * the beam energy, and fires the beam at the item in the target slot.
 */
public class ParticleColliderBlockEntity extends ContainerMachineBlockEntity implements EnergyNode {
    public static final int TARGET_SLOT = 0;
    private static final int OUTPUT_SLOTS = 4;
    private static final int SPIN_UP = 40;
    public static final double ENERGY_PER_PIPE = 0.25;
    public static final double COST_FACTOR = 1_000;

    private final EnergyBuffer energy = new EnergyBuffer(4_000_000, 50_000, 0);
    private final Peripheral peripheral = new Peripheral();

    private ColliderRing ring = new ColliderRing(List.of(), "Not checked yet");
    private boolean ringDirty = true;
    private volatile double beamEnergy = 1;
    private volatile int ringLength;
    private volatile @Nullable String ringProblem = "Not checked yet";
    private volatile int spinUp = -1;
    private volatile @Nullable Map<String, Object> lastCollision;
    private long collisions;

    public ParticleColliderBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, 1 + OUTPUT_SLOTS);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == TARGET_SLOT;
    }

    @Override
    protected boolean canExtract(int slot) {
        return slot != TARGET_SLOT;
    }

    void ringChanged() {
        ringDirty = true;
    }

    private double maxEnergy() {
        return ringLength * ENERGY_PER_PIPE;
    }

    private static long cost(double energy) {
        return Math.round(energy * energy * COST_FACTOR);
    }

    @Override
    protected void serverTick(ServerLevel level) {
        if (spinUp < 0 && ((ringDirty && level.getGameTime() % 10 == 0) || level.getGameTime() % 100 == 0)) checkRing(level);

        var ticks = spinUp;
        if (ticks < 0) return;
        if (ticks > 0) {
            spinUp = ticks - 1;
            beamParticles(level);
            return;
        }
        spinUp = -1;
        finish(level);
    }

    private void freshRing() {
        if (ringDirty && spinUp < 0 && getLevel() instanceof ServerLevel level) checkRing(level);
    }

    private void checkRing(ServerLevel level) {
        ringDirty = false;
        var found = ColliderRing.find(level, getBlockPos());
        if (found.notLoaded() && ring.complete()) return;
        ring = found;
        ringLength = ring.complete() ? ring.length() : 0;
        ringProblem = ring.problem();
        if (beamEnergy > maxEnergy() && ringLength > 0) beamEnergy = maxEnergy();
    }

    private void beamParticles(ServerLevel level) {
        var pipes = ring.pipes();
        if (pipes.isEmpty()) return;
        var step = (int) ((level.getGameTime() * 3) % pipes.size());
        for (var i = 0; i < 4; i++) {
            var pos = pipes.get((step + i * Math.max(1, pipes.size() / 4)) % pipes.size());
            level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, 0.05, 0.05, 0.05, 0.0);
        }
    }

    private void setRingActive(ServerLevel level, boolean active) {
        showState(ParticleColliderBlock.ACTIVE, active);
        for (var pos : ring.pipes()) {
            if (!level.isLoaded(pos)) continue;
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof BeamPipeBlock && state.getValue(BeamPipeBlock.ACTIVE) != active) {
                level.setBlock(pos, state.setValue(BeamPipeBlock.ACTIVE, active), 2);
            }
        }
    }

    private void finish(ServerLevel level) {
        setRingActive(level, false);
        var target = getItem(TARGET_SLOT);
        if (target.isEmpty()) {
            lastCollision = Map.of("energy", beamEnergy, "kind", "no_target");
            peripheral.queueEvent("collision", lastCollision);
            return;
        }

        var result = Collision.collide(beamEnergy, new Random(level.getRandom().nextLong()),
            () -> new ItemStack(UnleashedRegistry.Items.EXOTIC_MATTER.get()));
        if (result.consumed()) target.shrink(1);
        String productName = null;
        if (!result.product().isEmpty()) {
            productName = BuiltInRegistries.ITEM.getKey(result.product().getItem()).toString();
            storeProduct(level, result.product());
        }
        collisions++;
        setChanged();

        var pos = getBlockPos();
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.5f, 0.5f + (float) Math.min(1.5, beamEnergy / 30));
        level.sendParticles(result.kind().equals("exotic") ? ParticleTypes.REVERSE_PORTAL : ParticleTypes.ELECTRIC_SPARK,
            pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 30, 0.3, 0.3, 0.3, 0.2);

        var lua = result.toLua(productName);
        lastCollision = lua;
        peripheral.queueEvent("collision", lua);
        UnleashedTrigger.award(level, this, "first_collision");
        if (result.kind().equals("exotic")) UnleashedTrigger.award(level, this, "exotic_matter");
    }

    private void storeProduct(ServerLevel level, ItemStack product) {
        var rest = product.copy();
        for (var slot = 1; slot <= OUTPUT_SLOTS && !rest.isEmpty(); slot++) {
            var here = getItem(slot);
            if (here.isEmpty()) {
                setItem(slot, rest);
                return;
            }
            if (ItemStack.isSameItemSameTags(here, rest) && here.getCount() < here.getMaxStackSize()) {
                var move = Math.min(here.getMaxStackSize() - here.getCount(), rest.getCount());
                here.grow(move);
                rest.shrink(move);
            }
        }
        if (!rest.isEmpty()) {
            var pos = getBlockPos();
            net.minecraft.world.Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, rest);
        }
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
        var problem = ringProblem;
        return List.of(
            problem == null
                ? Component.translatable("gui.computercraft.unleashed.collider.ring", ringLength, String.format(Locale.ROOT, "%.2f", maxEnergy()))
                : Component.translatable("gui.computercraft.unleashed.collider.no_ring", problem),
            Component.translatable("gui.computercraft.unleashed.collider.beam", String.format(Locale.ROOT, "%.2f", beamEnergy), EnergyHelper.format(cost(beamEnergy))),
            Component.translatable("gui.computercraft.unleashed.stored", EnergyHelper.format(energy.stored()), EnergyHelper.format(energy.capacity()))
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        saveItems(tag);
        energy.save(tag);
        tag.putDouble("BeamEnergy", beamEnergy);
        tag.putLong("Collisions", collisions);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        loadItems(tag);
        energy.load(tag);
        if (tag.contains("BeamEnergy")) beamEnergy = tag.getDouble("BeamEnergy");
        collisions = tag.getLong("Collisions");
        ringDirty = true;
    }

    /**
     * The particle collider: accelerates a beam around a ring of beam pipe and fires it at the item in its target
     * slot. When a collision ends, attached computers get a {@code collision} event with what happened: the energy,
     * the kind ("elastic", "shower", "transmutation" or "exotic"), the product if any, and the particles the detector
     * saw, each with its momentum ({@code px}, {@code py}, {@code pz}) and energy in GeV.
     *
     * @cc.module particle_collider
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(ParticleColliderBlockEntity.this);
        }

        @Override
        public String getType() {
            return "particle_collider";
        }

        /**
         * Whether the ring is closed and long enough.
         *
         * @return Whether it is, and if not, why.
         * @cc.treturn boolean Whether the ring is complete.
         * @cc.treturn string|nil What is wrong with it.
         */
        @LuaFunction(mainThread = true)
        public MethodResult isRingComplete() {
            freshRing();
            var problem = ringProblem;
            return problem == null ? MethodResult.of(true) : MethodResult.of(false, problem);
        }

        /**
         * How many pipes the ring has.
         *
         * @return The length, or 0 when there is no ring.
         */
        @LuaFunction(mainThread = true)
        public int getRingLength() {
            freshRing();
            return ringLength;
        }

        /**
         * The highest beam energy the ring allows.
         *
         * @return TeV.
         */
        @LuaFunction(mainThread = true)
        public double getMaxEnergy() {
            freshRing();
            return maxEnergy();
        }

        /**
         * The beam energy for the next collision.
         *
         * @return TeV.
         */
        @LuaFunction
        public double getBeamEnergy() {
            return beamEnergy;
        }

        /**
         * Set the beam energy for the next collision.
         *
         * @param tev The energy in TeV, up to {@link #getMaxEnergy()}.
         * @throws LuaException If the energy is out of range.
         */
        @LuaFunction(mainThread = true)
        public void setBeamEnergy(double tev) throws LuaException {
            freshRing();
            if (!(tev > 0)) throw new LuaException("Beam energy must be above 0");
            if (tev > maxEnergy() + 1e-9) throw new LuaException(String.format(Locale.ROOT, "The ring allows at most %.2f TeV", maxEnergy()));
            beamEnergy = tev;
            setChanged();
        }

        /**
         * The energy one collision costs at the current beam energy.
         *
         * @return FE.
         */
        @LuaFunction
        public long getCollisionCost() {
            return cost(beamEnergy);
        }

        /**
         * Whether a collision is spinning up.
         *
         * @return Whether it is.
         */
        @LuaFunction
        public boolean isBusy() {
            return spinUp >= 0;
        }

        /**
         * Start a collision. It takes two seconds; a {@code collision} event says what happened.
         *
         * @return Whether it started, and if not, why.
         * @cc.treturn boolean Whether a collision started.
         * @cc.treturn string|nil Why not.
         */
        @LuaFunction(mainThread = true)
        public MethodResult collide() {
            if (spinUp >= 0) return MethodResult.of(false, "A collision is already spinning up");
            if (getLevel() instanceof ServerLevel level) checkRing(level);
            var problem = ringProblem;
            if (problem != null) return MethodResult.of(false, problem);
            if (getItem(TARGET_SLOT).isEmpty()) return MethodResult.of(false, "No target in the collider");
            var needed = cost(beamEnergy);
            if (!energy.spend(needed)) return MethodResult.of(false, "Needs " + needed + " FE");
            if (getLevel() instanceof ServerLevel level) {
                setRingActive(level, true);
                level.playSound(null, getBlockPos(), SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.0f, 0.5f);
            }
            spinUp = SPIN_UP;
            return MethodResult.of(true);
        }

        /**
         * What the last collision did.
         *
         * @return The same table the {@code collision} event carries, or nil.
         */
        @LuaFunction
        public @Nullable Map<String, Object> getLastCollision() {
            return lastCollision;
        }

        /**
         * The energy stored.
         *
         * @return The energy, in FE.
         */
        @LuaFunction
        public long getEnergy() {
            return energy.stored();
        }

        /**
         * The most energy the collider holds.
         *
         * @return The capacity, in FE.
         */
        @LuaFunction
        public long getEnergyCapacity() {
            return energy.capacity();
        }
    }
}
