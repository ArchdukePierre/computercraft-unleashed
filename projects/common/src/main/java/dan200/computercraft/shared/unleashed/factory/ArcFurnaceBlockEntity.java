// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.factory;

import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import dan200.computercraft.shared.unleashed.material.MaterialRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public class ArcFurnaceBlockEntity extends FactoryBlockEntity {
    public static final int USE = 64;

    public ArcFurnaceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, 2, 1, PowerBlocks.LIT, 60_000);
    }

    @Override
    protected String machineType() {
        return "arc_furnace";
    }

    @Override
    protected int baseUse() {
        return USE;
    }

    @Override
    protected @Nullable Job findJob(ServerLevel level) {
        return findRecipe(level, "arc_furnace");
    }

    @Override
    protected void onMade(ServerLevel level, Job job) {
        if (job.output().is(MaterialRegistry.Items.STEEL_INGOT.get())) UnleashedTrigger.award(level, this, "steel");
    }
}
