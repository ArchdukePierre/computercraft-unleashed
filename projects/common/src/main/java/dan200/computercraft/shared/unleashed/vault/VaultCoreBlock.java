// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.vault;

import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.MachineBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

public class VaultCoreBlock extends MachineBlock<VaultCoreBlockEntity> {
    public static final BooleanProperty ON = BooleanProperty.create("on");

    public VaultCoreBlock(Properties properties, RegistryEntry<BlockEntityType<VaultCoreBlockEntity>> type) {
        super(properties, type, null);
        registerDefaultState(getStateDefinition().any().setValue(ON, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ON);
    }

    @Override
    @Deprecated
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        var held = player.getItemInHand(hand);
        if (held.getItem() instanceof VaultLinkItem) {
            if (level.isClientSide) return InteractionResult.SUCCESS;
            if (!(level.getBlockEntity(pos) instanceof VaultCoreBlockEntity core) || !(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.CONSUME;
            }
            if (!core.allows(serverPlayer)) {
                player.displayClientMessage(Component.translatable("gui.computercraft.unleashed.vault.not_yours").withStyle(ChatFormatting.RED), true);
                return InteractionResult.CONSUME;
            }
            VaultLinkItem.setLink(held, core);
            player.displayClientMessage(Component.translatable("gui.computercraft.unleashed.vault.linked").withStyle(ChatFormatting.GOLD), true);
            return InteractionResult.CONSUME;
        }
        return super.use(state, level, pos, player, hand, hit);
    }
}
