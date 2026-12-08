// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.server;

import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessage;
import dan200.computercraft.shared.network.NetworkMessages;
import dan200.computercraft.shared.peripheral.monitor.MonitorWatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

public class MonitorResyncServerMessage implements NetworkMessage<ServerNetworkContext> {
    private final BlockPos pos;

    public MonitorResyncServerMessage(BlockPos pos) {
        this.pos = pos;
    }

    public MonitorResyncServerMessage(FriendlyByteBuf buf) {
        pos = buf.readBlockPos();
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
    }

    @Override
    public void handle(ServerNetworkContext context) {
        MonitorWatcher.requestResync(context.getSender(), pos);
    }

    @Override
    public MessageType<MonitorResyncServerMessage> type() {
        return NetworkMessages.MONITOR_RESYNC;
    }
}
