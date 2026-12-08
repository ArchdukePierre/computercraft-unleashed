// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.factory;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import dan200.computercraft.shared.unleashed.material.MaterialRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A gas centrifuge: enriches uranium (and makes D-T fuel cells from lithium and deuterium). Its rotor must be run up by
 * a program: it only separates above 1400 RPM, it shakes itself apart if left at a resonance (600 and 1200 RPM) or
 * run above 1800, and a crashed rotor needs a steel plate and {@code repair()}.
 */
public class CentrifugeBlockEntity extends FactoryBlockEntity {
    public static final int USE = 48;
    public static final double MIN_SPEED = 1400;
    public static final double MAX_SAFE_SPEED = 1800;
    public static final double TOP_SPEED = 2000;

    private volatile double speed;
    private volatile double target;
    private volatile double vibration;
    private volatile double stress;
    private volatile boolean crashed;

    public CentrifugeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, 2, 1, PowerBlocks.SPINNING, 60_000);
    }

    @Override
    protected Peripheral createPeripheral() {
        return new CentrifugePeripheral();
    }

    @Override
    protected String machineType() {
        return "centrifuge";
    }

    @Override
    protected int baseUse() {
        return USE;
    }

    @Override
    protected @Nullable Job findJob(ServerLevel level) {
        return findRecipe(level, "centrifuge");
    }

    @Override
    protected boolean ready(ServerLevel level) {
        return !crashed && speed >= MIN_SPEED;
    }

    private static double resonance(double speed, double at) {
        var d = (speed - at) / 50;
        return Math.exp(-d * d);
    }

    @Override
    protected void tickMachine(ServerLevel level) {
        var goal = crashed ? 0 : target;
        var now = speed;
        var use = now > 1 || goal > 0 ? (int) Math.ceil(4 + now / 40) : 0;
        if (use == 0 || energy().spend(use)) {
            now += Math.max(-8, Math.min(5, goal - now));
        } else {
            now = Math.max(0, now - 3);
        }
        speed = now;

        var shake = Math.min(1, resonance(now, 600) + resonance(now, 1200)) + Math.max(0, (now - MAX_SAFE_SPEED) / 400);
        vibration = Math.min(1, shake);
        var load = stress;
        if (shake > 0.6) load += (shake - 0.6) * 0.01;
        if (now > MAX_SAFE_SPEED) load += (now - MAX_SAFE_SPEED) / 200 * 0.01;
        if (shake <= 0.6 && now <= MAX_SAFE_SPEED) load = Math.max(0, load - 0.002);
        stress = load;

        if (load >= 1 && !crashed) {
            crashed = true;
            speed = 0;
            stress = 0;
            setChanged();
            peripheral().queueEvent("centrifuge_crash");
            finish("stopped");
        }
        if ((level.getGameTime() & 7) == 0) showState(PowerBlocks.SPINNING, speed > 50);
    }

    @Override
    protected void onMade(ServerLevel level, Job job) {
        if (job.output().is(MaterialRegistry.Items.ENRICHED_URANIUM.get())) UnleashedTrigger.award(level, this, "enriched");
    }

    @Override
    public CentrifugePeripheral peripheral() {
        return (CentrifugePeripheral) super.peripheral();
    }

    @Override
    public List<Component> status() {
        var lines = new ArrayList<>(super.status());
        lines.add(0, Component.translatable(crashed ? "gui.computercraft.unleashed.centrifuge.crashed" : "gui.computercraft.unleashed.centrifuge.speed",
            String.format(Locale.ROOT, "%.0f", speed), String.format(Locale.ROOT, "%.0f", target)));
        return lines;
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        super.saveMachine(tag);
        tag.putDouble("Speed", speed);
        tag.putDouble("Target", target);
        tag.putDouble("Stress", stress);
        tag.putBoolean("Crashed", crashed);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        super.loadMachine(tag);
        speed = Math.max(0, tag.getDouble("Speed"));
        target = Math.max(0, Math.min(TOP_SPEED, tag.getDouble("Target")));
        stress = Math.max(0, tag.getDouble("Stress"));
        crashed = tag.getBoolean("Crashed");
    }

    /**
     * A gas centrifuge: a factory with a rotor a program must run up to speed (1400 to 1800 RPM), passing quickly
     * through its resonances at 600 and 1200 RPM.
     *
     * @cc.module centrifuge
     */
    public final class CentrifugePeripheral extends Peripheral {
        CentrifugePeripheral() {
        }

        /**
         * Set the speed the rotor runs up (or down) to.
         *
         * @param rpm From 0 to 2000.
         * @throws LuaException If the speed is out of range.
         */
        @LuaFunction
        public void setSpeed(double rpm) throws LuaException {
            if (!(rpm >= 0 && rpm <= TOP_SPEED)) throw new LuaException("Speed must be between 0 and 2000");
            target = rpm;
            setChanged();
        }

        /**
         * The rotor's speed now.
         *
         * @return RPM.
         */
        @LuaFunction
        public double getSpeed() {
            return speed;
        }

        /**
         * The speed the rotor is running towards.
         *
         * @return RPM.
         */
        @LuaFunction
        public double getTargetSpeed() {
            return target;
        }

        /**
         * How hard the rotor is shaking.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getVibration() {
            return vibration;
        }

        /**
         * Whether the rotor has crashed.
         *
         * @return Whether it has.
         */
        @LuaFunction
        public boolean isCrashed() {
            return crashed;
        }

        /**
         * Fit a new rotor after a crash, using a steel plate from the centrifuge's input.
         *
         * @return Whether it was repaired, and why not if it was not.
         * @cc.treturn boolean Whether the rotor was repaired.
         * @cc.treturn string|nil Why not: {@code not_crashed} or {@code no_steel_plate}.
         */
        @LuaFunction(mainThread = true)
        public Object[] repair() {
            if (!crashed) return new Object[]{ false, "not_crashed" };
            for (var slot = 0; slot < inputSlots(); slot++) {
                if (getItem(slot).is(MaterialRegistry.Items.STEEL_PLATE.get())) {
                    removeItem(slot, 1);
                    crashed = false;
                    stress = 0;
                    setChanged();
                    return new Object[]{ true };
                }
            }
            return new Object[]{ false, "no_steel_plate" };
        }
    }
}
