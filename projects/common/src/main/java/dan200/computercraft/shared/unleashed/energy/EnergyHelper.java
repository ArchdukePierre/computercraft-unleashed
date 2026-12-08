// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.energy;

import dan200.computercraft.shared.platform.PlatformHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

import java.util.Locale;

public final class EnergyHelper {
    private EnergyHelper() {
    }

    public static long push(ServerLevel level, BlockPos pos, Direction side, EnergyBuffer from, long amount) {
        var offer = from.extract(amount, true);
        if (offer <= 0) return 0;

        var targetPos = pos.relative(side);
        if (!level.isLoaded(targetPos)) return 0;

        long moved;
        if (level.getBlockEntity(targetPos) instanceof EnergyNode node) {
            moved = node.receiveEnergy(side.getOpposite(), offer, false);
        } else {
            moved = PlatformHelper.get().pushEnergy(level, targetPos, side.getOpposite(), offer);
        }
        if (moved > 0) from.extract(moved, false);
        return moved;
    }

    public static long pushAll(ServerLevel level, BlockPos pos, EnergyNode node, long amount) {
        var total = 0L;
        for (var side : Direction.values()) {
            if (total >= amount) break;
            if (!node.providesEnergy(side)) continue;
            total += push(level, pos, side, node.energy(), amount - total);
        }
        return total;
    }

    public static String format(long fe) {
        if (fe >= 1_000_000_000L) return String.format(Locale.ROOT, "%.2fG FE", fe / 1e9);
        if (fe >= 1_000_000L) return String.format(Locale.ROOT, "%.2fM FE", fe / 1e6);
        if (fe >= 10_000L) return String.format(Locale.ROOT, "%.1fk FE", fe / 1e3);
        return fe + " FE";
    }
}
