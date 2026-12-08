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

public final class WallLampBlock extends LampBlock {
    private static final VoxelShape[] SHAPES = new VoxelShape[Direction.values().length];

    static {
        SHAPES[Direction.NORTH.ordinal()] = Block.box(4, 2, 7, 12, 14, 16);
        SHAPES[Direction.SOUTH.ordinal()] = Block.box(4, 2, 0, 12, 14, 9);
        SHAPES[Direction.WEST.ordinal()] = Block.box(7, 2, 4, 16, 14, 12);
        SHAPES[Direction.EAST.ordinal()] = Block.box(0, 2, 4, 9, 14, 12);
    }

    public WallLampBlock(Properties properties, RegistryEntry<BlockEntityType<LampBlockEntity>> type) {
        super(properties, LampKind.WALL_LAMP, type, null, Shapes.block());
    }

    @Override
    protected BlockState defaultState(BlockState state) {
        return super.defaultState(state).setValue(PowerBlocks.FACING, Direction.NORTH);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PowerBlocks.FACING);
    }

    @Override
    public Direction mountSide(BlockState state) {
        return state.getValue(PowerBlocks.FACING).getOpposite();
    }

    @Override
    @Deprecated
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(PowerBlocks.FACING).ordinal()];
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var face = context.getClickedFace();
        if (face.getAxis().isHorizontal()) {
            var state = defaultBlockState().setValue(PowerBlocks.FACING, face);
            if (state.canSurvive(level, pos)) return state;
        }
        for (var dir : context.getNearestLookingDirections()) {
            if (!dir.getAxis().isHorizontal()) continue;
            var state = defaultBlockState().setValue(PowerBlocks.FACING, dir.getOpposite());
            if (state.canSurvive(level, pos)) return state;
        }
        return null;
    }

    @Override
    @Deprecated
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(PowerBlocks.FACING, rotation.rotate(state.getValue(PowerBlocks.FACING)));
    }

    @Override
    @Deprecated
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(PowerBlocks.FACING)));
    }
}
