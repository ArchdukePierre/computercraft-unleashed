// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.grid;

import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class PowerCableBlock extends Block implements EntityBlock, SimpleWaterloggedBlock, GridConductor {
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final VoxelShape[] SHAPES = new VoxelShape[64];

    static {
        var core = Block.box(6, 6, 6, 10, 10, 10);
        var arms = new VoxelShape[]{
            Block.box(6, 0, 6, 10, 6, 10), Block.box(6, 10, 6, 10, 16, 10),
            Block.box(6, 6, 0, 10, 10, 6), Block.box(6, 6, 10, 10, 10, 16),
            Block.box(0, 6, 6, 6, 10, 10), Block.box(10, 6, 6, 16, 10, 10),
        };
        for (var mask = 0; mask < 64; mask++) {
            var shape = core;
            for (var dir : DIRECTIONS) {
                if ((mask & (1 << dir.ordinal())) != 0) shape = Shapes.or(shape, arms[dir.ordinal()]);
            }
            SHAPES[mask] = shape.optimize();
        }
    }

    private final long limit;
    private final RegistryEntry<BlockEntityType<PowerCableBlockEntity>> type;

    public PowerCableBlock(Properties properties, long limit, RegistryEntry<BlockEntityType<PowerCableBlockEntity>> type) {
        super(properties);
        this.limit = limit;
        this.type = type;
        var state = stateDefinition.any().setValue(WATERLOGGED, false);
        for (var dir : DIRECTIONS) state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(dir), false);
        registerDefaultState(state);
    }

    @Override
    public long gridLimit() {
        return limit;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PipeBlock.NORTH, PipeBlock.EAST, PipeBlock.SOUTH, PipeBlock.WEST, PipeBlock.UP, PipeBlock.DOWN, WATERLOGGED);
    }

    private static int mask(BlockState state) {
        var mask = 0;
        for (var dir : DIRECTIONS) {
            if (state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(dir))) mask |= 1 << dir.ordinal();
        }
        return mask;
    }

    @Override
    @Deprecated
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[mask(state)];
    }

    public static boolean connects(LevelAccessor level, BlockPos pos, Direction dir, BlockState neighbour) {
        var block = neighbour.getBlock();
        if (block instanceof GridConductor || block instanceof MachineBlock<?> || block instanceof GridConnectable) return true;
        if (neighbour.isAir() || !(level instanceof ServerLevel server)) return false;
        var target = pos.relative(dir);
        return server.getBlockEntity(target) != null && PlatformHelper.get().energyRoles(server, target, dir.getOpposite()) != 0;
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var state = defaultBlockState().setValue(WATERLOGGED, level.getFluidState(pos).getType() == Fluids.WATER);
        for (var dir : DIRECTIONS) {
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(dir), connects(level, pos, dir, level.getBlockState(pos.relative(dir))));
        }
        return state;
    }

    @Override
    @Deprecated
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(dir), connects(level, pos, dir, neighbour));
    }

    @Override
    @Deprecated
    public FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return !state.getValue(WATERLOGGED);
    }

    @Override
    @Deprecated
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!level.isClientSide && oldState != state) GridNetworks.changed(level, pos);
    }

    @Override
    @Deprecated
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        super.onRemove(state, level, pos, newState, isMoving);
        if (!level.isClientSide && !state.is(newState.getBlock())) GridNetworks.changed(level, pos);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return type.get().create(pos, state);
    }
}
