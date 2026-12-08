// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.generator;

import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.unleashed.ContainerMachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import dan200.computercraft.shared.unleashed.energy.EnergyBuffer;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import dan200.computercraft.shared.unleashed.material.FuelRodItem;
import dan200.computercraft.shared.unleashed.material.MaterialRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * A radioisotope thermoelectric generator: turns the decay heat of spent fuel rods into a little steady energy. Each
 * depleted fuel rod in it gives 10 FE a tick at first, fading over five game days. Radioactive decay cannot be switched
 * off, so this is the one generator that needs no program.
 */
public class RtgBlockEntity extends ContainerMachineBlockEntity implements EnergyNode {
    public static final int SLOTS = 4;
    public static final int PER_ROD = 10;
    public static final int LIFETIME = 5 * 24_000;

    private final EnergyBuffer energy = new EnergyBuffer(20_000, 0, 256);
    private final Peripheral peripheral = new Peripheral();
    private volatile int output;
    private volatile int rods;
    private volatile double left;
    private double carry;

    public RtgBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, SLOTS);
    }

    @Override
    protected void serverTick(ServerLevel level) {
        var write = (level.getGameTime() + getBlockPos().asLong()) % 100 == 0;
        double power = 0;
        var count = 0;
        double sum = 0;
        for (var slot = 0; slot < SLOTS; slot++) {
            var stack = getItem(slot);
            if (!stack.is(MaterialRegistry.Items.DEPLETED_FUEL_ROD.get())) continue;
            var decay = FuelRodItem.decay(stack);
            if (decay <= 0) continue;
            count++;
            sum += decay;
            power += PER_ROD * decay * stack.getCount();
            if (write) {
                stack.getOrCreateTag().putDouble(FuelRodItem.DECAY, Math.max(0, decay - 100.0 / LIFETIME));
                setChanged();
            }
        }
        rods = count;
        left = count == 0 ? 0 : sum / count;

        carry += power;
        var made = (int) Math.floor(carry);
        carry -= made;
        output = made;
        if (made > 0) energy.generate(made);
        EnergyHelper.pushAll(level, getBlockPos(), this, energy.maxExtract());

        if ((level.getGameTime() & 15) == 0) {
            showState(PowerBlocks.ACTIVE, count > 0);
            if (count > 0) UnleashedTrigger.award(level, this, "rtg");
        }
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return stack.is(MaterialRegistry.Items.DEPLETED_FUEL_ROD.get());
    }

    @Override
    protected boolean canExtract(int slot) {
        return FuelRodItem.decay(getItem(slot)) <= 0;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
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
            Component.translatable("gui.computercraft.unleashed.rtg.rods", rods, Math.round(left * 100)),
            Component.translatable("gui.computercraft.unleashed.output", output)
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        saveItems(tag);
        energy.save(tag);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        loadItems(tag);
        energy.load(tag);
    }

    /**
     * An RTG turns the decay heat of depleted fuel rods into energy. It needs no program.
     *
     * @cc.module rtg
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(RtgBlockEntity.this);
        }

        @Override
        public String getType() {
            return "rtg";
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
         * The depleted fuel rods still giving heat.
         *
         * @return The count.
         */
        @LuaFunction
        public int getFuelRods() {
            return rods;
        }

        /**
         * How much decay heat the rods have left, on average.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getFuelLeft() {
            return left;
        }

        /**
         * The energy waiting in the RTG.
         *
         * @return The energy, in FE.
         */
        @LuaFunction
        public long getEnergy() {
            return energy.stored();
        }

        /**
         * The most energy the RTG holds.
         *
         * @return The capacity, in FE.
         */
        @LuaFunction
        public long getEnergyCapacity() {
            return energy.capacity();
        }
    }
}
