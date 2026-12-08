// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.fission;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.config.Config;
import dan200.computercraft.shared.unleashed.ContainerMachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachineBlock;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import dan200.computercraft.shared.unleashed.generator.SteamSource;
import dan200.computercraft.shared.unleashed.material.FuelRodItem;
import dan200.computercraft.shared.unleashed.material.MaterialRegistry;
import dan200.computercraft.shared.unleashed.material.Radiation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A fission reactor core. Nine fuel rods go in its slots; its 3x3x3 shell decides how it behaves: water source blocks
 * cool it (and turn the heat into steam for the turbine on top), graphite blocks moderate it, water and lead (or steel)
 * blocks shield it. The control rods start fully in and move at a tenth of their travel a second toward where a
 * program sets them; {@code scram()} drops them at once.
 * <p>
 * Over 1200 K the reactor raises an alarm. Over 1600 K the core melts into corium (or, with meltdowns turned off in the
 * server config, it SCRAMs itself at 1500 K). Unshielded, a running reactor gives radiation sickness to everyone
 * within eight blocks.
 */
public class FissionReactorBlockEntity extends ContainerMachineBlockEntity implements SteamSource {
    public static final int SLOTS = 9;
    public static final double ALARM_TEMPERATURE = 1200;
    public static final double MELTDOWN_TEMPERATURE = 1600;
    public static final double SCRAM_TEMPERATURE = 1500;
    public static final double ROD_SPEED = 0.005;
    public static final double RADIUS = 8;
    private static final int STEAM_CAPACITY = 20_000;

    private final FissionCore core = new FissionCore();
    private final Peripheral peripheral = new Peripheral();
    private volatile double rodTarget = 1;
    private volatile double rods = 1;
    private volatile int water;
    private volatile int graphite;
    private volatile double shielding;
    private volatile double radiation;
    private volatile double power;
    private volatile double temperature = 300;
    private volatile double reactivity;
    private volatile double xenon;
    private volatile int fuelRods;
    private volatile int steamRate;
    private volatile List<Map<String, Object>> fuel = List.of();
    private int steam;
    private boolean alarmed;
    private boolean radiationAlarmed;
    private int baseloadTicks;
    private boolean scanned;

    public FissionReactorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, SLOTS);
    }

    @Override
    protected void serverTick(ServerLevel level) {
        var time = level.getGameTime();
        if (!scanned || (time + getBlockPos().asLong()) % 40 == 0) scan(level);

        var target = rodTarget;
        var now = rods;
        rods = now + Math.max(-ROD_SPEED, Math.min(ROD_SPEED, target - now));

        double strength = 0;
        var count = 0;
        for (var slot = 0; slot < SLOTS; slot++) {
            var stack = getItem(slot);
            if (!stack.is(MaterialRegistry.Items.FUEL_ROD.get())) continue;
            count++;
            strength += 1 - 0.8 * FuelRodItem.burnup(stack);
        }

        core.tick(new FissionCore.Inputs(strength, graphite, water, rods));
        power = core.power();
        temperature = core.fuelTemperature();
        reactivity = core.reactivity();
        xenon = core.xenon();
        fuelRods = count;
        steamRate = (int) Math.round(core.steam());
        steam = Math.min(STEAM_CAPACITY, steam + steamRate);

        burnFuel(time);

        if (temperature > ALARM_TEMPERATURE && !alarmed) {
            alarmed = true;
            peripheral.queueEvent("reactor_alarm", "temperature");
        } else if (temperature < ALARM_TEMPERATURE - 50) {
            alarmed = false;
        }
        if (Config.fissionMeltdown) {
            if (temperature > MELTDOWN_TEMPERATURE) {
                meltdown(level);
                return;
            }
        } else if (temperature > SCRAM_TEMPERATURE && rodTarget < 1) {
            scram("temperature");
        }

        radiation = Math.max(0, Math.min(1, power * (1 - shielding)));
        if (radiation > 0.3 && !radiationAlarmed) {
            radiationAlarmed = true;
            peripheral.queueEvent("reactor_alarm", "radiation");
        } else if (radiation < 0.2) {
            radiationAlarmed = false;
        }
        if (radiation > 0.02 && (time + getBlockPos().asLong()) % 40 == 0) {
            Radiation.expose(level, getBlockPos().getCenter(), RADIUS, radiation > 0.5 ? 1 : 0, 200);
        }

        if (power > 0.05) UnleashedTrigger.award(level, this, "critical");
        baseloadTicks = power >= 0.9 && temperature < ALARM_TEMPERATURE ? baseloadTicks + 1 : 0;
        if (baseloadTicks == 12_000) UnleashedTrigger.award(level, this, "baseload");

        if ((time & 7) == 0) showState(PowerBlocks.GLOW, power < 0.01 ? 0 : power < 0.3 ? 1 : power < 0.8 ? 2 : 3);
    }

    private void burnFuel(long time) {
        var burn = Math.min(power, 2) / FissionCore.ROD_LIFE;
        var write = (time + getBlockPos().asLong()) % 20 == 0;
        var snapshot = write ? new ArrayList<Map<String, Object>>() : null;
        for (var slot = 0; slot < SLOTS; slot++) {
            var stack = getItem(slot);
            if (!stack.is(MaterialRegistry.Items.FUEL_ROD.get())) continue;
            var burnup = FuelRodItem.burnup(stack);
            if (burn > 0) {
                burnup += burn;
                if (burnup >= 1) {
                    var spent = new ItemStack(MaterialRegistry.Items.DEPLETED_FUEL_ROD.get());
                    spent.getOrCreateTag().putDouble(FuelRodItem.DECAY, 1);
                    setItem(slot, spent);
                    peripheral.queueEvent("reactor_alarm", "fuel");
                    continue;
                }
                if (write) stack.getOrCreateTag().putDouble(FuelRodItem.BURNUP, burnup);
            }
            if (snapshot != null) snapshot.add(Map.of("slot", slot + 1, "burnup", burnup));
        }
        if (snapshot != null) {
            fuel = List.copyOf(snapshot);
            if (burn > 0) setChanged();
        }
    }

    private void scan(ServerLevel level) {
        scanned = true;
        var pos = getBlockPos();
        var wet = 0;
        var moderators = 0;
        var shielded = 0;
        for (var dx = -1; dx <= 1; dx++) {
            for (var dy = -1; dy <= 1; dy++) {
                for (var dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    var p = pos.offset(dx, dy, dz);
                    var state = level.getBlockState(p);
                    var fluid = state.getFluidState();
                    if (fluid.isSource() && fluid.is(FluidTags.WATER)) {
                        wet++;
                        shielded++;
                    } else if (state.is(MaterialRegistry.Blocks.GRAPHITE_BLOCK.get())) {
                        moderators++;
                    } else if (state.is(MaterialRegistry.Blocks.LEAD_BLOCK.get()) || state.is(MaterialRegistry.Blocks.STEEL_BLOCK.get())
                        || state.getBlock() instanceof MachineBlock<?>) {
                        shielded++;
                    }
                }
            }
        }
        water = wet;
        graphite = moderators;
        shielding = shielded / 26.0;
    }

    private void scram(String reason) {
        rodTarget = 1;
        rods = 1;
        setChanged();
        peripheral.queueEvent("reactor_scram", reason);
    }

    private void meltdown(ServerLevel level) {
        var pos = getBlockPos();
        UnleashedTrigger.award(level, this, "meltdown");
        clearContent();
        level.playSound(null, pos, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 3.0f, 0.5f);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 60, 0.6, 0.8, 0.6, 0.02);
        level.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 30, 0.5, 0.5, 0.5, 0.1);
        Radiation.expose(level, pos.getCenter(), 12, 2, 600);
        level.setBlock(pos, MaterialRegistry.Blocks.CORIUM.get().defaultBlockState(), Block.UPDATE_ALL);
    }

    @Override
    public int takeSteam(int max) {
        var taken = Math.max(0, Math.min(max, steam));
        steam -= taken;
        return taken;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return stack.is(MaterialRegistry.Items.FUEL_ROD.get()) && getItem(slot).isEmpty();
    }

    @Override
    protected boolean canExtract(int slot) {
        var stack = getItem(slot);
        return stack.is(MaterialRegistry.Items.DEPLETED_FUEL_ROD.get()) || power < 0.01;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        return List.of(
            Component.translatable("gui.computercraft.unleashed.fission.power", Math.round(power * 100), String.format(Locale.ROOT, "%.0f", temperature)),
            Component.translatable("gui.computercraft.unleashed.fission.rods", Math.round(rods * 100), fuelRods),
            Component.translatable("gui.computercraft.unleashed.fission.shell", water, graphite, Math.round(shielding * 100))
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        saveItems(tag);
        core.save(tag);
        tag.putDouble("RodTarget", rodTarget);
        tag.putDouble("Rods", rods);
        tag.putInt("Steam", steam);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        loadItems(tag);
        core.load(tag);
        rodTarget = tag.contains("RodTarget") ? Math.max(0, Math.min(1, tag.getDouble("RodTarget"))) : 1;
        rods = tag.contains("Rods") ? Math.max(0, Math.min(1, tag.getDouble("Rods"))) : 1;
        steam = tag.getInt("Steam");
        power = core.power();
        temperature = core.fuelTemperature();
    }

    /**
     * A fission reactor core. A program withdraws the control rods to start the chain reaction, holds the power and
     * temperature, and drops the rods in an emergency.
     *
     * @cc.module fission_reactor
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(FissionReactorBlockEntity.this);
        }

        @Override
        public String getType() {
            return "fission_reactor";
        }

        /**
         * Where the control rods are now. They move at a tenth of their travel a second toward where they are set.
         *
         * @return From 0 (all out) to 1 (all in).
         */
        @LuaFunction
        public double getControlRods() {
            return rods;
        }

        /**
         * Set where the control rods should go. Withdraw them slowly: past prompt criticality the power runs away in
         * moments.
         *
         * @param value From 0 (all out) to 1 (all in).
         * @throws LuaException If the value is out of range.
         */
        @LuaFunction
        public void setControlRods(double value) throws LuaException {
            if (!(value >= 0 && value <= 1)) throw new LuaException("Control rods must be between 0 and 1");
            rodTarget = value;
            setChanged();
        }

        /**
         * Drop every control rod in at once and stop the chain reaction.
         */
        @LuaFunction
        public void scram() {
            FissionReactorBlockEntity.this.scram("manual");
        }

        /**
         * The reactor's power.
         *
         * @return As a fraction of full power (1).
         */
        @LuaFunction
        public double getPower() {
            return power;
        }

        /**
         * The core's reactivity: above 0 the power rises, below 0 it falls. Above 0.0065 (prompt critical) it runs
         * away.
         *
         * @return The reactivity.
         */
        @LuaFunction
        public double getReactivity() {
            return reactivity;
        }

        /**
         * The fuel's temperature.
         *
         * @return Kelvin.
         */
        @LuaFunction
        public double getTemperature() {
            return temperature;
        }

        /**
         * The temperature at which the core melts down (or shuts itself down, if meltdowns are off).
         *
         * @return Kelvin.
         */
        @LuaFunction
        public double getMaxTemperature() {
            return Config.fissionMeltdown ? MELTDOWN_TEMPERATURE : SCRAM_TEMPERATURE;
        }

        /**
         * The steam the reactor made in the last tick, for the turbine on top of it.
         *
         * @return mB per tick.
         */
        @LuaFunction
        public int getSteamRate() {
            return steamRate;
        }

        /**
         * The xenon in the core, relative to its level at steady full power. After a shutdown it rises for minutes.
         *
         * @return From 0 to about 2.5.
         */
        @LuaFunction
        public double getXenon() {
            return xenon;
        }

        /**
         * The fuel rods in the core (not counting depleted ones).
         *
         * @return The count.
         */
        @LuaFunction
        public int getFuelRods() {
            return fuelRods;
        }

        /**
         * Each fuel rod and how far it has burnt.
         *
         * @return A list of tables with {@code slot} and {@code burnup} (0 to 1).
         */
        @LuaFunction
        public List<Map<String, Object>> getFuel() {
            return fuel;
        }

        /**
         * The water source blocks in the reactor's shell.
         *
         * @return The count.
         */
        @LuaFunction
        public int getCoolant() {
            return water;
        }

        /**
         * The graphite blocks in the reactor's shell.
         *
         * @return The count.
         */
        @LuaFunction
        public int getModerators() {
            return graphite;
        }

        /**
         * How much of the shell shields the core: water, lead and steel blocks and machines.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getShielding() {
            return shielding;
        }

        /**
         * The radiation escaping the reactor now.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getRadiation() {
            return radiation;
        }
    }
}
