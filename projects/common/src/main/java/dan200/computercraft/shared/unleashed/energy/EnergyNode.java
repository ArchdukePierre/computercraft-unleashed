// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.energy;

import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

public interface EnergyNode {
    EnergyBuffer energy();

    boolean acceptsEnergy(@Nullable Direction side);

    boolean providesEnergy(@Nullable Direction side);

    default long receiveEnergy(@Nullable Direction side, long amount, boolean simulate) {
        return acceptsEnergy(side) ? energy().receive(amount, simulate) : 0;
    }

    default long extractEnergy(@Nullable Direction side, long amount, boolean simulate) {
        return providesEnergy(side) ? energy().extract(amount, simulate) : 0;
    }
}
