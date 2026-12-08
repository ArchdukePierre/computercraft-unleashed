// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.nextgen.analyzer;

import dan200.computercraft.api.network.Packet;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Map;

final class PacketSummary {
    private static final int MAX_TEXT = 48;
    private static final int MAX_ENTRIES = 4;

    private PacketSummary() {
    }

    static String describe(Packet packet, double distance) {
        var builder = new StringBuilder(96);
        builder.append(packet.channel()).append(" > ").append(packet.replyChannel()).append("  ");

        var payload = packet.payload();
        if (payload instanceof Map<?, ?> map && map.containsKey("nMessageID") && map.containsKey("message")) {
            builder.append("rednet");
            var protocol = map.get("sProtocol");
            if (protocol != null) builder.append(" [").append(protocol).append(']');
            builder.append(' ');
            value(builder, map.get("message"), 0);
        } else {
            value(builder, payload, 0);
        }

        if (distance >= 0 && distance < Double.MAX_VALUE / 2) {
            builder.append(String.format(Locale.ROOT, "  %.0fm", distance));
        }
        return builder.length() > 160 ? builder.substring(0, 157) + "..." : builder.toString();
    }

    private static void value(StringBuilder builder, @Nullable Object value, int depth) {
        if (value == null) {
            builder.append("nil");
        } else if (value instanceof String text) {
            builder.append('"').append(text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) + "..." : text).append('"');
        } else if (value instanceof byte[] bytes) {
            builder.append('"').append(bytes.length).append(" bytes\"");
        } else if (value instanceof Number || value instanceof Boolean) {
            builder.append(value);
        } else if (value instanceof Map<?, ?> map) {
            if (depth >= 1) {
                builder.append("{").append(map.size()).append(" entries}");
                return;
            }
            builder.append('{');
            var count = 0;
            for (var entry : map.entrySet()) {
                if (count++ >= MAX_ENTRIES) {
                    builder.append(", ...");
                    break;
                }
                if (count > 1) builder.append(", ");
                builder.append(entry.getKey()).append('=');
                value(builder, entry.getValue(), depth + 1);
            }
            builder.append('}');
        } else {
            builder.append(value.getClass().getSimpleName());
        }
    }
}
