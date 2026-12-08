// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.apis;

import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;

import java.nio.ByteBuffer;

/**
 * Copy text to the clipboard of the player using this computer.
 * <p>
 * The text goes to whoever typed on the computer last, if they did so in the last few seconds and still have its
 * screen open, so it suits a "copy" key in an editor. Players can turn this off on their side, and servers can turn
 * it off for everyone.
 * <p>
 * There is no way to read the player's clipboard: text only reaches a computer when the player pastes it (the
 * {@code paste} event).
 *
 * @cc.module clipboard
 * @cc.since 1.122.0
 */
public class ClipboardAPI implements ILuaAPI {
    /**
     * Where copied text goes.
     */
    @FunctionalInterface
    public interface Sink {
        boolean copy(ByteBuffer text) throws LuaException;
    }

    private final Sink sink;

    public ClipboardAPI(Sink sink) {
        this.sink = sink;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "clipboard" };
    }

    /**
     * Copy text to the clipboard of the player using this computer.
     * <p>
     * This only reaches the player who typed on this computer in the last few seconds, and only while they have its
     * screen open. It sends at most one copy every quarter of a second.
     *
     * @param text The text to copy.
     * @return Whether the text was sent to a player. This is {@code false} if nobody is typing on the computer, or
     * the last copy was too recent.
     * @throws LuaException If the text is too long.
     * @cc.usage Copy the current line in a custom editor.
     * <pre>{@code
     * if clipboard and clipboard.set then
     *   clipboard.set("print('Hello')")
     * end
     * }</pre>
     */
    @LuaFunction(mainThread = true)
    public final boolean set(ByteBuffer text) throws LuaException {
        return sink.copy(text);
    }
}
