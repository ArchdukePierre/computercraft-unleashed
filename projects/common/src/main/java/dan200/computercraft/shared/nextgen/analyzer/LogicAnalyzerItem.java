// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.nextgen.analyzer;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.peripheral.IDynamicPeripheral;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.impl.network.wired.WiredNetworkInfo;
import dan200.computercraft.shared.command.text.ChatHelpers;
import dan200.computercraft.shared.computer.core.ServerContext;
import dan200.computercraft.shared.config.Config;
import dan200.computercraft.shared.nextgen.fiber.FiberCableBlockEntity;
import dan200.computercraft.shared.peripheral.modem.wireless.WirelessModemBlockEntity;
import dan200.computercraft.shared.platform.PlatformHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

public class LogicAnalyzerItem extends Item {
    private static final int MAX_LISTED = 40;

    public LogicAnalyzerItem(Properties properties) {
        super(properties);
    }

    static boolean isHolding(Player player) {
        for (var hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).getItem() instanceof LogicAnalyzerItem) return true;
        }
        return false;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(context.getPlayer() instanceof ServerPlayer player) || !(level instanceof ServerLevel serverLevel)) return InteractionResult.PASS;

        var pos = context.getClickedPos();
        if (player.isSecondaryUseActive()) {
            toggleMonitor(player, serverLevel, pos);
        } else {
            inspect(player, serverLevel, pos, context.getClickedFace());
        }
        return InteractionResult.CONSUME;
    }

    private static void inspect(ServerPlayer player, ServerLevel level, BlockPos pos, Direction face) {
        var found = false;

        var peripheral = PlatformHelper.get().getPeripheral(level, pos, face);
        if (peripheral == null) {
            for (var side : Direction.values()) {
                if ((peripheral = PlatformHelper.get().getPeripheral(level, pos, side)) != null) break;
            }
        }
        if (peripheral != null) {
            found = true;
            describePeripheral(player, level, peripheral);
        }

        var element = wiredElementAt(level, pos);
        if (element != null) {
            found = true;
            var snapshot = WiredNetworkInfo.of(element.getNode());
            player.sendSystemMessage(header(Component.translatable("item.computercraft.logic_analyzer.network", snapshot.nodes(), snapshot.peripherals().size())));
            var shown = 0;
            for (var entry : snapshot.peripherals().entrySet()) {
                if (shown++ >= MAX_LISTED) {
                    player.sendSystemMessage(Component.literal("  ...").withStyle(ChatFormatting.GRAY));
                    break;
                }
                player.sendSystemMessage(Component.literal("  ").append(ChatHelpers.copy(entry.getKey())).append(Component.literal("  " + entry.getValue()).withStyle(ChatFormatting.GRAY)));
            }
        }

        if (level.getBlockEntity(pos) instanceof FiberCableBlockEntity cable) {
            found = true;
            player.sendSystemMessage(header(Component.translatable(
                "item.computercraft.logic_analyzer.traffic", String.format(Locale.ROOT, "%.1f", cable.getPacketsPerSecond()), cable.getPacketCount()
            )));
        }

        if (!found) player.displayClientMessage(Component.translatable("item.computercraft.logic_analyzer.nothing"), true);
    }

    private static void describePeripheral(ServerPlayer player, ServerLevel level, IPeripheral peripheral) {
        var types = new TreeSet<>(peripheral.getAdditionalTypes());
        var title = Component.literal(peripheral.getType());
        if (!types.isEmpty()) title.append(Component.literal(" (" + String.join(", ", types) + ")").withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(header(Component.translatable("item.computercraft.logic_analyzer.peripheral", title)));

        var methods = new TreeSet<>(ServerContext.get(level.getServer()).peripheralMethods().getSelfMethods(peripheral).keySet());
        if (peripheral instanceof IDynamicPeripheral dynamic) methods.addAll(List.of(dynamic.getMethodNames()));

        var line = Component.literal("  ");
        var count = 0;
        for (var method : methods) {
            if (count > 0) line.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
            line.append(ChatHelpers.copy(method));
            count++;
        }
        if (count == 0) line.append(Component.translatable("item.computercraft.logic_analyzer.no_methods").withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(line);
    }

    private static void toggleMonitor(ServerPlayer player, ServerLevel level, BlockPos pos) {
        var centre = Vec3.atCenterOf(pos);

        var element = wiredElementAt(level, pos);
        if (element != null) {
            var on = PacketTaps.toggle(player, element.getNode(), level, centre, Double.MAX_VALUE);
            player.displayClientMessage(Component.translatable(on ? "item.computercraft.logic_analyzer.watching_wired" : "item.computercraft.logic_analyzer.stopped"), true);
            return;
        }

        if (level.getBlockEntity(pos) instanceof WirelessModemBlockEntity) {
            var on = PacketTaps.toggle(player, ComputerCraftAPI.getWirelessNetwork(level.getServer()), level, centre, Config.modemRange);
            player.displayClientMessage(Component.translatable(on ? "item.computercraft.logic_analyzer.watching_wireless" : "item.computercraft.logic_analyzer.stopped"), true);
            return;
        }

        player.displayClientMessage(Component.translatable("item.computercraft.logic_analyzer.no_network"), true);
    }

    private static dan200.computercraft.api.network.wired.@Nullable WiredElement wiredElementAt(Level level, BlockPos pos) {
        for (var side : Direction.values()) {
            var element = PlatformHelper.get().getWiredElement(level, pos, side);
            if (element != null) return element;
        }
        return null;
    }

    private static MutableComponent header(Component text) {
        return Component.literal("").append(Component.literal("[Analyzer] ").withStyle(ChatFormatting.AQUA)).append(text);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.computercraft.logic_analyzer.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
