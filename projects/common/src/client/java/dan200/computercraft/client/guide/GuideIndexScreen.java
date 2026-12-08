// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide;

import dan200.computercraft.client.guide.scenes.GuideContent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class GuideIndexScreen extends Screen {
    private static final int CELL_W = 118;
    private static final int CELL_W_MAX = 160;
    private static final int CELL_H = 22;

    private final @Nullable Screen parent;
    private double scroll;
    private int contentHeight;
    private int cellW = CELL_W;

    private record Entry(Item item, int x, int y) {
    }

    private final List<Entry> entries = new ArrayList<>();

    public GuideIndexScreen(@Nullable Screen parent) {
        super(Component.translatable("gui.computercraft.guide.index"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        var longest = 0;
        for (var category : GuideContent.categories()) {
            for (var item : category.items()) {
                if (Guides.has(item)) longest = Math.max(longest, font.width(item.getDescription()));
            }
        }
        cellW = Mth.clamp(longest + 30, CELL_W, CELL_W_MAX);
    }

    private String fit(Component name, int room) {
        var text = name.getString();
        if (font.width(text) <= room) return text;
        return font.plainSubstrByWidth(text, room - font.width("...")).stripTrailing() + "...";
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        scroll = Mth.clamp(scroll - delta * 20, 0, Math.max(0, contentHeight - (height - GuideScreen.HEADER - 8)));
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && my > GuideScreen.HEADER) {
            for (var entry : entries) {
                if (mx >= entry.x() && mx < entry.x() + cellW && my >= entry.y() && my < entry.y() + CELL_H) {
                    if (minecraft != null) minecraft.setScreen(new GuideScreen(Guides.forItem(entry.item()), 0, this));
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        graphics.fillGradient(0, 0, width, height, GuideScreen.BG_TOP, GuideScreen.BG_BOTTOM);
        entries.clear();
        var columns = Math.max(1, (width - 24) / (cellW + 6));
        var left = (width - columns * (cellW + 6) + 6) / 2;
        var y = GuideScreen.HEADER + 10 - (int) scroll;
        var start = y;
        Item hoveredItem = null;
        for (var category : GuideContent.categories()) {
            var items = category.items().stream().filter(Guides::has).toList();
            if (items.isEmpty()) continue;
            graphics.drawString(font, category.title(), left, y, GuideScreen.ACCENT, false);
            graphics.fill(left, y + 11, left + columns * (cellW + 6) - 6, y + 12, 0x30FFFFFF);
            y += 16;
            for (var i = 0; i < items.size(); i++) {
                var x = left + (i % columns) * (cellW + 6);
                var cy = y + (i / columns) * (CELL_H + 4);
                var item = items.get(i);
                var hover = mouseX >= x && mouseX < x + cellW && mouseY >= cy && mouseY < cy + CELL_H && mouseY > GuideScreen.HEADER;
                graphics.fill(x, cy, x + cellW, cy + CELL_H, hover ? 0xFF2C3744 : 0xFF161D25);
                graphics.renderItem(new ItemStack(item), x + 3, cy + 3);
                graphics.drawString(font, fit(item.getDescription(), cellW - 26), x + 23, cy + 7, GuideScreen.TEXT, false);
                entries.add(new Entry(item, x, cy));
                if (hover) hoveredItem = item;
            }
            y += ((items.size() + columns - 1) / columns) * (CELL_H + 4) + 10;
        }
        contentHeight = y - start;

        graphics.fill(0, 0, width, GuideScreen.HEADER, GuideScreen.BAR);
        graphics.fill(0, GuideScreen.HEADER - 1, width, GuideScreen.HEADER, 0x40FFFFFF);
        graphics.drawString(font, title, 12, 11, GuideScreen.TEXT, false);
        var hint = Component.translatable("gui.computercraft.guide.index_hint");
        graphics.drawString(font, hint, width - 12 - font.width(hint), 11, GuideScreen.DIM, false);
        if (hoveredItem != null) {
            var count = Guides.forItem(hoveredItem).size();
            graphics.renderComponentTooltip(font, List.of(
                hoveredItem.getDescription(),
                Component.translatable("gui.computercraft.guide.scenes", count).withStyle(ChatFormatting.GRAY)
            ), mouseX, mouseY);
        }
    }
}
