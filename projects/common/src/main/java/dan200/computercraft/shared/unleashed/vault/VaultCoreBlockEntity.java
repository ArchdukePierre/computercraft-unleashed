// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.vault;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.platform.ItemContainer;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.unleashed.ContainerMachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import dan200.computercraft.shared.unleashed.energy.EnergyBuffer;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import dan200.computercraft.shared.unleashed.quantum.EntangledCrystalItem;
import dan200.computercraft.shared.util.NBTUtil;
import net.minecraft.ResourceLocationException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The Vault Core: it keeps a list of everything in the chests, barrels and shulker boxes within {@link #RANGE} blocks
 * (any block in the {@code computercraft:vault_storage} tag), and moves items out of them on request: into the pickup
 * chest on top of it, into a block next to it, or into its owner's inventory wherever they are, through a Vault Link.
 * <p>
 * Moving items costs energy: {@link #LOCAL_COST} FE an item next to the core, more for deliveries the further away the
 * player is, and a flat {@link #DIMENSION_COST} FE an item to another dimension, which also needs an entangled crystal
 * in the core. The core keeps its chunk loaded, so a Vault Link can reach it from anywhere.
 */
public class VaultCoreBlockEntity extends ContainerMachineBlockEntity implements EnergyNode {
    public static final int RANGE = 16;
    public static final int LOCAL_COST = 1;
    public static final int BLOCKS_PER_FE = 64;
    public static final int DIMENSION_COST = 64;
    public static final int CRYSTAL_SLOT = 0;
    public static final TagKey<Block> STORAGE = TagKey.create(Registries.BLOCK, new ResourceLocation(ComputerCraftAPI.MOD_ID, "vault_storage"));

    private static final int FRESH_TICKS = 20;

    private final EnergyBuffer energy = new EnergyBuffer(200_000, 4_000, 0);
    private final Peripheral peripheral = new Peripheral();
    private UUID id = UUID.randomUUID();

    private final List<BlockPos> storages = new ArrayList<>();
    private final Map<Key, Long> totals = new HashMap<>();
    private long indexedAt;
    private boolean stale = true;
    private int slotsTotal;
    private int slotsUsed;

    /**
     * One kind of item: the item and its NBT, so enchanted books with different enchantments count apart.
     *
     * @param item The item.
     * @param tag  Its NBT, or {@code null}.
     */
    private record Key(Item item, @Nullable CompoundTag tag) {
        static Key of(ItemStack stack) {
            var tag = stack.getTag();
            return new Key(stack.getItem(), tag == null ? null : tag.copy());
        }

        ItemStack stack(int count) {
            var stack = new ItemStack(item, count);
            if (tag != null) stack.setTag(tag.copy());
            return stack;
        }
    }

    public VaultCoreBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, 1);
    }

    public UUID id() {
        return id;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return stack.is(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get()) && EntangledCrystalItem.getPair(stack) != null;
    }

    @Override
    protected boolean canExtract(int slot) {
        return true;
    }

    @Override
    protected boolean keepsChunk() {
        return true;
    }

    public boolean reachesOtherDimensions() {
        return canPlaceItem(CRYSTAL_SLOT, getItem(CRYSTAL_SLOT));
    }

    @Override
    protected void serverTick(ServerLevel level) {
        if (level.getGameTime() % 20 == 0) showState(VaultCoreBlock.ON, energy.stored() > 0);
    }

    private boolean inRange(BlockPos pos) {
        var centre = getBlockPos();
        return Math.abs(pos.getX() - centre.getX()) <= RANGE && Math.abs(pos.getY() - centre.getY()) <= RANGE
            && Math.abs(pos.getZ() - centre.getZ()) <= RANGE;
    }

    private void findStorages(ServerLevel level) {
        storages.clear();
        var centre = getBlockPos();
        var pickup = centre.above();
        var pickupState = level.getBlockState(pickup);
        var pickupPartner = pickupState.getBlock() instanceof ChestBlock && pickupState.getValue(ChestBlock.TYPE) != ChestType.SINGLE
            ? pickup.relative(ChestBlock.getConnectedDirection(pickupState)) : null;

        for (var cx = (centre.getX() - RANGE) >> 4; cx <= (centre.getX() + RANGE) >> 4; cx++) {
            for (var cz = (centre.getZ() - RANGE) >> 4; cz <= (centre.getZ() + RANGE) >> 4; cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (var pos : chunk.getBlockEntitiesPos()) {
                    if (!inRange(pos) || pos.equals(pickup) || pos.equals(pickupPartner)) continue;
                    var state = chunk.getBlockState(pos);
                    if (!state.is(STORAGE)) continue;
                    if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                        var partner = pos.relative(ChestBlock.getConnectedDirection(state));
                        if (partner.equals(pickup)) continue;
                        if (inRange(partner) && partner.compareTo(pos) < 0) continue;
                    }
                    storages.add(pos.immutable());
                }
            }
        }
        storages.sort(Comparator.comparingDouble(pos -> pos.distSqr(centre)));
    }

    private List<ItemContainer> containers(ServerLevel level) {
        var out = new ArrayList<ItemContainer>(storages.size());
        for (var pos : storages) {
            var container = PlatformHelper.get().getContainer(level, pos, Direction.UP);
            if (container != null) out.add(container);
        }
        return out;
    }

    private void index(ServerLevel level, boolean force) {
        if (!force && !stale && level.getGameTime() - indexedAt < FRESH_TICKS) return;
        stale = false;
        indexedAt = level.getGameTime();
        findStorages(level);
        totals.clear();
        slotsTotal = 0;
        slotsUsed = 0;
        for (var container : containers(level)) {
            slotsTotal += container.size();
            for (var it = container.contents(); it.hasNext(); ) {
                var stack = it.next();
                if (stack.isEmpty()) continue;
                slotsUsed++;
                totals.merge(Key.of(stack), (long) stack.getCount(), Long::sum);
            }
        }
    }

    public List<Map<String, Object>> entries(ServerLevel level, @Nullable String query) {
        index(level, false);
        var needle = query == null ? null : query.toLowerCase(Locale.ROOT).trim();
        var keys = new ArrayList<>(totals.keySet());
        keys.sort(Comparator.<Key>comparingLong(key -> totals.getOrDefault(key, 0L)).reversed()
            .thenComparing(key -> BuiltInRegistries.ITEM.getKey(key.item()).toString()));
        var out = new ArrayList<Map<String, Object>>();
        for (var key : keys) {
            var name = BuiltInRegistries.ITEM.getKey(key.item()).toString();
            var displayName = key.stack(1).getHoverName().getString();
            if (needle != null && !needle.isEmpty() && !name.contains(needle) && !displayName.toLowerCase(Locale.ROOT).contains(needle)) {
                continue;
            }
            var entry = new LinkedHashMap<String, Object>();
            entry.put("name", name);
            entry.put("displayName", displayName);
            entry.put("count", totals.getOrDefault(key, 0L));
            var hash = NBTUtil.getNBTHash(key.tag());
            if (hash != null) entry.put("nbt", hash);
            out.add(entry);
        }
        return out;
    }

    public long count(ServerLevel level, Item item) {
        index(level, false);
        var total = 0L;
        for (var entry : totals.entrySet()) {
            if (entry.getKey().item() == item) total += entry.getValue();
        }
        return total;
    }

    private int moveOut(ServerLevel level, Item item, int limit, ItemContainer target) {
        index(level, false);
        var moved = 0;
        for (var container : containers(level)) {
            for (var slot = 0; slot < container.size() && moved < limit; slot++) {
                var stack = container.getItem(slot);
                if (stack.isEmpty() || stack.getItem() != item) continue;
                var count = container.moveTo(slot, target, limit - moved);
                if (count == ItemContainer.NO_SPACE) return moved;
                if (count > 0) moved += count;
            }
            if (moved >= limit) break;
        }
        if (moved > 0) stale = true;
        return moved;
    }

    private int moveIn(ServerLevel level, ItemContainer from, int limit) {
        index(level, true);
        var containers = containers(level);
        var moved = 0;
        for (var slot = 0; slot < from.size() && moved < limit; slot++) {
            var stack = from.getItem(slot);
            if (stack.isEmpty()) continue;
            var holders = new ArrayList<ItemContainer>();
            var others = new ArrayList<ItemContainer>();
            for (var container : containers) (holds(container, stack) ? holders : others).add(container);
            holders.addAll(others);
            for (var container : holders) {
                var count = from.moveTo(slot, container, limit - moved);
                if (count > 0) moved += count;
                if (from.getItem(slot).isEmpty() || moved >= limit) break;
            }
        }
        if (moved > 0) stale = true;
        return moved;
    }

    private static boolean holds(ItemContainer container, ItemStack stack) {
        for (var it = container.contents(); it.hasNext(); ) {
            if (ItemStack.isSameItemSameTags(it.next(), stack)) return true;
        }
        return false;
    }

    private @Nullable ItemContainer neighbour(ServerLevel level, Direction side) {
        return PlatformHelper.get().getContainer(level, getBlockPos().relative(side), side.getOpposite());
    }

    private static int roomFor(Inventory inventory, ItemStack stack) {
        var room = 0;
        for (var slot = 0; slot < inventory.items.size(); slot++) {
            var there = inventory.items.get(slot);
            if (there.isEmpty()) {
                room += stack.getMaxStackSize();
            } else if (ItemStack.isSameItemSameTags(stack, there)) {
                room += Math.max(0, there.getMaxStackSize() - there.getCount());
            }
        }
        return room;
    }

    public int deliveryCost(ServerPlayer player) {
        var level = getLevel();
        if (level == null) return -1;
        if (player.level() != level) return reachesOtherDimensions() ? DIMENSION_COST : -1;
        var distance = player.position().distanceTo(Vec3.atCenterOf(getBlockPos()));
        return LOCAL_COST + (int) (distance / BLOCKS_PER_FE);
    }

    public boolean allows(ServerPlayer player) {
        var owner = getOwner();
        return owner == null || owner.equals(player.getUUID()) || player.hasPermissions(2) && player.isCreative();
    }

    public int deliver(Item item, int limit, ServerPlayer player) throws LuaException {
        if (!(getLevel() instanceof ServerLevel level)) throw new LuaException("The Vault Core is not loaded");
        if (!allows(player)) throw new LuaException("This Vault Core belongs to someone else");
        var cost = deliveryCost(player);
        if (cost < 0) throw new LuaException("Put an entangled crystal in the Vault Core to reach other dimensions");
        var room = roomFor(player.getInventory(), new ItemStack(item));
        if (room <= 0) throw new LuaException("Your inventory is full");
        var affordable = (int) Math.min(Integer.MAX_VALUE, energy.stored() / cost);
        if (affordable <= 0) throw new LuaException("Not enough energy: " + cost + " FE an item");
        var wanted = Math.min(Math.min(limit, room), affordable);

        var buffer = new SimpleContainer(1);
        var bufferContainer = PlatformHelper.get().wrapContainer(buffer);
        var delivered = 0;
        while (delivered < wanted) {
            var moved = moveOut(level, item, Math.min(wanted - delivered, item.getMaxStackSize()), bufferContainer);
            if (moved <= 0) break;
            var stack = buffer.removeItemNoUpdate(0);
            player.getInventory().add(stack);
            if (!stack.isEmpty()) {
                buffer.setItem(0, stack);
                moveIn(level, bufferContainer, stack.getCount());
                if (!buffer.getItem(0).isEmpty()) player.drop(buffer.removeItemNoUpdate(0), false);
                delivered += moved - stack.getCount();
                break;
            }
            delivered += moved;
        }
        if (delivered > 0) {
            energy.spend((long) delivered * cost);
            UnleashedTrigger.award(level, this, "vault");
            if (player.level() != level) UnleashedTrigger.award(player, "vault_other_dimension");
        }
        return delivered;
    }

    static Item item(String name) throws LuaException {
        ResourceLocation id;
        try {
            id = new ResourceLocation(name.contains(":") ? name : "minecraft:" + name);
        } catch (ResourceLocationException e) {
            throw new LuaException("Unknown item '" + name + "'");
        }
        var item = BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
        if (item == Items.AIR) throw new LuaException("Unknown item '" + name + "'");
        return item;
    }

    private static Direction side(Optional<String> name) throws LuaException {
        if (name.isEmpty()) return Direction.UP;
        return switch (name.get().toLowerCase(Locale.ROOT)) {
            case "top", "up" -> Direction.UP;
            case "bottom", "down" -> Direction.DOWN;
            case "north" -> Direction.NORTH;
            case "south" -> Direction.SOUTH;
            case "east" -> Direction.EAST;
            case "west" -> Direction.WEST;
            default -> throw new LuaException("Unknown side '" + name.get() + "': use top, bottom, north, south, east or west");
        };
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
        if (getLevel() instanceof ServerLevel level) {
            index(level, true);
            lines.add(Component.translatable("gui.computercraft.unleashed.vault.storage", storages.size(), slotsUsed, slotsTotal));
            lines.add(Component.translatable("gui.computercraft.unleashed.vault.kinds", totals.size()));
            var pickup = neighbour(level, Direction.UP);
            if (pickup == null) lines.add(Component.translatable("gui.computercraft.unleashed.vault.no_pickup"));
        }
        if (reachesOtherDimensions()) lines.add(Component.translatable("gui.computercraft.unleashed.vault.dimensions"));
        lines.add(Component.translatable("gui.computercraft.unleashed.stored", EnergyHelper.format(energy.stored()), EnergyHelper.format(energy.capacity())));
        return lines;
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        saveItems(tag);
        energy.save(tag);
        tag.putUUID("VaultId", id);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        loadItems(tag);
        energy.load(tag);
        if (tag.hasUUID("VaultId")) id = tag.getUUID("VaultId");
    }

    /**
     * Find anything in your storage and take it. The Vault Core keeps a list of everything in the chests, barrels and
     * shulker boxes within 16 blocks of it. Items you take go into the pickup chest on top of the core, or into a block
     * on another side of it.
     * <p>
     * Moving an item costs 1 FE. A Vault Link on a pocket computer gives you the same functions anywhere, and its
     * {@code take} puts items straight into your inventory.
     *
     * @cc.module vault
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(VaultCoreBlockEntity.this);
        }

        @Override
        public String getType() {
            return "vault";
        }

        private ServerLevel level() throws LuaException {
            if (getLevel() instanceof ServerLevel level) return level;
            throw new LuaException("The Vault Core is not loaded");
        }

        /**
         * Every kind of item in the vault, most plentiful first.
         *
         * @return A list of tables with {@code name}, {@code displayName}, {@code count}, and {@code nbt} for items with
         * NBT.
         * @throws LuaException If the core is not loaded.
         */
        @LuaFunction(mainThread = true)
        public List<Map<String, Object>> list() throws LuaException {
            return entries(level(), null);
        }

        /**
         * The items whose name or id contains some text, in any case, most plentiful first.
         *
         * @param query The text, such as {@code "iron"}.
         * @return A list of tables, as {@link #list()} gives.
         * @throws LuaException If the core is not loaded.
         */
        @LuaFunction(mainThread = true)
        public List<Map<String, Object>> find(String query) throws LuaException {
            return entries(level(), query);
        }

        /**
         * How many of an item the vault holds.
         *
         * @param name The item's id, such as {@code "minecraft:torch"} ({@code "torch"} works too).
         * @return The count.
         * @throws LuaException If the item does not exist.
         */
        @LuaFunction(mainThread = true)
        public long count(String name) throws LuaException {
            return VaultCoreBlockEntity.this.count(level(), item(name));
        }

        /**
         * Take items out of storage into the block on one side of the core: the pickup chest on top by default.
         *
         * @param name  The item's id.
         * @param count How many, 64 if left out.
         * @param side  {@code "top"} (the default), {@code "bottom"}, {@code "north"}, {@code "south"}, {@code "east"}
         *              or {@code "west"}.
         * @return How many moved, or {@code nil} and why not.
         * @throws LuaException If the item or side does not exist.
         */
        @LuaFunction(mainThread = true)
        public MethodResult pull(String name, Optional<Integer> count, Optional<String> side) throws LuaException {
            var level = level();
            var item = item(name);
            var target = neighbour(level, side(side));
            if (target == null) return MethodResult.of(null, "No chest on that side of the Vault Core");
            var limit = Math.max(0, count.orElse(64));
            var affordable = (int) Math.min(limit, energy.stored() / LOCAL_COST);
            if (affordable <= 0 && limit > 0) return MethodResult.of(null, "Not enough energy: " + LOCAL_COST + " FE an item");
            var moved = moveOut(level, item, affordable, target);
            if (moved > 0) {
                energy.spend((long) moved * LOCAL_COST);
                UnleashedTrigger.award(level, VaultCoreBlockEntity.this, "vault");
            }
            return MethodResult.of(moved);
        }

        /**
         * Put everything in the pickup chest (or the block on another side) away into storage, next to items of the
         * same kind where there are some.
         *
         * @param side The side to empty, {@code "top"} by default.
         * @return How many items moved, or {@code nil} and why not.
         * @throws LuaException If the side does not exist.
         */
        @LuaFunction(mainThread = true)
        public MethodResult store(Optional<String> side) throws LuaException {
            var level = level();
            var from = neighbour(level, side(side));
            if (from == null) return MethodResult.of(null, "No chest on that side of the Vault Core");
            var affordable = (int) Math.min(Integer.MAX_VALUE, energy.stored() / LOCAL_COST);
            if (affordable <= 0) return MethodResult.of(null, "Not enough energy: " + LOCAL_COST + " FE an item");
            var moved = moveIn(level, from, affordable);
            if (moved > 0) energy.spend((long) moved * LOCAL_COST);
            return MethodResult.of(moved);
        }

        /**
         * Take items the way the Vault app does: here, into the pickup chest on top of the core. (On a pocket computer
         * with a Vault Link, the same call puts them in your inventory.)
         *
         * @param name  The item's id.
         * @param count How many, 64 if left out.
         * @return How many moved, or {@code nil} and why not.
         * @throws LuaException If the item does not exist.
         */
        @LuaFunction(mainThread = true)
        public MethodResult take(String name, Optional<Integer> count) throws LuaException {
            return pull(name, count, Optional.empty());
        }

        /**
         * Send items to the core's owner, wherever they are. It costs more energy the further away they are, and to
         * another dimension it needs an entangled crystal in the core.
         *
         * @param name  The item's id.
         * @param count How many, 64 if left out.
         * @return How many arrived, or {@code nil} and why not.
         * @throws LuaException If the item does not exist.
         */
        @LuaFunction(mainThread = true)
        public MethodResult deliver(String name, Optional<Integer> count) throws LuaException {
            var level = level();
            var item = item(name);
            var owner = getOwner();
            var player = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
            if (player == null) return MethodResult.of(null, "The owner is not online");
            try {
                return MethodResult.of(VaultCoreBlockEntity.this.deliver(item, Math.max(0, count.orElse(64)), player));
            } catch (LuaException e) {
                return MethodResult.of(null, e.getMessage());
            }
        }

        /**
         * Whether this vault delivers into your inventory ({@code true} on a pocket computer's Vault Link).
         *
         * @return {@code false} for the core itself.
         */
        @LuaFunction
        public boolean isRemote() {
            return false;
        }

        /**
         * How full storage is.
         *
         * @return A table with {@code containers}, {@code slots} and {@code used}.
         * @throws LuaException If the core is not loaded.
         */
        @LuaFunction(mainThread = true)
        public Map<String, Object> getStorage() throws LuaException {
            index(level(), false);
            return Map.of("containers", storages.size(), "slots", slotsTotal, "used", slotsUsed);
        }

        /**
         * How far the core looks for storage, in blocks along each axis.
         *
         * @return The range.
         */
        @LuaFunction
        public int getRange() {
            return RANGE;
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
         * The most energy the core holds.
         *
         * @return The capacity, in FE.
         */
        @LuaFunction
        public long getEnergyCapacity() {
            return energy.capacity();
        }
    }
}
