// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.server;

import dan200.computercraft.shared.computer.inventory.AbstractComputerMenu;
import dan200.computercraft.shared.computer.menu.ComputerMenu;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessages;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.inventory.AbstractContainerMenu;

public class TerminalResyncServerMessage extends ComputerServerMessage {
    public TerminalResyncServerMessage(AbstractContainerMenu menu) {
        super(menu);
    }

    public TerminalResyncServerMessage(FriendlyByteBuf buf) {
        super(buf);
    }

    @Override
    protected boolean allowedWhileWatching() {
        return true;
    }

    @Override
    protected void handle(ServerNetworkContext context, ComputerMenu container) {
        if (container instanceof AbstractComputerMenu menu) container.getComputer().resyncTerminal(menu);
    }

    @Override
    public MessageType<TerminalResyncServerMessage> type() {
        return NetworkMessages.TERMINAL_RESYNC;
    }
}
