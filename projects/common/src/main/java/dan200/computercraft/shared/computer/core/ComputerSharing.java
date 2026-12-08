// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.computer.core;

import dan200.computercraft.shared.config.Config;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ComputerSharing extends SavedData {
    private static final String NAME = "computercraft_sharing";
    public static final int MAX_PASSWORD = 32;
    public static final int MAX_FRIENDS = 32;
    private static final int MAX_TRIES = 5;
    private static final long TRY_WINDOW_MS = 60_000;

    private static final SecureRandom RANDOM = new SecureRandom();

    private static final class Entry {
        @Nullable Boolean open;
        @Nullable String salt;
        @Nullable String hash;
        final Map<UUID, String> friends = new LinkedHashMap<>();
        final Set<UUID> viewers = new HashSet<>();

        boolean isEmpty() {
            return open == null && hash == null && friends.isEmpty() && viewers.isEmpty();
        }
    }

    private final Map<Integer, Entry> entries = new HashMap<>();
    private final Map<UUID, Deque<Long>> tries = new HashMap<>();

    private ComputerSharing() {
    }

    public static ComputerSharing get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ComputerSharing::load, ComputerSharing::new, NAME);
    }

    private @Nullable Entry entry(int computer) {
        return entries.get(computer);
    }

    private Entry entryForChange(int computer) {
        return entries.computeIfAbsent(computer, id -> new Entry());
    }

    private void changed(int computer) {
        var entry = entries.get(computer);
        if (entry != null && entry.isEmpty()) entries.remove(computer);
        setDirty();
    }

    public boolean isOpen(int computer) {
        var entry = entry(computer);
        return entry != null && entry.open != null ? entry.open : !Config.privateComputers;
    }

    public void setOpen(int computer, boolean open) {
        entryForChange(computer).open = open;
        changed(computer);
    }

    public boolean isFriend(int computer, UUID player) {
        var entry = entry(computer);
        return entry != null && entry.friends.containsKey(player);
    }

    public Map<UUID, String> friends(int computer) {
        var entry = entry(computer);
        return entry == null ? Map.of() : Map.copyOf(entry.friends);
    }

    public boolean addFriend(int computer, UUID player, String name) {
        var entry = entryForChange(computer);
        if (!entry.friends.containsKey(player) && entry.friends.size() >= MAX_FRIENDS) {
            changed(computer);
            return false;
        }
        entry.friends.put(player, name);
        changed(computer);
        return true;
    }

    public void removeFriend(int computer, UUID player) {
        var entry = entry(computer);
        if (entry == null) return;
        entry.friends.remove(player);
        changed(computer);
    }

    public boolean hasPassword(int computer) {
        var entry = entry(computer);
        return entry != null && entry.hash != null;
    }

    public void setPassword(int computer, @Nullable String password) {
        var entry = entryForChange(computer);
        entry.viewers.clear();
        if (password == null || password.isEmpty()) {
            entry.salt = null;
            entry.hash = null;
        } else {
            var salt = new byte[16];
            RANDOM.nextBytes(salt);
            entry.salt = HexFormat.of().formatHex(salt);
            entry.hash = hash(entry.salt, password);
        }
        changed(computer);
    }

    public boolean isViewer(int computer, UUID player) {
        var entry = entry(computer);
        return entry != null && entry.viewers.contains(player);
    }

    public int viewerCount(int computer) {
        var entry = entry(computer);
        return entry == null ? 0 : entry.viewers.size();
    }

    public boolean tooManyTries(ServerPlayer player) {
        var times = tries.get(player.getUUID());
        if (times == null) return false;
        var now = System.currentTimeMillis();
        for (var first = times.peekFirst(); first != null && now - first > TRY_WINDOW_MS; first = times.peekFirst()) {
            times.removeFirst();
        }
        if (times.isEmpty()) tries.remove(player.getUUID());
        return times.size() >= MAX_TRIES;
    }

    public boolean tryPassword(int computer, ServerPlayer player, String password) {
        if (tooManyTries(player)) return false;
        var entry = entry(computer);
        if (entry == null || entry.salt == null || entry.hash == null || !MessageDigest.isEqual(
            entry.hash.getBytes(StandardCharsets.UTF_8), hash(entry.salt, password).getBytes(StandardCharsets.UTF_8)
        )) {
            tries.computeIfAbsent(player.getUUID(), id -> new ArrayDeque<>()).addLast(System.currentTimeMillis());
            return false;
        }
        entry.viewers.add(player.getUUID());
        changed(computer);
        return true;
    }

    private static String hash(String salt, String password) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt.getBytes(StandardCharsets.UTF_8));
            digest.update(password.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e);
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        var list = new ListTag();
        for (var e : entries.entrySet()) {
            var entry = e.getValue();
            if (entry.isEmpty()) continue;
            var out = new CompoundTag();
            out.putInt("Id", e.getKey());
            if (entry.open != null) out.putBoolean("Open", entry.open);
            if (entry.salt != null && entry.hash != null) {
                out.putString("Salt", entry.salt);
                out.putString("Hash", entry.hash);
            }
            var friends = new ListTag();
            for (var friend : entry.friends.entrySet()) {
                var f = new CompoundTag();
                f.putUUID("Id", friend.getKey());
                f.putString("Name", friend.getValue());
                friends.add(f);
            }
            out.put("Friends", friends);
            var viewers = new ListTag();
            for (var viewer : entry.viewers) {
                var v = new CompoundTag();
                v.putUUID("Id", viewer);
                viewers.add(v);
            }
            out.put("Viewers", viewers);
            list.add(out);
        }
        tag.put("Computers", list);
        return tag;
    }

    private static ComputerSharing load(CompoundTag tag) {
        var sharing = new ComputerSharing();
        for (var t : tag.getList("Computers", Tag.TAG_COMPOUND)) {
            var in = (CompoundTag) t;
            var entry = new Entry();
            if (in.contains("Open")) entry.open = in.getBoolean("Open");
            if (in.contains("Salt") && in.contains("Hash")) {
                entry.salt = in.getString("Salt");
                entry.hash = in.getString("Hash");
            }
            for (var f : in.getList("Friends", Tag.TAG_COMPOUND)) {
                var friend = (CompoundTag) f;
                if (friend.hasUUID("Id")) entry.friends.put(friend.getUUID("Id"), friend.getString("Name"));
            }
            for (var v : in.getList("Viewers", Tag.TAG_COMPOUND)) {
                var viewer = (CompoundTag) v;
                if (viewer.hasUUID("Id")) entry.viewers.add(viewer.getUUID("Id"));
            }
            if (!entry.isEmpty()) sharing.entries.put(in.getInt("Id"), entry);
        }
        return sharing;
    }
}
