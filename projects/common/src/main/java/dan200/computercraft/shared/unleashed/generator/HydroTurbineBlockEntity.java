// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.generator;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.unleashed.MachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.energy.EnergyBuffer;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * A hydro turbine: makes energy from moving water. Each block of flowing water beside it gives 6 FE a tick, and water
 * falling onto it gives 12, through a gate a program opens. Free power, so it is small: a tier 1 trickle.
 */
public class HydroTurbineBlockEntity extends MachineBlockEntity implements EnergyNode {
    public static final int PER_SIDE = 6;
    public static final int FALLING = 12;

    private final EnergyBuffer energy = new EnergyBuffer(20_000, 0, 512);
    private final Peripheral peripheral = new Peripheral();
    private volatile double gate;
    private volatile int sides;
    private volatile boolean falling;
    private volatile int output;
    private boolean scanned;

    public HydroTurbineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    protected void serverTick(ServerLevel level) {
        if (!scanned || (level.getGameTime() + getBlockPos().asLong()) % 40 == 0) scan(level);
        output = (int) Math.round((sides * PER_SIDE + (falling ? FALLING : 0)) * gate);
        if (output > 0) energy.generate(output);
        EnergyHelper.pushAll(level, getBlockPos(), this, energy.maxExtract());
        if ((level.getGameTime() & 7) == 0) showState(PowerBlocks.SPINNING, output > 0);
    }

    private void scan(ServerLevel level) {
        scanned = true;
        var count = 0;
        for (var dir : Direction.Plane.HORIZONTAL) {
            var fluid = level.getFluidState(getBlockPos().relative(dir));
            if (fluid.is(FluidTags.WATER) && !fluid.isSource()) count++;
        }
        sides = count;
        var above = level.getFluidState(getBlockPos().above());
        falling = above.is(FluidTags.WATER) && above.hasProperty(FlowingFluid.FALLING) && above.getValue(FlowingFluid.FALLING);
    }

    @Override
    public EnergyBuffer energy() {
        return energy;
    }

    @Override
    public boolean acceptsEnergy(@Nullable Direction side) {
        return false;
    }

    @Override
    public boolean providesEnergy(@Nullable Direction side) {
        return true;
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        return List.of(
            Component.translatable("gui.computercraft.unleashed.hydro.flow", sides + (falling ? 2 : 0), Math.round(gate * 100)),
            Component.translatable("gui.computercraft.unleashed.output", output)
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        energy.save(tag);
        tag.putDouble("Gate", gate);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        energy.load(tag);
        gate = Math.max(0, Math.min(1, tag.getDouble("Gate")));
    }

    /**
     * A hydro turbine makes energy from moving water, through a gate a program opens.
     *
     * @cc.module hydro_turbine
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(HydroTurbineBlockEntity.this);
        }

        @Override
        public String getType() {
            return "hydro_turbine";
        }

        /**
         * The moving water reaching the turbine: each flowing block beside it counts 1, water falling on it 2.
         *
         * @return The flow.
         */
        @LuaFunction
        public int getFlow() {
            return sides + (falling ? 2 : 0);
        }

        /**
         * How far the gate is open.
         *
         * @return From 0 (shut) to 1 (open).
         */
        @LuaFunction
        public double getGate() {
            return gate;
        }

        /**
         * Open or shut the gate.
         *
         * @param value From 0 (shut) to 1 (open).
         * @throws LuaException If the value is out of range.
         */
        @LuaFunction
        public void setGate(double value) throws LuaException {
            if (!(value >= 0 && value <= 1)) throw new LuaException("Gate must be between 0 and 1");
            gate = value;
            setChanged();
        }

        /**
         * The energy made in the last tick.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public int getOutput() {
            return output;
        }

        /**
         * The energy waiting in the turbine.
         *
         * @return The energy, in FE.
         */
        @LuaFunction
        public long getEnergy() {
            return energy.stored();
        }

        /**
         * The most energy the turbine holds.
         *
         * @return The capacity, in FE.
         */
        @LuaFunction
        public long getEnergyCapacity() {
            return energy.capacity();
        }
    }
}
