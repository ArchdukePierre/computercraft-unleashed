// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.computer.core;

import dan200.computercraft.shared.config.Config;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ComputerChunkKeeper {
    public static final TicketType<ChunkPos> TICKET = TicketType.create("computercraft:computer", Comparator.comparingLong(ChunkPos::toLong));
    private static final int TICKET_DISTANCE = 1;

    private static final int RELEASE_DELAY = 5 * 20;
    private static final int RESTORE_TIMEOUT = 60 * 20;
    private static final int FAR_AWAY_CHUNKS = 16;

    private final MinecraftServer server;
    private final Map<UUID, Kept> computers = new HashMap<>();
    private final Map<UUID, MachineHold> machines = new HashMap<>();
    private final Map<ResourceKey<Level>, Map<Long, ChunkHold>> chunks = new HashMap<>();
    private final Set<UUID> refused = new HashSet<>();
    private final Set<UUID> told = new HashSet<>();
    private final Set<UUID> awardedAway = new HashSet<>();
    private final Map<ResourceKey<Level>, Map<Long, Integer>> restoring = new HashMap<>();
    private boolean restored = false;
    private int tick = 0;

    ComputerChunkKeeper(MinecraftServer server) {
        this.server = server;
    }

    private static final class Kept {
        final UUID instance;
        final int computerId;
        ResourceKey<Level> dimension;
        long chunk;
        @Nullable UUID owner;
        int offSince = -1;

        Kept(UUID instance, int computerId, ResourceKey<Level> dimension, long chunk, @Nullable UUID owner) {
            this.instance = instance;
            this.computerId = computerId;
            this.dimension = dimension;
            this.chunk = chunk;
            this.owner = owner;
        }
    }

    private record MachineHold(ResourceKey<Level> dimension, long chunk) {
    }

    private static final class ChunkHold {
        final Set<UUID> computers = new HashSet<>();
    }

    void update(ServerComputer computer) {
        if (!Config.keepLoaded) {
            release(computer.getInstanceUUID());
            return;
        }

        var id = computer.getInstanceUUID();
        var existing = computers.get(id);
        if (!computer.isOn()) {
            if (existing != null && existing.offSince < 0) existing.offSince = tick;
            return;
        }

        var level = computer.getLevel();
        var dimension = level.dimension();
        var chunk = ChunkPos.asLong(computer.getPosition());

        if (existing != null) {
            existing.offSince = -1;
            existing.owner = computer.getOwner();
            if (existing.dimension.equals(dimension) && existing.chunk == chunk) return;

            var oldDimension = existing.dimension;
            var oldChunk = existing.chunk;
            hold(level, chunk, id);
            existing.dimension = dimension;
            existing.chunk = chunk;
            let(oldDimension, oldChunk, id);
            markDirty(dimension);
            if (!oldDimension.equals(dimension)) markDirty(oldDimension);
            return;
        }

        if (refused.contains(id)) return;
        var owner = computer.getOwner();
        if (owner != null && !Config.keepLoadedOwnerOffline && server.getPlayerList().getPlayer(owner) == null) return;
        var reason = overCap(dimension, chunk, owner);
        if (reason != null) {
            refused.add(id);
            if (told.add(id)) tellOwner(owner, computer, reason);
            return;
        }

        computers.put(id, new Kept(id, computer.getID(), dimension, chunk, owner));
        hold(level, chunk, id);
        clearRestoring(dimension, chunk);
        markDirty(dimension);
    }

    void release(UUID instance) {
        refused.remove(instance);
        told.remove(instance);
        let(instance);
    }

    private void let(UUID instance) {
        var kept = computers.remove(instance);
        if (kept == null) return;
        if (!server.isRunning()) return;
        let(kept.dimension, kept.chunk, instance);
        markDirty(kept.dimension);
        refused.clear();
    }

    public void keepMachine(ServerLevel level, BlockPos pos) {
        if (!Config.keepLoaded || !server.isRunning()) return;
        var id = machineId(level, pos);
        if (machines.containsKey(id)) return;
        var chunk = ChunkPos.asLong(pos);
        machines.put(id, new MachineHold(level.dimension(), chunk));
        hold(level, chunk, id);
        clearRestoring(level.dimension(), chunk);
        markDirty(level.dimension());
    }

    public void releaseMachine(ServerLevel level, BlockPos pos) {
        var held = machines.remove(machineId(level, pos));
        if (held == null || !server.isRunning()) return;
        let(held.dimension(), held.chunk(), machineId(level, pos));
        markDirty(held.dimension());
    }

    private static UUID machineId(ServerLevel level, BlockPos pos) {
        return UUID.nameUUIDFromBytes((level.dimension().location() + "@" + pos.asLong()).getBytes(StandardCharsets.UTF_8));
    }

    void tick() {
        tick++;
        if (!restored) {
            restored = true;
            if (Config.keepLoaded) restoreAll();
        }

        if (tick % 20 != 0) return;

        if (tick % 100 == 0) awardFarAway();

        List<UUID> off = null;
        for (var kept : computers.values()) {
            if (kept.offSince >= 0 && tick - kept.offSince >= RELEASE_DELAY) {
                if (off == null) off = new ArrayList<>();
                off.add(kept.instance);
            }
        }
        if (off != null) {
            for (var id : off) release(id);
        }

        if (!Config.keepLoadedOwnerOffline) {
            List<UUID> away = null;
            for (var kept : computers.values()) {
                if (kept.owner != null && server.getPlayerList().getPlayer(kept.owner) == null) {
                    if (away == null) away = new ArrayList<>();
                    away.add(kept.instance);
                }
            }
            if (away != null) {
                for (var id : away) let(id);
            }
        }

        for (var entry : restoring.entrySet()) {
            var level = server.getLevel(entry.getKey());
            var it = entry.getValue().entrySet().iterator();
            while (it.hasNext()) {
                var pending = it.next();
                if (tick - pending.getValue() < RESTORE_TIMEOUT) continue;
                it.remove();
                var hold = chunks.getOrDefault(entry.getKey(), Map.of()).get(pending.getKey());
                if ((hold == null || hold.computers.isEmpty()) && level != null) {
                    level.getChunkSource().removeRegionTicket(TICKET, new ChunkPos(pending.getKey()), TICKET_DISTANCE, new ChunkPos(pending.getKey()));
                }
                markDirty(entry.getKey());
            }
        }
    }

    private void awardFarAway() {
        for (var kept : computers.values()) {
            if (kept.owner == null || kept.offSince >= 0 || awardedAway.contains(kept.owner)) continue;
            var player = server.getPlayerList().getPlayer(kept.owner);
            if (player == null) continue;
            var here = player.chunkPosition();
            var far = !player.level().dimension().equals(kept.dimension)
                || Math.max(Math.abs(here.x - ChunkPos.getX(kept.chunk)), Math.abs(here.z - ChunkPos.getZ(kept.chunk))) > FAR_AWAY_CHUNKS;
            if (!far) continue;
            awardedAway.add(kept.owner);
            UnleashedTrigger.award(player, "kept_running");
        }
    }

    private @Nullable Component overCap(ResourceKey<Level> dimension, long chunk, @Nullable UUID owner) {
        var inWorld = chunks.getOrDefault(dimension, Map.of());
        var newChunk = !inWorld.containsKey(chunk);

        if (newChunk && Config.keepLoadedPerWorld > 0 && inWorld.size() >= Config.keepLoadedPerWorld) {
            return Component.translatable("commands.computercraft.kept.world_cap", Config.keepLoadedPerWorld);
        }

        if (owner != null && Config.keepLoadedPerPlayer > 0) {
            var alreadyHeld = false;
            for (var kept : computers.values()) {
                if (owner.equals(kept.owner) && kept.dimension.equals(dimension) && kept.chunk == chunk) {
                    alreadyHeld = true;
                    break;
                }
            }
            if (!alreadyHeld && countOwnerChunks(owner) >= Config.keepLoadedPerPlayer) {
                return Component.translatable("commands.computercraft.kept.player_cap", Config.keepLoadedPerPlayer);
            }
        }
        return null;
    }

    private int countOwnerChunks(UUID owner) {
        var seen = new HashSet<String>();
        for (var kept : computers.values()) {
            if (owner.equals(kept.owner)) seen.add(kept.dimension.location() + "/" + kept.chunk);
        }
        return seen.size();
    }

    private void tellOwner(@Nullable UUID owner, ServerComputer computer, Component reason) {
        if (owner == null) return;
        var player = server.getPlayerList().getPlayer(owner);
        if (player == null) return;
        var pos = computer.getPosition();
        player.sendSystemMessage(Component.translatable(
            "commands.computercraft.kept.refused", computer.getID(), pos.getX(), pos.getY(), pos.getZ(), reason
        ).withStyle(ChatFormatting.GRAY));
    }

    private void hold(ServerLevel level, long chunk, UUID computer) {
        var inWorld = chunks.computeIfAbsent(level.dimension(), x -> new HashMap<>());
        var hold = inWorld.get(chunk);
        if (hold == null) {
            hold = new ChunkHold();
            inWorld.put(chunk, hold);
            if (!isRestoring(level.dimension(), chunk)) {
                var pos = new ChunkPos(chunk);
                level.getChunkSource().addRegionTicket(TICKET, pos, TICKET_DISTANCE, pos);
            }
        }
        hold.computers.add(computer);
    }

    private void let(ResourceKey<Level> dimension, long chunk, UUID computer) {
        var inWorld = chunks.get(dimension);
        if (inWorld == null) return;
        var hold = inWorld.get(chunk);
        if (hold == null) return;
        hold.computers.remove(computer);
        if (!hold.computers.isEmpty()) return;
        inWorld.remove(chunk);
        if (isRestoring(dimension, chunk)) return;
        var level = server.getLevel(dimension);
        if (level != null) {
            var pos = new ChunkPos(chunk);
            level.getChunkSource().removeRegionTicket(TICKET, pos, TICKET_DISTANCE, pos);
        }
    }

    private boolean isRestoring(ResourceKey<Level> dimension, long chunk) {
        var pending = restoring.get(dimension);
        return pending != null && pending.containsKey(chunk);
    }

    private void clearRestoring(ResourceKey<Level> dimension, long chunk) {
        var pending = restoring.get(dimension);
        if (pending != null) pending.remove(chunk);
    }

    private void restoreAll() {
        for (var level : server.getAllLevels()) {
            var saved = KeptChunks.get(level);
            var pending = restoring.computeIfAbsent(level.dimension(), x -> new HashMap<>());
            for (var chunk : saved.chunks()) {
                if (pending.containsKey(chunk)) continue;
                pending.put(chunk, tick);
                var pos = new ChunkPos(chunk);
                level.getChunkSource().addRegionTicket(TICKET, pos, TICKET_DISTANCE, pos);
            }
        }
    }

    private void markDirty(ResourceKey<Level> dimension) {
        var level = server.getLevel(dimension);
        if (level == null) return;
        var saved = KeptChunks.get(level);
        var now = new HashSet<Long>();
        var inWorld = chunks.get(dimension);
        if (inWorld != null) now.addAll(inWorld.keySet());
        var pending = restoring.get(dimension);
        if (pending != null) now.addAll(pending.keySet());
        saved.set(now);
    }

    public record Entry(ResourceKey<Level> dimension, ChunkPos chunk, List<Integer> computers, Set<UUID> owners, int machines, boolean restoring) {
    }

    public List<Entry> entries() {
        var out = new ArrayList<Entry>();
        for (var world : chunks.entrySet()) {
            for (var chunk : world.getValue().entrySet()) {
                var ids = new ArrayList<Integer>();
                var owners = new HashSet<UUID>();
                var machineCount = 0;
                for (var id : chunk.getValue().computers) {
                    var kept = computers.get(id);
                    if (kept == null) {
                        if (machines.containsKey(id)) machineCount++;
                        continue;
                    }
                    ids.add(kept.computerId);
                    if (kept.owner != null) owners.add(kept.owner);
                }
                Collections.sort(ids);
                out.add(new Entry(world.getKey(), new ChunkPos(chunk.getKey()), ids, owners, machineCount, false));
            }
        }
        for (var world : restoring.entrySet()) {
            for (var chunk : world.getValue().keySet()) {
                var inWorld = chunks.get(world.getKey());
                if (inWorld != null && inWorld.containsKey(chunk)) continue;
                out.add(new Entry(world.getKey(), new ChunkPos(chunk), List.of(), Set.of(), 0, true));
            }
        }
        out.sort(Comparator.<Entry, String>comparing(e -> e.dimension().location().toString()).thenComparingLong(e -> e.chunk().toLong()));
        return out;
    }

    public boolean isKept(UUID instance) {
        return computers.containsKey(instance);
    }

    public boolean isMachineKept(ServerLevel level, BlockPos pos) {
        return machines.containsKey(machineId(level, pos));
    }

    public boolean isChunkKept(ServerLevel level, ChunkPos chunk) {
        var inWorld = chunks.get(level.dimension());
        return (inWorld != null && inWorld.containsKey(chunk.toLong())) || isRestoring(level.dimension(), chunk.toLong());
    }
}
