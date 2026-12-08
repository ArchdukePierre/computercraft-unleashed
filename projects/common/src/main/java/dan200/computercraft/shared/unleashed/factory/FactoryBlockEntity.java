// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.factory;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.unleashed.ContainerMachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.PowerRegistry;
import dan200.computercraft.shared.unleashed.energy.EnergyBuffer;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A factory: an electric furnace, crusher, arc furnace or centrifuge. It does nothing until a program starts a batch
 * ({@code start(count)}), then works through its input one item at a time, using energy each tick, and sends
 * {@code machine_done} when the batch ends.
 */
public abstract class FactoryBlockEntity extends ContainerMachineBlockEntity implements EnergyNode {
    /**
     * One item's work.
     *
     * @param inputs        What it uses.
     * @param output        What it makes.
     * @param extra         A second output, or empty.
     * @param chance        The second output's chance.
     * @param energyPerTick The energy it uses each tick.
     * @param time          How long it takes, in ticks.
     */
    protected record Job(List<MachineRecipe.Input> inputs, ItemStack output, ItemStack extra, float chance, int energyPerTick, int time) {
        static Job of(MachineRecipe recipe) {
            var time = recipe.time();
            return new Job(recipe.inputs(), recipe.output(), recipe.extra(), recipe.chance(), (recipe.energy() + time - 1) / time, time);
        }
    }

    private final int inputs;
    private final int outputs;
    private final BooleanProperty working;
    private final EnergyBuffer energy;
    private final Peripheral peripheral;
    private volatile boolean running;
    private final AtomicInteger remaining = new AtomicInteger(-1);
    private final AtomicInteger made = new AtomicInteger();
    private volatile int progress;
    private volatile int jobTime = 1;
    private volatile int jobUse;
    private @Nullable Job job;

    protected FactoryBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, int inputs, int outputs, BooleanProperty working, long capacity) {
        super(type, pos, state, inputs + outputs);
        this.inputs = inputs;
        this.outputs = outputs;
        this.working = working;
        energy = new EnergyBuffer(capacity, Math.max(256, capacity / 20), 0);
        peripheral = createPeripheral();
    }

    protected Peripheral createPeripheral() {
        return new Peripheral();
    }

    protected abstract String machineType();

    protected abstract @Nullable Job findJob(ServerLevel level);

    protected abstract int baseUse();

    protected boolean ready(ServerLevel level) {
        return true;
    }

    protected void tickMachine(ServerLevel level) {
    }

    protected final int inputSlots() {
        return inputs;
    }

    protected final boolean isRunning() {
        return running;
    }

    @Override
    protected void serverTick(ServerLevel level) {
        tickMachine(level);
        if (!running) {
            progress = 0;
            if ((level.getGameTime() & 7) == 0) showState(working, false);
            return;
        }

        var job = this.job;
        if (job == null || !hasInputs(job)) job = this.job = findJob(level);
        if (job == null) {
            finish("no_input");
            return;
        }
        if (!fits(job)) {
            finish("output_full");
            return;
        }
        jobTime = job.time();
        jobUse = job.energyPerTick();
        if (!ready(level) || !energy.spend(job.energyPerTick())) {
            if ((level.getGameTime() & 7) == 0) showState(working, false);
            return;
        }

        showState(working, true);
        var done = progress + 1;
        if (done < job.time()) {
            progress = done;
            return;
        }

        progress = 0;
        complete(level, job);
        this.job = null;
        made.incrementAndGet();
        if (remaining.get() > 0 && remaining.decrementAndGet() == 0) finish("done");
    }

    protected final @Nullable Job findRecipe(ServerLevel level, String machine) {
        MachineRecipe best = null;
        for (var recipe : level.getRecipeManager().getAllRecipesFor(PowerRegistry.RecipeTypes.MACHINE.get())) {
            if (!recipe.machine().equals(machine) || !recipe.matches(this, inputs)) continue;
            if (best == null || recipe.inputs().size() > best.inputs().size()
                || (recipe.inputs().size() == best.inputs().size() && recipe.id().compareTo(best.id()) < 0)) {
                best = recipe;
            }
        }
        return best == null ? null : Job.of(best);
    }

    protected final void finish(String reason) {
        if (!running) return;
        running = false;
        progress = 0;
        setChanged();
        peripheral.queueEvent("machine_done", made.get(), reason);
    }

    private boolean hasInputs(Job job) {
        var used = new boolean[inputs];
        for (var input : job.inputs()) {
            if (find(input.ingredient(), input.count(), used) < 0) return false;
        }
        return true;
    }

    private int find(Ingredient ingredient, int count, boolean[] used) {
        for (var slot = 0; slot < inputs; slot++) {
            if (used[slot]) continue;
            var stack = getItem(slot);
            if (!stack.isEmpty() && ingredient.test(stack) && stack.getCount() >= count) {
                used[slot] = true;
                return slot;
            }
        }
        return -1;
    }

    private boolean fits(Job job) {
        var room = new ItemStack[outputs];
        for (var i = 0; i < outputs; i++) room[i] = getItem(inputs + i).copy();
        return place(room, job.output().copy()) && (job.extra().isEmpty() || place(room, job.extra().copy()));
    }

    private boolean place(ItemStack[] slots, ItemStack stack) {
        for (var i = 0; i < slots.length && !stack.isEmpty(); i++) {
            var slot = slots[i];
            if (slot.isEmpty()) {
                slots[i] = stack.copy();
                stack.setCount(0);
            } else if (ItemStack.isSameItemSameTags(slot, stack)) {
                var move = Math.min(stack.getCount(), Math.min(slot.getMaxStackSize(), getMaxStackSize()) - slot.getCount());
                if (move > 0) {
                    slot.grow(move);
                    stack.shrink(move);
                }
            }
        }
        return stack.isEmpty();
    }

    private void complete(ServerLevel level, Job job) {
        var used = new boolean[inputs];
        for (var input : job.inputs()) {
            var slot = find(input.ingredient(), input.count(), used);
            if (slot >= 0) removeItem(slot, input.count());
        }
        var slots = new ItemStack[outputs];
        for (var i = 0; i < outputs; i++) slots[i] = getItem(inputs + i).copy();
        place(slots, job.output().copy());
        if (!job.extra().isEmpty() && level.random.nextFloat() < job.chance()) place(slots, job.extra().copy());
        for (var i = 0; i < outputs; i++) setItem(inputs + i, slots[i]);
        onMade(level, job);
    }

    protected void onMade(ServerLevel level, Job job) {
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot < inputs;
    }

    @Override
    protected boolean canExtract(int slot) {
        return slot >= inputs;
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
        return false;
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        var lines = new ArrayList<Component>();
        lines.add(Component.translatable(running ? "gui.computercraft.unleashed.factory.running" : "gui.computercraft.unleashed.factory.idle", made.get()));
        lines.add(Component.translatable("gui.computercraft.unleashed.stored", EnergyHelper.format(energy.stored()), EnergyHelper.format(energy.capacity())));
        return lines;
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        saveItems(tag);
        energy.save(tag);
        tag.putBoolean("Running", running);
        tag.putInt("Remaining", remaining.get());
        tag.putInt("Made", made.get());
        tag.putInt("Progress", progress);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        loadItems(tag);
        energy.load(tag);
        running = tag.getBoolean("Running");
        remaining.set(tag.contains("Remaining") ? tag.getInt("Remaining") : -1);
        made.set(tag.getInt("Made"));
        progress = tag.getInt("Progress");
    }

    static Map<String, Object> describe(ItemStack stack) {
        return Map.of("name", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), "count", stack.getCount());
    }

    /**
     * A factory: an electric furnace, crusher or arc furnace (the centrifuge has these methods too). Nothing happens
     * until a program starts a batch.
     *
     * @cc.module machine
     */
    public class Peripheral extends MachinePeripheral {
        protected Peripheral() {
            super(FactoryBlockEntity.this);
        }

        @Override
        public final String getType() {
            return machineType();
        }

        @Override
        public final Set<String> getAdditionalTypes() {
            return Set.of("machine");
        }

        /**
         * Start working through the input.
         *
         * @param count How many items to make, or nothing to keep going until the input runs out.
         * @return Whether it started, and why not if it did not.
         * @throws LuaException If the count is less than 1.
         * @cc.treturn boolean Whether the machine started.
         * @cc.treturn string|nil Why not: {@code no_input} or {@code output_full}.
         */
        @LuaFunction(mainThread = true)
        public final Object[] start(Optional<Integer> count) throws LuaException {
            if (count.isPresent() && count.get() < 1) throw new LuaException("Count must be at least 1");
            if (!(getLevel() instanceof ServerLevel level)) return new Object[]{ false, "no_input" };
            var found = findJob(level);
            if (found == null) return new Object[]{ false, "no_input" };
            if (!fits(found)) return new Object[]{ false, "output_full" };
            job = found;
            remaining.set(count.orElse(-1));
            made.set(0);
            running = true;
            setChanged();
            return new Object[]{ true };
        }

        /**
         * Stop the batch. The item being worked on is not made.
         */
        @LuaFunction
        public final void stop() {
            finish("stopped");
        }

        /**
         * Whether a batch is running.
         *
         * @return Whether one is.
         */
        @LuaFunction("isRunning")
        public final boolean running() {
            return running;
        }

        /**
         * How many more items the batch will make.
         *
         * @return The count, or {@code nil} if it runs until the input runs out.
         * @cc.treturn number|nil The count.
         */
        @LuaFunction
        public final Object[] getRemaining() {
            var left = remaining.get();
            return left < 0 ? new Object[]{ null } : new Object[]{ left };
        }

        /**
         * How far through the current item the machine is.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public final double getProgress() {
            return Math.min(1, progress / (double) Math.max(1, jobTime));
        }

        /**
         * What the machine would make from its input now.
         *
         * @return A table with {@code inputs} (a list of items), {@code output}, {@code energy} and {@code time}, or
         * {@code nil} if the input makes nothing.
         */
        @LuaFunction(mainThread = true)
        public final @Nullable Map<String, Object> getRecipe() {
            if (!(getLevel() instanceof ServerLevel level)) return null;
            var found = findJob(level);
            if (found == null) return null;
            var ins = new ArrayList<Map<String, Object>>();
            for (var input : found.inputs()) {
                var items = input.ingredient().getItems();
                var name = items.length == 0 ? "" : BuiltInRegistries.ITEM.getKey(items[0].getItem()).toString();
                ins.add(Map.of("name", name, "count", input.count()));
            }
            var out = new HashMap<String, Object>();
            out.put("inputs", ins);
            out.put("output", describe(found.output()));
            out.put("energy", found.energyPerTick() * found.time());
            out.put("time", found.time());
            return out;
        }

        /**
         * Every item in the machine.
         *
         * @return A list of tables with {@code slot}, {@code name} and {@code count}.
         */
        @LuaFunction(mainThread = true)
        public final List<Map<String, Object>> getItems() {
            var out = new ArrayList<Map<String, Object>>();
            for (var slot = 0; slot < getContainerSize(); slot++) {
                var stack = getItem(slot);
                if (stack.isEmpty()) continue;
                var item = new HashMap<>(describe(stack));
                item.put("slot", slot + 1);
                out.add(item);
            }
            return out;
        }

        /**
         * How many items this batch has made.
         *
         * @return The count.
         */
        @LuaFunction
        public final int getMade() {
            return made.get();
        }

        /**
         * The energy the machine uses while working.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public final int getEnergyUse() {
            var use = jobUse;
            return use > 0 ? use : baseUse();
        }

        /**
         * The energy stored in the machine.
         *
         * @return The energy, in FE.
         */
        @LuaFunction
        public final long getEnergy() {
            return energy.stored();
        }

        /**
         * The most energy the machine holds.
         *
         * @return The capacity, in FE.
         */
        @LuaFunction
        public final long getEnergyCapacity() {
            return energy.capacity();
        }
    }
}
