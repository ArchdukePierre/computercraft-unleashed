// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import dan200.computercraft.shared.computer.transfer.ComputerFiles;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class QuillExplorer {
    static final int HEADER_H = 22;
    static final int ROW_H = 13;
    private static final int INDENT = 9;

    private final QuillScreen screen;
    private final QuillWorkspace workspace;
    private final Map<String, Folder> folders = new HashMap<>();

    private int x;
    private int y;
    private int w;
    private int h;
    private int scroll;
    private String selected = "";
    private long lastClick;
    private @Nullable String lastClickPath;

    private static final class Folder {
        @Nullable List<ComputerFiles.Entry> children;
        boolean loading;
        @Nullable Component error;
    }

    record Row(String path, String name, boolean directory, int depth, long size) {
    }

    QuillExplorer(QuillScreen screen, QuillWorkspace workspace) {
        this.screen = screen;
        this.workspace = workspace;
    }

    void layout(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
    }

    boolean contains(double mx, double my) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    String selected() {
        return selected;
    }

    String targetFolder() {
        var folder = folders.get(selected);
        if (folder != null && isDirectory(selected)) return selected;
        var slash = selected.lastIndexOf('/');
        return slash < 0 ? "" : selected.substring(0, slash);
    }

    private boolean isDirectory(String path) {
        if (path.isEmpty()) return true;
        var parent = parentOf(path);
        var folder = folders.get(parent);
        if (folder == null || folder.children == null) return false;
        var name = path.substring(path.lastIndexOf('/') + 1);
        for (var entry : folder.children) {
            if (entry.name().equals(name)) return entry.directory();
        }
        return false;
    }

    long sizeOf(String path) {
        var folder = folders.get(parentOf(path));
        if (folder == null || folder.children == null) return -1;
        var name = path.substring(path.lastIndexOf('/') + 1);
        for (var entry : folder.children) {
            if (entry.name().equals(name) && !entry.directory()) return entry.size();
        }
        return -1;
    }

    static String parentOf(String path) {
        var slash = path.lastIndexOf('/');
        return slash < 0 ? "" : path.substring(0, slash);
    }

    static String child(String folder, String name) {
        return folder.isEmpty() ? name : folder + "/" + name;
    }

    void load(String path) {
        var folder = folders.computeIfAbsent(path, p -> new Folder());
        if (folder.loading) return;
        folder.loading = true;
        screen.parent().requestList(path, (computerId, listed, entries, error) -> listed(path, entries, error));
    }

    void listed(String path, List<ComputerFiles.Entry> entries, @Nullable Component error) {
        var folder = folders.computeIfAbsent(path, p -> new Folder());
        folder.loading = false;
        folder.error = error;
        if (error == null) {
            var sorted = new ArrayList<>(entries);
            sorted.sort((a, b) -> a.directory() != b.directory() ? (a.directory() ? -1 : 1) : a.name().compareToIgnoreCase(b.name()));
            folder.children = sorted;
        }
    }

    void refresh() {
        for (var path : new ArrayList<>(workspace.expanded)) load(path);
    }

    void collapseAll() {
        workspace.expanded.clear();
        workspace.expanded.add("");
        scroll = 0;
    }

    void ensureLoaded() {
        for (var path : new ArrayList<>(workspace.expanded)) {
            var folder = folders.get(path);
            if (folder == null || (folder.children == null && !folder.loading && folder.error == null)) load(path);
        }
    }

    void forget(String path) {
        folders.keySet().removeIf(p -> p.equals(path) || p.startsWith(path + "/"));
        workspace.expanded.removeIf(p -> p.equals(path) || p.startsWith(path + "/"));
    }

    void select(String path) {
        selected = path;
        var parent = parentOf(path);
        while (!parent.isEmpty()) {
            if (workspace.expanded.add(parent)) load(parent);
            parent = parentOf(parent);
        }
        var rows = rows();
        for (var i = 0; i < rows.size(); i++) {
            if (rows.get(i).path.equals(path)) {
                var visible = visibleRows();
                if (i < scroll) scroll = i;
                if (i >= scroll + visible) scroll = i - visible + 1;
            }
        }
    }

    List<Row> rows() {
        var rows = new ArrayList<Row>();
        addRows(rows, "", 0);
        return rows;
    }

    private void addRows(List<Row> rows, String path, int depth) {
        var folder = folders.get(path);
        if (folder == null || folder.children == null) return;
        for (var entry : folder.children) {
            var childPath = child(path, entry.name());
            rows.add(new Row(childPath, entry.name(), entry.directory(), depth, entry.size()));
            if (entry.directory() && workspace.expanded.contains(childPath)) addRows(rows, childPath, depth + 1);
        }
    }

    private int visibleRows() {
        return Math.max(1, (h - HEADER_H - 4) / ROW_H);
    }

    private static final String[] HEADER_ICONS_KEYS = { "explorer.new_file", "explorer.new_folder", "explorer.refresh", "explorer.collapse" };

    private int headerButtonX(int index) {
        return x + w - 6 - (4 - index) * 16;
    }

    void render(GuiGraphics graphics, int mx, int my, boolean focused, int zoom, int windowH) {
        var font = screen.font();
        graphics.fill(x, y, x + w, y + h, QuillTheme.SIDE_BAR);
        graphics.drawString(font, screen.text("explorer"), x + 8, y + 7, QuillTheme.TEXT_DIM, false);

        String[][] icons = { QuillCanvas.ICON_NEW_FILE, QuillCanvas.ICON_NEW_FOLDER, QuillCanvas.ICON_REFRESH, QuillCanvas.ICON_COLLAPSE };
        for (var i = 0; i < icons.length; i++) {
            var bx = headerButtonX(i);
            var hot = mx >= bx && mx < bx + 14 && my >= y + 4 && my < y + 18;
            if (hot) {
                graphics.fill(bx, y + 4, bx + 14, y + 18, QuillTheme.HOVER);
                screen.tooltip(screen.text(HEADER_ICONS_KEYS[i]));
            }
            QuillCanvas.icon(graphics, icons[i], bx + 2, y + 6, hot ? QuillTheme.TEXT : QuillTheme.TEXT_DIM);
        }

        var top = y + HEADER_H;
        QuillCanvas.scissor(graphics, zoom, windowH, x, top, w, h - HEADER_H);
        var root = folders.get("");
        var rows = rows();
        var visible = visibleRows();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, rows.size() - visible)));

        if (root == null || (root.children == null && root.loading)) {
            graphics.drawString(font, screen.text("loading", "/"), x + 10, top + 4, QuillTheme.TEXT_FAINT, false);
        } else if (root.error != null) {
            for (var line : font.split(root.error, w - 16)) {
                graphics.drawString(font, line, x + 10, top + 4, QuillTheme.ERROR, false);
                top += 10;
            }
        } else if (rows.isEmpty()) {
            graphics.drawString(font, screen.text("explorer.empty"), x + 10, top + 4, QuillTheme.TEXT_FAINT, false);
        }

        var activeFile = workspace.activeFile();
        var activePath = activeFile == null ? null : activeFile.path;
        for (var i = 0; i < visible && scroll + i < rows.size(); i++) {
            var row = rows.get(scroll + i);
            var ry = top + i * ROW_H;
            var hot = mx >= x && mx < x + w && my >= ry && my < ry + ROW_H;
            if (row.path.equals(selected)) {
                graphics.fill(x, ry, x + w, ry + ROW_H, focused ? QuillTheme.ROW_SELECTED : 0x1FE5B84B);
            } else if (hot) {
                graphics.fill(x, ry, x + w, ry + ROW_H, QuillTheme.HOVER);
            }

            var rx = x + 6 + row.depth * INDENT;
            if (row.directory) {
                var open = workspace.expanded.contains(row.path);
                QuillCanvas.icon(graphics, open ? QuillCanvas.ICON_ARROW_DOWN : QuillCanvas.ICON_ARROW_RIGHT, rx, ry + (open ? 5 : 4), QuillTheme.TEXT_DIM);
                QuillCanvas.icon(graphics, QuillCanvas.ICON_FOLDER, rx + 8, ry + 2, QuillTheme.DIRECTORY);
            } else {
                QuillCanvas.icon(graphics, QuillCanvas.ICON_FILE, rx + 8, ry + 2, fileColour(row.name));
            }

            var nameX = rx + 21;
            var name = row.name;
            var room = x + w - 4 - nameX;
            if (font.width(name) > room) name = font.plainSubstrByWidth(name, Math.max(0, room - font.width(".."))) + "..";
            var colour = row.path.equals(activePath) ? QuillTheme.TEXT : QuillTheme.TEXT_DIM;
            var open = workspace.indexOf(row.path);
            if (open >= 0 && workspace.files.get(open).document.isDirty()) colour = QuillTheme.ACCENT;
            graphics.drawString(font, name, nameX, ry + 3, colour, false);

            var folder = row.directory ? folders.get(row.path) : null;
            if (folder != null && folder.loading && folder.children == null) {
                graphics.drawString(font, "...", x + w - 16, ry + 3, QuillTheme.TEXT_FAINT, false);
            }
        }
        QuillCanvas.endScissor(graphics);

        if (rows.size() > visible) {
            var trackTop = y + HEADER_H;
            var trackH = h - HEADER_H;
            var barH = Math.max(10, trackH * visible / rows.size());
            var barY = trackTop + (trackH - barH) * scroll / Math.max(1, rows.size() - visible);
            graphics.fill(x + w - 4, barY, x + w - 1, barY + barH, 0x40FFFFFF);
        }
    }

    static int fileColour(String name) {
        var lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".lua") || !lower.contains(".")) return 0xFF82AAFF;
        var language = CodeLanguage.forName(name);
        if (language != null) {
            return switch (language) {
                case RUST -> 0xFFF78C6C;
                case PYTHON -> 0xFFFFCB6B;
                case RUBY -> 0xFFFF5370;
                case GO -> 0xFF89DDFF;
                case JAVA -> 0xFFE0A060;
                case CSHARP -> 0xFFC792EA;
                case C, CPP -> 0xFF7FB2E5;
                default -> 0xFF82AAFF;
            };
        }
        if (lower.endsWith(".txt") || lower.endsWith(".md")) return 0xFFB4BAC4;
        if (lower.endsWith(".nfp") || lower.endsWith(".nft")) return 0xFFF78C6C;
        if (lower.endsWith(".json") || lower.endsWith(".cfg") || lower.endsWith(".settings")) return 0xFFFFCB6B;
        return 0xFF9097A3;
    }

    boolean mouseClicked(double mx, double my, int button) {
        if (!contains(mx, my)) return false;
        screen.focusExplorer();

        if (my < y + HEADER_H) {
            for (var i = 0; i < 4; i++) {
                var bx = headerButtonX(i);
                if (mx >= bx && mx < bx + 14 && my >= y + 4 && my < y + 18) {
                    switch (i) {
                        case 0 -> screen.newFile(targetFolder());
                        case 1 -> screen.newFolder(targetFolder());
                        case 2 -> refresh();
                        default -> collapseAll();
                    }
                    return true;
                }
            }
            return true;
        }

        var rows = rows();
        var index = scroll + (int) ((my - y - HEADER_H) / ROW_H);
        if (index < 0 || index >= rows.size()) {
            selected = "";
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) screen.explorerContextMenu(mx, my, null);
            return true;
        }

        var row = rows.get(index);
        selected = row.path;
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            screen.explorerContextMenu(mx, my, row);
            return true;
        }
        if (button != 0) return true;

        var now = Util.getMillis();
        var doubleClick = row.path.equals(lastClickPath) && now - lastClick < 400;
        lastClick = now;
        lastClickPath = row.path;

        if (row.directory) {
            toggle(row.path);
        } else {
            screen.openFile(row.path, doubleClick);
        }
        return true;
    }

    private void toggle(String path) {
        if (!workspace.expanded.remove(path)) {
            workspace.expanded.add(path);
            load(path);
        }
    }

    boolean mouseScrolled(double mx, double my, double delta) {
        if (!contains(mx, my)) return false;
        scroll = Math.max(0, scroll - (int) Math.signum(delta) * 3);
        return true;
    }

    boolean keyPressed(int key) {
        var rows = rows();
        var index = -1;
        for (var i = 0; i < rows.size(); i++) {
            if (rows.get(i).path.equals(selected)) index = i;
        }
        switch (key) {
            case GLFW.GLFW_KEY_UP -> {
                if (!rows.isEmpty()) select(rows.get(Math.max(0, index - 1)).path);
                return true;
            }
            case GLFW.GLFW_KEY_DOWN -> {
                if (!rows.isEmpty()) select(rows.get(Math.min(rows.size() - 1, index + 1)).path);
                return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                if (index >= 0 && rows.get(index).directory && !workspace.expanded.contains(selected)) toggle(selected);
                return true;
            }
            case GLFW.GLFW_KEY_LEFT -> {
                if (index >= 0 && rows.get(index).directory && workspace.expanded.contains(selected)) {
                    toggle(selected);
                } else if (!parentOf(selected).isEmpty()) {
                    select(parentOf(selected));
                }
                return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (index >= 0) {
                    var row = rows.get(index);
                    if (row.directory) {
                        toggle(row.path);
                    } else {
                        screen.openFile(row.path, true);
                    }
                }
                return true;
            }
            case GLFW.GLFW_KEY_F2 -> {
                if (index >= 0) screen.rename(rows.get(index).path);
                return true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
                if (index >= 0) screen.delete(rows.get(index).path, rows.get(index).directory);
                return true;
            }
            default -> {
                return false;
            }
        }
    }
}
