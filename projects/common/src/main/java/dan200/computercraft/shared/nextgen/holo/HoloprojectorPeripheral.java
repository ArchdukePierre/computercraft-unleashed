// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.nextgen.holo;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.core.apis.TermMethods;
import dan200.computercraft.core.terminal.Terminal;
import org.jspecify.annotations.Nullable;

/**
 * A holoprojector draws a terminal as a floating screen above the block. It has every function a monitor has (it can
 * be used with {@code term.redirect}), plus controls for its size and look.
 *
 * @cc.module holoprojector
 * @cc.since 1.122.0
 */
public class HoloprojectorPeripheral extends TermMethods implements IPeripheral {
    private final HoloprojectorBlockEntity projector;

    HoloprojectorPeripheral(HoloprojectorBlockEntity projector) {
        this.projector = projector;
    }

    @Override
    public String getType() {
        return "holoprojector";
    }

    @Override
    public Terminal getTerminal() {
        return projector.getTerminal();
    }

    /**
     * Change the size of the projected screen, in characters.
     *
     * @param width  The width, between 1 and 82.
     * @param height The height, between 1 and 40.
     * @throws LuaException If the size is out of range.
     */
    @LuaFunction
    public final void setSize(int width, int height) throws LuaException {
        if (width < 1 || height < 1 || width > HoloprojectorBlockEntity.MAX_WIDTH || height > HoloprojectorBlockEntity.MAX_HEIGHT) {
            throw new LuaException("Size must be between 1x1 and " + HoloprojectorBlockEntity.MAX_WIDTH + "x" + HoloprojectorBlockEntity.MAX_HEIGHT);
        }
        projector.setSize(width, height);
    }

    /**
     * Set how large the projection is drawn. 1 is the default: one character is about a tenth of a block wide.
     *
     * @param scale The scale, between 0.25 and 4.
     */
    @LuaFunction
    public final void setScale(double scale) {
        projector.setScale((float) scale);
    }

    /**
     * Get the scale the projection is drawn at.
     *
     * @return The scale.
     */
    @LuaFunction
    public final double getScale() {
        return projector.getScale();
    }

    /**
     * Set how solid the projection looks.
     *
     * @param opacity From 0.1 (faint) to 1 (solid).
     */
    @LuaFunction
    public final void setOpacity(double opacity) {
        projector.setOpacity((float) opacity);
    }

    /**
     * Get how solid the projection looks.
     *
     * @return The opacity, from 0.1 to 1.
     */
    @LuaFunction
    public final double getOpacity() {
        return projector.getOpacity();
    }

    @Override
    public void attach(IComputerAccess computer) {
        projector.attach(computer);
    }

    @Override
    public void detach(IComputerAccess computer) {
        projector.detach(computer);
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return other instanceof HoloprojectorPeripheral o && o.projector == projector;
    }

    @Override
    public Object getTarget() {
        return projector;
    }
}
