// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.grid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public final class PowerCableBlockEntity extends BlockEntity {
    public PowerCableBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        GridNetworks.changed(getLevel(), getBlockPos());
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        GridNetworks.changed(getLevel(), getBlockPos());
    }
}
