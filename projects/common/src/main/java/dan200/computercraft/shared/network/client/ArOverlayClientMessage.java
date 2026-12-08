// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.client;

import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessage;
import dan200.computercraft.shared.network.NetworkMessages;
import dan200.computercraft.shared.unleashed.ar.ArControllerBlockEntity;
import dan200.computercraft.shared.unleashed.ar.ArElement;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ArOverlayClientMessage implements NetworkMessage<ClientNetworkContext> {
    private final UUID controller;
    private final boolean visible;
    private final List<ArElement> elements;

    public ArOverlayClientMessage(UUID controller, boolean visible, List<ArElement> elements) {
        this.controller = controller;
        this.visible = visible;
        this.elements = elements;
    }

    public ArOverlayClientMessage(FriendlyByteBuf buf) {
        controller = buf.readUUID();
        visible = buf.readBoolean();
        var count = buf.readVarInt();
        if (count < 0 || count > ArControllerBlockEntity.MAX_ELEMENTS) throw new DecoderException("Too many AR elements");
        var list = new ArrayList<ArElement>(count);
        for (var i = 0; i < count; i++) list.add(ArElement.read(buf));
        elements = list;
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(controller);
        buf.writeBoolean(visible);
        buf.writeVarInt(elements.size());
        for (var element : elements) element.write(buf);
    }

    @Override
    public void handle(ClientNetworkContext context) {
        context.handleArOverlay(controller, visible, elements);
    }

    @Override
    public MessageType<ArOverlayClientMessage> type() {
        return NetworkMessages.AR_OVERLAY;
    }
}
