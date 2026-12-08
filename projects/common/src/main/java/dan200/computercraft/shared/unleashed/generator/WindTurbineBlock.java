// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.generator;

import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.PowerMachineBlock;
import dan200.computercraft.shared.unleashed.material.MaterialRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

public final class WindTurbineBlock extends PowerMachineBlock<WindTurbineBlockEntity> {
    private final RegistryEntry<BlockEntityType<WindTurbineBlockEntity>> type;

    public WindTurbineBlock(Properties properties, RegistryEntry<BlockEntityType<WindTurbineBlockEntity>> type) {
        super(properties, type, Block.box(2, 0, 2, 14, 12, 14), PowerBlocks.FACING);
        this.type = type;
    }

    @Override
    @Deprecated
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        var held = player.getItemInHand(hand);
        if (held.is(MaterialRegistry.Items.TURBINE_BLADE.get()) && level.getBlockEntity(pos) instanceof WindTurbineBlockEntity turbine) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (turbine.repair() && !player.getAbilities().instabuild) held.shrink(1);
            return InteractionResult.CONSUME;
        }
        return super.use(state, level, pos, player, hand, hit);
    }

    @Override
    @Deprecated
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    public <U extends BlockEntity> @Nullable BlockEntityTicker<U> getTicker(Level level, BlockState state, BlockEntityType<U> type) {
        if (type != this.type.get()) return null;
        if (!level.isClientSide) return super.getTicker(level, state, type);
        BlockEntityTicker<WindTurbineBlockEntity> ticker = (l, p, s, turbine) -> turbine.clientTick();
        @SuppressWarnings("unchecked") var cast = (BlockEntityTicker<U>) ticker;
        return cast;
    }
}
