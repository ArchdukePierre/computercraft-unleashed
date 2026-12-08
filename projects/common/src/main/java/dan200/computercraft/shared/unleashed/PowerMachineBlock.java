// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed;

import dan200.computercraft.shared.platform.RegistryEntry;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public class PowerMachineBlock<T extends MachineBlockEntity> extends MachineBlock<T> {
    private static final ThreadLocal<Property<?>[]> PENDING = new ThreadLocal<>();

    public PowerMachineBlock(Properties properties, RegistryEntry<BlockEntityType<T>> type, @Nullable VoxelShape shape, Property<?>... extra) {
        super(stash(properties, extra), type, shape);
        PENDING.remove();
        var state = stateDefinition.any();
        for (var property : extra) state = withDefault(state, property);
        registerDefaultState(state);
    }

    private static Properties stash(Properties properties, Property<?>[] extra) {
        PENDING.set(extra);
        return properties;
    }

    private static BlockState withDefault(BlockState state, Property<?> property) {
        if (property instanceof BooleanProperty bool) return state.setValue(bool, false);
        if (property instanceof DirectionProperty direction && direction.getPossibleValues().contains(Direction.NORTH)) {
            return state.setValue(direction, Direction.NORTH);
        }
        if (property instanceof IntegerProperty integer) {
            var lowest = integer.getPossibleValues().stream().min(Integer::compare).orElse(0);
            return state.setValue(integer, lowest);
        }
        return state;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        var extra = PENDING.get();
        if (extra != null) builder.add(extra);
    }
}
