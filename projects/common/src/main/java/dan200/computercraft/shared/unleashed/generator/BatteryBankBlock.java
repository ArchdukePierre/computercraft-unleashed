// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.generator;

import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.PowerMachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public final class BatteryBankBlock extends PowerMachineBlock<BatteryBankBlockEntity> {
    public BatteryBankBlock(Properties properties, RegistryEntry<BlockEntityType<BatteryBankBlockEntity>> type) {
        super(properties, type, null, PowerBlocks.FACING, PowerBlocks.CHARGE);
    }

    @Override
    @Deprecated
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    @Deprecated
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof BatteryBankBlockEntity bank ? bank.comparatorSignal() : 0;
    }
}
