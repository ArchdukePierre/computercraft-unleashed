// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.solar;

import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.unleashed.MachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.energy.EnergyBuffer;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * A photovoltaic panel: makes energy from daylight. Output follows the sun like a daylight detector does, drops in
 * rain and storms (the sky darkens) and is a quarter higher above y 128, where the air is thin.
 */
public class PhotovoltaicPanelBlockEntity extends MachineBlockEntity implements EnergyNode {
    public static final int PEAK_OUTPUT = 40;

    private final EnergyBuffer energy = new EnergyBuffer(32_000, 0, 512);
    private final Peripheral peripheral = new Peripheral();
    private volatile int output;
    private volatile int light;
    private volatile boolean sky;
    private boolean measured;

    public PhotovoltaicPanelBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    protected void serverTick(ServerLevel level) {
        if (!measured || level.getGameTime() % 20 == Math.floorMod(getBlockPos().asLong(), 20)) measure(level);
        if (output > 0) energy.generate(output);
        EnergyHelper.pushAll(level, getBlockPos(), this, energy.maxExtract());
    }

    private void measure(ServerLevel level) {
        measured = true;
        var above = getBlockPos().above();
        sky = level.canSeeSky(above);
        if (!sky || !level.dimensionType().hasSkyLight()) {
            light = 0;
            output = 0;
            return;
        }

        var brightness = level.getBrightness(LightLayer.SKY, above) - level.getSkyDarken();
        var angle = level.getSunAngle(1.0f);
        var target = angle < (float) Math.PI ? 0.0f : (float) Math.PI * 2;
        angle += (target - angle) * 0.2f;
        brightness = Math.round(brightness * Mth.cos(angle));
        light = Mth.clamp(brightness, 0, 15);

        var rate = PEAK_OUTPUT * light / 15.0;
        if (getBlockPos().getY() > 128) rate *= 1.25;
        output = (int) Math.round(rate);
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
        return side != Direction.UP;
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        return List.of(
            Component.translatable("gui.computercraft.unleashed.output", output),
            Component.translatable("gui.computercraft.unleashed.stored", EnergyHelper.format(energy.stored()), EnergyHelper.format(energy.capacity())),
            Component.translatable(sky ? "gui.computercraft.unleashed.solar.sky" : "gui.computercraft.unleashed.solar.no_sky")
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        energy.save(tag);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        energy.load(tag);
    }

    /**
     * A photovoltaic panel makes energy from daylight.
     *
     * @cc.module solar_panel
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(PhotovoltaicPanelBlockEntity.this);
        }

        @Override
        public String getType() {
            return "solar_panel";
        }

        /**
         * The energy the panel makes now.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public int getOutput() {
            return output;
        }

        /**
         * How bright the daylight on the panel is.
         *
         * @return From 0 (night or no sky) to 15 (noon, clear sky).
         */
        @LuaFunction
        public int getLight() {
            return light;
        }

        /**
         * Whether the panel can see the sky.
         *
         * @return Whether it can.
         */
        @LuaFunction
        public boolean canSeeSky() {
            return sky;
        }

        /**
         * The energy waiting in the panel.
         *
         * @return The energy, in FE.
         */
        @LuaFunction
        public long getEnergy() {
            return energy.stored();
        }

        /**
         * The most energy the panel holds.
         *
         * @return The capacity, in FE.
         */
        @LuaFunction
        public long getEnergyCapacity() {
            return energy.capacity();
        }
    }
}
