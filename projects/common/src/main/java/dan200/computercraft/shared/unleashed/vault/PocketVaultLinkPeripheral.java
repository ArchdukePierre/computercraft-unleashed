// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.vault;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.pocket.IPocketAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Your vault in your pocket. A pocket computer with a Vault Link has the same functions as a Vault Core, reaching the
 * core its link is tuned to from anywhere in the same dimension (and from other dimensions if the core holds an
 * entangled crystal). {@code take} puts items straight into your inventory; each item costs the core more energy the
 * further away you are.
 * <p>
 * To tune the link, stand within 8 blocks of your Vault Core and call {@code link()} (the Vault app does it when you
 * offers it under Ctrl), or use the Vault Link item on the core before crafting it onto the pocket computer.
 *
 * @cc.module vault
 */
public class PocketVaultLinkPeripheral implements IPeripheral {
    public static final int LINK_RANGE = 8;

    private final IPocketAccess access;

    PocketVaultLinkPeripheral(IPocketAccess access) {
        this.access = access;
    }

    @Override
    public String getType() {
        return "vault";
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return other instanceof PocketVaultLinkPeripheral link && link.access == access;
    }

    private VaultLinkItem.@Nullable Link tuned() {
        var handle = access.getUpgradeHandle();
        return handle == null ? null : VaultLinkItem.getLink(handle.getItem());
    }

    private ServerPlayer holder() throws LuaException {
        if (access.getEntity() instanceof ServerPlayer player) return player;
        throw new LuaException("The Vault Link only works in a player's hands");
    }

    private VaultCoreBlockEntity core() throws LuaException {
        var link = tuned();
        if (link == null) throw new LuaException("Not linked: stand near your Vault Core, press Ctrl in the Vault app and choose Link");
        var core = VaultLinkItem.find(access.getLevel().getServer(), link);
        if (core == null) throw new LuaException("The Vault Core is gone, or its world is not loaded");
        return core;
    }

    private static ServerLevel level(VaultCoreBlockEntity core) throws LuaException {
        if (core.getLevel() instanceof ServerLevel level) return level;
        throw new LuaException("The Vault Core is not loaded");
    }

    /**
     * Every kind of item in the linked vault, most plentiful first.
     *
     * @return A list of tables with {@code name}, {@code displayName}, {@code count}, and {@code nbt} for items with
     * NBT.
     * @throws LuaException If the link is not tuned or the core cannot be reached.
     */
    @LuaFunction(mainThread = true)
    public final List<Map<String, Object>> list() throws LuaException {
        var core = core();
        return core.entries(level(core), null);
    }

    /**
     * The items whose name or id contains some text, in any case, most plentiful first.
     *
     * @param query The text, such as {@code "iron"}.
     * @return A list of tables, as {@link #list()} gives.
     * @throws LuaException If the link is not tuned or the core cannot be reached.
     */
    @LuaFunction(mainThread = true)
    public final List<Map<String, Object>> find(String query) throws LuaException {
        var core = core();
        return core.entries(level(core), query);
    }

    /**
     * How many of an item the linked vault holds.
     *
     * @param name The item's id, such as {@code "minecraft:torch"}.
     * @return The count.
     * @throws LuaException If the item does not exist, the link is not tuned or the core cannot be reached.
     */
    @LuaFunction(mainThread = true)
    public final long count(String name) throws LuaException {
        var core = core();
        return core.count(level(core), VaultCoreBlockEntity.item(name));
    }

    /**
     * Take items out of the linked vault, straight into your inventory.
     *
     * @param name  The item's id.
     * @param count How many, 64 if left out.
     * @return How many arrived, or {@code nil} and why not.
     * @throws LuaException If the item does not exist.
     */
    @LuaFunction(mainThread = true)
    public final MethodResult take(String name, Optional<Integer> count) throws LuaException {
        var item = VaultCoreBlockEntity.item(name);
        try {
            return MethodResult.of(core().deliver(item, Math.max(0, count.orElse(64)), holder()));
        } catch (LuaException e) {
            return MethodResult.of(null, e.getMessage());
        }
    }

    /**
     * The FE each item taken costs, from where you stand now.
     *
     * @return The cost, or {@code nil} and why the core cannot reach you.
     */
    @LuaFunction(mainThread = true)
    public final MethodResult getCost() {
        try {
            var cost = core().deliveryCost(holder());
            return cost < 0 ? MethodResult.of(null, "Put an entangled crystal in the Vault Core to reach other dimensions") : MethodResult.of(cost);
        } catch (LuaException e) {
            return MethodResult.of(null, e.getMessage());
        }
    }

    /**
     * Tune the link to the nearest Vault Core of yours within 8 blocks.
     *
     * @return {@code true}, or {@code false} and why not.
     * @throws LuaException If the pocket computer is not held by a player.
     */
    @LuaFunction(mainThread = true)
    public final MethodResult link() throws LuaException {
        var player = holder();
        var level = player.serverLevel();
        var here = player.position();
        VaultCoreBlockEntity best = null;
        var bestDistance = Double.MAX_VALUE;
        var range = LINK_RANGE;
        for (var cx = ((int) Math.floor(here.x) - range) >> 4; cx <= ((int) Math.floor(here.x) + range) >> 4; cx++) {
            for (var cz = ((int) Math.floor(here.z) - range) >> 4; cz <= ((int) Math.floor(here.z) + range) >> 4; cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (var entity : chunk.getBlockEntities().values()) {
                    if (!(entity instanceof VaultCoreBlockEntity core) || !core.allows(player)) continue;
                    var distance = here.distanceTo(Vec3.atCenterOf(core.getBlockPos()));
                    if (distance <= range && distance < bestDistance) {
                        best = core;
                        bestDistance = distance;
                    }
                }
            }
        }
        var handle = access.getUpgradeHandle();
        if (best == null || handle == null) return MethodResult.of(false, "No Vault Core of yours within " + range + " blocks");
        var item = handle.getItem().copy();
        VaultLinkItem.setLink(item, best);
        handle.setItem(item);
        return MethodResult.of(true);
    }

    /**
     * Whether the link is tuned to a core.
     *
     * @return Whether it is.
     */
    @LuaFunction
    public final boolean isLinked() {
        return tuned() != null;
    }

    /**
     * Where the linked core is.
     *
     * @return A table with {@code x}, {@code y}, {@code z} and {@code dimension}, or {@code nil} if not linked.
     */
    @LuaFunction
    public final @Nullable Map<String, Object> getLink() {
        var link = tuned();
        if (link == null) return null;
        var pos = link.pos();
        return Map.of("x", pos.getX(), "y", pos.getY(), "z", pos.getZ(), "dimension", link.dimension().location().toString());
    }

    /**
     * Whether this vault delivers into your inventory.
     *
     * @return {@code true}.
     */
    @LuaFunction
    public final boolean isRemote() {
        return true;
    }

    /**
     * The energy stored in the linked core.
     *
     * @return The energy, in FE.
     * @throws LuaException If the link is not tuned or the core cannot be reached.
     */
    @LuaFunction(mainThread = true)
    public final long getEnergy() throws LuaException {
        return core().energy().stored();
    }

    /**
     * The most energy the linked core holds.
     *
     * @return The capacity, in FE.
     * @throws LuaException If the link is not tuned or the core cannot be reached.
     */
    @LuaFunction(mainThread = true)
    public final long getEnergyCapacity() throws LuaException {
        return core().energy().capacity();
    }
}
