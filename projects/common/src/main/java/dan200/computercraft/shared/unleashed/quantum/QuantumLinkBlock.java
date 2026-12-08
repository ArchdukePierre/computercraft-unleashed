// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.quantum;

import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.MachineBlock;
import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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

public class QuantumLinkBlock extends MachineBlock<QuantumLinkBlockEntity> {
    public static final BooleanProperty LINKED = BooleanProperty.create("linked");

    public QuantumLinkBlock(Properties properties, RegistryEntry<BlockEntityType<QuantumLinkBlockEntity>> type) {
        super(properties, type, Block.box(1, 0, 1, 15, 15, 15));
        registerDefaultState(getStateDefinition().any().setValue(LINKED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LINKED);
    }

    @Override
    @Deprecated
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof QuantumLinkBlockEntity link)) return InteractionResult.PASS;
        var held = player.getItemInHand(hand);

        if (held.is(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get()) && link.getItem(QuantumLinkBlockEntity.CRYSTAL_SLOT).isEmpty()) {
            if (!level.isClientSide) {
                link.setItem(QuantumLinkBlockEntity.CRYSTAL_SLOT, held.split(1));
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0f, 1.2f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (held.isEmpty() && player.isShiftKeyDown() && hand == InteractionHand.MAIN_HAND && !link.getItem(QuantumLinkBlockEntity.CRYSTAL_SLOT).isEmpty()) {
            if (!level.isClientSide) {
                player.setItemInHand(hand, link.removeItemNoUpdate(QuantumLinkBlockEntity.CRYSTAL_SLOT));
                link.setChanged();
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.BLOCKS, 1.0f, 1.0f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        return super.use(state, level, pos, player, hand, hit);
    }
}
