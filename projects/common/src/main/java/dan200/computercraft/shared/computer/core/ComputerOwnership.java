// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.computer.core;

import dan200.computercraft.shared.config.Config;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

public final class ComputerOwnership {
    private ComputerOwnership() {
    }

    public enum Mode {
        OWNER,

        OPERATORS,

        EVERYONE,
    }

    public static boolean canManage(ServerPlayer player, ServerComputer computer) {
        return canManage(player, computer.getOwner(), computer.getID());
    }

    public static boolean canManage(ServerPlayer player, @Nullable UUID owner) {
        return canManage(player, owner, -1);
    }

    public static boolean canManage(ServerPlayer player, @Nullable UUID owner, int computerId) {
        return switch (Config.fileAccess) {
            case EVERYONE -> true;
            case OPERATORS -> isOperator(player);
            case OWNER -> isOperator(player) || player.getUUID().equals(owner) || isFriend(player, computerId);
        };
    }

    public static boolean canUse(ServerPlayer player, ServerComputer computer) {
        var owner = computer.getOwner();
        if (owner == null || owner.equals(player.getUUID()) || isOperator(player)) return true;
        var server = player.getServer();
        if (server == null) return true;
        var sharing = ComputerSharing.get(server);
        return sharing.isOpen(computer.getID()) || sharing.isFriend(computer.getID(), player.getUUID());
    }

    public static boolean canView(ServerPlayer player, ServerComputer computer) {
        return canUse(player, computer) || isViewer(player, computer);
    }

    public static boolean canReadFiles(ServerPlayer player, ServerComputer computer) {
        if (canManage(player, computer)) return true;
        return Config.fileAccess != Mode.OPERATORS && isViewer(player, computer);
    }

    public static boolean canShare(ServerPlayer player, ServerComputer computer) {
        return isOperator(player) || player.getUUID().equals(computer.getOwner());
    }

    private static boolean isFriend(ServerPlayer player, int computerId) {
        var server = player.getServer();
        return computerId >= 0 && server != null && ComputerSharing.get(server).isFriend(computerId, player.getUUID());
    }

    private static boolean isViewer(ServerPlayer player, ServerComputer computer) {
        var server = player.getServer();
        return server != null && ComputerSharing.get(server).isViewer(computer.getID(), player.getUUID());
    }

    public static Component deniedMessage() {
        return Component.translatable(Config.fileAccess == Mode.OPERATORS
            ? "gui.computercraft.ownership.operators_only"
            : "gui.computercraft.ownership.not_owner");
    }

    public static Component watchingMessage() {
        return Component.translatable("gui.computercraft.sharing.watching");
    }

    private static boolean isOperator(ServerPlayer player) {
        var server = player.getServer();
        return player.hasPermissions(2) || (server != null && server.isSingleplayerOwner(player.getGameProfile()));
    }
}
