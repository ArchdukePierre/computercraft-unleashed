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
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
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
 * A steam turbine: sits on a boiler, a fission reactor or another turbine, and turns steam into energy. The valve
 * sets how much steam it takes; the load sets how hard the generator pulls on the rotor. With too little load the
 * rotor speeds up until it trips at 2200 RPM; with too much it slows down and wastes steam. It works best at 1800 RPM,
 * so a program that adjusts the load to hold that speed gets the most from its steam.
 * <p>
 * Steam it does not take is still there for the turbine above it.
 */
public class SteamTurbineBlockEntity extends MachineBlockEntity implements EnergyNode, SteamSource {
    public static final int MAX_STEAM = 500;
    public static final double FE_PER_STEAM = 2.5;
    public static final double BEST_RPM = 1800;
    public static final double TRIP_RPM = 2200;
    private static final double FULL_LOAD = MAX_STEAM * FE_PER_STEAM;
    private static final double INERTIA = 40;

    private final EnergyBuffer energy = new EnergyBuffer(200_000, 0, 8_192);
    private final Peripheral peripheral = new Peripheral();
    private volatile double valve;
    private volatile double load;
    private volatile double rpm;
    private volatile boolean tripped;
    private volatile int steamRate;
    private volatile int output;

    public SteamTurbineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static double efficiency(double rpm) {
        var off = (rpm - BEST_RPM) / 1200;
        return Math.max(0, 1 - off * off);
    }

    private @Nullable SteamSource below(ServerLevel level) {
        return level.getBlockEntity(getBlockPos().below()) instanceof SteamSource source ? source : null;
    }

    @Override
    protected void serverTick(ServerLevel level) {
        var source = below(level);
        var steam = 0;
        if (!tripped && source != null && valve > 0) steam = source.takeSteam((int) Math.round(MAX_STEAM * valve));
        steamRate = steam;

        var speed = rpm;
        var input = steam * FE_PER_STEAM;
        var pull = load * FULL_LOAD * (speed / BEST_RPM) * (speed / BEST_RPM);
        var friction = 1 + speed * 0.002;
        var squared = speed * speed + (input - pull - friction) * INERTIA * (speed < 300 ? 4 : 1);
        speed = Math.sqrt(Math.max(0, squared));
        rpm = speed;

        var made = (int) Math.round(Math.min(pull, input + speed * speed / (INERTIA * 400)) * efficiency(speed));
        output = made;
        if (made > 0) energy.generate(made);
        EnergyHelper.pushAll(level, getBlockPos(), this, energy.maxExtract());

        if (!tripped && speed > TRIP_RPM) {
            tripped = true;
            peripheral.queueEvent("turbine_trip", "overspeed");
        }
        if (made > 0 && Math.abs(speed - BEST_RPM) < 50) UnleashedTrigger.award(level, this, "full_steam");
        if ((level.getGameTime() & 7) == 0) showState(PowerBlocks.SPINNING, speed > 60);
    }

    @Override
    public int takeSteam(int max) {
        if (!(getLevel() instanceof ServerLevel level)) return 0;
        var source = below(level);
        return source != null && source != this ? source.takeSteam(max) : 0;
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
        return side != Direction.DOWN;
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        return List.of(
            Component.translatable(tripped ? "gui.computercraft.unleashed.turbine.tripped" : "gui.computercraft.unleashed.turbine.speed", String.format(Locale.ROOT, "%.0f", rpm)),
            Component.translatable("gui.computercraft.unleashed.turbine.steam", steamRate, Math.round(valve * 100), Math.round(load * 100)),
            Component.translatable("gui.computercraft.unleashed.output", output)
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        energy.save(tag);
        tag.putDouble("Valve", valve);
        tag.putDouble("Load", load);
        tag.putDouble("Rpm", rpm);
        tag.putBoolean("Tripped", tripped);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        energy.load(tag);
        valve = Math.max(0, Math.min(1, tag.getDouble("Valve")));
        load = Math.max(0, Math.min(1, tag.getDouble("Load")));
        rpm = Math.max(0, tag.getDouble("Rpm"));
        tripped = tag.getBoolean("Tripped");
    }

    /**
     * A steam turbine turns steam from the block below it into energy. A program sets the valve and the load, and
     * should hold the rotor near 1800 RPM.
     *
     * @cc.module steam_turbine
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(SteamTurbineBlockEntity.this);
        }

        @Override
        public String getType() {
            return "steam_turbine";
        }

        /**
         * The rotor's speed. 1800 is best; at 2200 the turbine trips.
         *
         * @return RPM.
         */
        @LuaFunction
        public double getRotorSpeed() {
            return rpm;
        }

        /**
         * The steam going through the turbine.
         *
         * @return mB per tick.
         */
        @LuaFunction
        public int getSteamRate() {
            return steamRate;
        }

        /**
         * How far the steam valve is open.
         *
         * @return From 0 (shut) to 1 (open: up to 500 mB a tick).
         */
        @LuaFunction
        public double getValve() {
            return valve;
        }

        /**
         * Open or shut the steam valve.
         *
         * @param value From 0 (shut) to 1 (open).
         * @throws LuaException If the value is out of range.
         */
        @LuaFunction
        public void setValve(double value) throws LuaException {
            if (!(value >= 0 && value <= 1)) throw new LuaException("Valve must be between 0 and 1");
            valve = value;
            setChanged();
        }

        /**
         * How hard the generator pulls on the rotor.
         *
         * @return From 0 (free spinning) to 1 (full field).
         */
        @LuaFunction
        public double getLoad() {
            return load;
        }

        /**
         * Set how hard the generator pulls on the rotor. More load makes more energy and slows the rotor.
         *
         * @param value From 0 (free spinning) to 1 (full field).
         * @throws LuaException If the value is out of range.
         */
        @LuaFunction
        public void setLoad(double value) throws LuaException {
            if (!(value >= 0 && value <= 1)) throw new LuaException("Load must be between 0 and 1");
            load = value;
            setChanged();
        }

        /**
         * How well the generator works at the rotor's speed now.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getEfficiency() {
            return efficiency(rpm);
        }

        /**
         * The energy the turbine made in the last tick.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public int getOutput() {
            return output;
        }

        /**
         * Whether the turbine tripped (it shut its valve after overspeeding).
         *
         * @return Whether it did.
         */
        @LuaFunction
        public boolean isTripped() {
            return tripped;
        }

        /**
         * Clear a trip once the rotor has slowed below 2000 RPM, so the valve works again.
         *
         * @return Whether the trip was cleared.
         */
        @LuaFunction
        public boolean reset() {
            if (!tripped) return true;
            if (rpm >= 2000) return false;
            tripped = false;
            setChanged();
            return true;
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
