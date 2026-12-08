// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.server;

import dan200.computercraft.shared.computer.core.ComputerOwnership;
import dan200.computercraft.shared.computer.core.ComputerSharing;
import dan200.computercraft.shared.computer.menu.ComputerMenu;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessages;
import dan200.computercraft.shared.network.client.SharingStateClientMessage;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

public class SharingUpdateServerMessage extends ComputerServerMessage {
    private static final int MAX_VALUE = 64;

    public enum Action {
        GET,
        SET_OPEN,
        SET_PASSWORD,
        ADD_FRIEND,
        REMOVE_FRIEND,
    }

    private final Action action;
    private final String value;

    public SharingUpdateServerMessage(AbstractContainerMenu menu, Action action, String value) {
        super(menu);
        if (value.length() > MAX_VALUE) throw new IllegalArgumentException("Value is too long");
        this.action = action;
        this.value = value;
    }

    public SharingUpdateServerMessage(FriendlyByteBuf buf) {
        super(buf);
        action = buf.readEnum(Action.class);
        value = buf.readUtf(MAX_VALUE);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        super.write(buf);
        buf.writeEnum(action);
        buf.writeUtf(value, MAX_VALUE);
    }

    @Override
    protected void handle(ServerNetworkContext context, ComputerMenu container) {
        var player = context.getSender();
        var computer = container.getComputer();
        if (!ComputerOwnership.canShare(player, computer)) return;

        var sharing = ComputerSharing.get(player.server);
        var id = computer.getID();
        Component message = null;
        var error = false;
        switch (action) {
            case GET -> {
            }
            case SET_OPEN -> sharing.setOpen(id, Boolean.parseBoolean(value));
            case SET_PASSWORD -> {
                if (value.length() > ComputerSharing.MAX_PASSWORD) {
                    message = Component.translatable("gui.computercraft.sharing.password.too_long", ComputerSharing.MAX_PASSWORD);
                    error = true;
                } else {
                    sharing.setPassword(id, value);
                    message = Component.translatable(value.isEmpty() ? "gui.computercraft.sharing.password.removed" : "gui.computercraft.sharing.password.set");
                }
            }
            case ADD_FRIEND -> {
                var uuid = parse(value);
                var friend = uuid == null ? null : player.server.getPlayerList().getPlayer(uuid);
                if (friend == null) {
                    message = Component.translatable("gui.computercraft.sharing.friend.gone");
                    error = true;
                } else if (friend.getUUID().equals(computer.getOwner())) {
                    message = Component.translatable("gui.computercraft.sharing.friend.owner");
                    error = true;
                } else if (!sharing.addFriend(id, friend.getUUID(), friend.getGameProfile().getName())) {
                    message = Component.translatable("gui.computercraft.sharing.friend.full", ComputerSharing.MAX_FRIENDS);
                    error = true;
                } else {
                    message = Component.translatable("gui.computercraft.sharing.friend.added", friend.getGameProfile().getName());
                }
            }
            case REMOVE_FRIEND -> {
                var uuid = parse(value);
                if (uuid != null) sharing.removeFriend(id, uuid);
            }
        }
        ServerNetworking.sendToPlayer(SharingStateClientMessage.of(player, computer, message, error), player);
    }

    private static @Nullable UUID parse(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Override
    public MessageType<SharingUpdateServerMessage> type() {
        return NetworkMessages.SHARING_UPDATE;
    }
}
