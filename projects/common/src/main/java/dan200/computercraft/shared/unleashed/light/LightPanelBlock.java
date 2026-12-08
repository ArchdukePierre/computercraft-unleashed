// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.light;

import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.grid.GridConductor;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.shapes.Shapes;

public final class LightPanelBlock extends LampBlock implements GridConductor {
    public static final long LIMIT = 2_048;

    public LightPanelBlock(Properties properties, RegistryEntry<BlockEntityType<LampBlockEntity>> type) {
        super(properties, LampKind.LIGHT_PANEL, type, null, Shapes.block());
    }

    @Override
    public long gridLimit() {
        return LIMIT;
    }
}
