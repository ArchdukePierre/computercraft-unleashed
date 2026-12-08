// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.server;

import dan200.computercraft.core.util.StringUtil;
import dan200.computercraft.shared.computer.core.ComputerOwnership;
import dan200.computercraft.shared.computer.menu.ComputerMenu;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessages;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;

public class ComputerLabelServerMessage extends ComputerServerMessage {
    private static final int MAX_LENGTH = 64;

    private final @Nullable String label;

    public ComputerLabelServerMessage(AbstractContainerMenu menu, @Nullable String label) {
        super(menu);
        if (label != null && label.length() > MAX_LENGTH) throw new IllegalArgumentException("Label is too long");
        this.label = label;
    }

    public ComputerLabelServerMessage(FriendlyByteBuf buf) {
        super(buf);
        label = buf.readBoolean() ? buf.readUtf(MAX_LENGTH) : null;
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        super.write(buf);
        buf.writeBoolean(label != null);
        if (label != null) buf.writeUtf(label, MAX_LENGTH);
    }

    @Override
    protected void handle(ServerNetworkContext context, ComputerMenu container) {
        var computer = container.getComputer();
        if (!ComputerOwnership.canManage(context.getSender(), computer)) return;

        var clean = label == null ? "" : label.strip();
        computer.setLabel(clean.isEmpty() ? null : StringUtil.normaliseLabel(clean));
    }

    @Override
    public MessageType<ComputerLabelServerMessage> type() {
        return NetworkMessages.COMPUTER_LABEL;
    }
}
