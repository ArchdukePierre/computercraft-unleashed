// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.network.client;

import dan200.computercraft.shared.network.MessageType;
import dan200.computercraft.shared.network.NetworkMessage;
import dan200.computercraft.shared.network.NetworkMessages;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

public class AnalyzerPacketsClientMessage implements NetworkMessage<ClientNetworkContext> {
    private static final int MAX_LINES = 64;
    private static final int MAX_LINE = 256;

    private final List<String> lines;
    private final int dropped;
    private final boolean stopped;

    public AnalyzerPacketsClientMessage(List<String> lines, int dropped) {
        this(lines, dropped, false);
    }

    private AnalyzerPacketsClientMessage(List<String> lines, int dropped, boolean stopped) {
        this.lines = lines;
        this.dropped = dropped;
        this.stopped = stopped;
    }

    public static AnalyzerPacketsClientMessage stopped() {
        return new AnalyzerPacketsClientMessage(List.of(), 0, true);
    }

    public AnalyzerPacketsClientMessage(FriendlyByteBuf buf) {
        var count = buf.readVarInt();
        if (count < 0 || count > MAX_LINES) throw new DecoderException("Too many lines");
        var lines = this.lines = new ArrayList<>(count);
        for (var i = 0; i < count; i++) lines.add(buf.readUtf(MAX_LINE));
        dropped = buf.readVarInt();
        stopped = buf.readBoolean();
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(lines.size());
        for (var line : lines) buf.writeUtf(line.length() > MAX_LINE ? line.substring(0, MAX_LINE) : line, MAX_LINE);
        buf.writeVarInt(dropped);
        buf.writeBoolean(stopped);
    }

    @Override
    public void handle(ClientNetworkContext context) {
        context.handleAnalyzerPackets(lines, dropped, stopped);
    }

    @Override
    public MessageType<AnalyzerPacketsClientMessage> type() {
        return NetworkMessages.ANALYZER_PACKETS;
    }
}
