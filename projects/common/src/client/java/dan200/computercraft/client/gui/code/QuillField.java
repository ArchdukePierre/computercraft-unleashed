// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import dan200.computercraft.client.gui.KeyConverter;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

final class QuillField {
    private final int maxLength;
    private String text = "";
    private int cursor;
    private int anchor;
    private int scroll;
    private long blinkStart = Util.getMillis();

    QuillField(int maxLength) {
        this.maxLength = maxLength;
    }

    String text() {
        return text;
    }

    void setText(String value) {
        text = clean(value);
        cursor = anchor = text.length();
        scroll = 0;
    }

    void selectAll() {
        anchor = 0;
        cursor = text.length();
    }

    void select(int start, int end) {
        anchor = Math.max(0, Math.min(text.length(), start));
        cursor = Math.max(0, Math.min(text.length(), end));
    }

    private String clean(String value) {
        var out = new StringBuilder();
        for (var i = 0; i < value.length() && out.length() < maxLength; i++) {
            var c = value.charAt(i);
            if (c == '\n' || c == '\r') break;
            if (c >= ' ' && c != 127) out.append(c);
        }
        return out.toString();
    }

    private int start() {
        return Math.min(cursor, anchor);
    }

    private int end() {
        return Math.max(cursor, anchor);
    }

    private void insert(String value) {
        var clean = clean(value);
        var room = maxLength - (text.length() - (end() - start()));
        if (clean.length() > room) clean = clean.substring(0, Math.max(0, room));
        text = text.substring(0, start()) + clean + text.substring(end());
        cursor = anchor = start() + clean.length();
        blinkStart = Util.getMillis();
    }

    boolean charTyped(char c) {
        if (c < ' ' || c == 127) return false;
        insert(String.valueOf(c));
        return true;
    }

    boolean keyPressed(int key, int scancode) {
        var shift = Screen.hasShiftDown();
        var ctrl = Screen.hasControlDown();
        blinkStart = Util.getMillis();
        if (ctrl) {
            switch (KeyConverter.physicalToActual(key, scancode)) {
                case GLFW.GLFW_KEY_A -> {
                    selectAll();
                    return true;
                }
                case GLFW.GLFW_KEY_C -> {
                    if (cursor != anchor) Minecraft.getInstance().keyboardHandler.setClipboard(text.substring(start(), end()));
                    return true;
                }
                case GLFW.GLFW_KEY_X -> {
                    if (cursor != anchor) {
                        Minecraft.getInstance().keyboardHandler.setClipboard(text.substring(start(), end()));
                        insert("");
                    }
                    return true;
                }
                case GLFW.GLFW_KEY_V -> {
                    insert(Minecraft.getInstance().keyboardHandler.getClipboard());
                    return true;
                }
                default -> {
                }
            }
        }

        switch (key) {
            case GLFW.GLFW_KEY_LEFT -> {
                if (cursor != anchor && !shift) {
                    cursor = anchor = start();
                } else {
                    cursor = ctrl ? wordLeft(cursor) : Math.max(0, cursor - 1);
                    if (!shift) anchor = cursor;
                }
                return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                if (cursor != anchor && !shift) {
                    cursor = anchor = end();
                } else {
                    cursor = ctrl ? wordRight(cursor) : Math.min(text.length(), cursor + 1);
                    if (!shift) anchor = cursor;
                }
                return true;
            }
            case GLFW.GLFW_KEY_HOME -> {
                cursor = 0;
                if (!shift) anchor = cursor;
                return true;
            }
            case GLFW.GLFW_KEY_END -> {
                cursor = text.length();
                if (!shift) anchor = cursor;
                return true;
            }
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (cursor == anchor) anchor = ctrl ? wordLeft(cursor) : Math.max(0, cursor - 1);
                insert("");
                return true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
                if (cursor == anchor) anchor = ctrl ? wordRight(cursor) : Math.min(text.length(), cursor + 1);
                insert("");
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private int wordLeft(int i) {
        while (i > 0 && text.charAt(i - 1) == ' ') i--;
        while (i > 0 && text.charAt(i - 1) != ' ') i--;
        return i;
    }

    private int wordRight(int i) {
        while (i < text.length() && text.charAt(i) == ' ') i++;
        while (i < text.length() && text.charAt(i) != ' ') i++;
        return i;
    }

    void click(Font font, int x, double mouseX, boolean select) {
        var visible = text.substring(Math.min(scroll, text.length()));
        var offset = font.plainSubstrByWidth(visible, (int) Math.max(0, mouseX - x)).length();
        cursor = Math.min(text.length(), scroll + offset);
        if (!select) anchor = cursor;
        blinkStart = Util.getMillis();
    }

    void render(GuiGraphics graphics, Font font, int x, int y, int width, boolean focused, String hint) {
        if (cursor < scroll) scroll = cursor;
        while (scroll < cursor && font.width(text.substring(scroll, cursor)) > width - 2) scroll++;
        var visible = font.plainSubstrByWidth(text.substring(Math.min(scroll, text.length())), width);

        if (text.isEmpty() && !hint.isEmpty()) graphics.drawString(font, hint, x, y, QuillTheme.TEXT_FAINT, false);

        if (focused && cursor != anchor) {
            var selStart = Math.max(start(), scroll) - scroll;
            var selEnd = Math.min(end() - scroll, visible.length());
            if (selEnd > selStart) {
                var sx = x + font.width(visible.substring(0, selStart));
                var ex = x + font.width(visible.substring(0, selEnd));
                graphics.fill(sx, y - 1, ex, y + 9, QuillTheme.SELECTION);
            }
        }
        graphics.drawString(font, visible, x, y, QuillTheme.TEXT, false);

        if (focused && (Util.getMillis() - blinkStart) / 530 % 2 == 0) {
            var cx = x + font.width(visible.substring(0, Math.max(0, Math.min(visible.length(), cursor - scroll))));
            graphics.fill(cx, y - 1, cx + 1, y + 9, QuillTheme.CURSOR);
        }
    }
}
