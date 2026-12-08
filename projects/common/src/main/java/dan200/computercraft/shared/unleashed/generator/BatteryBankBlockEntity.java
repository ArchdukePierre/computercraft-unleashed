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
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * A battery bank: sixteen million FE in lithium cells. On a grid it charges from spare power and gives it back when the
 * generators fall short. A program can make it only charge, only give power, or neither.
 */
public class BatteryBankBlockEntity extends MachineBlockEntity implements EnergyNode {
    public static final long CAPACITY = 16_000_000;
    private static final long RATE = 32_768;

    /**
     * What the bank does.
     */
    enum Mode {
        AUTO, CHARGE, DISCHARGE, OFF;

        String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final EnergyBuffer energy = new EnergyBuffer(CAPACITY, RATE, RATE);
    private final Peripheral peripheral = new Peripheral();
    private volatile Mode mode = Mode.AUTO;
    private long lastStored;
    private long inThisSecond;
    private long outThisSecond;
    private volatile long inRate;
    private volatile long outRate;

    public BatteryBankBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    protected void serverTick(ServerLevel level) {
        var now = energy.stored();
        if (now > lastStored) inThisSecond += now - lastStored;
        if (now < lastStored) outThisSecond += lastStored - now;
        if (mode == Mode.DISCHARGE) outThisSecond += EnergyHelper.pushAll(level, getBlockPos(), this, RATE);
        lastStored = energy.stored();

        if (level.getGameTime() % 20 == 0) {
            inRate = inThisSecond / 20;
            outRate = outThisSecond / 20;
            inThisSecond = outThisSecond = 0;
        }
        if (level.getGameTime() % 10 == 0) {
            showState(PowerBlocks.CHARGE, (int) Math.round(energy.fraction() * 4));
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
        return mode == Mode.AUTO || mode == Mode.CHARGE;
    }

    @Override
    public boolean providesEnergy(@Nullable Direction side) {
        return mode == Mode.AUTO || mode == Mode.DISCHARGE;
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        return List.of(
            Component.translatable("gui.computercraft.unleashed.stored", EnergyHelper.format(energy.stored()), EnergyHelper.format(energy.capacity())),
            Component.translatable("gui.computercraft.unleashed.capacitor.rates", EnergyHelper.format(inRate), EnergyHelper.format(outRate)),
            Component.translatable("gui.computercraft.unleashed.battery.mode", mode.id())
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        energy.save(tag);
        tag.putString("Mode", mode.id());
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        energy.load(tag);
        lastStored = energy.stored();
        mode = Mode.AUTO;
        for (var m : Mode.values()) {
            if (m.id().equals(tag.getString("Mode"))) mode = m;
        }
    }

    /**
     * A battery bank stores sixteen million FE. On its own setting it charges from spare grid power and gives it back
     * when the generators fall short.
     *
     * @cc.module battery_bank
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(BatteryBankBlockEntity.this);
        }

        @Override
        public String getType() {
            return "battery_bank";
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
         * What the bank does.
         *
         * @return One of {@code auto}, {@code charge}, {@code discharge} or {@code off}.
         */
        @LuaFunction
        public String getMode() {
            return mode.id();
        }

        /**
         * Set what the bank does: {@code auto} charges from spare power and covers shortfalls, {@code charge} only
         * charges, {@code discharge} only gives power (also to machines touching it), {@code off} does neither.
         *
         * @param mode The mode.
         * @throws LuaException If the mode is not one of those.
         */
        @LuaFunction
        public void setMode(String mode) throws LuaException {
            for (var m : Mode.values()) {
                if (m.id().equals(mode)) {
                    BatteryBankBlockEntity.this.mode = m;
                    setChanged();
                    return;
                }
            }
            throw new LuaException("Unknown mode '" + mode + "' (use auto, charge, discharge or off)");
        }
    }
}
