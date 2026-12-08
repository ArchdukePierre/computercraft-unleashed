// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.generator;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.unleashed.ContainerMachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A boiler: boils water into steam for the steam turbine on top of it. It burns furnace fuel at the rate a program
 * sets, and lava touching it adds free heat. It needs water source blocks touching it: each gives 25 mB of water a
 * tick.
 */
public class BoilerBlockEntity extends ContainerMachineBlockEntity implements SteamSource {
    public static final int FUEL_STEAM = 40;
    public static final int LAVA_STEAM = 6;
    public static final int WATER_PER_SOURCE = 25;
    private static final int STEAM_CAPACITY = 4_000;
    private static final int BURN_SPEED = 4;

    private final Peripheral peripheral = new Peripheral();
    private volatile double burnRate;
    private double burnLeft;
    private volatile int burnTotal;
    private volatile double temperature = 20;
    private volatile int waterSources;
    private volatile int lavaSources;
    private volatile int steamRate;
    private int steam;
    private boolean scanned;

    public BoilerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, 1);
    }

    @Override
    protected void serverTick(ServerLevel level) {
        if (!scanned || (level.getGameTime() + getBlockPos().asLong()) % 40 == 0) scan(level);

        var rate = burnRate;
        var heat = lavaSources * (double) LAVA_STEAM;
        var burning = false;
        if (rate > 0) {
            if (burnLeft <= 0) takeFuel(level);
            if (burnLeft > 0) {
                burnLeft -= BURN_SPEED * rate;
                heat += FUEL_STEAM * rate;
                burning = true;
            }
        }

        var now = Math.max(20, temperature - (temperature - 20) * 0.001 - (heat <= 0 ? 0.05 : 0));
        if (now < 100) now = Math.min(100, now + heat * 0.08);
        var made = 0;
        if (now >= 100 && heat > 0) {
            made = (int) Math.min(heat, waterSources * WATER_PER_SOURCE);
            now = Math.min(300, now + (heat - made) * 0.02);
        }
        temperature = now;
        steam = Math.min(STEAM_CAPACITY, steam + made);
        steamRate = made;

        if ((level.getGameTime() & 7) == 0) showState(PowerBlocks.LIT, burning || (lavaSources > 0 && temperature > 60));
    }

    private void takeFuel(ServerLevel level) {
        var fuel = getItem(0);
        var time = PlatformHelper.get().getBurnTime(fuel);
        if (fuel.isEmpty() || time <= 0) return;
        var remainder = fuel.getItem().getCraftingRemainingItem();
        var left = fuel.copy();
        left.shrink(1);
        burnLeft = burnTotal = time;
        if (left.isEmpty()) {
            setItem(0, remainder == null ? ItemStack.EMPTY : new ItemStack(remainder));
        } else {
            setItem(0, left);
            if (remainder != null) {
                var pos = getBlockPos();
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, new ItemStack(remainder));
            }
        }
    }

    private void scan(ServerLevel level) {
        scanned = true;
        var water = 0;
        var lava = 0;
        for (var dir : Direction.values()) {
            if (dir == Direction.UP) continue;
            var fluid = level.getFluidState(getBlockPos().relative(dir));
            if (!fluid.isSource()) continue;
            if (fluid.is(FluidTags.WATER)) water++;
            if (fluid.is(FluidTags.LAVA)) lava++;
        }
        waterSources = water;
        lavaSources = lava;
    }

    @Override
    public int takeSteam(int max) {
        var taken = Math.max(0, Math.min(max, steam));
        steam -= taken;
        return taken;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return PlatformHelper.get().getBurnTime(stack) > 0;
    }

    @Override
    protected boolean canExtract(int slot) {
        return PlatformHelper.get().getBurnTime(getItem(slot)) <= 0;
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        return List.of(
            Component.translatable("gui.computercraft.unleashed.boiler.heat", String.format(Locale.ROOT, "%.0f", temperature), steamRate),
            Component.translatable("gui.computercraft.unleashed.boiler.rate", Math.round(burnRate * 100)),
            Component.translatable("gui.computercraft.unleashed.boiler.sources", waterSources, lavaSources)
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        saveItems(tag);
        tag.putDouble("BurnRate", burnRate);
        tag.putDouble("BurnLeft", burnLeft);
        tag.putInt("BurnTotal", burnTotal);
        tag.putDouble("Temperature", temperature);
        tag.putInt("Steam", steam);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        loadItems(tag);
        burnRate = Math.max(0, Math.min(1, tag.getDouble("BurnRate")));
        burnLeft = tag.getDouble("BurnLeft");
        burnTotal = tag.getInt("BurnTotal");
        temperature = tag.contains("Temperature") ? tag.getDouble("Temperature") : 20;
        steam = tag.getInt("Steam");
    }

    /**
     * A boiler turns water into steam for the steam turbine on top of it. It burns furnace fuel only as fast as a
     * program tells it to.
     *
     * @cc.module boiler
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(BoilerBlockEntity.this);
        }

        @Override
        public String getType() {
            return "boiler";
        }

        /**
         * The water's temperature. It boils at 100.
         *
         * @return Degrees Celsius.
         */
        @LuaFunction
        public double getTemperature() {
            return temperature;
        }

        /**
         * The steam made in the last tick.
         *
         * @return mB per tick.
         */
        @LuaFunction
        public int getSteamRate() {
            return steamRate;
        }

        /**
         * How fast the boiler burns its fuel.
         *
         * @return From 0 (not burning) to 1 (full).
         */
        @LuaFunction
        public double getBurnRate() {
            return burnRate;
        }

        /**
         * Set how fast the boiler burns its fuel. At 1 it makes 40 mB of steam a tick from fuel, and uses fuel four
         * times as fast as a furnace.
         *
         * @param rate From 0 (not burning) to 1 (full).
         * @throws LuaException If the rate is out of range.
         */
        @LuaFunction
        public void setBurnRate(double rate) throws LuaException {
            if (!(rate >= 0 && rate <= 1)) throw new LuaException("Burn rate must be between 0 and 1");
            burnRate = rate;
            setChanged();
        }

        /**
         * The water source blocks touching the boiler (not counting the top).
         *
         * @return The count.
         */
        @LuaFunction
        public int getWaterSources() {
            return waterSources;
        }

        /**
         * The lava source blocks touching the boiler (not counting the top).
         *
         * @return The count.
         */
        @LuaFunction
        public int getLavaSources() {
            return lavaSources;
        }

        /**
         * The fuel waiting in the boiler.
         *
         * @return A table with {@code name} and {@code count}, or {@code nil} if there is none.
         */
        @LuaFunction(mainThread = true)
        public @Nullable Map<String, Object> getFuel() {
            var fuel = getItem(0);
            if (fuel.isEmpty()) return null;
            return Map.of("name", BuiltInRegistries.ITEM.getKey(fuel.getItem()).toString(), "count", fuel.getCount());
        }

        /**
         * How long the fuel burning now lasts at the current burn rate.
         *
         * @return Ticks, or 0 if nothing is burning.
         */
        @LuaFunction
        public int getBurnTime() {
            var rate = burnRate;
            return rate <= 0 || burnLeft <= 0 ? 0 : (int) Math.ceil(burnLeft / (BURN_SPEED * rate));
        }
    }
}
