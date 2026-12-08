// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.client;

import dan200.computercraft.shared.computer.terminal.TerminalState;
import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessage;
import dan200.computercraft.shared.network.NetworkMessages;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import org.jspecify.annotations.Nullable;

public class HoloprojectorClientMessage implements NetworkMessage<ClientNetworkContext> {
    private final BlockPos pos;
    private final @Nullable TerminalState state;
    private final float scale;
    private final float opacity;

    public HoloprojectorClientMessage(BlockPos pos, @Nullable TerminalState state, float scale, float opacity) {
        this.pos = pos;
        this.state = state;
        this.scale = scale;
        this.opacity = opacity;
    }

    public HoloprojectorClientMessage(FriendlyByteBuf buf) {
        pos = buf.readBlockPos();
        state = buf.readNullable(TerminalState::new);
        scale = buf.readFloat();
        opacity = buf.readFloat();
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeNullable(state, (b, s) -> s.write(b));
        buf.writeFloat(scale);
        buf.writeFloat(opacity);
    }

    @Override
    public void handle(ClientNetworkContext context) {
        context.handleHoloprojector(pos, state, scale, opacity);
    }

    @Override
    public MessageType<HoloprojectorClientMessage> type() {
        return NetworkMessages.HOLOPROJECTOR;
    }
}
