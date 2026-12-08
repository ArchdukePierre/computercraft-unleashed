// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.apis;

import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.MethodResult;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class TLangAPI implements ILuaAPI {
    private static final String UNAVAILABLE = "Other languages are not available in the web emulator. Run this on a computer in the game.";

    public TLangAPI(@Nullable IAPIEnvironment environment) {
    }

    public TLangAPI() {
    }

    @Override
    public String[] getNames() {
        return new String[0];
    }

    @Override
    public @Nullable String getModuleName() {
        return "cc.internal.lang";
    }

    public final MethodResult compile(String language, ByteBuffer source, Optional<String> chunkName, Optional<Boolean> keep) throws LuaException {
        throw new LuaException(UNAVAILABLE);
    }

    public final MethodResult check(String language, ByteBuffer source) throws LuaException {
        throw new LuaException(UNAVAILABLE);
    }

    public final @Nullable String language(String path) {
        return null;
    }

    public final List<Map<String, Object>> languages() {
        return List.of();
    }
}
