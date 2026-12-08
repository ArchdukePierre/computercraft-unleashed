// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.quantum;

import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class EntangledRegistry<T extends BlockEntity> {
    private final Map<UUID, Set<T>> byPair = new ConcurrentHashMap<>();

    public void add(UUID pair, T block) {
        byPair.computeIfAbsent(pair, x -> ConcurrentHashMap.newKeySet()).add(block);
    }

    public void remove(UUID pair, T block) {
        var blocks = byPair.get(pair);
        if (blocks == null) return;
        blocks.remove(block);
        if (blocks.isEmpty()) byPair.remove(pair, blocks);
    }

    public @Nullable T partner(UUID pair, T self) {
        var blocks = byPair.get(pair);
        if (blocks == null) return null;
        for (var block : blocks) {
            if (block != self && !block.isRemoved()) return block;
        }
        return null;
    }

    public void reset() {
        byPair.clear();
    }
}
