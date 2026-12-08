// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed;

import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.computer.core.ServerContext;
import dan200.computercraft.shared.unleashed.grid.GridDevice;
import dan200.computercraft.shared.unleashed.grid.GridNetworks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public abstract class MachineBlockEntity extends BlockEntity implements GridDevice {
    private @Nullable UUID owner;
    private int gridId = -1;
    private boolean keepAsked;

    protected MachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public IPeripheral gridPeripheral() {
        return peripheral();
    }

    @Override
    public String gridName(ServerLevel level) {
        var type = peripheral().getType();
        if (gridId < 0) {
            gridId = ServerContext.get(level.getServer()).getNextId("peripheral." + type);
            setChanged();
        }
        return type + "_" + gridId;
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        GridNetworks.changed(getLevel(), getBlockPos());
    }

    protected boolean keepsChunk() {
        return false;
    }

    public abstract IPeripheral peripheral();

    protected abstract void serverTick(ServerLevel level);

    public abstract List<Component> status();

    protected abstract void saveMachine(CompoundTag tag);

    protected abstract void loadMachine(CompoundTag tag);

    @Override
    protected final void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) tag.putUUID("Owner", owner);
        if (gridId >= 0) tag.putInt("GridId", gridId);
        saveMachine(tag);
    }

    @Override
    public final void load(CompoundTag tag) {
        super.load(tag);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        gridId = tag.contains("GridId") ? tag.getInt("GridId") : -1;
        loadMachine(tag);
    }

    public @Nullable UUID getOwner() {
        return owner;
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
        setChanged();
    }

    void computersChanged() {
        if (getLevel() instanceof ServerLevel level) level.getServer().execute(this::updateKeep);
    }

    private void updateKeep() {
        if (!(getLevel() instanceof ServerLevel level) || !level.getServer().isRunning()) return;
        var keeper = ServerContext.get(level.getServer()).keeper();
        if (!isRemoved() && (keepsChunk() || peripheral() instanceof MachinePeripheral machine && machine.hasComputers())) {
            keeper.keepMachine(level, getBlockPos());
        } else {
            keeper.releaseMachine(level, getBlockPos());
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        GridNetworks.changed(getLevel(), getBlockPos());
        if (getLevel() instanceof ServerLevel level && level.getServer().isRunning()) {
            ServerContext.get(level.getServer()).keeper().releaseMachine(level, getBlockPos());
        }
    }

    public static void tick(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, MachineBlockEntity entity) {
        if (!(level instanceof ServerLevel server)) return;
        if (!entity.keepAsked && entity.keepsChunk()) {
            entity.keepAsked = true;
            entity.updateKeep();
        }
        entity.serverTick(server);
    }

    protected <T extends Comparable<T>> void showState(Property<T> property, T value) {
        var level = getLevel();
        if (level == null || level.isClientSide) return;
        var state = getBlockState();
        if (!state.hasProperty(property) || state.getValue(property).equals(value)) return;
        level.setBlock(getBlockPos(), state.setValue(property, value), 3);
    }
}
