// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui;

import dan200.computercraft.client.network.ClientNetworking;
import dan200.computercraft.shared.computer.core.ComputerSharing;
import dan200.computercraft.shared.network.server.ComputerUnlockServerMessage;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class ComputerPasswordScreen extends Screen {
    private static final Component EXPLAIN = Component.translatable("gui.computercraft.sharing.password.explain");
    private static final Component PASSWORD = Component.translatable("gui.computercraft.sharing.password.label");
    private static final Component WATCH = Component.translatable("gui.computercraft.sharing.password.watch");

    private static final int FIELD_W = 200;

    private final BlockPos pos;
    private @Nullable Component error;
    private @Nullable EditBox field;
    private String typed = "";

    public ComputerPasswordScreen(BlockPos pos, Component name, @Nullable Component error) {
        super(Component.translatable("gui.computercraft.sharing.password.title", name));
        this.pos = pos;
        this.error = error;
    }

    public BlockPos pos() {
        return pos;
    }

    public void refused(@Nullable Component error) {
        this.error = error;
        typed = "";
        if (field != null) field.setValue("");
    }

    @Override
    protected void init() {
        super.init();
        var centre = width / 2;
        var top = height / 2 - 40;

        var field = this.field = new EditBox(font, centre - FIELD_W / 2, top + 30, FIELD_W, 20, PASSWORD);
        field.setMaxLength(ComputerSharing.MAX_PASSWORD);
        field.setValue(typed);
        field.setResponder(value -> {
            typed = value;
            error = null;
        });
        addWidget(field);
        setInitialFocus(field);

        addRenderableWidget(Button.builder(WATCH, b -> submit()).bounds(centre - FIELD_W / 2, top + 58, FIELD_W / 2 - 2, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(centre + 2, top + 58, FIELD_W / 2 - 2, 20).build());
    }

    private void submit() {
        if (typed.isEmpty()) return;
        ClientNetworking.sendToServer(new ComputerUnlockServerMessage(pos, typed));
    }

    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            submit();
            return true;
        }
        return super.keyPressed(key, scancode, modifiers);
    }

    @Override
    public void tick() {
        if (field != null) field.tick();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        renderBackground(graphics);
        var centre = width / 2;
        var top = height / 2 - 40;
        graphics.drawCenteredString(font, title, centre, top - 6, 0xFFFFFF);
        var lines = font.split(EXPLAIN, Math.min(width - 20, 300));
        for (var i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawCenteredString(font, lines.get(i), centre, top + 7 + i * 10, 0xA0A0A0);
        }

        var x = centre - FIELD_W / 2;
        var y = top + 30;
        graphics.fill(x - 1, y - 1, x + FIELD_W + 1, y + 21, 0xFFA0A0A0);
        graphics.fill(x, y, x + FIELD_W, y + 20, 0xFF000000);
        var field = this.field;
        if (typed.isEmpty()) {
            graphics.drawString(font, PASSWORD, x + 5, y + 6, 0x707070, false);
        } else {
            var stars = "*".repeat(typed.length());
            graphics.drawString(font, stars, x + 5, y + 7, 0xE0E0E0, false);
        }
        if (field != null && field.isFocused() && (Util.getMillis() / 500) % 2 == 0) {
            var cursorX = x + 5 + font.width("*") * Math.min(typed.length(), field.getCursorPosition());
            graphics.fill(cursorX, y + 5, cursorX + 1, y + 15, 0xFFD0D0D0);
        }

        var error = this.error;
        if (error != null) graphics.drawCenteredString(font, error, centre, top + 86, 0xFF8A80);
        super.render(graphics, mouseX, mouseY, partialTicks);
    }
}
