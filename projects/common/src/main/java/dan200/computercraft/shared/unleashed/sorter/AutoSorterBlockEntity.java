// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.sorter;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.platform.ItemContainer;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.unleashed.MachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import dan200.computercraft.shared.unleashed.energy.EnergyBuffer;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import net.minecraft.ResourceLocationException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Auto Sorter. It looks after the storage joined to it (see {@link StorageScan}): chests, barrels and shulker
 * boxes, vanilla's and Sophisticated Storage's.
 * <ul>
 *     <li>It puts away whatever arrives in the container on top of it (a chest, a barrel, or a placed backpack): each
 *     item goes to the container that already holds that item, or else one holding the same kind of thing (see
 *     {@link SortCategory}), or else an empty one.</li>
 *     <li>It tidies each container in turn: stacks of the same item are merged, and everything is put in order.</li>
 *     <li>It gathers each item into one place: what is scattered across several containers moves to the one holding
 *     the most of it.</li>
 * </ul>
 * Moving an item costs 1 FE, and tidying 1 FE a stack moved. Sneak and use it with an empty hand to choose which of
 * these it does.
 */
public class AutoSorterBlockEntity extends MachineBlockEntity implements EnergyNode {
    public static final int REACH = 16;
    public static final int MAX_CONTAINERS = 256;
    private static final int RESCAN_TICKS = 40;
    private static final int TIDY_EVERY = 4;
    private static final int ROUTE_SLOTS = 4;
    private static final int PROBLEM_TICKS = 200;

    /**
     * What the sorter does.
     */
    public enum Mode {
        ALL,
        INPUT,
        TIDY,
        OFF;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        Mode next() {
            return values()[(ordinal() + 1) % values().length];
        }

        boolean routes() {
            return this == ALL || this == INPUT;
        }

        boolean tidies() {
            return this == ALL || this == TIDY;
        }
    }

    /**
     * One kind of item: the item and its NBT.
     *
     * @param item The item.
     * @param tag  Its NBT, or {@code null}.
     */
    private record Key(Item item, @Nullable CompoundTag tag) {
        static Key of(ItemStack stack) {
            var tag = stack.getTag();
            return new Key(stack.getItem(), tag == null ? null : tag.copy());
        }
    }

    /**
     * What one container holds, worked out at each scan and kept up to date as items move.
     */
    private static final class Store {
        final BlockPos pos;
        final Map<Key, Integer> kinds = new HashMap<>();
        final int[] categories = new int[SortCategory.values().length];
        int size;

        Store(BlockPos pos) {
            this.pos = pos;
        }

        void add(Key key, SortCategory category, int count) {
            var now = kinds.getOrDefault(key, 0) + count;
            if (now > 0) {
                kinds.put(key, now);
            } else {
                kinds.remove(key);
            }
            categories[category.ordinal()] = Math.max(0, categories[category.ordinal()] + count);
        }

        boolean isEmpty() {
            return kinds.isEmpty();
        }

        @Nullable SortCategory theme() {
            var best = -1;
            var bestCount = 0;
            for (var i = 0; i < categories.length; i++) {
                if (categories[i] > bestCount) {
                    best = i;
                    bestCount = categories[i];
                }
            }
            return best < 0 ? null : SortCategory.values()[best];
        }
    }

    private static final Comparator<ItemStack> ORDER = Comparator
        .comparing((ItemStack stack) -> SortCategory.of(stack))
        .thenComparing(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())
        .thenComparingInt(AutoSorterBlockEntity::tagHash)
        .thenComparing(ItemStack::getCount, Comparator.reverseOrder());

    private static int tagHash(ItemStack stack) {
        var tag = stack.getTag();
        return tag == null ? 0 : tag.hashCode();
    }

    private final EnergyBuffer energy = new EnergyBuffer(100_000, 4_000, 0);
    private final Peripheral peripheral = new Peripheral();
    private Mode mode = Mode.ALL;
    private final List<Store> stores = new ArrayList<>();
    private long nextScan;
    private int tidyCursor;
    private int gatherCursor;
    private int fullPass;
    private long moved;
    private long lastWorkAt = -1000;
    private @Nullable Component problem;
    private long problemAt = -PROBLEM_TICKS;
    private boolean awarded;

    public AutoSorterBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public Mode getMode() {
        return mode;
    }

    public void setMode(Mode mode) {
        this.mode = mode;
        setChanged();
    }

    public Mode cycleMode() {
        setMode(mode.next());
        return mode;
    }

    private static @Nullable ItemContainer container(ServerLevel level, BlockPos pos, Direction side) {
        return PlatformHelper.get().getContainer(level, pos, side);
    }

    private void scan(ServerLevel level) {
        stores.clear();
        for (var pos : StorageScan.connected(level, getBlockPos(), MAX_CONTAINERS, REACH)) {
            var container = container(level, pos, Direction.UP);
            if (container == null) continue;
            var store = new Store(pos);
            store.size = container.size();
            for (var slot = 0; slot < store.size; slot++) {
                var stack = container.getItem(slot);
                if (!stack.isEmpty()) store.add(Key.of(stack), SortCategory.of(stack), stack.getCount());
            }
            stores.add(store);
        }
    }

    @Override
    protected void serverTick(ServerLevel level) {
        var now = level.getGameTime();
        if (mode == Mode.OFF) {
            if (now % 20 == 0) showState(AutoSorterBlock.ACTIVE, false);
            return;
        }
        if (now >= nextScan) {
            scan(level);
            nextScan = now + RESCAN_TICKS;
        }

        var worked = false;
        if (energy.stored() > 0 && !stores.isEmpty()) {
            if (mode.routes()) worked |= routeInput(level);
            if (mode.tidies() && (fullPass > 0 || now % TIDY_EVERY == 0)) worked |= tidyNext(level);
            if (mode == Mode.ALL && now % TIDY_EVERY == 2) worked |= gatherNext(level);
        }
        if (worked) lastWorkAt = now;
        if (now % 10 == 0) showState(AutoSorterBlock.ACTIVE, now - lastWorkAt < 40);
    }

    private void note(ServerLevel level, Component message) {
        problem = message;
        problemAt = level.getGameTime();
    }

    private boolean pay(int amount) {
        return energy.spend(amount);
    }

    private List<Store> homes(Key key, SortCategory category) {
        var out = new ArrayList<Store>();
        for (var store : stores) {
            if (store.kinds.containsKey(key)) out.add(store);
        }
        out.sort(Comparator.comparingInt((Store store) -> store.kinds.getOrDefault(key, 0)).reversed());
        for (var store : stores) {
            if (!out.contains(store) && !store.isEmpty() && store.theme() == category) out.add(store);
        }
        for (var store : stores) {
            if (store.isEmpty() && !out.contains(store)) out.add(store);
        }
        return out;
    }

    private boolean routeInput(ServerLevel level) {
        var input = container(level, getBlockPos().above(), Direction.DOWN);
        if (input == null) return false;
        var worked = false;
        var handled = 0;
        for (var slot = 0; slot < input.size() && handled < ROUTE_SLOTS; slot++) {
            var stack = input.getItem(slot);
            if (stack.isEmpty()) continue;
            handled++;
            var key = Key.of(stack);
            var category = SortCategory.of(stack);
            var left = stack.getCount();
            var name = stack.getHoverName();
            for (var store : homes(key, category)) {
                var budget = (int) Math.min(left, energy.stored());
                if (budget <= 0) return worked;
                var destination = container(level, store.pos, Direction.UP);
                if (destination == null) continue;
                var count = input.moveTo(slot, destination, budget);
                if (count <= 0) continue;
                pay(count);
                moved += count;
                worked = true;
                store.add(key, category, count);
                left -= count;
                if (left <= 0) break;
            }
            if (left > 0) note(level, Component.translatable("gui.computercraft.unleashed.sorter.no_room", name));
        }
        if (worked && !awarded) {
            awarded = true;
            UnleashedTrigger.award(level, this, "auto_sorter");
        }
        return worked;
    }

    private boolean tidyNext(ServerLevel level) {
        var store = stores.get(Math.floorMod(tidyCursor++, stores.size()));
        if (fullPass > 0) fullPass--;
        var container = container(level, store.pos, Direction.UP);
        if (container == null || energy.stored() < container.size() * 2L) return false;
        return tidy(container) > 0;
    }

    private int tidy(ItemContainer container) {
        var size = container.size();
        var moves = 0;

        for (var from = size - 1; from > 0; from--) {
            var stack = container.getItem(from);
            if (stack.isEmpty()) continue;
            for (var to = 0; to < from; to++) {
                var there = container.getItem(to);
                if (there.isEmpty() || there.getCount() >= there.getMaxStackSize() || !ItemStack.isSameItemSameTags(stack, there)) continue;
                var target = container.singleSlot(to);
                if (target == null) return moves;
                if (container.moveTo(from, target, stack.getCount()) > 0 && pay(1)) moves++;
                stack = container.getItem(from);
                if (stack.isEmpty()) break;
            }
        }

        for (var at = 0; at < size; at++) {
            var best = -1;
            var bestStack = ItemStack.EMPTY;
            for (var slot = at; slot < size; slot++) {
                var stack = container.getItem(slot);
                if (stack.isEmpty()) continue;
                if (best < 0 || ORDER.compare(stack, bestStack) < 0) {
                    best = slot;
                    bestStack = stack;
                }
            }
            if (best < 0) break;
            if (best == at) continue;

            var here = container.getItem(at);
            var wanted = bestStack.copy();
            if (!here.isEmpty()) {
                var spare = emptySlot(container, at, best);
                if (spare < 0) return moves;
                var spareSlot = container.singleSlot(spare);
                if (spareSlot == null || container.moveTo(at, spareSlot, here.getCount()) != here.getCount()) return moves;
                pay(1);
                moves++;
            }
            var atSlot = container.singleSlot(at);
            if (atSlot == null || container.moveTo(best, atSlot, wanted.getCount()) != wanted.getCount()) return moves;
            pay(1);
            moves++;
        }
        return moves;
    }

    private static int emptySlot(ItemContainer container, int not1, int not2) {
        for (var slot = container.size() - 1; slot >= 0; slot--) {
            if (slot != not1 && slot != not2 && container.getItem(slot).isEmpty()) return slot;
        }
        return -1;
    }

    private boolean gatherNext(ServerLevel level) {
        if (stores.size() < 2) return false;
        for (var tries = 0; tries < stores.size(); tries++) {
            var index = Math.floorMod(gatherCursor++, stores.size());
            var store = stores.get(index);
            for (var entry : new ArrayList<>(store.kinds.entrySet())) {
                var key = entry.getKey();
                int count = entry.getValue();
                Store home = null;
                var homeCount = count;
                for (var i = 0; i < stores.size(); i++) {
                    var other = stores.get(i);
                    if (other == store) continue;
                    int there = other.kinds.getOrDefault(key, 0);
                    if (there > homeCount || (there == homeCount && there > 0 && i < index && home == null)) {
                        home = other;
                        homeCount = there;
                    }
                }
                if (home != null && moveKind(level, store, home, key) > 0) return true;
            }
        }
        return false;
    }

    private int moveKind(ServerLevel level, Store from, Store to, Key key) {
        var source = container(level, from.pos, Direction.UP);
        var destination = container(level, to.pos, Direction.UP);
        if (source == null || destination == null) return 0;
        var total = 0;
        for (var slot = 0; slot < source.size(); slot++) {
            var stack = source.getItem(slot);
            if (stack.isEmpty() || !Key.of(stack).equals(key)) continue;
            var budget = (int) Math.min(stack.getCount(), energy.stored());
            if (budget <= 0) break;
            var category = SortCategory.of(stack);
            var count = source.moveTo(slot, destination, budget);
            if (count <= 0) break;
            pay(count);
            moved += count;
            total += count;
            from.add(key, category, -count);
            to.add(key, category, count);
        }
        return total;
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
        lines.add(Component.translatable("gui.computercraft.unleashed.sorter.mode." + mode.id()));
        if (getLevel() instanceof ServerLevel level) {
            scan(level);
            nextScan = level.getGameTime() + RESCAN_TICKS;
            var slots = 0;
            var used = 0;
            for (var store : stores) {
                slots += store.size;
                var container = container(level, store.pos, Direction.UP);
                if (container == null) continue;
                for (var slot = 0; slot < container.size(); slot++) {
                    if (!container.getItem(slot).isEmpty()) used++;
                }
            }
            lines.add(Component.translatable("gui.computercraft.unleashed.sorter.storage", stores.size(), used, slots));
            if (stores.isEmpty()) lines.add(Component.translatable("gui.computercraft.unleashed.sorter.no_storage"));
            if (container(level, getBlockPos().above(), Direction.DOWN) == null) {
                lines.add(Component.translatable("gui.computercraft.unleashed.sorter.no_input"));
            }
            var shown = problem;
            if (shown != null && level.getGameTime() - problemAt < PROBLEM_TICKS) lines.add(shown);
        }
        lines.add(Component.translatable("gui.computercraft.unleashed.sorter.moved", moved));
        lines.add(Component.translatable("gui.computercraft.unleashed.stored", EnergyHelper.format(energy.stored()), EnergyHelper.format(energy.capacity())));
        return lines;
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        energy.save(tag);
        tag.putString("Mode", mode.id());
        tag.putLong("Moved", moved);
        tag.putBoolean("Awarded", awarded);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        energy.load(tag);
        mode = parseMode(tag.getString("Mode"));
        moved = tag.getLong("Moved");
        awarded = tag.getBoolean("Awarded");
    }

    private static Mode parseMode(String name) {
        for (var mode : Mode.values()) {
            if (mode.id().equals(name)) return mode;
        }
        return Mode.ALL;
    }

    /**
     * The Auto Sorter. It puts away what arrives in the container on top of it, tidies each container joined to it,
     * and gathers each item into one place.
     *
     * @cc.module auto_sorter
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(AutoSorterBlockEntity.this);
        }

        @Override
        public String getType() {
            return "auto_sorter";
        }

        /**
         * What the sorter does.
         *
         * @return {@code "all"}, {@code "input"} (only put away what arrives on top), {@code "tidy"} (only tidy each
         * container) or {@code "off"}.
         */
        @LuaFunction
        public String getMode() {
            return mode.id();
        }

        /**
         * Change what the sorter does.
         *
         * @param name {@code "all"}, {@code "input"}, {@code "tidy"} or {@code "off"}.
         * @throws LuaException If the mode is unknown.
         */
        @LuaFunction(mainThread = true)
        public void setMode(String name) throws LuaException {
            for (var mode : Mode.values()) {
                if (mode.id().equals(name)) {
                    AutoSorterBlockEntity.this.setMode(mode);
                    return;
                }
            }
            throw new LuaException("Unknown mode '" + name + "': use all, input, tidy or off");
        }

        /**
         * Tidy every container now, one each tick, instead of one every few ticks.
         *
         * @return How many containers will be tidied.
         */
        @LuaFunction(mainThread = true)
        public int sortNow() {
            fullPass = stores.size();
            return fullPass;
        }

        /**
         * The storage this sorter looks after.
         *
         * @return A table with {@code containers} and {@code slots}.
         */
        @LuaFunction(mainThread = true)
        public Map<String, Object> getStorage() {
            var slots = 0;
            for (var store : stores) slots += store.size;
            var out = new HashMap<String, Object>();
            out.put("containers", stores.size());
            out.put("slots", slots);
            return out;
        }

        /**
         * The kind of thing an item is, which decides where the sorter puts it.
         *
         * @param name The item's id, such as {@code "minecraft:iron_ingot"}.
         * @return The kind, such as {@code "metals"}, or nothing if there is no such item.
         */
        @LuaFunction
        public @Nullable String getCategory(String name) {
            try {
                var id = new ResourceLocation(name.contains(":") ? name : "minecraft:" + name);
                var item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
                return item == null ? null : SortCategory.of(new ItemStack(item)).id();
            } catch (ResourceLocationException e) {
                return null;
            }
        }

        /**
         * How many items the sorter has moved.
         *
         * @return The count.
         */
        @LuaFunction
        public long getMoved() {
            return moved;
        }

        /**
         * The energy stored.
         *
         * @return In FE.
         */
        @LuaFunction
        public long getEnergy() {
            return energy.stored();
        }

        /**
         * The most energy it can store.
         *
         * @return In FE.
         */
        @LuaFunction
        public long getEnergyCapacity() {
            return energy.capacity();
        }
    }
}
