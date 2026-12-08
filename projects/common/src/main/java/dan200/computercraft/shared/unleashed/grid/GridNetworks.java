// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.grid;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class GridNetworks {
    private static final Map<ResourceKey<Level>, GridNetworks> LEVELS = new HashMap<>();
    private static final ConcurrentLinkedQueue<Change> CHANGES = new ConcurrentLinkedQueue<>();

    private static final int REACH = 2;

    private final ServerLevel level;
    private final Map<BlockPos, Grid> byConductor = new HashMap<>();
    private final List<Grid> grids = new ArrayList<>();
    private final Set<BlockPos> dirty = new LinkedHashSet<>();

    private record Change(ResourceKey<Level> level, BlockPos pos) {
    }

    private GridNetworks(ServerLevel level) {
        this.level = level;
    }

    public static void changed(@Nullable Level level, BlockPos pos) {
        if (level instanceof ServerLevel) CHANGES.add(new Change(level.dimension(), pos.immutable()));
    }

    public static void tick(MinecraftServer server) {
        Change change;
        while ((change = CHANGES.poll()) != null) {
            var level = server.getLevel(change.level());
            if (level != null) get(level).dirty.add(change.pos());
        }
        for (var networks : LEVELS.values()) networks.tickLevel();
    }

    public static void reset() {
        LEVELS.clear();
        CHANGES.clear();
    }

    static GridNetworks get(ServerLevel level) {
        var networks = LEVELS.get(level.dimension());
        if (networks == null || networks.level != level) {
            networks = new GridNetworks(level);
            LEVELS.put(level.dimension(), networks);
        }
        return networks;
    }

    public static @Nullable Grid gridAt(ServerLevel level, BlockPos pos) {
        var networks = LEVELS.get(level.dimension());
        return networks == null || networks.level != level ? null : networks.byConductor.get(pos);
    }

    void markDirty(BlockPos pos) {
        dirty.add(pos.immutable());
    }

    private void tickLevel() {
        if (!dirty.isEmpty()) rebuild();
        for (var grid : grids) grid.tick(level);
    }

    private void rebuild() {
        var changes = new ArrayList<>(dirty);
        dirty.clear();

        var dissolved = new HashSet<Grid>();
        var seeds = new LinkedHashSet<BlockPos>();
        var cursor = new BlockPos.MutableBlockPos();
        for (var pos : changes) {
            for (var dx = -REACH; dx <= REACH; dx++) {
                for (var dy = -REACH; dy <= REACH; dy++) {
                    for (var dz = -REACH; dz <= REACH; dz++) {
                        cursor.setWithOffset(pos, dx, dy, dz);
                        var grid = byConductor.get(cursor);
                        if (grid != null) dissolved.add(grid);
                        if (Grid.isConductor(level, cursor)) seeds.add(cursor.immutable());
                    }
                }
            }
        }

        var oldLamps = new IdentityHashMap<GridLamp, Boolean>();
        var interfaces = new LinkedHashSet<GridInterfaceBlockEntity>();
        var wasPowered = new HashSet<BlockPos>();
        for (var grid : dissolved) {
            grids.remove(grid);
            for (var pos : grid.conductors()) {
                byConductor.remove(pos);
                seeds.add(pos);
                if (grid.lampsPowered()) wasPowered.add(pos);
            }
            for (var lamp : grid.lamps()) oldLamps.put(lamp, Boolean.TRUE);
            interfaces.addAll(grid.interfaces());
            grid.dissolve(level);
        }

        for (var seed : seeds) {
            if (byConductor.containsKey(seed) || !Grid.isConductor(level, seed)) continue;
            var grid = Grid.build(this, level, seed);
            grids.add(grid);
            var powered = false;
            for (var pos : grid.conductors()) {
                byConductor.put(pos, grid);
                if (wasPowered.contains(pos)) powered = true;
            }
            for (var lamp : grid.lamps()) oldLamps.remove(lamp);
            interfaces.addAll(grid.interfaces());
            grid.start(level, powered);
        }

        for (var lamp : oldLamps.keySet()) lamp.setGridPowered(false);
        for (var face : interfaces) face.setGrid(face.isRemoved() ? null : byConductor.get(face.getBlockPos()));
    }
}
