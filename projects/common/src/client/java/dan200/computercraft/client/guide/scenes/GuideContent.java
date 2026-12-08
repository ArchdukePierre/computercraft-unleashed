// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide.scenes;

import dan200.computercraft.client.guide.GuideScene;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class GuideContent {
    private GuideContent() {
    }

    public record Category(Component title, List<Item> items) {
    }

    public static void register(Consumer<GuideScene> out) {
        ComputerScenes.register(out);
        NetworkScenes.register(out);
        VaultScenes.register(out);
        PowerScenes.register(out);
        NuclearScenes.register(out);
        FactoryScenes.register(out);
        LightScenes.register(out);
        QuantumScenes.register(out);
        MaterialScenes.register(out);
    }

    public static List<Category> categories() {
        return List.of(
            category("computers", "Computers", ComputerScenes.ITEMS),
            category("networks", "Networks", NetworkScenes.ITEMS),
            category("storage", "Storage", VaultScenes.ITEMS),
            category("power", "Power grid", PowerScenes.GRID_ITEMS),
            category("generators", "Generators", PowerScenes.GENERATOR_ITEMS),
            category("nuclear", "Nuclear and fusion", NuclearScenes.ITEMS),
            category("factories", "Factories", FactoryScenes.ITEMS),
            category("lights", "Lights", LightScenes.ITEMS),
            category("physics", "Quantum and physics", QuantumScenes.ITEMS),
            category("materials", "Ores and materials", MaterialScenes.ITEMS)
        );
    }

    private static Category category(String id, String english, List<Supplier<? extends ItemLike>> items) {
        var out = new ArrayList<Item>();
        for (var item : items) out.add(item.get().asItem());
        return new Category(Component.translatableWithFallback("gui.computercraft.guide.category." + id, english), out);
    }

    static BlockState facing(Block block, Direction facing) {
        var state = block.defaultBlockState();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && facing.getAxis().isHorizontal()) {
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        if (state.hasProperty(BlockStateProperties.FACING)) return state.setValue(BlockStateProperties.FACING, facing);
        return state;
    }

    static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, T value) {
        return state.hasProperty(property) ? state.setValue(property, value) : state;
    }

    private static final List<BooleanProperty> SIDES = List.of(
        BlockStateProperties.NORTH, BlockStateProperties.EAST, BlockStateProperties.SOUTH, BlockStateProperties.WEST,
        BlockStateProperties.UP, BlockStateProperties.DOWN
    );
    private static final List<Direction> SIDE_DIRECTIONS = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP, Direction.DOWN);

    static BlockState connect(BlockState state, BlockPos pos, Collection<BlockPos> network) {
        for (var i = 0; i < SIDES.size(); i++) {
            if (state.hasProperty(SIDES.get(i))) state = state.setValue(SIDES.get(i), network.contains(pos.relative(SIDE_DIRECTIONS.get(i))));
        }
        return state;
    }

    static void cable(GuideScene.Builder scene, Block block, List<BlockPos> run, BlockPos... also) {
        var network = new HashSet<BlockPos>(run);
        network.addAll(List.of(also));
        var states = new ArrayList<BlockState>();
        for (var pos : run) states.add(connect(block.defaultBlockState(), pos, network));
        scene.placeEach(run, states);
    }

    static Set<BlockPos> without(Collection<BlockPos> all, Collection<BlockPos> skip) {
        var out = new HashSet<BlockPos>(all);
        out.removeAll(skip);
        return out;
    }
}
