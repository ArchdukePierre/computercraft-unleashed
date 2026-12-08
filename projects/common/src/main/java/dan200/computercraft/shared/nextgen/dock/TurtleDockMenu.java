// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.nextgen.dock;

import dan200.computercraft.shared.ModRegistry;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class TurtleDockMenu extends AbstractContainerMenu {
    public static final int SLOT_Y = 34;

    private final Container dock;
    private final ContainerData data;

    public TurtleDockMenu(int id, Inventory player, Container dock, ContainerData data) {
        super(ModRegistry.Menus.TURTLE_DOCK.get(), id);
        checkContainerSize(dock, 3);
        checkContainerDataCount(data, 2);
        this.dock = dock;
        this.data = data;

        addSlot(new FilteredSlot(dock, TurtleDockBlockEntity.SLOT_FUEL, 26, SLOT_Y));
        addSlot(new FilteredSlot(dock, TurtleDockBlockEntity.SLOT_DISK, 62, SLOT_Y));
        addSlot(new FilteredSlot(dock, TurtleDockBlockEntity.SLOT_UPGRADE, 98, SLOT_Y));

        for (var y = 0; y < 3; y++) {
            for (var x = 0; x < 9; x++) addSlot(new Slot(player, x + y * 9 + 9, 8 + x * 18, 84 + y * 18));
        }
        for (var x = 0; x < 9; x++) addSlot(new Slot(player, x, 8 + x * 18, 142));

        addDataSlots(data);
    }

    public TurtleDockMenu(int id, Inventory player) {
        this(id, player, new SimpleContainer(3), new SimpleContainerData(2));
    }

    public int getDocked() {
        return data.get(0);
    }

    public int getStatus() {
        return data.get(1);
    }

    @Override
    public boolean stillValid(Player player) {
        return dock.stillValid(player);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        return dock instanceof TurtleDockBlockEntity entity && entity.handleButton(player, id);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        var slot = slots.get(slotIndex);
        if (!slot.hasItem()) return ItemStack.EMPTY;

        var existing = slot.getItem().copy();
        var result = existing.copy();
        if (slotIndex < 3) {
            if (!moveItemStackTo(existing, 3, 39, true)) return ItemStack.EMPTY;
        } else {
            if (!moveItemStackTo(existing, 0, 3, false)) return ItemStack.EMPTY;
        }

        if (existing.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (existing.getCount() == result.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, existing);
        return result;
    }

    private static final class FilteredSlot extends Slot {
        FilteredSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return container.canPlaceItem(getContainerSlot(), stack);
        }
    }
}
