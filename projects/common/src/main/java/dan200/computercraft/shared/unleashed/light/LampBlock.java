// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.light;

import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.grid.GridConnectable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public class LampBlock extends Block implements EntityBlock, GridConnectable {
    private final LampKind kind;
    private final RegistryEntry<BlockEntityType<LampBlockEntity>> type;
    private final @Nullable Direction mount;
    private final VoxelShape shape;

    public LampBlock(Properties properties, LampKind kind, RegistryEntry<BlockEntityType<LampBlockEntity>> type, @Nullable Direction mount, VoxelShape shape) {
        super(properties);
        this.kind = kind;
        this.type = type;
        this.mount = mount;
        this.shape = shape;
        registerDefaultState(defaultState(stateDefinition.any()));
    }

    protected BlockState defaultState(BlockState state) {
        return state.setValue(PowerBlocks.LIT, false).setValue(PowerBlocks.LEVEL, 0);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PowerBlocks.LIT, PowerBlocks.LEVEL);
    }

    public LampKind kind() {
        return kind;
    }

    public @Nullable Direction mountSide(BlockState state) {
        return mount;
    }

    public BlockPos entityPos(BlockState state, BlockPos pos) {
        return pos;
    }

    public void showLight(Level level, BlockPos pos, BlockState state, int light) {
        if (!state.is(this) || state.getValue(PowerBlocks.LEVEL) == light) return;
        level.setBlock(pos, state.setValue(PowerBlocks.LEVEL, light).setValue(PowerBlocks.LIT, light > 0), Block.UPDATE_ALL);
    }

    @Override
    @Deprecated
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    @Deprecated
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var side = mountSide(state);
        if (side == null) return true;
        var support = pos.relative(side);
        return side.getAxis() == Direction.Axis.Y
            ? Block.canSupportCenter(level, support, side.getOpposite())
            : level.getBlockState(support).isFaceSturdy(level, support, side.getOpposite());
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState();
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    @Deprecated
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (dir == mountSide(state) && !state.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, dir, neighbour, level, pos, neighbourPos);
    }

    @Override
    @Deprecated
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !player.getItemInHand(hand).isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(entityPos(state, pos)) instanceof LampBlockEntity lamp) {
            player.sendSystemMessage(getName().copy().withStyle(ChatFormatting.GOLD));
            for (var line : lamp.status()) player.sendSystemMessage(Component.literal("  ").append(line).withStyle(ChatFormatting.GRAY));
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer instanceof Player player && level.getBlockEntity(pos) instanceof LampBlockEntity lamp) {
            lamp.setPlacedBy(player.getUUID());
        }
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return type.get().create(pos, state);
    }
}
