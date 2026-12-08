// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui;

import dan200.computercraft.shared.nextgen.dock.TurtleDockBlockEntity;
import dan200.computercraft.shared.nextgen.dock.TurtleDockMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class TurtleDockScreen extends AbstractContainerScreen<TurtleDockMenu> {
    private static final Component FUEL = Component.translatable("gui.computercraft.turtle_dock.fuel");
    private static final Component IMAGE = Component.translatable("gui.computercraft.turtle_dock.image");
    private static final Component TOOL = Component.translatable("gui.computercraft.turtle_dock.tool");

    public TurtleDockScreen(TurtleDockMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 166;
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        var x = leftPos + 120;
        var y = topPos + 6;
        addRenderableWidget(button("gui.computercraft.turtle_dock.install", TurtleDockBlockEntity.BUTTON_INSTALL, x, y));
        addRenderableWidget(button("gui.computercraft.turtle_dock.reboot", TurtleDockBlockEntity.BUTTON_REBOOT, x, y + 17));
        addRenderableWidget(button("gui.computercraft.turtle_dock.equip_left", TurtleDockBlockEntity.BUTTON_EQUIP_LEFT, x, y + 34));
        addRenderableWidget(button("gui.computercraft.turtle_dock.equip_right", TurtleDockBlockEntity.BUTTON_EQUIP_RIGHT, x, y + 51));
    }

    private Button button(String key, int id, int x, int y) {
        return Button.builder(Component.translatable(key), b -> {
            var minecraft = this.minecraft;
            if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }).bounds(x, y, 52, 16).build();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTicks, int mouseX, int mouseY) {
        var x = leftPos;
        var y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xFFC6C6C6);
        graphics.fill(x, y, x + imageWidth - 1, y + 1, 0xFFFFFFFF);
        graphics.fill(x, y, x + 1, y + imageHeight - 1, 0xFFFFFFFF);
        graphics.fill(x + 1, y + imageHeight - 1, x + imageWidth, y + imageHeight, 0xFF555555);
        graphics.fill(x + imageWidth - 1, y + 1, x + imageWidth, y + imageHeight, 0xFF555555);

        for (var slot : menu.slots) slotBackground(graphics, x + slot.x, y + slot.y);
    }

    private static void slotBackground(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF8B8B8B);
        graphics.fill(x - 1, y - 1, x + 16, y, 0xFF373737);
        graphics.fill(x - 1, y - 1, x, y + 16, 0xFF373737);
        graphics.fill(x + 16, y, x + 17, y + 17, 0xFFFFFFFF);
        graphics.fill(x, y + 16, x + 17, y + 17, 0xFFFFFFFF);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        graphics.drawString(font, FUEL, 26 + 8 - font.width(FUEL) / 2, TurtleDockMenu.SLOT_Y - 11, 0x404040, false);
        graphics.drawString(font, IMAGE, 62 + 8 - font.width(IMAGE) / 2, TurtleDockMenu.SLOT_Y - 11, 0x404040, false);
        graphics.drawString(font, TOOL, 98 + 8 - font.width(TOOL) / 2, TurtleDockMenu.SLOT_Y - 11, 0x404040, false);

        var docked = Component.translatable("gui.computercraft.turtle_dock.docked", menu.getDocked());
        graphics.drawString(font, docked, 8, 54, 0x404040, false);
        graphics.drawString(font, Component.translatable("gui.computercraft.turtle_dock.status." + menu.getStatus()), 8, 63, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTicks);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
