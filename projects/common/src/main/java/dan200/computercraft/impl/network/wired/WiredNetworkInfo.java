// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.impl.network.wired;

import dan200.computercraft.api.network.wired.WiredNode;
import dan200.computercraft.api.peripheral.IPeripheral;

import java.util.Map;
import java.util.TreeMap;

public final class WiredNetworkInfo {
    private WiredNetworkInfo() {
    }

    public record Snapshot(int nodes, Map<String, String> peripherals) {
    }

    public static Snapshot of(WiredNode node) {
        var impl = (WiredNodeImpl) node;
        while (true) {
            var network = impl.network;
            network.lock.readLock().lock();
            try {
                if (impl.network != network) continue;

                Map<String, String> peripherals = new TreeMap<>();
                for (var other : network.nodes) {
                    for (var entry : other.peripherals.entrySet()) peripherals.put(entry.getKey(), typeOf(entry.getValue()));
                }
                return new Snapshot(network.nodes.size(), peripherals);
            } finally {
                network.lock.readLock().unlock();
            }
        }
    }

    private static String typeOf(IPeripheral peripheral) {
        try {
            return peripheral.getType();
        } catch (RuntimeException e) {
            return "?";
        }
    }
}
