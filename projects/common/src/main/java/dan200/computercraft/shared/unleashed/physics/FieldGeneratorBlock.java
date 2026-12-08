// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.physics;

import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.MachineBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

public class FieldGeneratorBlock extends MachineBlock<FieldGeneratorBlockEntity> {
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    public FieldGeneratorBlock(Properties properties, RegistryEntry<BlockEntityType<FieldGeneratorBlockEntity>> type) {
        super(properties, type, Block.box(1, 0, 1, 15, 14, 15));
        registerDefaultState(getStateDefinition().any().setValue(ACTIVE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE);
    }
}
