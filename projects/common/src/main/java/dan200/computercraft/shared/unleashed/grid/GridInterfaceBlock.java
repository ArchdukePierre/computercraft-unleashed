// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.grid;

import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.PowerMachineBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class GridInterfaceBlock extends PowerMachineBlock<GridInterfaceBlockEntity> implements GridConductor {
    public GridInterfaceBlock(Properties properties, RegistryEntry<BlockEntityType<GridInterfaceBlockEntity>> type) {
        super(properties, type, null, PowerBlocks.FACING, PowerBlocks.ACTIVE);
    }

    @Override
    public long gridLimit() {
        return Long.MAX_VALUE;
    }
}
