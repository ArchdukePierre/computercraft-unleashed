// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.server;

import dan200.computercraft.core.util.StringUtil;
import dan200.computercraft.shared.computer.menu.ComputerMenu;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessages;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.inventory.AbstractContainerMenu;

public class HomeLaunchServerMessage extends ComputerServerMessage {
    public static final int MAX_LENGTH = 256;

    public static final String EVENT = "home_launch";

    private final String command;

    public HomeLaunchServerMessage(AbstractContainerMenu menu, String command) {
        super(menu);
        if (command.length() > MAX_LENGTH) throw new IllegalArgumentException("Command is too long");
        this.command = command;
    }

    public HomeLaunchServerMessage(FriendlyByteBuf buf) {
        super(buf);
        command = buf.readUtf(MAX_LENGTH);
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        super.write(buf);
        buf.writeUtf(command, MAX_LENGTH);
    }

    @Override
    protected boolean isUserInput() {
        return true;
    }

    @Override
    protected void handle(ServerNetworkContext context, ComputerMenu container) {
        var computer = container.getComputer();
        if (!computer.isOn()) return;

        var clean = sanitise(command);
        if (clean.isBlank()) return;
        computer.queueEvent(EVENT, new Object[]{ clean });
    }

    public static String sanitise(String command) {
        var out = new StringBuilder(command.length());
        command.codePoints().limit(MAX_LENGTH).forEach(c -> {
            if (c == '\n' || c == '\r' || c == '\t') {
                out.append(' ');
            } else {
                out.append(StringUtil.isTypableChar(c) ? (char) c : '?');
            }
        });
        return out.toString();
    }

    @Override
    public MessageType<HomeLaunchServerMessage> type() {
        return NetworkMessages.HOME_LAUNCH;
    }
}
