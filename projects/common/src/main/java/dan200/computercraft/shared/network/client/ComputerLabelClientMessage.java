// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.client;

import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessage;
import dan200.computercraft.shared.network.NetworkMessages;
import net.minecraft.network.FriendlyByteBuf;
import org.jspecify.annotations.Nullable;

public class ComputerLabelClientMessage implements NetworkMessage<ClientNetworkContext> {
    private static final int MAX_LENGTH = 64;

    private final int containerId;
    private final @Nullable String label;

    public ComputerLabelClientMessage(int containerId, @Nullable String label) {
        this.containerId = containerId;
        this.label = label != null && label.length() > MAX_LENGTH ? label.substring(0, MAX_LENGTH) : label;
    }

    public ComputerLabelClientMessage(FriendlyByteBuf buf) {
        containerId = buf.readVarInt();
        label = buf.readBoolean() ? buf.readUtf(MAX_LENGTH) : null;
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(containerId);
        buf.writeBoolean(label != null);
        if (label != null) buf.writeUtf(label, MAX_LENGTH);
    }

    @Override
    public void handle(ClientNetworkContext context) {
        context.handleComputerLabel(containerId, label);
    }

    @Override
    public MessageType<ComputerLabelClientMessage> type() {
        return NetworkMessages.COMPUTER_LABEL_CLIENT;
    }
}
