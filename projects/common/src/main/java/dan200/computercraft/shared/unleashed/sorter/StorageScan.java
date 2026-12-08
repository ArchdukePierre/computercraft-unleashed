// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.sorter;

import dan200.computercraft.shared.unleashed.vault.VaultCoreBlock;
import dan200.computercraft.shared.unleashed.vault.VaultCoreBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;

final class StorageScan {
    private StorageScan() {
    }

    static List<BlockPos> connected(ServerLevel level, BlockPos start, int limit, int reach) {
        var found = new LinkedHashSet<BlockPos>();
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        seen.add(start);
        for (var direction : Direction.values()) {
            var next = start.relative(direction).immutable();
            if (seen.add(next)) queue.add(next);
        }

        while (!queue.isEmpty() && found.size() < limit) {
            var pos = queue.removeFirst();
            if (Math.abs(pos.getX() - start.getX()) > reach || Math.abs(pos.getY() - start.getY()) > reach
                || Math.abs(pos.getZ() - start.getZ()) > reach || !level.isLoaded(pos)) {
                continue;
            }
            var state = level.getBlockState(pos);
            if (!state.is(VaultCoreBlockEntity.STORAGE) || isArrivals(level, pos)) continue;
            found.add(pos);
            for (var direction : Direction.values()) {
                var next = pos.relative(direction).immutable();
                if (seen.add(next)) queue.add(next);
            }
        }

        var out = new ArrayList<BlockPos>(found.size());
        for (var pos : found) {
            var partner = partner(level.getBlockState(pos), pos);
            if (partner != null && found.contains(partner) && partner.compareTo(pos) < 0) continue;
            out.add(pos);
        }
        return out;
    }

    private static boolean isArrivals(ServerLevel level, BlockPos pos) {
        var below = level.getBlockState(pos.below()).getBlock();
        if (below instanceof AutoSorterBlock || below instanceof VaultCoreBlock) return true;
        var partner = partner(level.getBlockState(pos), pos);
        if (partner == null) return false;
        var partnerBelow = level.getBlockState(partner.below()).getBlock();
        return partnerBelow instanceof AutoSorterBlock || partnerBelow instanceof VaultCoreBlock;
    }

    static @Nullable BlockPos partner(BlockState state, BlockPos pos) {
        ChestType type = null;
        Direction facing = null;
        for (var entry : state.getValues().entrySet()) {
            var name = entry.getKey().getName();
            var value = entry.getValue();
            if (name.equals("type") && value instanceof ChestType chestType) type = chestType;
            if (name.equals("facing") && value instanceof Direction direction) facing = direction;
        }
        if (type == null || facing == null || type == ChestType.SINGLE || facing.getAxis().isVertical()) return null;
        return pos.relative(type == ChestType.LEFT ? facing.getClockWise() : facing.getCounterClockWise());
    }
}
