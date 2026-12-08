// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.fusion;

import dan200.computercraft.shared.platform.RegistryEntry;
import dan200.computercraft.shared.unleashed.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public class FusionCoreBlock extends MachineBlock<FusionCoreBlockEntity> {
    public static final IntegerProperty PLASMA = IntegerProperty.create("plasma", 0, 3);

    public FusionCoreBlock(Properties properties, RegistryEntry<BlockEntityType<FusionCoreBlockEntity>> type) {
        super(properties, type, null);
        registerDefaultState(getStateDefinition().any().setValue(PLASMA, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PLASMA);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        var plasma = state.getValue(PLASMA);
        if (plasma == 0 || random.nextInt(4 - plasma + 1) != 0) return;
        double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.9;
        double y = pos.getY() + 1.02;
        double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.9;
        level.addParticle(plasma >= 3 ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK, x, y, z, 0, 0.02, 0);
    }

    @Override
    @Deprecated
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    @Deprecated
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof FusionCoreBlockEntity core ? core.comparatorSignal() : 0;
    }
}
