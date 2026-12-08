// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.computer.core;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class KeptChunks extends SavedData {
    private static final String NAME = "computercraft_kept_chunks";
    private static final String CHUNKS = "Chunks";

    private Set<Long> chunks = new HashSet<>();

    private KeptChunks() {
    }

    public static KeptChunks get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(KeptChunks::load, KeptChunks::new, NAME);
    }

    private static KeptChunks load(CompoundTag tag) {
        var data = new KeptChunks();
        for (var chunk : tag.getLongArray(CHUNKS)) data.chunks.add(chunk);
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        var sorted = chunks.stream().mapToLong(Long::longValue).toArray();
        Arrays.sort(sorted);
        tag.put(CHUNKS, new LongArrayTag(sorted));
        return tag;
    }

    public Set<Long> chunks() {
        return new HashSet<>(chunks);
    }

    void set(Set<Long> now) {
        if (chunks.equals(now)) return;
        chunks = new HashSet<>(now);
        setDirty();
    }
}
