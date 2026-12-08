// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.physics;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ColliderRingTest {
    private static final BlockPos COLLIDER = BlockPos.ZERO;

    private static Set<BlockPos> rectangle() {
        var pipes = new HashSet<BlockPos>();
        for (var x = 1; x <= 3; x++) pipes.add(new BlockPos(x, 0, 0));
        for (var z = 1; z <= 4; z++) pipes.add(new BlockPos(3, 0, z));
        for (var x = 2; x >= -3; x--) pipes.add(new BlockPos(x, 0, 4));
        for (var z = 3; z >= 0; z--) pipes.add(new BlockPos(-3, 0, z));
        for (var x = -2; x <= -1; x++) pipes.add(new BlockPos(x, 0, 0));
        return pipes;
    }

    private static ColliderRing find(Set<BlockPos> pipes) {
        return ColliderRing.find(COLLIDER, pos -> pipes.contains(pos) ? ColliderRing.Cell.PIPE : ColliderRing.Cell.OTHER);
    }

    @Test
    void findsAClosedRing() {
        var ring = find(rectangle());
        assertTrue(ring.complete(), ring.problem());
        assertEquals(19, ring.length());
        assertTrue(Set.of(new BlockPos(1, 0, 0), new BlockPos(-1, 0, 0)).contains(ring.pipes().get(0)), "Starts next to the collider");
    }

    @Test
    void theRingIsInOrder() {
        var ring = find(rectangle());
        for (var i = 1; i < ring.length(); i++) {
            assertEquals(1, ring.pipes().get(i).distManhattan(ring.pipes().get(i - 1)), "Pipe " + i + " follows pipe " + (i - 1));
        }
    }

    @Test
    void aBranchIsRefused() {
        var pipes = rectangle();
        pipes.add(new BlockPos(2, 0, 1));
        var ring = find(pipes);
        assertFalse(ring.complete());
        assertNotNull(ring.problem());
        assertTrue(ring.problem().contains("branches"), ring.problem());
    }

    @Test
    void aGapIsFound() {
        var pipes = rectangle();
        pipes.remove(new BlockPos(3, 0, 2));
        var ring = find(pipes);
        assertFalse(ring.complete());
        assertNotNull(ring.problem());
        assertTrue(ring.problem().contains("broken"), ring.problem());
    }

    @Test
    void aTinyRingIsTooShort() {
        var pipes = Set.of(new BlockPos(1, 0, 0), new BlockPos(1, 0, 1), new BlockPos(0, 0, 1));
        var ring = find(pipes);
        assertFalse(ring.complete());
        assertNotNull(ring.problem());
        assertTrue(ring.problem().contains("at least"), ring.problem());
    }

    @Test
    void oneEndIsNotARing() {
        var ring = find(Set.of(new BlockPos(1, 0, 0), new BlockPos(2, 0, 0)));
        assertFalse(ring.complete());
    }

    @Test
    void anUnloadedPartIsNotABreak() {
        var pipes = rectangle();
        var ring = ColliderRing.find(COLLIDER, pos -> pos.getX() >= 3 ? ColliderRing.Cell.UNLOADED
            : pipes.contains(pos) ? ColliderRing.Cell.PIPE : ColliderRing.Cell.OTHER);
        assertFalse(ring.complete());
        assertTrue(ring.notLoaded());
    }
}
