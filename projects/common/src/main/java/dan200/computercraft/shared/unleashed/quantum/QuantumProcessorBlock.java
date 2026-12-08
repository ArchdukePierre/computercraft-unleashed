// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.quantum;

import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.MachineBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public class QuantumProcessorBlock extends MachineBlock<QuantumProcessorBlockEntity> {
    public static final BooleanProperty ON = BooleanProperty.create("on");

    public QuantumProcessorBlock(Properties properties, RegistryEntry<BlockEntityType<QuantumProcessorBlockEntity>> type) {
        super(properties, type, null);
        registerDefaultState(getStateDefinition().any().setValue(ON, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ON);
    }
}
