// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.nextgen.analyzer;

import dan200.computercraft.api.network.Packet;
import dan200.computercraft.api.network.PacketNetwork;
import dan200.computercraft.api.network.PacketReceiver;
import dan200.computercraft.shared.network.client.AnalyzerPacketsClientMessage;
import dan200.computercraft.shared.network.server.ServerNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

public final class PacketTaps {
    static final int MAX_DISTANCE = 64;
    private static final int MAX_PER_TICK = 8;
    private static final int MAX_QUEUED = 256;

    private static final Map<UUID, Tap> taps = new ConcurrentHashMap<>();

    private PacketTaps() {
    }

    static boolean toggle(ServerPlayer player, PacketNetwork network, Level level, Vec3 position, double range) {
        var existing = taps.remove(player.getUUID());
        if (existing != null) {
            existing.close();
            if (existing.network == network && existing.position.equals(position)) return false;
        }

        var tap = new Tap(player, network, level, position, range);
        taps.put(player.getUUID(), tap);
        network.addReceiver(tap.receiver);
        return true;
    }

    public static void tick() {
        for (var tap : taps.values()) {
            var player = tap.player;
            if (player.hasDisconnected() || player.isRemoved() || player.level() != tap.level
                || player.position().distanceToSqr(tap.position) > MAX_DISTANCE * MAX_DISTANCE
                || !LogicAnalyzerItem.isHolding(player)) {
                if (taps.remove(player.getUUID(), tap)) tap.close();
                if (!player.hasDisconnected() && !player.isRemoved()) ServerNetworking.sendToPlayer(AnalyzerPacketsClientMessage.stopped(), player);
                continue;
            }

            List<String> lines = new ArrayList<>(MAX_PER_TICK);
            String line;
            while (lines.size() < MAX_PER_TICK && (line = tap.queue.poll()) != null) {
                tap.queued.decrementAndGet();
                lines.add(line);
            }
            var dropped = tap.dropped.getAndSet(0);
            if (!lines.isEmpty() || dropped > 0) ServerNetworking.sendToPlayer(new AnalyzerPacketsClientMessage(lines, dropped), player);
        }
    }

    public static void reset() {
        for (var tap : taps.values()) tap.close();
        taps.clear();
    }

    private static final class Tap {
        final ServerPlayer player;
        final PacketNetwork network;
        final Level level;
        final Vec3 position;
        final ConcurrentLinkedQueue<String> queue = new ConcurrentLinkedQueue<>();
        final AtomicInteger queued = new AtomicInteger();
        final AtomicInteger dropped = new AtomicInteger();
        final PacketReceiver receiver;

        Tap(ServerPlayer player, PacketNetwork network, Level level, Vec3 position, double range) {
            this.player = player;
            this.network = network;
            this.level = level;
            this.position = position;
            receiver = new PacketReceiver() {
                @Override
                public Level getLevel() {
                    return level;
                }

                @Override
                public Vec3 getPosition() {
                    return position;
                }

                @Override
                public double getRange() {
                    return range;
                }

                @Override
                public boolean isInterdimensional() {
                    return false;
                }

                @Override
                public void receiveSameDimension(Packet packet, double distance) {
                    offer(PacketSummary.describe(packet, distance));
                }

                @Override
                public void receiveDifferentDimension(Packet packet) {
                    offer(PacketSummary.describe(packet, -1));
                }
            };
        }

        private void offer(String line) {
            if (queued.incrementAndGet() > MAX_QUEUED) {
                queued.decrementAndGet();
                dropped.incrementAndGet();
                return;
            }
            queue.add(line);
        }

        void close() {
            network.removeReceiver(receiver);
        }
    }
}
