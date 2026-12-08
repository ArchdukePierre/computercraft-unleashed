// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.generator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class WindTurbineTowerBlock extends Block {
    private static final VoxelShape SINGLE = Block.box(2, 0, 2, 14, 16, 14);

    private static final VoxelShape[] SHAPES = new VoxelShape[16];

    static {
        double[][] edge = {{0, 2, 16, 16}};
        double[][] corner = {{13, 4, 16, 16}, {9, 6, 16, 16}, {6, 9, 16, 16}, {4, 13, 16, 16}};
        for (var mask = 0; mask < 16; mask++) SHAPES[mask] = SINGLE;
        for (var turn = 0; turn < 4; turn++) {
            SHAPES[15 & ~(1 << turn)] = shape(edge, turn);
            SHAPES[15 & ~((1 << turn) | (1 << ((turn + 3) % 4)))] = shape(corner, turn);
        }
    }

    public WindTurbineTowerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState()
            .setValue(BlockStateProperties.NORTH, false).setValue(BlockStateProperties.EAST, false)
            .setValue(BlockStateProperties.SOUTH, false).setValue(BlockStateProperties.WEST, false));
    }

    private static VoxelShape shape(double[][] boxes, int turns) {
        var out = Shapes.empty();
        for (var box : boxes) {
            var x1 = box[0];
            var z1 = box[1];
            var x2 = box[2];
            var z2 = box[3];
            for (var i = 0; i < turns; i++) {
                var nx1 = 16 - z2;
                var nx2 = 16 - z1;
                z1 = x1;
                z2 = x2;
                x1 = nx1;
                x2 = nx2;
            }
            out = Shapes.or(out, Block.box(x1, 0, z1, x2, 16, z2));
        }
        return out.optimize();
    }

    private static BooleanProperty property(Direction side) {
        return switch (side) {
            case NORTH -> BlockStateProperties.NORTH;
            case EAST -> BlockStateProperties.EAST;
            case SOUTH -> BlockStateProperties.SOUTH;
            case WEST -> BlockStateProperties.WEST;
            default -> throw new IllegalArgumentException("Not a side: " + side);
        };
    }

    private static int mask(BlockState state) {
        return (state.getValue(BlockStateProperties.NORTH) ? 1 : 0) | (state.getValue(BlockStateProperties.EAST) ? 2 : 0)
            | (state.getValue(BlockStateProperties.SOUTH) ? 4 : 0) | (state.getValue(BlockStateProperties.WEST) ? 8 : 0);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH, BlockStateProperties.WEST);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var state = defaultBlockState();
        for (var side : Direction.Plane.HORIZONTAL) {
            state = state.setValue(property(side), level.getBlockState(pos.relative(side)).is(this));
        }
        return state;
    }

    @Override
    @Deprecated
    public BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return side.getAxis().isHorizontal() ? state.setValue(property(side), neighbour.is(this)) : state;
    }

    @Override
    @Deprecated
    public BlockState rotate(BlockState state, Rotation rotation) {
        var out = state;
        for (var side : Direction.Plane.HORIZONTAL) out = out.setValue(property(rotation.rotate(side)), state.getValue(property(side)));
        return out;
    }

    @Override
    @Deprecated
    public BlockState mirror(BlockState state, Mirror mirror) {
        var out = state;
        for (var side : Direction.Plane.HORIZONTAL) out = out.setValue(property(mirror.mirror(side)), state.getValue(property(side)));
        return out;
    }

    @Override
    @Deprecated
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[mask(state)];
    }
}
