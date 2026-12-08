// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.vault;

import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.pocket.AbstractPocketUpgrade;
import dan200.computercraft.api.pocket.IPocketAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import org.jspecify.annotations.Nullable;

public class PocketVaultLink extends AbstractPocketUpgrade.StackAware {
    private static final int LIGHT = 0x2BB5A5;

    public PocketVaultLink(ResourceLocation id, Ingredient item) {
        super(id, "upgrade.computercraft.vault_link.adjective", item);
    }

    @Override
    public @Nullable IPeripheral createPeripheral(IPocketAccess access) {
        return new PocketVaultLinkPeripheral(access);
    }

    @Override
    public void update(IPocketAccess access, @Nullable IPeripheral peripheral) {
        var handle = access.getUpgradeHandle();
        access.setLight(handle != null && VaultLinkItem.getLink(handle.getItem()) != null ? LIGHT : -1);
    }
}
