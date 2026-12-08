// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.nextgen.dock;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.filesystem.Mount;
import dan200.computercraft.api.turtle.ITurtleUpgrade;
import dan200.computercraft.api.turtle.TurtleSide;
import dan200.computercraft.api.upgrades.UpgradeData;
import dan200.computercraft.core.util.ThreadUtils;
import dan200.computercraft.impl.TurtleUpgrades;
import dan200.computercraft.shared.common.AbstractContainerBlockEntity;
import dan200.computercraft.shared.computer.core.ComputerOwnership;
import dan200.computercraft.shared.computer.transfer.ComputerFiles;
import dan200.computercraft.shared.config.Config;
import dan200.computercraft.shared.config.ConfigSpec;
import dan200.computercraft.shared.media.items.DiskItem;
import dan200.computercraft.shared.platform.PlatformHelper;
import dan200.computercraft.shared.turtle.blocks.TurtleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TurtleDockBlockEntity extends AbstractContainerBlockEntity {
    private static final Logger LOG = LoggerFactory.getLogger(TurtleDockBlockEntity.class);

    public static final int SLOT_FUEL = 0;
    public static final int SLOT_DISK = 1;
    public static final int SLOT_UPGRADE = 2;

    public static final int BUTTON_INSTALL = 0;
    public static final int BUTTON_REBOOT = 1;
    public static final int BUTTON_EQUIP_LEFT = 2;
    public static final int BUTTON_EQUIP_RIGHT = 3;

    public static final int STATUS_IDLE = 0;
    public static final int STATUS_INSTALLING = 1;
    public static final int STATUS_INSTALLED = 2;
    public static final int STATUS_FAILED = 3;
    public static final int STATUS_NO_DISK = 4;
    public static final int STATUS_NO_TURTLE = 5;
    public static final int STATUS_REBOOTED = 6;
    public static final int STATUS_EQUIPPED = 7;
    public static final int STATUS_NOT_UPGRADE = 8;
    public static final int STATUS_NOT_OWNER = 9;

    private static final int MAX_IMAGE_SIZE = 32 * 1024 * 1024;
    private static final int MAX_IMAGE_FILES = 4096;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(ThreadUtils.factory("Turtle Dock"));

    private final NonNullList<ItemStack> inventory = NonNullList.withSize(3, ItemStack.EMPTY);
    private int docked;
    private int status = STATUS_IDLE;
    private boolean installing;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return index == 0 ? docked : status;
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return 2;
        }
    };

    public TurtleDockBlockEntity(BlockEntityType<? extends TurtleDockBlockEntity> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public NonNullList<ItemStack> getContents() {
        return inventory;
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory playerInventory) {
        return new TurtleDockMenu(id, playerInventory, this, data);
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        var level = getLevel();
        if (level != null && !level.isClientSide) level.scheduleTick(getBlockPos(), getBlockState().getBlock(), 1);
    }

    private List<TurtleBlockEntity> dockedTurtles() {
        var level = getLevel();
        if (level == null) return List.of();

        List<TurtleBlockEntity> turtles = new ArrayList<>(6);
        for (var direction : new Direction[]{ Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN }) {
            var pos = getBlockPos().relative(direction);
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof TurtleBlockEntity turtle && !turtle.isRemoved()) turtles.add(turtle);
        }
        return turtles;
    }

    void blockTick() {
        if (!(getLevel() instanceof ServerLevel level)) return;

        var turtles = dockedTurtles();
        docked = turtles.size();
        var isDocked = !turtles.isEmpty();
        if (getBlockState().getValue(TurtleDockBlock.DOCKED) != isDocked) {
            level.setBlockAndUpdate(getBlockPos(), getBlockState().setValue(TurtleDockBlock.DOCKED, isDocked));
        }

        refuel(turtles);
        level.scheduleTick(getBlockPos(), getBlockState().getBlock(), 20);
    }

    private void refuel(List<TurtleBlockEntity> turtles) {
        for (var turtle : turtles) {
            var stack = inventory.get(SLOT_FUEL);
            if (stack.isEmpty()) return;

            var access = turtle.getAccess();
            if (!access.isFuelNeeded()) continue;

            var perItem = PlatformHelper.get().getBurnTime(stack) * 5 / 100;
            if (perItem <= 0 || access.getFuelLimit() - access.getFuelLevel() < perItem) continue;

            access.setFuelLevel(access.getFuelLevel() + perItem);
            var remainder = PlatformHelper.get().getCraftingRemainingItem(stack);
            stack.shrink(1);
            if (stack.isEmpty() && !remainder.isEmpty()) inventory.set(SLOT_FUEL, remainder.copy());
            setChanged();
        }
    }

    boolean handleButton(Player player, int button) {
        if (!(getLevel() instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)) return false;
        if (button < BUTTON_INSTALL || button > BUTTON_EQUIP_RIGHT) return false;

        var docked = dockedTurtles();
        var turtles = docked.stream().filter(t -> ComputerOwnership.canManage(serverPlayer, t.getOwnerId(), t.getComputerID())).toList();
        if (turtles.isEmpty() && !docked.isEmpty()) {
            status = STATUS_NOT_OWNER;
            return true;
        }

        switch (button) {
            case BUTTON_INSTALL -> install(level, turtles);
            case BUTTON_REBOOT -> {
                if (turtles.isEmpty()) {
                    status = STATUS_NO_TURTLE;
                } else {
                    for (var turtle : turtles) turtle.createServerComputer().reboot();
                    status = STATUS_REBOOTED;
                }
            }
            case BUTTON_EQUIP_LEFT, BUTTON_EQUIP_RIGHT -> equip(turtles, button == BUTTON_EQUIP_LEFT ? TurtleSide.LEFT : TurtleSide.RIGHT);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void equip(List<TurtleBlockEntity> turtles, TurtleSide side) {
        if (turtles.isEmpty()) {
            status = STATUS_NO_TURTLE;
            return;
        }

        var access = turtles.get(0).getAccess();
        var stack = inventory.get(SLOT_UPGRADE);
        UpgradeData<ITurtleUpgrade> newUpgrade = null;
        if (!stack.isEmpty()) {
            newUpgrade = TurtleUpgrades.instance().get(stack);
            if (newUpgrade == null) {
                status = STATUS_NOT_UPGRADE;
                return;
            }
        }

        var oldUpgrade = access.getUpgradeWithData(side);
        if (newUpgrade != null) stack.shrink(1);
        access.setUpgradeWithData(side, newUpgrade);

        if (oldUpgrade != null) {
            var oldItem = oldUpgrade.getUpgradeItem().copy();
            if (inventory.get(SLOT_UPGRADE).isEmpty()) {
                inventory.set(SLOT_UPGRADE, oldItem);
            } else {
                var level = getLevel();
                if (level != null) Containers.dropItemStack(level, getBlockPos().getX() + 0.5, getBlockPos().getY() + 1.0, getBlockPos().getZ() + 0.5, oldItem);
            }
        }
        status = STATUS_EQUIPPED;
        setChanged();
    }

    private void install(ServerLevel level, List<TurtleBlockEntity> turtles) {
        if (installing) return;
        if (turtles.isEmpty()) {
            status = STATUS_NO_TURTLE;
            return;
        }

        var disk = inventory.get(SLOT_DISK);
        var diskId = disk.getItem() instanceof DiskItem ? DiskItem.getDiskID(disk) : -1;
        if (diskId < 0) {
            status = STATUS_NO_DISK;
            return;
        }

        List<ComputerFiles> targets = new ArrayList<>(turtles.size());
        List<TurtleBlockEntity> targetTurtles = new ArrayList<>(turtles.size());
        for (var turtle : turtles) {
            try {
                targets.add(ComputerFiles.open(turtle.createServerComputer()));
                targetTurtles.add(turtle);
            } catch (IOException e) {
                LOG.debug("Cannot open turtle files", e);
            }
        }
        if (targets.isEmpty()) {
            status = STATUS_FAILED;
            return;
        }

        installing = true;
        status = STATUS_INSTALLING;
        var server = level.getServer();
        var capacity = Config.capacity(ConfigSpec.floppySpaceLimit.get());
        IO.execute(() -> {
            var ok = true;
            try {
                var files = readImage(ComputerCraftAPI.createSaveDirMount(server, "disk/" + diskId, capacity));
                for (var target : targets) {
                    for (var file : files.entrySet()) target.write(file.getKey(), file.getValue());
                }
            } catch (IOException | RuntimeException e) {
                LOG.warn("Failed to install turtle image", e);
                ok = false;
            }

            var finalOk = ok;
            server.execute(() -> {
                installing = false;
                status = finalOk ? STATUS_INSTALLED : STATUS_FAILED;
                if (finalOk) {
                    for (var turtle : targetTurtles) {
                        if (!turtle.isRemoved()) turtle.createServerComputer().reboot();
                    }
                }
            });
        });
    }

    private static Map<String, byte[]> readImage(Mount mount) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<>();
        var total = new long[]{ 0 };
        readDirectory(mount, "", files, total, 0);
        return files;
    }

    private static void readDirectory(Mount mount, String path, Map<String, byte[]> files, long[] total, int depth) throws IOException {
        if (depth > 32) throw new IOException("Disk image is nested too deeply");

        List<String> names = new ArrayList<>();
        mount.list(path, names);
        for (var name : names) {
            var child = path.isEmpty() ? name : path + "/" + name;
            if (mount.isDirectory(child)) {
                readDirectory(mount, child, files, total, depth + 1);
                continue;
            }

            var size = mount.getSize(child);
            total[0] += size;
            if (total[0] > MAX_IMAGE_SIZE || files.size() >= MAX_IMAGE_FILES) throw new IOException("Disk image is too large");

            try (var channel = mount.openForRead(child)) {
                var buffer = ByteBuffer.allocate((int) size);
                while (buffer.hasRemaining()) {
                    if (channel.read(buffer) < 0) break;
                }
                files.put(child, buffer.array());
            }
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        inventory.clear();
        ContainerHelper.loadAllItems(tag, inventory);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, inventory);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return switch (slot) {
            case SLOT_FUEL -> PlatformHelper.get().getBurnTime(stack) > 0;
            case SLOT_DISK -> stack.getItem() instanceof DiskItem;
            default -> true;
        };
    }
}
