// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.physics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public record ColliderRing(List<BlockPos> pipes, @Nullable String problem) {
    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 4096;

    private static final String NOT_LOADED = "Part of the ring is not loaded";

    public boolean complete() {
        return problem == null;
    }

    public int length() {
        return pipes.size();
    }

    public boolean notLoaded() {
        return NOT_LOADED.equals(problem);
    }

    public enum Cell {
        UNLOADED,
        PIPE,
        OTHER,
    }

    public static ColliderRing find(Level level, BlockPos collider) {
        return find(collider, pos -> !level.isLoaded(pos) ? Cell.UNLOADED
            : level.getBlockState(pos).getBlock() instanceof BeamPipeBlock ? Cell.PIPE : Cell.OTHER);
    }

    public static ColliderRing find(BlockPos collider, Function<BlockPos, Cell> blocks) {
        var ends = new ArrayList<BlockPos>();
        for (var dir : Direction.values()) {
            var pos = collider.relative(dir);
            if (blocks.apply(pos) == Cell.PIPE) ends.add(pos);
        }
        if (ends.size() < 2) return new ColliderRing(List.of(), "The ring needs beam pipe leaving the collider on two sides");
        if (ends.size() > 2) return new ColliderRing(List.of(), "Beam pipe must touch the collider on exactly two sides");

        var pipes = new ArrayList<BlockPos>();
        var previous = collider;
        var current = ends.get(0);
        while (true) {
            pipes.add(current);
            if (pipes.size() > MAX_LENGTH) return new ColliderRing(List.of(), "The ring is longer than " + MAX_LENGTH + " pipes");

            BlockPos next = null;
            var links = 0;
            var reachesCollider = false;
            for (var dir : Direction.values()) {
                var pos = current.relative(dir);
                if (pos.equals(collider)) {
                    links++;
                    if (!collider.equals(previous)) reachesCollider = true;
                    continue;
                }
                var cell = blocks.apply(pos);
                if (cell == Cell.UNLOADED) return new ColliderRing(List.of(), NOT_LOADED);
                if (cell != Cell.PIPE) continue;
                links++;
                if (!pos.equals(previous)) next = pos;
            }
            if (links > 2) return new ColliderRing(List.of(), "The ring branches at " + current.toShortString());
            if (reachesCollider && current.equals(ends.get(1))) break;
            if (next == null) return new ColliderRing(List.of(), "The ring is broken at " + current.toShortString());
            previous = current;
            current = next;
        }

        if (pipes.size() < MIN_LENGTH) return new ColliderRing(List.of(), "The ring needs at least " + MIN_LENGTH + " pipes");
        return new ColliderRing(List.copyOf(pipes), null);
    }
}
