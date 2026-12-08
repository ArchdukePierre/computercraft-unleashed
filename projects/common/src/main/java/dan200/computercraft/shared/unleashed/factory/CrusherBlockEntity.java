// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.factory;

import dan200.computercraft.shared.unleashed.PowerBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public class CrusherBlockEntity extends FactoryBlockEntity {
    public static final int USE = 24;

    public CrusherBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, 1, 2, PowerBlocks.ACTIVE, 30_000);
    }

    @Override
    protected String machineType() {
        return "crusher";
    }

    @Override
    protected int baseUse() {
        return USE;
    }

    @Override
    protected @Nullable Job findJob(ServerLevel level) {
        return findRecipe(level, "crusher");
    }
}
