// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.ar;

import net.minecraft.network.FriendlyByteBuf;

public record ArElement(
    Kind kind, float x, float y, float w, float h, int colour, int background, float value, float alpha, String text
) {
    public static final int MAX_TEXT = 200;

    public enum Kind {
        TEXT, RECT, LINE, BAR
    }

    public ArElement withText(String text) {
        return new ArElement(kind, x, y, w, h, colour, background, value, alpha, text);
    }

    public ArElement withValue(float value) {
        return new ArElement(kind, x, y, w, h, colour, background, value, alpha, text);
    }

    public ArElement withColour(int colour) {
        return new ArElement(kind, x, y, w, h, colour, background, value, alpha, text);
    }

    public ArElement moved(float newX, float newY) {
        if (kind == Kind.LINE) return new ArElement(kind, newX, newY, w + newX - x, h + newY - y, colour, background, value, alpha, text);
        return new ArElement(kind, newX, newY, w, h, colour, background, value, alpha, text);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeByte(kind.ordinal());
        buf.writeFloat(x);
        buf.writeFloat(y);
        buf.writeFloat(w);
        buf.writeFloat(h);
        buf.writeInt(colour);
        buf.writeInt(background);
        buf.writeFloat(value);
        buf.writeFloat(alpha);
        buf.writeUtf(text, MAX_TEXT);
    }

    public static ArElement read(FriendlyByteBuf buf) {
        var kinds = Kind.values();
        var kind = kinds[Math.floorMod(buf.readByte(), kinds.length)];
        return new ArElement(
            kind, buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
            buf.readInt(), buf.readInt(), buf.readFloat(), buf.readFloat(), buf.readUtf(MAX_TEXT)
        );
    }
}
