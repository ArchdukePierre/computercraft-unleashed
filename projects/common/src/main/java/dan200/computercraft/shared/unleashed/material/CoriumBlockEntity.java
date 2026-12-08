// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.material;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class CoriumBlockEntity extends BlockEntity {
    public static final double RADIUS = 6;

    public CoriumBlockEntity(BlockPos pos, BlockState state) {
        super(MaterialRegistry.BlockEntities.CORIUM.get(), pos, state);
    }

    static void tick(Level level, BlockPos pos, BlockState state, CoriumBlockEntity corium) {
        if (!(level instanceof ServerLevel server) || (level.getGameTime() + pos.asLong()) % 40 != 0) return;
        Radiation.expose(server, pos.getCenter(), RADIUS, 1, 200);
    }
}
