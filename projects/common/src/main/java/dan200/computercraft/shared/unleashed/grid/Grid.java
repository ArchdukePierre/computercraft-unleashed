// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.grid;

import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.computer.core.ServerContext;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.unleashed.MachineBlockEntity;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Grid {
    static final int MAX_CONDUCTORS = 65_536;
    static final int KEEP_CHUNKS = 16;
    private static final int LAMP_HOLD = 20;
    private static final int TAKES = 1;
    private static final int GIVES = 2;
    private static final Direction[] DIRECTIONS = Direction.values();

    private final GridNetworks networks;
    private final Set<BlockPos> conductors = new LinkedHashSet<>();
    private final Map<BlockPos, Endpoint> endpoints = new LinkedHashMap<>();
    private final Map<BlockPos, GridLamp> lamps = new LinkedHashMap<>();
    private final List<GridInterfaceBlockEntity> interfaces = new ArrayList<>();
    private final Map<Long, BlockPos> kept = new HashMap<>();
    private long limit = Long.MAX_VALUE;
    private boolean dissolved;

    private Endpoint[] endpointList = new Endpoint[0];
    private GridLamp[] lampList = new GridLamp[0];
    private long[] give = new long[0];
    private long[] take = new long[0];
    private int[] role = new int[0];

    private volatile boolean lampsPowered;
    private boolean brownout;
    private int lampOkTicks;
    private long age;

    private volatile long supply;
    private volatile long demand;
    private volatile long transfer;
    private volatile long stored;
    private volatile long storageCapacity;
    private volatile int conductorCount;

    private static final class Endpoint {
        final BlockPos pos;
        final List<Direction> sides = new ArrayList<>(1);
        final @Nullable BlockEntity entity;
        @Nullable Direction giveSide;
        @Nullable Direction takeSide;

        Endpoint(BlockPos pos, @Nullable BlockEntity entity) {
            this.pos = pos;
            this.entity = entity;
        }
    }

    private Grid(GridNetworks networks) {
        this.networks = networks;
    }

    static boolean isConductor(Level level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof GridConductor;
    }

    static Grid build(GridNetworks networks, ServerLevel level, BlockPos seed) {
        var grid = new Grid(networks);
        var queue = new ArrayDeque<BlockPos>();
        var start = seed.immutable();
        grid.conductors.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            var pos = queue.removeFirst();
            if (level.getBlockState(pos).getBlock() instanceof GridConductor conductor) {
                grid.limit = Math.min(grid.limit, conductor.gridLimit());
            }
            var here = level.getBlockEntity(pos);
            if (here instanceof GridLamp lamp) grid.lamps.putIfAbsent(pos, lamp);
            if (here instanceof GridInterfaceBlockEntity face) grid.interfaces.add(face);

            for (var dir : DIRECTIONS) {
                var next = pos.relative(dir);
                if (!level.isLoaded(next)) continue;
                var state = level.getBlockState(next);
                if (state.getBlock() instanceof GridConductor) {
                    if (grid.conductors.size() < MAX_CONDUCTORS && grid.conductors.add(next)) queue.add(next);
                } else if (!state.isAir()) {
                    grid.touch(level, next, dir.getOpposite(), state);
                }
            }
        }

        grid.endpointList = grid.endpoints.values().toArray(new Endpoint[0]);
        grid.lampList = grid.lamps.values().toArray(new GridLamp[0]);
        grid.give = new long[grid.endpointList.length];
        grid.take = new long[grid.endpointList.length];
        grid.role = new int[grid.endpointList.length];
        grid.conductorCount = grid.conductors.size();
        return grid;
    }

    private void touch(ServerLevel level, BlockPos pos, Direction side, BlockState state) {
        var lampPos = state.getBlock() instanceof GridLampProxy proxy ? proxy.lampPos(state, pos) : pos;
        if (level.getBlockEntity(lampPos) instanceof GridLamp lamp) {
            lamps.putIfAbsent(lampPos.immutable(), lamp);
            return;
        }

        var entity = level.getBlockEntity(pos);
        if (entity instanceof EnergyNode || entity instanceof GridDevice) {
            var endpoint = endpoints.computeIfAbsent(pos, p -> new Endpoint(p, entity));
            if (!endpoint.sides.contains(side)) endpoint.sides.add(side);
        } else if (entity != null && PlatformHelper.get().energyRoles(level, pos, side) != 0) {
            var endpoint = endpoints.computeIfAbsent(pos, p -> new Endpoint(p, null));
            if (!endpoint.sides.contains(side)) endpoint.sides.add(side);
        }

        for (var dir : DIRECTIONS) {
            if (dir == side) continue;
            var mounted = pos.relative(dir);
            if (level.isLoaded(mounted) && level.getBlockEntity(mounted) instanceof GridLamp lamp && pos.equals(lamp.mountPos())) {
                lamps.putIfAbsent(mounted, lamp);
            }
        }
    }

    void start(ServerLevel level, boolean powered) {
        lampsPowered = powered;
        brownout = false;
        for (var lamp : lampList) lamp.setGridPowered(powered);
        updateKeep(level);
    }

    void dissolve(ServerLevel level) {
        dissolved = true;
        releaseKept(level);
    }

    Collection<BlockPos> conductors() {
        return conductors;
    }

    Collection<GridLamp> lamps() {
        return lamps.values();
    }

    List<GridInterfaceBlockEntity> interfaces() {
        return interfaces;
    }

    boolean lampsPowered() {
        return lampsPowered;
    }

    Map<String, IPeripheral> devices(ServerLevel level) {
        var out = new LinkedHashMap<String, IPeripheral>();
        for (var endpoint : endpointList) {
            if (endpoint.entity instanceof GridDevice device && !endpoint.entity.isRemoved()) {
                out.putIfAbsent(device.gridName(level), device.gridPeripheral());
            }
        }
        for (var lamp : lampList) {
            if (lamp instanceof GridDevice device && !((BlockEntity) lamp).isRemoved()) {
                out.putIfAbsent(device.gridName(level), device.gridPeripheral());
            }
        }
        return out;
    }

    void tick(ServerLevel level) {
        if (dissolved) return;
        age++;
        if (age % 40 == 0) updateKeep(level);

        long genOffer = 0;
        long consumerWant = 0;
        long storeGive = 0;
        long storeTake = 0;
        long storedNow = 0;
        long capacityNow = 0;
        var platform = PlatformHelper.get();
        for (var i = 0; i < endpointList.length; i++) {
            var e = endpointList[i];
            give[i] = take[i] = 0;
            role[i] = 0;
            e.giveSide = e.takeSide = null;

            if (e.entity != null) {
                if (e.entity.isRemoved()) {
                    networks.markDirty(e.pos);
                    continue;
                }
                if (!(e.entity instanceof EnergyNode node)) continue;
                for (var side : e.sides) {
                    if (e.giveSide == null && node.providesEnergy(side)) {
                        e.giveSide = side;
                        give[i] = node.extractEnergy(side, limit, true);
                    }
                    if (e.takeSide == null && node.acceptsEnergy(side)) {
                        e.takeSide = side;
                        take[i] = node.receiveEnergy(side, limit, true);
                    }
                }
                if (e.giveSide != null && e.takeSide != null) {
                    storedNow += node.energy().stored();
                    capacityNow += node.energy().capacity();
                }
            } else {
                for (var side : e.sides) {
                    var roles = platform.energyRoles(level, e.pos, side);
                    if (e.giveSide == null && (roles & GIVES) != 0) {
                        e.giveSide = side;
                        give[i] = platform.extractEnergy(level, e.pos, side, limit, true);
                    }
                    if (e.takeSide == null && (roles & TAKES) != 0) {
                        e.takeSide = side;
                        take[i] = platform.receiveEnergy(level, e.pos, side, limit, true);
                    }
                }
            }

            var gives = e.giveSide != null;
            var takes = e.takeSide != null;
            role[i] = (gives ? GIVES : 0) | (takes ? TAKES : 0);
            if (gives && takes) {
                storeGive += give[i];
                storeTake += take[i];
            } else if (gives) {
                genOffer += give[i];
            } else if (takes) {
                consumerWant += take[i];
            }
        }

        long lampWant = 0;
        for (var lamp : lampList) {
            if (((BlockEntity) lamp).isRemoved()) {
                networks.markDirty(((BlockEntity) lamp).getBlockPos());
                continue;
            }
            lampWant += lamp.gridDemand();
        }

        var could = lampWant <= limit && genOffer + storeGive >= lampWant;
        if (!could) {
            if (lampsPowered && lampWant > 0) {
                setLampsPowered(false);
                brownout = true;
            }
            lampOkTicks = 0;
        } else if (!lampsPowered) {
            if (!brownout || ++lampOkTicks >= LAMP_HOLD) {
                setLampsPowered(true);
                brownout = false;
                lampOkTicks = 0;
            }
        }
        var toLamps = lampsPowered ? lampWant : 0;

        var room = limit - toLamps;
        var fromGenLamps = Math.min(genOffer, toLamps);
        var genLeft = genOffer - fromGenLamps;
        var storeLeft = storeGive - (toLamps - fromGenLamps);
        var toConsumers = Math.max(0, Math.min(Math.min(consumerWant, room), genLeft + Math.max(0, storeLeft)));
        var fromGenConsumers = Math.min(genLeft, toConsumers);
        genLeft -= fromGenConsumers;
        room -= toConsumers;
        var toStore = Math.max(0, Math.min(Math.min(storeTake, genLeft), room));
        var fromGen = fromGenLamps + fromGenConsumers + toStore;
        var fromStore = (toLamps - fromGenLamps) + (toConsumers - fromGenConsumers);

        long got = 0;
        if (fromGen > 0) got += move(level, GIVES, false, give, fromGen);
        if (fromStore > 0) got += move(level, GIVES, true, give, fromStore);
        var budget = Math.max(0, got - toLamps);
        var deliveredConsumers = budget > 0 ? move(level, TAKES, false, take, Math.min(toConsumers, budget)) : 0;
        budget -= deliveredConsumers;
        var deliveredStore = budget > 0 ? move(level, TAKES, true, take, Math.min(toStore, budget)) : 0;
        budget -= deliveredStore;
        if (budget > 0) refund(budget);

        supply = genOffer;
        demand = lampWant + consumerWant;
        transfer = Math.min(got, toLamps) + deliveredConsumers + deliveredStore;
        stored = storedNow;
        storageCapacity = capacityNow;
    }

    private long move(ServerLevel level, int kind, boolean storage, long[] caps, long total) {
        var want = storage ? (GIVES | TAKES) : kind;
        long sum = 0;
        for (var i = 0; i < endpointList.length; i++) {
            if (role[i] == want) sum += caps[i];
        }
        if (sum <= 0 || total <= 0) return 0;

        var ratio = Math.min(1.0, (double) total / sum);
        long moved = 0;
        var platform = PlatformHelper.get();
        for (var pass = 0; pass < 2 && moved < total; pass++) {
            for (var i = 0; i < endpointList.length && moved < total; i++) {
                if (role[i] != want || caps[i] <= 0) continue;
                var share = pass == 0 ? (long) Math.floor(caps[i] * ratio) : Math.min(caps[i], total - moved);
                share = Math.min(share, total - moved);
                if (share <= 0) continue;
                var e = endpointList[i];
                long done;
                if (kind == GIVES) {
                    var side = e.giveSide;
                    if (side == null) continue;
                    done = e.entity instanceof EnergyNode node ? node.extractEnergy(side, share, false) : platform.extractEnergy(level, e.pos, side, share, false);
                } else {
                    var side = e.takeSide;
                    if (side == null) continue;
                    done = e.entity instanceof EnergyNode node ? node.receiveEnergy(side, share, false) : platform.receiveEnergy(level, e.pos, side, share, false);
                }
                caps[i] -= done;
                moved += done;
            }
        }
        return moved;
    }

    private void refund(long amount) {
        for (var i = 0; i < endpointList.length; i++) {
            if ((role[i] & GIVES) != 0 && endpointList[i].entity instanceof EnergyNode node) {
                node.energy().generate(amount);
                return;
            }
        }
    }

    private void setLampsPowered(boolean powered) {
        lampsPowered = powered;
        for (var lamp : lampList) lamp.setGridPowered(powered);
    }

    private void updateKeep(ServerLevel level) {
        var wanted = false;
        for (var face : interfaces) {
            if (!face.isRemoved() && face.hasComputers()) {
                wanted = true;
                break;
            }
        }
        if (!wanted) {
            releaseKept(level);
            return;
        }

        var keeper = ServerContext.get(level.getServer()).keeper();
        for (var pos : conductors) {
            if (kept.size() >= KEEP_CHUNKS) break;
            var chunk = ChunkPos.asLong(pos);
            if (kept.containsKey(chunk) || level.getBlockEntity(pos) instanceof MachineBlockEntity) continue;
            kept.put(chunk, pos);
            keeper.keepMachine(level, pos);
        }
    }

    private void releaseKept(ServerLevel level) {
        if (kept.isEmpty()) return;
        var keeper = ServerContext.get(level.getServer()).keeper();
        for (var pos : kept.values()) keeper.releaseMachine(level, pos);
        kept.clear();
    }

    public boolean isPowered() {
        return lampsPowered;
    }

    public long getSupply() {
        return supply;
    }

    public long getDemand() {
        return demand;
    }

    public long getTransfer() {
        return transfer;
    }

    public long getStored() {
        return stored;
    }

    public long getStorageCapacity() {
        return storageCapacity;
    }

    public long getLimit() {
        return limit;
    }

    public int getConductorCount() {
        return conductorCount;
    }
}
