// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.container;

import dan200.computercraft.shared.computer.core.ComputerFamily;
import dan200.computercraft.shared.computer.core.ComputerOwnership;
import dan200.computercraft.shared.computer.core.ServerComputer;
import dan200.computercraft.shared.computer.terminal.TerminalState;
import dan200.computercraft.shared.config.Config;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

public class ComputerContainerData implements ContainerData {
    private static final int MAX_LABEL = 64;

    private final ComputerFamily family;
    private final TerminalState terminal;
    private final ItemStack displayStack;
    private final int uploadMaxSize;
    private final int computerId;
    private final @Nullable String label;
    private final boolean canManage;
    private final boolean readOnly;
    private final boolean canReadFiles;
    private final boolean canShare;

    public ComputerContainerData(ServerComputer computer, ItemStack displayStack) {
        this(computer, displayStack, null);
    }

    public ComputerContainerData(ServerComputer computer, ItemStack displayStack, @Nullable Player viewer) {
        family = computer.getFamily();
        terminal = computer.getTerminalState();
        this.displayStack = displayStack;
        uploadMaxSize = Config.uploadMaxSize;
        computerId = computer.getID();
        var computerLabel = computer.getLabel();
        label = computerLabel != null && computerLabel.length() > MAX_LABEL ? computerLabel.substring(0, MAX_LABEL) : computerLabel;
        var player = viewer instanceof ServerPlayer p ? p : null;
        canManage = player != null && ComputerOwnership.canManage(player, computer);
        readOnly = player != null && !ComputerOwnership.canUse(player, computer);
        canReadFiles = player != null && ComputerOwnership.canReadFiles(player, computer);
        canShare = player != null && ComputerOwnership.canShare(player, computer);
    }

    public ComputerContainerData(FriendlyByteBuf buf) {
        family = buf.readEnum(ComputerFamily.class);
        terminal = new TerminalState(buf);
        displayStack = buf.readItem();
        uploadMaxSize = buf.readInt();
        computerId = buf.readVarInt();
        label = buf.readBoolean() ? buf.readUtf(MAX_LABEL) : null;
        canManage = buf.readBoolean();
        readOnly = buf.readBoolean();
        canReadFiles = buf.readBoolean();
        canShare = buf.readBoolean();
    }

    @Override
    public void toBytes(FriendlyByteBuf buf) {
        buf.writeEnum(family);
        terminal.write(buf);
        buf.writeItem(displayStack);
        buf.writeInt(uploadMaxSize);
        buf.writeVarInt(computerId);
        buf.writeBoolean(label != null);
        if (label != null) buf.writeUtf(label, MAX_LABEL);
        buf.writeBoolean(canManage);
        buf.writeBoolean(readOnly);
        buf.writeBoolean(canReadFiles);
        buf.writeBoolean(canShare);
    }

    public ComputerFamily family() {
        return family;
    }

    public TerminalState terminal() {
        return terminal;
    }

    /**
     * Get a stack associated with this menu. This may be displayed on the client.
     *
     * @return The stack associated with this menu.
     */
    public ItemStack displayStack() {
        return displayStack;
    }

    public int uploadMaxSize() {
        return uploadMaxSize;
    }

    public int computerId() {
        return computerId;
    }

    public @Nullable String label() {
        return label;
    }

    public boolean canManage() {
        return canManage;
    }

    public boolean readOnly() {
        return readOnly;
    }

    public boolean canReadFiles() {
        return canReadFiles;
    }

    public boolean canShare() {
        return canShare;
    }
}
