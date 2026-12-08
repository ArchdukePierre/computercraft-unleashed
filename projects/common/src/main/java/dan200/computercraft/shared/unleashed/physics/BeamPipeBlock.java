// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.physics;

import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

public class BeamPipeBlock extends Block {
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    public static final Map<Direction, BooleanProperty> CONNECTIONS = new EnumMap<>(Map.of(
        Direction.NORTH, BlockStateProperties.NORTH, Direction.SOUTH, BlockStateProperties.SOUTH,
        Direction.EAST, BlockStateProperties.EAST, Direction.WEST, BlockStateProperties.WEST,
        Direction.UP, BlockStateProperties.UP, Direction.DOWN, BlockStateProperties.DOWN
    ));

    private static final VoxelShape CORE = Block.box(5, 5, 5, 11, 11, 11);
    private static final Map<Direction, VoxelShape> ARMS = new EnumMap<>(Map.of(
        Direction.NORTH, Block.box(5, 5, 0, 11, 11, 5), Direction.SOUTH, Block.box(5, 5, 11, 11, 11, 16),
        Direction.EAST, Block.box(11, 5, 5, 16, 11, 11), Direction.WEST, Block.box(0, 5, 5, 5, 11, 11),
        Direction.UP, Block.box(5, 11, 5, 11, 16, 11), Direction.DOWN, Block.box(5, 0, 5, 11, 5, 11)
    ));
    private static final VoxelShape[] SHAPES = new VoxelShape[64];

    static {
        for (var mask = 0; mask < SHAPES.length; mask++) {
            var shape = CORE;
            for (var direction : Direction.values()) {
                if ((mask & (1 << direction.ordinal())) != 0) shape = Shapes.or(shape, ARMS.get(direction));
            }
            SHAPES[mask] = shape.optimize();
        }
    }

    public BeamPipeBlock(Properties properties) {
        super(properties);
        var state = getStateDefinition().any().setValue(ACTIVE, false);
        for (var property : CONNECTIONS.values()) state = state.setValue(property, false);
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.NORTH, BlockStateProperties.SOUTH, BlockStateProperties.EAST, BlockStateProperties.WEST,
            BlockStateProperties.UP, BlockStateProperties.DOWN, ACTIVE);
    }

    public static boolean connectsTo(BlockState state) {
        return state.is(UnleashedRegistry.Blocks.BEAM_PIPE.get()) || state.is(UnleashedRegistry.Blocks.PARTICLE_COLLIDER.get());
    }

    private BlockState withConnections(BlockState state, BlockGetter level, BlockPos pos) {
        for (var entry : CONNECTIONS.entrySet()) {
            state = state.setValue(entry.getValue(), connectsTo(level.getBlockState(pos.relative(entry.getKey()))));
        }
        return state;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return withConnections(defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    @Override
    @Deprecated
    public BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return state.setValue(CONNECTIONS.get(side), connectsTo(other));
    }

    @Override
    @Deprecated
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var mask = 0;
        for (var entry : CONNECTIONS.entrySet()) {
            if (state.getValue(entry.getValue())) mask |= 1 << entry.getKey().ordinal();
        }
        return SHAPES[mask];
    }
}
