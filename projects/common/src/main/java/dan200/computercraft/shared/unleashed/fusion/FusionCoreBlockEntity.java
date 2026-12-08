// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.fusion;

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
import dan200.computercraft.shared.unleashed.material.MaterialRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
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

/**
 * A fusion reactor's core. It burns deuterium into a great deal of energy, if a program keeps its plasma confined.
 * See {@link FusionPlasma} for how the plasma behaves.
 * <p>
 * The core needs field coils on its four sides (and better, on the four corners too), a million FE to ignite, and
 * deuterium cells in its slot. It gives energy out of its top and bottom. A lost plasma is a safe shutdown: the fuel
 * in it is gone, nothing else is harmed.
 */
public class FusionCoreBlockEntity extends ContainerMachineBlockEntity implements EnergyNode {
    public static final long IGNITION_ENERGY = 1_000_000;
    public static final int IGNITION_FUEL = 100;
    public static final int CELL_FUEL = 1_000;
    private static final long CAPACITY = 10_000_000;

    private final EnergyBuffer energy = new EnergyBuffer(CAPACITY, 100_000, 100_000);
    private final FusionPlasma plasma = new FusionPlasma();
    private final Peripheral peripheral = new Peripheral();

    private volatile double fieldTarget = 0.5;
    private volatile double heating = 0;
    private volatile double injection = 0;

    private double fuel;
    private int coils;
    private boolean lowFuelSent;
    private long burnTicks;

    private volatile double temperature;
    private volatile double density;
    private volatile double field;
    private volatile double stability = 1;
    private volatile double rate;
    private volatile double output;
    private volatile double costs;
    private volatile double required;
    private volatile boolean burning;
    private volatile long fuelUnits;
    private volatile int coilCount;

    public FusionCoreBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, 1);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return stack.is(UnleashedRegistry.Items.DEUTERIUM_CELL.get()) || stack.is(MaterialRegistry.Items.DT_FUEL_CELL.get());
    }

    private static int cellFuel(ItemStack stack) {
        return stack.is(MaterialRegistry.Items.DT_FUEL_CELL.get()) ? 2 * CELL_FUEL : CELL_FUEL;
    }

    @Override
    protected boolean canExtract(int slot) {
        return false;
    }

    private double confinement() {
        return 0.85 + 0.0375 * (Math.max(4, coils) - 4);
    }

    private void scanCoils(ServerLevel level) {
        var pos = getBlockPos();
        var sides = 0;
        var corners = 0;
        for (var dx = -1; dx <= 1; dx++) {
            for (var dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                if (!level.getBlockState(pos.offset(dx, 0, dz)).is(UnleashedRegistry.Blocks.FIELD_COIL.get())) continue;
                if (dx == 0 || dz == 0) {
                    sides++;
                } else {
                    corners++;
                }
            }
        }
        coils = sides == 4 ? 4 + corners : sides;
        coilCount = coils;
    }

    private void showCoils(ServerLevel level, boolean powered) {
        var pos = getBlockPos();
        for (var dx = -1; dx <= 1; dx++) {
            for (var dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                var coilPos = pos.offset(dx, 0, dz);
                var state = level.getBlockState(coilPos);
                if (state.is(UnleashedRegistry.Blocks.FIELD_COIL.get()) && state.getValue(FieldCoilBlock.POWERED) != powered) {
                    level.setBlock(coilPos, state.setValue(FieldCoilBlock.POWERED, powered), 3);
                }
            }
        }
    }

    @Override
    protected void serverTick(ServerLevel level) {
        if (level.getGameTime() % 20 == 0) scanCoils(level);

        if (fuel < CELL_FUEL) {
            var cell = getItem(0);
            if (!cell.isEmpty() && canPlaceItem(0, cell)) {
                var units = cellFuel(cell);
                cell.shrink(1);
                fuel += units;
                setChanged();
            }
        }

        if (plasma.isBurning()) burn(level);

        EnergyHelper.pushAll(level, getBlockPos(), this, energy.maxExtract());

        if (level.getGameTime() % 10 == 0) {
            var plasmaLevel = !plasma.isBurning() ? 0 : plasma.temperature() < 80 ? 1 : plasma.temperature() < 160 ? 2 : 3;
            showState(FusionCoreBlock.PLASMA, plasmaLevel);
            showCoils(level, plasma.isBurning());
            level.updateNeighbourForOutputSignal(getBlockPos(), getBlockState().getBlock());
        }

        publish();
    }

    private void publish() {
        temperature = plasma.temperature();
        density = plasma.density();
        field = plasma.field();
        stability = plasma.stability();
        rate = plasma.rate();
        burning = plasma.isBurning();
        required = plasma.requiredField(confinement());
        fuelUnits = (long) Math.floor(fuel) + (long) getItem(0).getCount() * cellFuel(getItem(0));
    }

    private void burn(ServerLevel level) {
        if (coils < 4) {
            quench(level, "no_coils");
            return;
        }

        var target = fieldTarget;
        var fieldCost = FusionPlasma.FIELD_COST * target * target * coils / 8.0;
        var fieldPaid = pay(fieldCost);
        var heatCost = FusionPlasma.HEATING_COST * heating;
        var heatPaid = pay(heatCost);

        var inject = injection;
        var fuelWanted = inject * FusionPlasma.FUEL_PER_TICK;
        if (fuelWanted > fuel) inject = fuel <= 0 ? 0 : inject * fuel / fuelWanted;
        fuel = Math.max(0, fuel - inject * FusionPlasma.FUEL_PER_TICK);

        var lost = plasma.tick(target, heating * heatPaid, inject, fieldPaid, confinement());
        costs = fieldCost * fieldPaid + heatCost * heatPaid;
        if (lost != null) {
            quench(level, lost.name().toLowerCase(Locale.ROOT));
            return;
        }

        var made = plasma.output();
        output = made;
        energy.generate(Math.round(made));
        burnTicks++;
        if (burnTicks == 20L * 60 * 60) UnleashedTrigger.award(level, this, "fusion_hour");

        if (fuelUnits < 200 && !lowFuelSent) {
            lowFuelSent = true;
            peripheral.queueEvent("fusion_low_fuel", fuelUnits);
        } else if (fuelUnits > 500) {
            lowFuelSent = false;
        }
    }

    private double pay(double cost) {
        if (cost <= 0) return 1;
        var whole = Math.round(cost);
        if (energy.spend(whole)) return 1;
        var have = energy.stored();
        energy.spend(have);
        return whole <= 0 ? 1 : (double) have / whole;
    }

    private void quench(ServerLevel level, String reason) {
        plasma.quench();
        output = 0;
        costs = 0;
        burnTicks = 0;
        var pos = getBlockPos();
        level.playSound(null, pos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 1.0f, 0.6f);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 12, 0.3, 0.2, 0.3, 0.02);
        peripheral.queueEvent("fusion_quench", reason);
        setChanged();
    }

    int comparatorSignal() {
        if (!plasma.isBurning()) return 0;
        return 1 + (int) Math.min(14, Math.floor(plasma.output() / FusionPlasma.PEAK_OUTPUT * 15));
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
        return side == null || side.getAxis() == Direction.Axis.Y;
    }

    @Override
    public long receiveEnergy(@Nullable Direction side, long amount, boolean simulate) {
        return plasma.isBurning() ? 0 : energy.receive(amount, simulate);
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        var lines = new java.util.ArrayList<Component>();
        if (plasma.isBurning()) {
            lines.add(Component.translatable("gui.computercraft.unleashed.fusion.burning",
                String.format(Locale.ROOT, "%.0f", temperature), String.format(Locale.ROOT, "%.2f", density)));
            lines.add(Component.translatable("gui.computercraft.unleashed.fusion.field",
                String.format(Locale.ROOT, "%.2f", field), String.format(Locale.ROOT, "%.2f", required), Math.round(stability * 100)));
            lines.add(Component.translatable("gui.computercraft.unleashed.output", Math.round(output - costs)));
        } else {
            lines.add(Component.translatable("gui.computercraft.unleashed.fusion.cold"));
        }
        lines.add(Component.translatable("gui.computercraft.unleashed.stored", EnergyHelper.format(energy.stored()), EnergyHelper.format(energy.capacity())));
        lines.add(Component.translatable("gui.computercraft.unleashed.fusion.fuel", fuelUnits, coilCount));
        return lines;
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        saveItems(tag);
        energy.save(tag);
        tag.putDouble("Fuel", fuel);
        tag.putDouble("FieldTarget", fieldTarget);
        tag.putDouble("Heating", heating);
        tag.putDouble("Injection", injection);
        var p = new CompoundTag();
        p.putBoolean("Burning", plasma.isBurning());
        p.putDouble("Temperature", plasma.temperature());
        p.putDouble("Density", plasma.density());
        p.putDouble("Field", plasma.field());
        p.putDouble("Stability", plasma.stability());
        tag.put("Plasma", p);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        loadItems(tag);
        energy.load(tag);
        fuel = tag.getDouble("Fuel");
        if (tag.contains("FieldTarget")) fieldTarget = tag.getDouble("FieldTarget");
        heating = tag.getDouble("Heating");
        injection = tag.getDouble("Injection");
        var p = tag.getCompound("Plasma");
        plasma.restore(p.getBoolean("Burning"), p.getDouble("Temperature"), p.getDouble("Density"), p.getDouble("Field"), p.contains("Stability") ? p.getDouble("Stability") : 1);
    }

    private static double unit(double value) {
        return FusionPlasma.clamp(value, 0, 1);
    }

    /**
     * A fusion reactor makes a great deal of energy from deuterium, while a program keeps its plasma confined.
     * <p>
     * Set the field strength, the heaters and the fuel injection, and watch the plasma: the field must stay above
     * {@link #getRequiredField()} or the plasma loses stability. Events: {@code fusion_ignited},
     * {@code fusion_quench} (with the reason) and {@code fusion_low_fuel}.
     *
     * @cc.module fusion_reactor
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(FusionCoreBlockEntity.this);
        }

        @Override
        public String getType() {
            return "fusion_reactor";
        }

        /**
         * Light the plasma. Needs four field coils, a million FE in the core and 100 units of fuel.
         *
         * @return Whether it lit, and if not, why.
         * @cc.treturn boolean Whether the plasma lit.
         * @cc.treturn string|nil Why not.
         */
        @LuaFunction(mainThread = true)
        public MethodResult ignite() {
            var level = getLevel();
            if (!(level instanceof ServerLevel server)) return MethodResult.of(false, "Not loaded");
            if (plasma.isBurning()) return MethodResult.of(false, "Already burning");
            scanCoils(server);
            if (coils < 4) return MethodResult.of(false, "Needs field coils on all four sides");
            var cells = getItem(0).getCount();
            if (fuel + (long) cells * cellFuel(getItem(0)) < IGNITION_FUEL) return MethodResult.of(false, "Needs deuterium");
            if (energy.stored() < IGNITION_ENERGY) return MethodResult.of(false, "Needs " + IGNITION_ENERGY + " FE to ignite");
            if (fuel < IGNITION_FUEL && cells > 0) {
                var units = cellFuel(getItem(0));
                getItem(0).shrink(1);
                fuel += units;
            }
            energy.spend(IGNITION_ENERGY);
            fuel -= IGNITION_FUEL;
            plasma.ignite(fieldTarget);
            publish();
            var pos = getBlockPos();
            server.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.0f, 1.4f);
            server.sendParticles(ParticleTypes.FLASH, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, 0, 0, 0, 0);
            queueEvent("fusion_ignited");
            UnleashedTrigger.award(server, FusionCoreBlockEntity.this, "fusion_ignited");
            setChanged();
            return MethodResult.of(true);
        }

        /**
         * Shut the reactor down at once. The fuel in the plasma is lost.
         */
        @LuaFunction(mainThread = true)
        public void scram() {
            if (plasma.isBurning() && getLevel() instanceof ServerLevel server) quench(server, "scram");
            publish();
        }

        /**
         * Whether the plasma is burning.
         *
         * @return Whether it is.
         */
        @LuaFunction
        public boolean isIgnited() {
            return burning;
        }

        /**
         * The plasma's temperature.
         *
         * @return Millions of kelvin. Fusion is best near 150.
         */
        @LuaFunction
        public double getTemperature() {
            return temperature;
        }

        /**
         * The plasma's density.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getDensity() {
            return density;
        }

        /**
         * The magnetic field holding the plasma now. It follows the target set by {@link #setFieldStrength} over a
         * second or so.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getFieldStrength() {
            return field;
        }

        /**
         * The field the operator asked for.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getFieldTarget() {
            return fieldTarget;
        }

        /**
         * Set the magnetic field. A stronger field holds a hotter, denser plasma but costs more energy.
         *
         * @param strength From 0 to 1.
         */
        @LuaFunction
        public void setFieldStrength(double strength) {
            fieldTarget = unit(strength);
            setChanged();
        }

        /**
         * The field the plasma needs now. Below it, stability falls.
         *
         * @return The field needed (above 1 means no field can hold it).
         */
        @LuaFunction
        public double getRequiredField() {
            return required;
        }

        /**
         * How stable the plasma is. At 0 it quenches.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getStability() {
            return stability;
        }

        /**
         * The heater power.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getHeating() {
            return heating;
        }

        /**
         * Set the heater power. Heaters raise the temperature and cost energy.
         *
         * @param power From 0 to 1.
         */
        @LuaFunction
        public void setHeating(double power) {
            heating = unit(power);
            setChanged();
        }

        /**
         * The fuel injection rate.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getInjectionRate() {
            return injection;
        }

        /**
         * Set the fuel injection rate. More fuel makes the plasma denser; at full rate it uses one unit a tick.
         *
         * @param rate From 0 to 1.
         */
        @LuaFunction
        public void setInjectionRate(double rate) {
            injection = unit(rate);
            setChanged();
        }

        /**
         * The fusion rate.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getReactionRate() {
            return rate;
        }

        /**
         * The energy fusion makes now, before the field and heaters are paid for.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public double getPowerOutput() {
            return burning ? output : 0;
        }

        /**
         * The energy left after paying for the field and heaters.
         *
         * @return FE per tick (negative while starting up).
         */
        @LuaFunction
        public double getNetOutput() {
            return burning ? output - costs : 0;
        }

        /**
         * The energy stored in the core.
         *
         * @return The energy, in FE.
         */
        @LuaFunction
        public long getEnergy() {
            return energy.stored();
        }

        /**
         * The most energy the core holds.
         *
         * @return The capacity, in FE.
         */
        @LuaFunction
        public long getEnergyCapacity() {
            return energy.capacity();
        }

        /**
         * The fuel left, counting the cells in the slot.
         *
         * @return Fuel units (a deuterium cell holds 1000).
         */
        @LuaFunction
        public long getFuel() {
            return fuelUnits;
        }

        /**
         * How many field coils surround the core.
         *
         * @return From 0 to 8. Four are needed; eight confine best.
         */
        @LuaFunction
        public int getCoils() {
            return coilCount;
        }
    }
}
