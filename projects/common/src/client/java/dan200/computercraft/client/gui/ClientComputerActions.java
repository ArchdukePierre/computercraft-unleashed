// SPDX-FileCopyrightText: 2025 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui;

import dan200.computercraft.client.network.ClientNetworking;
import dan200.computercraft.shared.computer.inventory.AbstractComputerMenu;
import dan200.computercraft.shared.network.server.ComputerActionServerMessage;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * Actions that can be applied to a computer.
 *
 * @see ComputerActionServerMessage
 */
public final class ClientComputerActions {
    private final AbstractContainerMenu menu;
    private final Runnable refused;

    public ClientComputerActions(AbstractContainerMenu menu) {
        this(menu, () -> {
        });
    }

    public ClientComputerActions(AbstractContainerMenu menu, Runnable refused) {
        this.menu = menu;
        this.refused = refused;
    }

    private boolean watching() {
        if (!(menu instanceof AbstractComputerMenu computer) || !computer.isReadOnly()) return false;
        refused.run();
        return true;
    }

    public void terminate() {
        if (watching()) return;
        ClientNetworking.sendToServer(new ComputerActionServerMessage(menu, ComputerActionServerMessage.Action.TERMINATE));
    }

    public void turnOn() {
        if (watching()) return;
        ClientNetworking.sendToServer(new ComputerActionServerMessage(menu, ComputerActionServerMessage.Action.TURN_ON));
    }

    public void shutdown() {
        if (watching()) return;
        ClientNetworking.sendToServer(new ComputerActionServerMessage(menu, ComputerActionServerMessage.Action.SHUTDOWN));
    }

    public void reboot() {
        if (watching()) return;
        ClientNetworking.sendToServer(new ComputerActionServerMessage(menu, ComputerActionServerMessage.Action.REBOOT));
    }
}
