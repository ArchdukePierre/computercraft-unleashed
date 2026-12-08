// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.client;

import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessage;
import dan200.computercraft.shared.network.NetworkMessages;
import net.minecraft.network.FriendlyByteBuf;

public class ClipboardClientMessage implements NetworkMessage<ClientNetworkContext> {
    public static final int MAX_LENGTH = 300_000;

    private final int containerId;
    private final String text;

    public ClipboardClientMessage(int containerId, String text) {
        if (text.length() > MAX_LENGTH) throw new IllegalArgumentException("Text is too long");
        this.containerId = containerId;
        this.text = text;
    }

    public ClipboardClientMessage(FriendlyByteBuf buf) {
        containerId = buf.readVarInt();
        text = buf.readUtf(MAX_LENGTH);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(containerId);
        buf.writeUtf(text, MAX_LENGTH);
    }

    @Override
    public void handle(ClientNetworkContext context) {
        context.handleClipboard(containerId, text);
    }

    @Override
    public MessageType<ClipboardClientMessage> type() {
        return NetworkMessages.CLIPBOARD;
    }
}
