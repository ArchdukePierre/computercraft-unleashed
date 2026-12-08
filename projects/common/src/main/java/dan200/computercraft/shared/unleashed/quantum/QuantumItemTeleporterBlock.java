// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.quantum;

import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jspecify.annotations.Nullable;

public class QuantumItemTeleporterBlock extends MachineBlock<QuantumItemTeleporterBlockEntity> {
    public static final BooleanProperty LINKED = BooleanProperty.create("linked");

    private final RegistryEntry<BlockEntityType<QuantumItemTeleporterBlockEntity>> type;

    public QuantumItemTeleporterBlock(Properties properties, RegistryEntry<BlockEntityType<QuantumItemTeleporterBlockEntity>> type) {
        super(properties, type, null);
        this.type = type;
        registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH).setValue(LINKED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LINKED);
    }

    @Override
    @Deprecated
    public boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        var entity = level.getBlockEntity(pos);
        return entity != null && entity.triggerEvent(id, param);
    }

    @Override
    public <U extends BlockEntity> @Nullable BlockEntityTicker<U> getTicker(Level level, BlockState state, BlockEntityType<U> type) {
        if (!level.isClientSide) return super.getTicker(level, state, type);
        if (type != this.type.get()) return null;
        BlockEntityTicker<QuantumItemTeleporterBlockEntity> ticker = QuantumItemTeleporterBlockEntity::clientTick;
        @SuppressWarnings("unchecked") var cast = (BlockEntityTicker<U>) ticker;
        return cast;
    }
}
