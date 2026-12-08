// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed;

import dan200.computercraft.shared.platform.RegistryEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public class MachineBlock<T extends MachineBlockEntity> extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    private final RegistryEntry<BlockEntityType<T>> type;
    private final VoxelShape shape;

    public MachineBlock(Properties properties, RegistryEntry<BlockEntityType<T>> type, @Nullable VoxelShape shape) {
        super(properties);
        this.type = type;
        this.shape = shape == null ? Shapes.block() : shape;
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState();
        if (state.hasProperty(FACING)) state = state.setValue(FACING, context.getHorizontalDirection().getOpposite());
        return state;
    }

    @Override
    @Deprecated
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.hasProperty(FACING) ? state.setValue(FACING, rotation.rotate(state.getValue(FACING))) : state;
    }

    @Override
    @Deprecated
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.hasProperty(FACING) ? state.rotate(mirror.getRotation(state.getValue(FACING))) : state;
    }

    @Override
    @Deprecated
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer instanceof Player player && level.getBlockEntity(pos) instanceof MachineBlockEntity machine) {
            machine.setOwner(player.getUUID());
        }
    }

    @Override
    @Deprecated
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        var held = player.getItemInHand(hand);

        if (level.getBlockEntity(pos) instanceof ContainerMachineBlockEntity container) {
            if (!held.isEmpty()) {
                if (!accepts(container, held)) return InteractionResult.PASS;
                if (level.isClientSide) return InteractionResult.SUCCESS;
                var left = insert(container, held.copy());
                if (!player.getAbilities().instabuild) player.setItemInHand(hand, left);
                return InteractionResult.CONSUME;
            }
            if (player.isSecondaryUseActive()) {
                if (level.isClientSide) return InteractionResult.SUCCESS;
                for (var slot = 0; slot < container.getContainerSize(); slot++) {
                    var stack = container.getItem(slot);
                    if (stack.isEmpty() || !container.canTakeItemThroughFace(slot, stack, hit.getDirection())) continue;
                    player.getInventory().placeItemBackInInventory(container.removeItem(slot, stack.getCount()));
                }
                return InteractionResult.CONSUME;
            }
        }

        if (!held.isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(pos) instanceof MachineBlockEntity machine) {
            player.sendSystemMessage(getName().copy().withStyle(ChatFormatting.GOLD));
            for (var line : machine.status()) {
                player.sendSystemMessage(Component.literal("  ").append(line).withStyle(ChatFormatting.GRAY));
            }
        }
        return InteractionResult.CONSUME;
    }

    private static boolean accepts(Container container, ItemStack stack) {
        for (var slot = 0; slot < container.getContainerSize(); slot++) {
            if (!container.canPlaceItem(slot, stack)) continue;
            var there = container.getItem(slot);
            if (there.isEmpty() || (ItemStack.isSameItemSameTags(stack, there) && there.getCount() < Math.min(there.getMaxStackSize(), container.getMaxStackSize()))) {
                return true;
            }
        }
        return false;
    }

    private static ItemStack insert(Container container, ItemStack stack) {
        for (var slot = 0; slot < container.getContainerSize() && !stack.isEmpty(); slot++) {
            if (!container.canPlaceItem(slot, stack)) continue;
            var there = container.getItem(slot);
            var limit = Math.min(stack.getMaxStackSize(), container.getMaxStackSize());
            if (there.isEmpty()) {
                var moved = stack.split(limit);
                container.setItem(slot, moved);
            } else if (ItemStack.isSameItemSameTags(stack, there) && there.getCount() < limit) {
                var move = Math.min(stack.getCount(), limit - there.getCount());
                there.grow(move);
                stack.shrink(move);
                container.setChanged();
            }
        }
        return stack;
    }

    @Override
    @Deprecated
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof Container container) {
            Containers.dropContents(level, pos, container);
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return type.get().create(pos, state);
    }

    @Override
    public <U extends BlockEntity> @Nullable BlockEntityTicker<U> getTicker(Level level, BlockState state, BlockEntityType<U> type) {
        if (level.isClientSide || type != this.type.get()) return null;
        BlockEntityTicker<T> ticker = MachineBlockEntity::tick;
        @SuppressWarnings("unchecked") var cast = (BlockEntityTicker<U>) ticker;
        return cast;
    }
}
