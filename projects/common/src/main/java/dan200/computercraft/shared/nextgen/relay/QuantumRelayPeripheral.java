// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.nextgen.relay;

import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * Control a quantum relay, which bridges a wired network to wireless and ender modems in every dimension.
 *
 * @cc.module quantum_relay
 * @cc.since 1.122.0
 */
public class QuantumRelayPeripheral implements IPeripheral {
    private final QuantumRelayBlockEntity relay;

    QuantumRelayPeripheral(QuantumRelayBlockEntity relay) {
        this.relay = relay;
    }

    @Override
    public String getType() {
        return "quantum_relay";
    }

    /**
     * Whether this relay is forwarding packets.
     *
     * @return Whether the relay is on.
     */
    @LuaFunction
    public final boolean isEnabled() {
        return relay.isEnabled();
    }

    /**
     * Turn the relay on or off.
     *
     * @param enabled Whether to forward packets.
     */
    @LuaFunction
    public final void setEnabled(boolean enabled) {
        relay.setEnabled(enabled);
    }

    /**
     * Get packet counts since the relay was loaded.
     *
     * @return A table with {@code toWireless} (packets sent from the wired network into wireless space),
     * {@code toWired} (packets brought onto the wired network) and {@code dropped} (packets lost because too many were
     * waiting to be sent).
     */
    @LuaFunction
    public final Map<String, Object> getStats() {
        return Map.of(
            "toWireless", relay.getRelayedToWireless(), "toWired", relay.getRelayedToWired(),
            "dropped", relay.getDropped(), "enabled", relay.isEnabled()
        );
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return other instanceof QuantumRelayPeripheral o && o.relay == relay;
    }

    @Override
    public Object getTarget() {
        return relay;
    }
}
