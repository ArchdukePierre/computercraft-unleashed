// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.nextgen.tablet;

import dan200.computercraft.shared.ModRegistry;
import dan200.computercraft.shared.computer.blocks.AbstractComputerBlockEntity;
import dan200.computercraft.shared.computer.core.ComputerOwnership;
import dan200.computercraft.shared.computer.core.ServerComputer;
import dan200.computercraft.shared.computer.core.ServerContext;
import dan200.computercraft.shared.computer.inventory.ComputerMenuWithoutInventory;
import dan200.computercraft.shared.config.Config;
import dan200.computercraft.shared.network.container.ComputerContainerData;
import dan200.computercraft.shared.platform.PlatformHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.List;

public class CodeTabletItem extends Item {
    private static final String TAG_ID = "LinkedComputer";
    private static final String TAG_LABEL = "LinkedLabel";
    private static final String TAG_POS = "LinkedPos";
    private static final String TAG_DIMENSION = "LinkedDimension";

    public CodeTabletItem(Properties properties) {
        super(properties);
    }

    public static boolean isLinked(ItemStack stack) {
        var tag = stack.getTag();
        return tag != null && tag.contains(TAG_ID);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null || !player.isSecondaryUseActive()) return InteractionResult.PASS;

        var level = context.getLevel();
        if (!(level.getBlockEntity(context.getClickedPos()) instanceof AbstractComputerBlockEntity computerEntity)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;

        if (!(player instanceof ServerPlayer serverPlayer) || !computerEntity.isUsable(player)) {
            player.displayClientMessage(Component.translatable("item.computercraft.code_tablet.no_access").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        var computer = computerEntity.createServerComputer();
        if (!ComputerOwnership.canManage(serverPlayer, computer)) {
            player.displayClientMessage(ComputerOwnership.deniedMessage().copy().withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }

        var stack = context.getItemInHand();
        var tag = stack.getOrCreateTag();
        tag.putInt(TAG_ID, computer.getID());
        var label = computer.getLabel();
        if (label != null) {
            tag.putString(TAG_LABEL, label);
        } else {
            tag.remove(TAG_LABEL);
        }
        tag.putLong(TAG_POS, context.getClickedPos().asLong());
        tag.putString(TAG_DIMENSION, level.dimension().location().toString());

        player.displayClientMessage(Component.translatable("item.computercraft.code_tablet.linked", describe(stack)), true);
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!isLinked(stack)) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("item.computercraft.code_tablet.how_to_link"), true);
            return InteractionResultHolder.pass(stack);
        }
        if (level.isClientSide || !(player instanceof ServerPlayer serverPlayer)) return InteractionResultHolder.success(stack);

        var computer = find(serverPlayer.serverLevel(), stack);
        if (computer == null) {
            player.displayClientMessage(Component.translatable("item.computercraft.code_tablet.not_found", describe(stack)).withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!inRange(serverPlayer, computer)) {
            player.displayClientMessage(Component.translatable("item.computercraft.code_tablet.out_of_range", Config.codeTabletRange).withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!ComputerOwnership.canManage(serverPlayer, computer)) {
            player.displayClientMessage(ComputerOwnership.deniedMessage().copy().withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!isUsableRemotely(serverPlayer, computer)) {
            player.displayClientMessage(Component.translatable("item.computercraft.code_tablet.no_access").withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(stack);
        }

        var id = computer.getID();
        PlatformHelper.get().openMenu(
            player, Component.translatable("item.computercraft.code_tablet.title", describe(stack)),
            (containerId, inventory, entity) -> new ComputerMenuWithoutInventory(
                ModRegistry.Menus.COMPUTER.get(), containerId, inventory,
                p -> p instanceof ServerPlayer sp && isHoldingTablet(sp, id) && inRange(sp, computer),
                computer
            ),
            new ComputerContainerData(computer, stack.copy(), player)
        );
        return InteractionResultHolder.consume(stack);
    }

    private static boolean isUsableRemotely(ServerPlayer player, ServerComputer computer) {
        if (!computer.checkUsable(player)) return false;
        var level = computer.getLevel();
        var pos = computer.getPosition();
        if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof AbstractComputerBlockEntity entity && entity.getServerComputer() == computer) {
            return entity.isUsableRemotely(player);
        }
        return true;
    }

    private static boolean isHoldingTablet(Player player, int id) {
        for (var hand : InteractionHand.values()) {
            var held = player.getItemInHand(hand);
            var tag = held.getTag();
            if (held.getItem() instanceof CodeTabletItem && tag != null && tag.contains(TAG_ID) && tag.getInt(TAG_ID) == id) return true;
        }
        return false;
    }

    private static boolean inRange(ServerPlayer player, ServerComputer computer) {
        if (player.level() != computer.getLevel()) return false;
        var range = Config.codeTabletRange;
        return range <= 0 || player.blockPosition().distSqr(computer.getPosition()) <= (double) range * range;
    }

    private static @Nullable ServerComputer find(ServerLevel level, ItemStack stack) {
        var tag = stack.getOrCreateTag();
        var id = tag.getInt(TAG_ID);
        var linkedPos = BlockPos.of(tag.getLong(TAG_POS));

        ServerComputer best = null;
        var bestDistance = Double.MAX_VALUE;
        for (var computer : ServerContext.get(level.getServer()).registry().getComputers()) {
            if (computer.getID() != id || computer.getLevel() != level) continue;
            var distance = computer.getPosition().distSqr(linkedPos);
            if (distance < bestDistance) {
                best = computer;
                bestDistance = distance;
            }
        }
        return best;
    }

    private static Component describe(ItemStack stack) {
        var tag = stack.getOrCreateTag();
        return tag.contains(TAG_LABEL)
            ? Component.literal(tag.getString(TAG_LABEL))
            : Component.translatable("gui.computercraft.tooltip.computer_id", tag.getInt(TAG_ID));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (isLinked(stack)) {
            tooltip.add(Component.translatable("item.computercraft.code_tablet.tooltip.linked", describe(stack)).withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("item.computercraft.code_tablet.how_to_link").withStyle(ChatFormatting.GRAY));
        }
    }
}
