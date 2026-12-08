// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui;

import dan200.computercraft.client.gui.transfer.ClientTransfers;
import dan200.computercraft.client.network.ClientNetworking;
import dan200.computercraft.core.input.ComputerInput;
import dan200.computercraft.core.util.StringUtil;
import dan200.computercraft.shared.computer.inventory.AbstractComputerMenu;
import dan200.computercraft.shared.computer.menu.ComputerMenu;
import dan200.computercraft.shared.network.server.KeyEventServerMessage;
import dan200.computercraft.shared.network.server.MouseEventServerMessage;
import dan200.computercraft.shared.network.server.PasteEventComputerMessage;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;

/**
 * An {@link ComputerInput} for use on the client.
 * <p>
 * This queues events on the player's open {@link ComputerMenu}.
 */
public final class ClientComputerInput implements ComputerInput {
    private final AbstractContainerMenu menu;
    private final @Nullable ClientTransfers transfers;

    public ClientComputerInput(AbstractContainerMenu menu, @Nullable ClientTransfers transfers) {
        this.menu = menu;
        this.transfers = transfers;
    }

    public ClientComputerInput(AbstractContainerMenu menu) {
        this(menu, null);
    }

    private boolean watching() {
        return menu instanceof AbstractComputerMenu computer && computer.isReadOnly();
    }

    @Override
    public void keyDown(int key, boolean repeat) {
        if (watching()) return;
        ClientNetworking.sendToServer(new KeyEventServerMessage(menu, repeat ? KeyEventServerMessage.Action.REPEAT : KeyEventServerMessage.Action.DOWN, key));
    }

    @Override
    public void keyUp(int key) {
        if (watching()) return;
        ClientNetworking.sendToServer(new KeyEventServerMessage(menu, KeyEventServerMessage.Action.UP, key));
    }

    @Override
    public void charTyped(byte chr) {
        if (watching()) return;
        ClientNetworking.sendToServer(new KeyEventServerMessage(menu, KeyEventServerMessage.Action.CHAR, chr));
    }

    @Override
    public void paste(ByteBuffer contents) {
        if (watching()) return;
        if (contents.remaining() <= StringUtil.MAX_PASTE_LENGTH) {
            ClientNetworking.sendToServer(new PasteEventComputerMessage(menu, contents));
        } else if (transfers != null) {
            transfers.startPaste(contents);
        } else {
            ClientNetworking.sendToServer(new PasteEventComputerMessage(menu, contents.duplicate().limit(contents.position() + StringUtil.MAX_PASTE_LENGTH).slice()));
        }
    }

    @Override
    public void mouseClick(int button, int x, int y) {
        if (watching()) return;
        ClientNetworking.sendToServer(new MouseEventServerMessage(menu, MouseEventServerMessage.Action.CLICK, button, x, y));
    }

    @Override
    public void mouseUp(int button, int x, int y) {
        if (watching()) return;
        ClientNetworking.sendToServer(new MouseEventServerMessage(menu, MouseEventServerMessage.Action.UP, button, x, y));
    }

    @Override
    public void mouseDrag(int button, int x, int y) {
        if (watching()) return;
        ClientNetworking.sendToServer(new MouseEventServerMessage(menu, MouseEventServerMessage.Action.DRAG, button, x, y));
    }

    @Override
    public void mouseScroll(int direction, int x, int y) {
        if (watching()) return;
        ClientNetworking.sendToServer(new MouseEventServerMessage(menu, MouseEventServerMessage.Action.SCROLL, direction, x, y));
    }
}
