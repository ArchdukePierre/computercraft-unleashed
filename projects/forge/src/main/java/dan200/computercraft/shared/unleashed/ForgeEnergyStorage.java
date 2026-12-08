// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed;

import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import net.minecraft.core.Direction;
import net.minecraftforge.energy.IEnergyStorage;
import org.jspecify.annotations.Nullable;

public final class ForgeEnergyStorage implements IEnergyStorage {
    private final EnergyNode node;
    private final @Nullable Direction side;

    public ForgeEnergyStorage(EnergyNode node, @Nullable Direction side) {
        this.node = node;
        this.side = side;
    }

    private static int clamp(long value) {
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, value));
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        return maxReceive <= 0 ? 0 : clamp(node.receiveEnergy(side, maxReceive, simulate));
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        return maxExtract <= 0 ? 0 : clamp(node.extractEnergy(side, maxExtract, simulate));
    }

    @Override
    public int getEnergyStored() {
        return clamp(node.energy().stored());
    }

    @Override
    public int getMaxEnergyStored() {
        return clamp(node.energy().capacity());
    }

    @Override
    public boolean canExtract() {
        return node.providesEnergy(side) && node.energy().maxExtract() > 0;
    }

    @Override
    public boolean canReceive() {
        return node.acceptsEnergy(side) && node.energy().maxReceive() > 0;
    }
}
