// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.grid;

import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

public interface GridLamp {
    int gridDemand();

    void setGridPowered(boolean powered);

    @Nullable
    BlockPos mountPos();
}
