// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui;

import dan200.computercraft.core.util.StringUtil;
import dan200.computercraft.shared.computer.transfer.ServerTransfers;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;

public final class PasteToFileScreen extends Screen implements ComputerChildScreen {
    private static final Component TITLE = Component.translatable("gui.computercraft.paste_to_file");
    private static final Component SAVE_AS = Component.translatable("gui.computercraft.paste_to_file.path");
    private static final Component PASTE = Component.translatable("gui.computercraft.paste_to_file.paste");
    private static final Component EXACT = Component.translatable("gui.computercraft.paste_to_file.utf8");
    private static final Component CC_CHARSET = Component.translatable("gui.computercraft.paste_to_file.cc_charset");
    private static final Component CHARACTERS = Component.translatable("gui.computercraft.paste_to_file.characters");

    private static String lastPath = "startup.lua";
    private static boolean lastExact = true;

    private final AbstractComputerScreen<?> parent;
    private final String clipboard;
    private final Component summary;
    private @Nullable EditBox pathBox;
    private boolean exact = lastExact;

    PasteToFileScreen(AbstractComputerScreen<?> parent, String clipboard) {
        super(TITLE);
        this.parent = parent;
        this.clipboard = normaliseLineEndings(clipboard);
        summary = summary(this.clipboard);
    }

    public static String normaliseLineEndings(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    public static Component summary(String text) {
        var lines = text.isEmpty() ? 0 : (int) text.chars().filter(c -> c == '\n').count() + (text.endsWith("\n") ? 0 : 1);
        return Component.translatable("gui.computercraft.paste_to_file.summary", lines, formatSize(text.getBytes(StandardCharsets.UTF_8).length));
    }

    public static byte[] encode(String text, boolean exact) {
        if (exact) return text.getBytes(StandardCharsets.UTF_8);
        var converted = StringUtil.getClipboardString(text);
        var bytes = new byte[converted.remaining()];
        converted.get(bytes);
        return bytes;
    }

    public static String lastPath() {
        return lastPath;
    }

    public static boolean lastExact() {
        return lastExact;
    }

    public static void remember(String path, boolean exact) {
        lastPath = path;
        lastExact = exact;
    }

    @Override
    public Screen getParentScreen() {
        return parent;
    }

    @Override
    protected void init() {
        super.init();
        var centre = width / 2;
        var top = height / 2 - 50;

        var pathBox = this.pathBox = new EditBox(font, centre - 150, top + 30, 300, 20, SAVE_AS);
        pathBox.setMaxLength(ServerTransfers.MAX_PATH);
        pathBox.setValue(lastPath);
        addRenderableWidget(pathBox);
        setInitialFocus(pathBox);

        addRenderableWidget(CycleButton.booleanBuilder(EXACT, CC_CHARSET)
            .withInitialValue(exact)
            .create(centre - 150, top + 56, 300, 20, CHARACTERS, (button, value) -> exact = value));

        addRenderableWidget(Button.builder(PASTE, b -> paste()).bounds(centre - 150, top + 86, 145, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(centre + 5, top + 86, 145, 20).build());
    }

    private void paste() {
        var box = pathBox;
        if (box == null) return;
        var path = box.getValue().trim();
        if (path.isEmpty()) return;

        remember(path, exact);
        parent.writeFile(path, encode(clipboard, exact), false);
        minecraft().setScreen(parent);
    }

    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            paste();
            return true;
        }
        return super.keyPressed(key, scancode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft().setScreen(parent);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        renderBackground(graphics);
        var top = height / 2 - 50;
        graphics.drawCenteredString(font, title, width / 2, top - 4, 0xFFFFFF);
        graphics.drawCenteredString(font, summary, width / 2, top + 8, 0xA0A0A0);
        graphics.drawString(font, SAVE_AS, width / 2 - 150, top + 20, 0xA0A0A0);
        super.render(graphics, mouseX, mouseY, partialTicks);
    }

    private net.minecraft.client.Minecraft minecraft() {
        var minecraft = this.minecraft;
        if (minecraft == null) throw new IllegalStateException("Screen is not open");
        return minecraft;
    }

    public static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(java.util.Locale.ROOT, "%.1f KB", bytes / 1024.0);
        return String.format(java.util.Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
