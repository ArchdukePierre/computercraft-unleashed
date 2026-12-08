// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.storage;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.unleashed.MachineBlock;
import dan200.computercraft.shared.unleashed.MachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.UnleashedSides;
import dan200.computercraft.shared.unleashed.energy.EnergyBuffer;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A capacitor bank: stores two million FE. It takes energy in on every side and gives it out only on the sides set as
 * outputs (its front, to start with), so it can sit between a generator and the machines it feeds.
 */
public class CapacitorBankBlockEntity extends MachineBlockEntity implements EnergyNode {
    public static final long CAPACITY = 2_000_000;
    private static final long RATE = 8_192;

    private final EnergyBuffer energy = new EnergyBuffer(CAPACITY, RATE, RATE);
    private final Peripheral peripheral = new Peripheral();
    private volatile int outputs = -1;

    private long lastStored;
    private volatile long inRate;
    private volatile long outRate;
    private long inThisSecond;
    private long outThisSecond;

    public CapacitorBankBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private Direction facing() {
        var state = getBlockState();
        return state.hasProperty(MachineBlock.FACING) ? state.getValue(MachineBlock.FACING) : Direction.NORTH;
    }

    private int outputMask() {
        var mask = outputs;
        return mask < 0 ? 1 << facing().ordinal() : mask;
    }

    @Override
    protected void serverTick(ServerLevel level) {
        var before = energy.stored();
        var pushed = EnergyHelper.pushAll(level, getBlockPos(), this, RATE);
        outThisSecond += pushed;
        inThisSecond += Math.max(0, before - lastStored);
        lastStored = energy.stored();

        if (level.getGameTime() % 20 == 0) {
            inRate = inThisSecond / 20;
            outRate = outThisSecond / 20;
            inThisSecond = 0;
            outThisSecond = 0;
        }

        if (level.getGameTime() % 10 == 0) {
            var charge = (int) Math.round(energy.fraction() * 4);
            showState(CapacitorBankBlock.CHARGE, charge);
            level.updateNeighbourForOutputSignal(getBlockPos(), getBlockState().getBlock());
        }
    }

    int comparatorSignal() {
        var fraction = energy.fraction();
        return fraction <= 0 ? 0 : 1 + (int) Math.floor(fraction * 14);
    }

    @Override
    public EnergyBuffer energy() {
        return energy;
    }

    @Override
    public boolean acceptsEnergy(@Nullable Direction side) {
        return side == null || (outputMask() & (1 << side.ordinal())) == 0;
    }

    @Override
    public boolean providesEnergy(@Nullable Direction side) {
        return side == null || (outputMask() & (1 << side.ordinal())) != 0;
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        return List.of(
            Component.translatable("gui.computercraft.unleashed.stored", EnergyHelper.format(energy.stored()), EnergyHelper.format(energy.capacity())),
            Component.translatable("gui.computercraft.unleashed.capacitor.rates", EnergyHelper.format(inRate), EnergyHelper.format(outRate))
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        energy.save(tag);
        tag.putInt("Outputs", outputs);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        energy.load(tag);
        lastStored = energy.stored();
        outputs = tag.contains("Outputs") ? tag.getInt("Outputs") : -1;
    }

    /**
     * A capacitor bank stores energy. It takes energy in on every side and gives it out on its output sides.
     *
     * @cc.module capacitor
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(CapacitorBankBlockEntity.this);
        }

        @Override
        public String getType() {
            return "capacitor";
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
         * The most energy the bank holds.
         *
         * @return The capacity, in FE.
         */
        @LuaFunction
        public long getEnergyCapacity() {
            return energy.capacity();
        }

        /**
         * How full the bank is.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getFill() {
            return energy.fraction();
        }

        /**
         * The energy coming in, averaged over the last second.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public long getInputRate() {
            return inRate;
        }

        /**
         * The energy going out, averaged over the last second.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public long getOutputRate() {
            return outRate;
        }

        /**
         * Make a side give energy out (and stop taking it in), or take it in again.
         *
         * @param side   The side: north, south, east, west, up or down, or front, back, left, right, top or bottom.
         * @param output Whether the side gives energy out.
         * @throws LuaException If the side is not a side.
         */
        @LuaFunction
        public void setOutput(String side, boolean output) throws LuaException {
            var dir = UnleashedSides.parse(side, facing());
            var mask = outputMask();
            mask = output ? mask | (1 << dir.ordinal()) : mask & ~(1 << dir.ordinal());
            outputs = mask;
            setChanged();
        }

        /**
         * Whether a side gives energy out.
         *
         * @param side The side, as for {@link #setOutput}.
         * @return Whether it does.
         * @throws LuaException If the side is not a side.
         */
        @LuaFunction
        public boolean getOutput(String side) throws LuaException {
            var dir = UnleashedSides.parse(side, facing());
            return (outputMask() & (1 << dir.ordinal())) != 0;
        }

        /**
         * Every side and whether it gives energy out.
         *
         * @return A table of side names to true or false.
         */
        @LuaFunction
        public Map<String, Boolean> getOutputs() {
            var out = new HashMap<String, Boolean>();
            var mask = outputMask();
            for (var dir : Direction.values()) out.put(dir.getName(), (mask & (1 << dir.ordinal())) != 0);
            return out;
        }
    }
}
