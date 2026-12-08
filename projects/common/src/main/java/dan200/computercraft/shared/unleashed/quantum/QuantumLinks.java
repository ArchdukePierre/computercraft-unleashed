// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.quantum;

import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class QuantumLinks {
    private static final Map<UUID, Set<QuantumLinkBlockEntity>> LINKS = new ConcurrentHashMap<>();

    private QuantumLinks() {
    }

    static void add(UUID pair, QuantumLinkBlockEntity link) {
        LINKS.computeIfAbsent(pair, x -> ConcurrentHashMap.newKeySet()).add(link);
    }

    static void remove(UUID pair, QuantumLinkBlockEntity link) {
        var links = LINKS.get(pair);
        if (links == null) return;
        links.remove(link);
        if (links.isEmpty()) LINKS.remove(pair, links);
    }

    static @Nullable QuantumLinkBlockEntity partner(UUID pair, QuantumLinkBlockEntity self) {
        var links = LINKS.get(pair);
        if (links == null) return null;
        for (var link : links) {
            if (link != self && !link.isRemoved()) return link;
        }
        return null;
    }

    public static void reset() {
        LINKS.clear();
    }
}
