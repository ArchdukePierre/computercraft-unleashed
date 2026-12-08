// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.nextgen.fiber;

import dan200.computercraft.shared.ModRegistry;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.util.WaterloggableHelpers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

import static dan200.computercraft.shared.util.WaterloggableHelpers.WATERLOGGED;

public class FiberCableBlock extends Block implements EntityBlock, SimpleWaterloggedBlock {
    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    public static final Map<Direction, BooleanProperty> CONNECTIONS = new EnumMap<>(Map.of(
        Direction.NORTH, NORTH, Direction.SOUTH, SOUTH, Direction.EAST, EAST,
        Direction.WEST, WEST, Direction.UP, UP, Direction.DOWN, DOWN
    ));

    private static final VoxelShape CORE = Block.box(5, 5, 5, 11, 11, 11);
    private static final Map<Direction, VoxelShape> ARMS = new EnumMap<>(Map.of(
        Direction.NORTH, Block.box(5, 5, 0, 11, 11, 5),
        Direction.SOUTH, Block.box(5, 5, 11, 11, 11, 16),
        Direction.EAST, Block.box(11, 5, 5, 16, 11, 11),
        Direction.WEST, Block.box(0, 5, 5, 5, 11, 11),
        Direction.UP, Block.box(5, 11, 5, 11, 16, 11),
        Direction.DOWN, Block.box(5, 0, 5, 11, 5, 11)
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

    public FiberCableBlock(Properties properties) {
        super(properties);
        var state = getStateDefinition().any().setValue(ACTIVE, false).setValue(WATERLOGGED, false);
        for (var property : CONNECTIONS.values()) state = state.setValue(property, false);
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, SOUTH, EAST, WEST, UP, DOWN, ACTIVE, WATERLOGGED);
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

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState().setValue(WATERLOGGED, WaterloggableHelpers.getFluidStateForPlacement(context));
        return withConnections(state, context.getLevel(), context.getClickedPos());
    }

    static BlockState withConnections(BlockState state, Level level, BlockPos pos) {
        for (var entry : CONNECTIONS.entrySet()) {
            state = state.setValue(entry.getValue(), PlatformHelper.get().hasWiredElementIn(level, pos, entry.getKey()));
        }
        return state;
    }

    @Override
    @Deprecated
    public FluidState getFluidState(BlockState state) {
        return WaterloggableHelpers.getFluidState(state);
    }

    @Override
    @Deprecated
    public BlockState updateShape(BlockState state, Direction side, BlockState otherState, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        WaterloggableHelpers.updateShape(state, level, pos);
        if (level instanceof Level realLevel) {
            return state.setValue(CONNECTIONS.get(side), PlatformHelper.get().hasWiredElementIn(realLevel, pos, side));
        }
        return state;
    }

    @Override
    @Deprecated
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbourBlock, BlockPos neighbourPos, boolean isMoving) {
        super.neighborChanged(state, level, pos, neighbourBlock, neighbourPos, isMoving);
        if (level.getBlockEntity(pos) instanceof FiberCableBlockEntity cable) cable.neighborChanged();
    }

    @Override
    @Deprecated
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof FiberCableBlockEntity cable) cable.blockTick();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FiberCableBlockEntity(ModRegistry.BlockEntities.FIBER_CABLE.get(), pos, state);
    }
}
