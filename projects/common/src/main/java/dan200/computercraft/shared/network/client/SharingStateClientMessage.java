// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.client;

import dan200.computercraft.shared.computer.core.ComputerSharing;
import dan200.computercraft.shared.computer.core.ServerComputer;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessage;
import dan200.computercraft.shared.network.NetworkMessages;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

public class SharingStateClientMessage implements NetworkMessage<ClientNetworkContext> {
    private static final int MAX_NAME = 32;
    private static final int MAX_OTHERS = 64;

    public record Person(UUID id, String name, boolean online) {
    }

    public record State(
        boolean open, boolean hasPassword, int viewers, List<Person> friends, List<Person> others,
        @Nullable Component message, boolean error
    ) {
    }

    private final int containerId;
    private final State state;

    public SharingStateClientMessage(int containerId, State state) {
        this.containerId = containerId;
        this.state = state;
    }

    public static SharingStateClientMessage of(ServerPlayer player, ServerComputer computer, @Nullable Component message, boolean error) {
        var server = player.server;
        var sharing = ComputerSharing.get(server);
        var id = computer.getID();
        var players = server.getPlayerList();

        var friends = new ArrayList<Person>();
        var known = new HashSet<UUID>();
        for (var friend : sharing.friends(id).entrySet()) {
            var online = players.getPlayer(friend.getKey());
            friends.add(new Person(friend.getKey(), online != null ? online.getGameProfile().getName() : friend.getValue(), online != null));
            known.add(friend.getKey());
        }

        var owner = computer.getOwner();
        var level = computer.getLevel();
        var position = computer.getPosition();
        var others = new ArrayList<ServerPlayer>();
        for (var other : players.getPlayers()) {
            if (other.getUUID().equals(owner) || other == player || known.contains(other.getUUID())) continue;
            others.add(other);
        }
        others.sort(Comparator.comparingDouble((ServerPlayer p) -> p.level() == level ? p.distanceToSqr(position.getCenter()) : Double.MAX_VALUE)
            .thenComparing(p -> p.getGameProfile().getName(), String.CASE_INSENSITIVE_ORDER));
        var otherPeople = new ArrayList<Person>();
        for (var other : others) {
            if (otherPeople.size() >= MAX_OTHERS) break;
            otherPeople.add(new Person(other.getUUID(), other.getGameProfile().getName(), true));
        }

        return new SharingStateClientMessage(player.containerMenu.containerId, new State(
            sharing.isOpen(id), sharing.hasPassword(id), sharing.viewerCount(id), friends, otherPeople, message, error
        ));
    }

    public SharingStateClientMessage(FriendlyByteBuf buf) {
        containerId = buf.readVarInt();
        var open = buf.readBoolean();
        var hasPassword = buf.readBoolean();
        var viewers = buf.readVarInt();
        var friends = buf.readCollection(ArrayList::new, SharingStateClientMessage::readPerson);
        var others = buf.readCollection(ArrayList::new, SharingStateClientMessage::readPerson);
        var message = buf.readBoolean() ? buf.readComponent() : null;
        var error = buf.readBoolean();
        state = new State(open, hasPassword, viewers, List.copyOf(friends), List.copyOf(others), message, error);
    }

    private static Person readPerson(FriendlyByteBuf buf) {
        return new Person(buf.readUUID(), buf.readUtf(MAX_NAME), buf.readBoolean());
    }

    private static void writePerson(FriendlyByteBuf buf, Person person) {
        buf.writeUUID(person.id());
        var name = person.name();
        buf.writeUtf(name.length() > MAX_NAME ? name.substring(0, MAX_NAME) : name, MAX_NAME);
        buf.writeBoolean(person.online());
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(containerId);
        buf.writeBoolean(state.open());
        buf.writeBoolean(state.hasPassword());
        buf.writeVarInt(state.viewers());
        buf.writeCollection(state.friends(), SharingStateClientMessage::writePerson);
        buf.writeCollection(state.others(), SharingStateClientMessage::writePerson);
        var message = state.message();
        buf.writeBoolean(message != null);
        if (message != null) buf.writeComponent(message);
        buf.writeBoolean(state.error());
    }

    @Override
    public void handle(ClientNetworkContext context) {
        context.handleSharingState(containerId, state);
    }

    @Override
    public MessageType<SharingStateClientMessage> type() {
        return NetworkMessages.SHARING_STATE;
    }
}
