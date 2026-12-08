// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.light;

import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.grid.GridLampProxy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class FloorLampBlock extends LampBlock implements GridLampProxy {
    private static final VoxelShape LOWER = Shapes.or(Block.box(3, 0, 3, 13, 2, 13), Block.box(7, 2, 7, 9, 16, 9));
    private static final VoxelShape UPPER = Shapes.or(Block.box(7, 0, 7, 9, 8, 9), Block.box(2, 6, 2, 14, 16, 14));

    public FloorLampBlock(Properties properties, RegistryEntry<BlockEntityType<LampBlockEntity>> type) {
        super(properties, LampKind.FLOOR_LAMP, type, Direction.DOWN, Shapes.block());
    }

    @Override
    protected BlockState defaultState(BlockState state) {
        return super.defaultState(state).setValue(PowerBlocks.HALF, DoubleBlockHalf.LOWER);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PowerBlocks.HALF);
    }

    private static boolean isLower(BlockState state) {
        return state.getValue(PowerBlocks.HALF) == DoubleBlockHalf.LOWER;
    }

    @Override
    public @Nullable Direction mountSide(BlockState state) {
        return isLower(state) ? Direction.DOWN : null;
    }

    @Override
    public BlockPos entityPos(BlockState state, BlockPos pos) {
        return isLower(state) ? pos : pos.below();
    }

    @Override
    public BlockPos lampPos(BlockState state, BlockPos pos) {
        return entityPos(state, pos);
    }

    @Override
    public void showLight(Level level, BlockPos pos, BlockState state, int light) {
        super.showLight(level, pos, state, light);
        var top = level.getBlockState(pos.above());
        if (top.is(this) && !isLower(top) && top.getValue(PowerBlocks.LEVEL) != light) {
            level.setBlock(pos.above(), top.setValue(PowerBlocks.LEVEL, light).setValue(PowerBlocks.LIT, light > 0), Block.UPDATE_ALL);
        }
    }

    @Override
    @Deprecated
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return isLower(state) ? LOWER : UPPER;
    }

    @Override
    @Deprecated
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (isLower(state)) return super.canSurvive(state, level, pos);
        var below = level.getBlockState(pos.below());
        return below.is(this) && isLower(below);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var pos = context.getClickedPos();
        var level = context.getLevel();
        if (pos.getY() >= level.getMaxBuildHeight() - 1 || !level.getBlockState(pos.above()).canBeReplaced(context)) return null;
        return super.getStateForPlacement(context);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        level.setBlock(pos.above(), state.setValue(PowerBlocks.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        super.setPlacedBy(level, pos, state, placer, stack);
    }

    @Override
    @Deprecated
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        var lower = isLower(state);
        if (dir.getAxis() == Direction.Axis.Y && lower == (dir == Direction.UP)) {
            return neighbour.is(this) && isLower(neighbour) != lower ? state : Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, dir, neighbour, level, pos, neighbourPos);
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && !isLower(state)) {
            var below = pos.below();
            var bottom = level.getBlockState(below);
            if (bottom.is(this) && isLower(bottom)) {
                level.setBlock(below, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                level.levelEvent(player, 2001, below, Block.getId(bottom));
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return isLower(state) ? super.newBlockEntity(pos, state) : null;
    }
}
