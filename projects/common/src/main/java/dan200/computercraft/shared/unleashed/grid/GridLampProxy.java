// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.grid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public interface GridLampProxy {
    BlockPos lampPos(BlockState state, BlockPos pos);
}
