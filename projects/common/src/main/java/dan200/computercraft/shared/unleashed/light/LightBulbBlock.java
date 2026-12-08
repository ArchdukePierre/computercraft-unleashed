// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.light;

import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class LightBulbBlock extends LampBlock {
    private static final VoxelShape[] SHAPES = new VoxelShape[Direction.values().length];

    static {
        SHAPES[Direction.DOWN.ordinal()] = Shapes.or(Block.box(6, 12, 6, 10, 16, 10), Block.box(5, 4, 5, 11, 12, 11));
        SHAPES[Direction.UP.ordinal()] = Shapes.or(Block.box(6, 0, 6, 10, 4, 10), Block.box(5, 4, 5, 11, 12, 11));
        SHAPES[Direction.NORTH.ordinal()] = Shapes.or(Block.box(6, 6, 12, 10, 10, 16), Block.box(5, 5, 4, 11, 11, 12));
        SHAPES[Direction.SOUTH.ordinal()] = Shapes.or(Block.box(6, 6, 0, 10, 10, 4), Block.box(5, 5, 4, 11, 11, 12));
        SHAPES[Direction.WEST.ordinal()] = Shapes.or(Block.box(12, 6, 6, 16, 10, 10), Block.box(4, 5, 5, 12, 11, 11));
        SHAPES[Direction.EAST.ordinal()] = Shapes.or(Block.box(0, 6, 6, 4, 10, 10), Block.box(4, 5, 5, 12, 11, 11));
    }

    public LightBulbBlock(Properties properties, RegistryEntry<BlockEntityType<LampBlockEntity>> type) {
        super(properties, LampKind.LIGHT_BULB, type, null, Shapes.block());
    }

    @Override
    protected BlockState defaultState(BlockState state) {
        return super.defaultState(state).setValue(PowerBlocks.FACING6, Direction.DOWN);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PowerBlocks.FACING6);
    }

    @Override
    public Direction mountSide(BlockState state) {
        return state.getValue(PowerBlocks.FACING6).getOpposite();
    }

    @Override
    @Deprecated
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(PowerBlocks.FACING6).ordinal()];
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var preferred = defaultBlockState().setValue(PowerBlocks.FACING6, context.getClickedFace());
        if (preferred.canSurvive(level, pos)) return preferred;
        for (var dir : context.getNearestLookingDirections()) {
            var state = defaultBlockState().setValue(PowerBlocks.FACING6, dir.getOpposite());
            if (state.canSurvive(level, pos)) return state;
        }
        return null;
    }

    @Override
    @Deprecated
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(PowerBlocks.FACING6, rotation.rotate(state.getValue(PowerBlocks.FACING6)));
    }

    @Override
    @Deprecated
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(PowerBlocks.FACING6)));
    }
}
