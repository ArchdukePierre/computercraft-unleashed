// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed;

import dan200.computercraft.api.lua.LuaException;
import net.minecraft.core.Direction;

import java.util.Locale;

public final class UnleashedSides {
    private UnleashedSides() {
    }

    public static Direction parse(String name, Direction facing) throws LuaException {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "north" -> Direction.NORTH;
            case "south" -> Direction.SOUTH;
            case "east" -> Direction.EAST;
            case "west" -> Direction.WEST;
            case "up", "top" -> Direction.UP;
            case "down", "bottom" -> Direction.DOWN;
            case "front" -> facing;
            case "back" -> facing.getOpposite();
            case "left" -> facing.getCounterClockWise();
            case "right" -> facing.getClockWise();
            default -> throw new LuaException("Unknown side '" + name + "'");
        };
    }
}
