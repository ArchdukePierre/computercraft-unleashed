// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.grid;

import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.ILuaContext;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.core.util.LuaUtil;
import dan200.computercraft.shared.computer.core.ServerContext;
import dan200.computercraft.shared.unleashed.MachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A Grid Interface: put it next to a computer and every machine and lamp on its grid becomes one of that computer's
 * peripherals, named like wired modem peripherals.
 */
public final class GridInterfaceBlockEntity extends MachineBlockEntity {
    private final Peripheral peripheral = new Peripheral();
    private final GridHub hub = new GridHub(() -> ServerContext.get(Objects.requireNonNull(Objects.requireNonNull(getLevel()).getServer())).peripheralMethods());
    private volatile @Nullable Grid grid;

    public GridInterfaceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    void setGrid(@Nullable Grid grid) {
        this.grid = grid;
        hub.setDevices(grid != null && getLevel() instanceof ServerLevel level ? grid.devices(level) : Map.of());
    }

    boolean hasComputers() {
        return peripheral.hasComputers();
    }

    @Override
    protected void serverTick(ServerLevel level) {
        if ((level.getGameTime() + getBlockPos().asLong()) % 20 == 0) showState(PowerBlocks.ACTIVE, grid != null);
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        var grid = this.grid;
        if (grid == null) return List.of(Component.translatable("gui.computercraft.unleashed.grid.none"));
        return List.of(
            Component.translatable("gui.computercraft.unleashed.grid.size", grid.getConductorCount(), hub.names().size()),
            Component.translatable("gui.computercraft.unleashed.grid.flow", EnergyHelper.format(grid.getSupply()), EnergyHelper.format(grid.getDemand())),
            Component.translatable("gui.computercraft.unleashed.grid.stored", EnergyHelper.format(grid.getStored()), EnergyHelper.format(grid.getStorageCapacity()))
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
    }

    /**
     * A Grid Interface connects a computer to a power grid. Every machine and lamp on the grid appears as one of the
     * computer's peripherals (as a wired modem's peripherals do), and the interface reports the grid's energy.
     *
     * @cc.module grid_interface
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(GridInterfaceBlockEntity.this);
        }

        @Override
        public String getType() {
            return "grid_interface";
        }

        @Override
        public Set<String> getAdditionalTypes() {
            return Set.of("peripheral_hub");
        }

        @Override
        public void attach(IComputerAccess computer) {
            super.attach(computer);
            hub.attach(computer);
        }

        @Override
        public void detach(IComputerAccess computer) {
            hub.detach(computer);
            super.detach(computer);
        }

        /**
         * Every device on the grid, with its type.
         *
         * @return A list of tables with {@code name} and {@code type}.
         */
        @LuaFunction
        public List<Map<String, Object>> getDevices() {
            var out = new ArrayList<Map<String, Object>>();
            for (var entry : hub.devices().entrySet()) out.add(Map.of("name", entry.getKey(), "type", entry.getValue().getType()));
            return out;
        }

        /**
         * The energy the grid's generators could give in the last tick.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public long getSupply() {
            var grid = GridInterfaceBlockEntity.this.grid;
            return grid == null ? 0 : grid.getSupply();
        }

        /**
         * The energy the grid's lamps and machines asked for in the last tick.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public long getDemand() {
            var grid = GridInterfaceBlockEntity.this.grid;
            return grid == null ? 0 : grid.getDemand();
        }

        /**
         * The energy the grid moved in the last tick.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public long getTransfer() {
            var grid = GridInterfaceBlockEntity.this.grid;
            return grid == null ? 0 : grid.getTransfer();
        }

        /**
         * The energy held in the grid's storage (capacitor and battery banks).
         *
         * @return The energy, in FE.
         */
        @LuaFunction
        public long getStored() {
            var grid = GridInterfaceBlockEntity.this.grid;
            return grid == null ? 0 : grid.getStored();
        }

        /**
         * The most energy the grid's storage holds.
         *
         * @return The capacity, in FE.
         */
        @LuaFunction
        public long getStorageCapacity() {
            var grid = GridInterfaceBlockEntity.this.grid;
            return grid == null ? 0 : grid.getStorageCapacity();
        }

        /**
         * The most energy the grid's cables carry each tick: its weakest cable's limit.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public long getLimit() {
            var grid = GridInterfaceBlockEntity.this.grid;
            return grid == null ? 0 : Math.min(grid.getLimit(), Long.MAX_VALUE / 2);
        }

        /**
         * Whether the grid has power for its lamps.
         *
         * @return Whether it does.
         */
        @LuaFunction
        public boolean isPowered() {
            var grid = GridInterfaceBlockEntity.this.grid;
            return grid != null && grid.isPowered();
        }

        /**
         * The number of cables (and other conductors) in the grid.
         *
         * @return The count.
         */
        @LuaFunction
        public int getCableCount() {
            var grid = GridInterfaceBlockEntity.this.grid;
            return grid == null ? 0 : grid.getConductorCount();
        }

        /**
         * List the devices on the grid. Part of what makes the interface a peripheral hub: use
         * {@code peripheral.getNames} instead.
         *
         * @param computer The calling computer.
         * @return The names of the devices.
         */
        @LuaFunction
        public Collection<String> getNamesRemote(IComputerAccess computer) {
            return hub.namesFor(computer);
        }

        /**
         * Whether a device is on the grid.
         *
         * @param computer The calling computer.
         * @param name     The device's name.
         * @return Whether it is.
         */
        @LuaFunction
        public boolean isPresentRemote(IComputerAccess computer, String name) {
            return hub.peripheral(computer, name) != null;
        }

        /**
         * The types of a device on the grid.
         *
         * @param computer The calling computer.
         * @param name     The device's name.
         * @return Its types.
         * @cc.treturn string|nil The device's type, then any other types, or {@code nil} if it is not there.
         */
        @LuaFunction
        public Object @Nullable [] getTypeRemote(IComputerAccess computer, String name) {
            var device = hub.peripheral(computer, name);
            return device == null ? null : LuaUtil.consArray(device.getType(), device.getAdditionalTypes());
        }

        /**
         * Whether a device on the grid has a type.
         *
         * @param computer The calling computer.
         * @param name     The device's name.
         * @param type     The type.
         * @return Whether it has it.
         * @cc.treturn boolean|nil Whether it has the type, or {@code nil} if the device is not there.
         */
        @LuaFunction
        public Object @Nullable [] hasTypeRemote(IComputerAccess computer, String name, String type) {
            var device = hub.peripheral(computer, name);
            return device == null ? null : new Object[]{ device.getType().equals(type) || device.getAdditionalTypes().contains(type) };
        }

        /**
         * The methods of a device on the grid.
         *
         * @param computer The calling computer.
         * @param name     The device's name.
         * @return Its methods.
         * @cc.treturn { string... }|nil The method names, or {@code nil} if the device is not there.
         */
        @LuaFunction
        public Object @Nullable [] getMethodsRemote(IComputerAccess computer, String name) {
            if (hub.peripheral(computer, name) == null) return null;
            return new Object[]{ hub.methodNames(computer, name) };
        }

        /**
         * Call a method of a device on the grid.
         *
         * @param computer  The calling computer.
         * @param context   The Lua context.
         * @param arguments The device's name, the method's name, then its arguments.
         * @return What the method returns.
         * @throws LuaException If there is no such device or method, or the method fails.
         * @cc.tparam string name The device's name.
         * @cc.tparam string method The method's name.
         * @cc.param ... The method's arguments.
         * @cc.treturn any What the method returns.
         */
        @LuaFunction
        public MethodResult callRemote(IComputerAccess computer, ILuaContext context, IArguments arguments) throws LuaException {
            return hub.call(computer, context, arguments.getString(0), arguments.getString(1), arguments.drop(2));
        }
    }
}
