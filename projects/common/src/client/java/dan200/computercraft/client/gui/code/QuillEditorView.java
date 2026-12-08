// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import dan200.computercraft.client.gui.KeyConverter;
import dan200.computercraft.client.gui.code.QuillDocument.Pos;
import dan200.computercraft.client.gui.code.QuillWorkspace.OpenFile;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

final class QuillEditorView {
    static final int LINE_H = 11;
    private static final int CHAR_W = QuillCanvas.CHAR_W;
    private static final int SCROLLBAR = 8;
    private static final int PAD = 3;
    private static final int FIND_H = 20;
    private static final int MAX_SUGGESTIONS = 8;

    private final QuillScreen screen;
    private @Nullable OpenFile file;

    private int x;
    private int y;
    private int w;
    private int h;

    private boolean dragging;
    private boolean draggingScrollbar;
    private int dragGrabOffset;
    private long lastClick;
    private int clickCount;
    private @Nullable Pos lastClickPos;
    private double lastMouseX;
    private double lastMouseY;
    private long blinkStart = Util.getMillis();

    private boolean findOpen;
    private boolean replaceOpen;
    final QuillField findField = new QuillField(200);
    final QuillField replaceField = new QuillField(200);
    private boolean matchCase;

    private List<String> suggestions = List.of();
    private int suggestion;
    private QuillCompletion.@Nullable Context suggestionContext;

    QuillEditorView(QuillScreen screen) {
        this.screen = screen;
    }

    void setFile(@Nullable OpenFile file) {
        if (this.file == file) return;
        this.file = file;
        dragging = false;
        closeSuggestions();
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

    boolean findOpen() {
        return findOpen;
    }

    private int gutterWidth(QuillDocument document) {
        var digits = Math.max(3, String.valueOf(document.lineCount()).length());
        return digits * CHAR_W + 14;
    }

    private int textLeft(QuillDocument document) {
        return x + gutterWidth(document) + 4;
    }

    private int textTop() {
        return y + PAD;
    }

    private int rows() {
        return Math.max(1, (h - PAD) / LINE_H);
    }

    private int columns(QuillDocument document) {
        return Math.max(1, (x + w - SCROLLBAR - 2 - textLeft(document)) / CHAR_W);
    }

    private Pos positionAt(QuillDocument document, OpenFile file, double mx, double my) {
        var line = file.scrollLine + (int) Math.floor((my - textTop()) / LINE_H);
        line = Math.max(0, Math.min(document.lineCount() - 1, line));
        var visual = file.scrollColumn + (int) Math.round((mx - textLeft(document)) / CHAR_W);
        return new Pos(line, document.columnAt(line, Math.max(0, visual)));
    }

    void scrollToCursor() {
        var file = this.file;
        if (file == null || file.loading) return;
        var document = file.document;
        var cursor = document.cursor();
        var rows = rows();
        var margin = Math.min(3, rows / 4);
        if (cursor.line() < file.scrollLine + margin) file.scrollLine = Math.max(0, cursor.line() - margin);
        if (cursor.line() > file.scrollLine + rows - 1 - margin) file.scrollLine = cursor.line() - rows + 1 + margin;

        var visual = document.visualColumn(cursor.line(), cursor.column());
        var columns = columns(document);
        if (visual < file.scrollColumn + 2) file.scrollColumn = Math.max(0, visual - 4);
        if (visual > file.scrollColumn + columns - 3) file.scrollColumn = visual - columns + 4;
        clampScroll(file);
    }

    private void clampScroll(OpenFile file) {
        var maxLine = Math.max(0, file.document.lineCount() - Math.max(1, rows() / 2));
        file.scrollLine = Math.max(0, Math.min(maxLine, file.scrollLine));
        file.scrollColumn = Math.max(0, file.scrollColumn);
    }

    void goToLine(int line) {
        var file = this.file;
        if (file == null || file.loading) return;
        var document = file.document;
        var target = Math.max(0, Math.min(document.lineCount() - 1, line));
        document.moveTo(new Pos(target, 0), false);
        document.home(false);
        file.scrollLine = Math.max(0, target - rows() / 3);
        scrollToCursor();
        blinkStart = Util.getMillis();
    }

    void render(GuiGraphics graphics, QuillCanvas canvas, int mx, int my, boolean focused, int zoom, int windowH) {
        var font = screen.font();
        graphics.fill(x, y, x + w, y + h, QuillTheme.EDITOR);

        var file = this.file;
        if (file == null) {
            renderWelcome(graphics);
            return;
        }
        if (file.loading) {
            graphics.drawString(font, screen.text("loading", "/" + file.path), x + 16, y + 16, QuillTheme.TEXT_DIM, false);
            return;
        }
        var error = file.error;
        if (error != null) {
            graphics.drawString(font, error, x + 16, y + 16, QuillTheme.ERROR, false);
            return;
        }

        var document = file.document;
        clampScroll(file);
        var rows = rows();
        var columns = columns(document);
        var left = textLeft(document);
        var gutter = gutterWidth(document);
        var cursor = document.cursor();
        var selStart = document.selectionStart();
        var selEnd = document.selectionEnd();
        var hasSelection = document.hasSelection();
        var language = file.language();
        var problem = file.problem;
        var query = findOpen ? findField.text() : "";

        QuillCanvas.scissor(graphics, zoom, windowH, x, y, w - SCROLLBAR, h);

        var colours = new int[256];
        for (var row = 0; row < rows; row++) {
            var line = file.scrollLine + row;
            if (line >= document.lineCount()) break;
            var ly = textTop() + row * LINE_H;
            var text = document.line(line);

            if (line == cursor.line() && !hasSelection) graphics.fill(x, ly, x + w - SCROLLBAR, ly + LINE_H, QuillTheme.CURRENT_LINE);

            if (hasSelection && line >= selStart.line() && line <= selEnd.line()) {
                var from = line == selStart.line() ? document.visualColumn(line, selStart.column()) : 0;
                var to = line == selEnd.line() ? document.visualColumn(line, selEnd.column()) : document.visualColumn(line, text.length()) + 1;
                fillColumns(graphics, file, left, ly, from, to, columns, focused ? QuillTheme.SELECTION : QuillTheme.SELECTION_INACTIVE);
            }

            if (!query.isEmpty()) {
                var haystack = matchCase ? text : text.toLowerCase(Locale.ROOT);
                var needle = matchCase ? query : query.toLowerCase(Locale.ROOT);
                var index = haystack.indexOf(needle);
                while (index >= 0) {
                    var current = hasSelection && selStart.equals(new Pos(line, index)) && selEnd.equals(new Pos(line, index + needle.length()));
                    fillColumns(graphics, file, left, ly, document.visualColumn(line, index), document.visualColumn(line, index + needle.length()),
                        columns, current ? QuillTheme.MATCH_CURRENT : QuillTheme.MATCH);
                    index = haystack.indexOf(needle, index + Math.max(1, needle.length()));
                }
            }

            var indent = 0;
            while (indent < text.length() && (text.charAt(indent) == ' ' || text.charAt(indent) == '\t')) indent++;
            var indentWidth = text.isBlank() ? 0 : document.visualColumn(line, indent);
            var unit = document.usesTabs() ? document.tabWidth() : document.indentUnit().length();
            for (var level = unit; level < indentWidth; level += unit) {
                var gx = left + (level - file.scrollColumn) * CHAR_W;
                if (gx >= left && gx < x + w - SCROLLBAR) graphics.fill(gx, ly, gx + 1, ly + LINE_H, QuillTheme.INDENT_GUIDE);
            }

            if (colours.length < text.length()) colours = new int[text.length() * 2];
            var lineColours = colours;
            Arrays.fill(lineColours, 0, text.length(), QuillTheme.TEXT);
            if (language != null) {
                language.lex(text, file.lex.stateAt(line), (start, end, kind) -> {
                    var colour = QuillTheme.token(kind);
                    for (var i = start; i < end; i++) lineColours[i] = colour;
                });
            }
            var visual = 0;
            for (var i = 0; i < text.length(); i++) {
                var c = text.charAt(i);
                if (c == '\t') {
                    visual = (visual / document.tabWidth() + 1) * document.tabWidth();
                    continue;
                }
                if (visual >= file.scrollColumn && visual < file.scrollColumn + columns + 1) {
                    canvas.glyph(left + (visual - file.scrollColumn) * CHAR_W, ly + 1, c, lineColours[i]);
                }
                visual++;
                if (visual > file.scrollColumn + columns + 1) break;
            }
        }

        canvas.flush(graphics);

        if (problem != null) {
            var line = problem.line() - 1;
            if (line >= file.scrollLine && line < file.scrollLine + rows && line < document.lineCount()) {
                var text = document.line(line);
                var first = 0;
                while (first < text.length() && Character.isWhitespace(text.charAt(first))) first++;
                var from = document.visualColumn(line, first);
                var to = Math.max(from + 2, document.visualColumn(line, text.length()));
                var ly = textTop() + (line - file.scrollLine) * LINE_H;
                var startX = Math.max(left, left + (from - file.scrollColumn) * CHAR_W);
                var endX = Math.min(x + w - SCROLLBAR, left + (to - file.scrollColumn) * CHAR_W);
                for (var px = startX; px < endX; px++) {
                    var offset = (px / 2) % 2;
                    graphics.fill(px, ly + LINE_H - 2 + offset, px + 1, ly + LINE_H - 1 + offset, QuillTheme.ERROR);
                }
            }
        }

        if (language != null) renderBracketMatch(graphics, file, left, rows, columns);

        if (focused && (Util.getMillis() - blinkStart) / 530 % 2 == 0) {
            var visual = document.visualColumn(cursor.line(), cursor.column());
            var row = cursor.line() - file.scrollLine;
            if (row >= 0 && row < rows && visual >= file.scrollColumn && visual <= file.scrollColumn + columns) {
                var cx = left + (visual - file.scrollColumn) * CHAR_W;
                var cy = textTop() + row * LINE_H;
                graphics.fill(cx, cy, cx + 1, cy + LINE_H, QuillTheme.CURSOR);
            }
        }

        graphics.fill(x, y, x + gutter, y + h, QuillTheme.EDITOR);
        for (var row = 0; row < rows; row++) {
            var line = file.scrollLine + row;
            if (line >= document.lineCount()) break;
            var number = String.valueOf(line + 1);
            var ly = textTop() + row * LINE_H;
            canvas.text(x + gutter - 6 - number.length() * CHAR_W, ly + 1, number,
                line == cursor.line() ? QuillTheme.GUTTER_ACTIVE : QuillTheme.GUTTER);
            if (problem != null && problem.line() - 1 == line) QuillCanvas.icon(graphics, QuillCanvas.ICON_DOT, x + 3, ly + 3, QuillTheme.ERROR);
        }
        canvas.flush(graphics);
        QuillCanvas.endScissor(graphics);

        renderScrollbar(graphics, file, rows, mx, my);
        if (findOpen) renderFind(graphics, mx, my);
        if (!suggestions.isEmpty() && focused) renderSuggestions(graphics, file, left);
    }

    private void fillColumns(GuiGraphics graphics, OpenFile file, int left, int ly, int from, int to, int columns, int colour) {
        var start = Math.max(from, file.scrollColumn);
        var end = Math.min(to, file.scrollColumn + columns + 1);
        if (end <= start) return;
        graphics.fill(left + (start - file.scrollColumn) * CHAR_W, ly, left + (end - file.scrollColumn) * CHAR_W, ly + LINE_H, colour);
    }

    private void renderWelcome(GuiGraphics graphics) {
        var font = screen.font();
        var cx = x + w / 2;
        var top = y + Math.max(20, h / 2 - 50);
        QuillScreen.drawCentred(graphics, font, screen.text("welcome.title"), cx, top, QuillTheme.TEXT);
        QuillScreen.drawCentred(graphics, font, screen.text("welcome.hint"), cx, top + 14, QuillTheme.TEXT_DIM);
        String[][] keys = {
            { "Ctrl+N", "welcome.new" }, { "Ctrl+S", "welcome.save" }, { "F5", "welcome.run" },
            { "Ctrl+F", "welcome.find" }, { "Ctrl+`", "welcome.terminal" }, { "Esc", "welcome.close" },
        };
        var ky = top + 36;
        for (var key : keys) {
            var label = screen.text(key[1]);
            var keyWidth = font.width(key[0]);
            graphics.drawString(font, key[0], cx - 8 - keyWidth, ky, QuillTheme.ACCENT, false);
            graphics.drawString(font, label, cx + 8, ky, QuillTheme.TEXT_DIM, false);
            ky += 12;
        }
    }

    private void renderBracketMatch(GuiGraphics graphics, OpenFile file, int left, int rows, int columns) {
        var document = file.document;
        var cursor = document.cursor();
        var line = document.line(cursor.line());
        Pos at = null;
        if (cursor.column() > 0 && isBracket(line.charAt(cursor.column() - 1))) {
            at = new Pos(cursor.line(), cursor.column() - 1);
        } else if (cursor.column() < line.length() && isBracket(line.charAt(cursor.column()))) {
            at = cursor;
        }
        if (at == null) return;
        var match = matchBracket(document, at);
        if (match == null) return;
        for (var pos : new Pos[]{ at, match }) {
            var row = pos.line() - file.scrollLine;
            var visual = document.visualColumn(pos.line(), pos.column());
            if (row < 0 || row >= rows || visual < file.scrollColumn || visual > file.scrollColumn + columns) continue;
            var bx = left + (visual - file.scrollColumn) * CHAR_W;
            var by = textTop() + row * LINE_H;
            QuillCanvas.outline(graphics, bx - 1, by, CHAR_W + 2, LINE_H, QuillTheme.BRACKET_MATCH);
        }
    }

    private static boolean isBracket(char c) {
        return "()[]{}".indexOf(c) >= 0;
    }

    private static @Nullable Pos matchBracket(QuillDocument document, Pos at) {
        var open = document.line(at.line()).charAt(at.column());
        var index = "([{)]}".indexOf(open);
        if (index < 0) return null;
        var forward = index < 3;
        var close = "([{)]}".charAt(forward ? index + 3 : index - 3);
        var depth = 0;
        var line = at.line();
        var column = at.column();
        for (var steps = 0; steps < 200_000; steps++) {
            var text = document.line(line);
            if (column >= 0 && column < text.length()) {
                var c = text.charAt(column);
                if (c == open) {
                    depth++;
                } else if (c == close) {
                    depth--;
                    if (depth == 0) return new Pos(line, column);
                }
            }
            if (forward) {
                column++;
                if (column >= text.length()) {
                    line++;
                    column = 0;
                    if (line >= document.lineCount() || line > at.line() + 2000) return null;
                }
            } else {
                column--;
                if (column < 0) {
                    line--;
                    if (line < 0 || line < at.line() - 2000) return null;
                    column = document.line(line).length() - 1;
                }
            }
        }
        return null;
    }

    private int scrollbarThumb(int rows, int lineCount, int[] out) {
        var total = lineCount + rows / 2;
        var trackTop = y + 2;
        var trackH = h - 4;
        var thumbH = Math.max(12, (int) ((long) trackH * rows / Math.max(rows, total)));
        var file = this.file;
        var scroll = file == null ? 0 : file.scrollLine;
        var maxScroll = Math.max(1, lineCount - Math.max(1, rows / 2));
        var thumbY = trackTop + (int) ((long) (trackH - thumbH) * scroll / maxScroll);
        out[0] = thumbY;
        out[1] = thumbH;
        return trackH;
    }

    private void renderScrollbar(GuiGraphics graphics, OpenFile file, int rows, int mx, int my) {
        var lineCount = file.document.lineCount();
        if (lineCount <= rows / 2) return;
        var thumb = new int[2];
        scrollbarThumb(rows, lineCount, thumb);
        var sx = x + w - SCROLLBAR;
        var hot = draggingScrollbar || (mx >= sx && mx < x + w && my >= y && my < y + h);
        graphics.fill(sx + 2, thumb[0], sx + SCROLLBAR - 2, thumb[0] + thumb[1], hot ? 0x66FFFFFF : 0x33FFFFFF);
        var problem = file.problem;
        if (problem != null) {
            var my2 = y + 2 + (int) ((long) (h - 4) * (problem.line() - 1) / Math.max(1, lineCount));
            graphics.fill(sx + 1, my2, sx + SCROLLBAR - 1, my2 + 2, QuillTheme.ERROR);
        }
    }

    void openFind(boolean replace) {
        var file = this.file;
        findOpen = true;
        replaceOpen = replace;
        if (file != null && !file.loading && file.document.hasSelection()) {
            var selected = file.document.selectedText();
            if (selected.indexOf('\n') < 0) findField.setText(selected);
        }
        findField.selectAll();
        screen.focusFind(false);
    }

    void closeFind() {
        findOpen = false;
        replaceOpen = false;
    }

    private int findX() {
        return x + w - SCROLLBAR - findWidth() - 4;
    }

    private int findWidth() {
        return Math.min(320, Math.max(160, w - 60));
    }

    private int findHeight() {
        return replaceOpen ? FIND_H * 2 + 2 : FIND_H;
    }

    boolean findContains(double mx, double my) {
        return findOpen && mx >= findX() && mx < findX() + findWidth() && my >= y + 2 && my < y + 2 + findHeight();
    }

    private void renderFind(GuiGraphics graphics, int mx, int my) {
        var font = screen.font();
        var fx = findX();
        var fy = y + 2;
        var fw = findWidth();
        graphics.fill(fx, fy, fx + fw, fy + findHeight(), QuillTheme.MENU);
        QuillCanvas.outline(graphics, fx, fy, fw, findHeight(), QuillTheme.MENU_BORDER);

        var buttonsW = 18 * 4 + 44;
        var fieldW = fw - buttonsW - 8;
        graphics.fill(fx + 4, fy + 3, fx + 4 + fieldW, fy + FIND_H - 3, QuillTheme.INPUT);
        findField.render(graphics, font, fx + 7, fy + 6, fieldW - 6, screen.focus() == QuillScreen.Focus.FIND, screen.text("find.hint"));

        var bx = fx + 4 + fieldW + 2;
        var caseHot = mx >= bx && mx < bx + 18 && my >= fy && my < fy + FIND_H;
        if (matchCase) graphics.fill(bx + 1, fy + 3, bx + 17, fy + FIND_H - 3, QuillTheme.ACCENT_DIM);
        if (caseHot) graphics.fill(bx + 1, fy + 3, bx + 17, fy + FIND_H - 3, QuillTheme.HOVER);
        graphics.drawString(font, "Aa", bx + 3, fy + 6, matchCase ? QuillTheme.TEXT : QuillTheme.TEXT_DIM, false);
        bx += 18;

        var file = this.file;
        var count = file == null || file.loading || findField.text().isEmpty() ? 0 : file.document.countMatches(findField.text(), matchCase, 10000);
        var countText = findField.text().isEmpty() ? "" : count == 0 ? screen.text("find.none") : screen.text("find.count", count);
        graphics.drawString(font, font.plainSubstrByWidth(countText, 42), bx + 2, fy + 6, count == 0 && !countText.isEmpty() ? QuillTheme.ERROR : QuillTheme.TEXT_DIM, false);
        bx += 44;

        iconButton(graphics, QuillCanvas.ICON_UP, bx, fy, mx, my);
        bx += 18;
        iconButton(graphics, QuillCanvas.ICON_DOWN, bx, fy, mx, my);
        bx += 18;
        iconButton(graphics, QuillCanvas.ICON_CLOSE, bx, fy, mx, my);

        if (replaceOpen) {
            var ry = fy + FIND_H + 2;
            graphics.fill(fx + 4, ry + 1, fx + 4 + fieldW, ry + FIND_H - 5, QuillTheme.INPUT);
            replaceField.render(graphics, font, fx + 7, ry + 4, fieldW - 6, screen.focus() == QuillScreen.Focus.REPLACE, screen.text("replace.hint"));
            var rx = fx + 4 + fieldW + 4;
            textButton(graphics, screen.text("replace.one"), rx, ry, 52, mx, my);
            textButton(graphics, screen.text("replace.all"), rx + 56, ry, 52, mx, my);
        }
    }

    private void iconButton(GuiGraphics graphics, String[] icon, int bx, int fy, int mx, int my) {
        if (mx >= bx && mx < bx + 18 && my >= fy && my < fy + FIND_H) graphics.fill(bx + 1, fy + 3, bx + 17, fy + FIND_H - 3, QuillTheme.HOVER);
        QuillCanvas.icon(graphics, icon, bx + 9 - icon[0].length() / 2, fy + FIND_H / 2 - icon.length / 2, QuillTheme.TEXT_DIM);
    }

    private void textButton(GuiGraphics graphics, String label, int bx, int by, int bw, int mx, int my) {
        var hot = mx >= bx && mx < bx + bw && my >= by && my < by + FIND_H - 4;
        graphics.fill(bx, by + 1, bx + bw, by + FIND_H - 5, hot ? QuillTheme.BUTTON_HOVER : QuillTheme.BUTTON);
        var font = screen.font();
        QuillScreen.drawCentred(graphics, font, font.plainSubstrByWidth(label, bw - 4), bx + bw / 2, by + 5, QuillTheme.TEXT);
    }

    private boolean findClicked(double mx, double my) {
        var font = screen.font();
        var fx = findX();
        var fy = y + 2;
        var fw = findWidth();
        var buttonsW = 18 * 4 + 44;
        var fieldW = fw - buttonsW - 8;

        if (my < fy + FIND_H) {
            if (mx < fx + 4 + fieldW) {
                screen.focusFind(false);
                findField.click(font, fx + 7, mx, Screen.hasShiftDown());
                return true;
            }
            var bx = fx + 4 + fieldW + 2;
            if (mx < bx + 18) {
                matchCase = !matchCase;
            } else if (mx >= bx + 18 + 44 && mx < bx + 18 + 44 + 18) {
                findNext(false);
            } else if (mx >= bx + 18 + 44 + 18 && mx < bx + 18 + 44 + 36) {
                findNext(true);
            } else if (mx >= bx + 18 + 44 + 36) {
                closeFind();
                screen.focusEditor();
            }
            return true;
        }

        if (replaceOpen) {
            if (mx < fx + 4 + fieldW) {
                screen.focusFind(true);
                replaceField.click(font, fx + 7, mx, Screen.hasShiftDown());
            } else {
                var rx = fx + 4 + fieldW + 4;
                if (mx >= rx && mx < rx + 52) {
                    replaceOne();
                } else if (mx >= rx + 56 && mx < rx + 108) {
                    replaceAll();
                }
            }
        }
        return true;
    }

    void findNext(boolean forward) {
        var file = this.file;
        if (file == null || file.loading) return;
        var document = file.document;
        var from = forward ? document.selectionEnd() : document.selectionStart();
        var match = document.find(findField.text(), from, forward, matchCase);
        if (match == null) return;
        document.select(match.start(), match.end());
        scrollToCursor();
    }

    void findAsYouType() {
        var file = this.file;
        if (file == null || file.loading || findField.text().isEmpty()) return;
        var document = file.document;
        var match = document.find(findField.text(), document.selectionStart(), true, matchCase);
        if (match == null) return;
        document.select(match.start(), match.end());
        scrollToCursor();
    }

    private void replaceOne() {
        var file = this.file;
        if (file == null || file.loading || findField.text().isEmpty()) return;
        var document = file.document;
        var selected = document.selectedText();
        var matches = matchCase ? selected.equals(findField.text()) : selected.equalsIgnoreCase(findField.text());
        if (matches) document.paste(replaceField.text());
        findNext(true);
    }

    private void replaceAll() {
        var file = this.file;
        if (file == null || file.loading || findField.text().isEmpty()) return;
        var count = file.document.replaceAll(findField.text(), replaceField.text(), matchCase);
        screen.showMessage(screen.text("replace.done", count));
    }

    boolean findKeyPressed(int key, int scancode, boolean replace) {
        switch (key) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (replace) {
                    if (Screen.hasControlDown()) {
                        replaceAll();
                    } else {
                        replaceOne();
                    }
                } else {
                    findNext(!Screen.hasShiftDown());
                }
                return true;
            }
            case GLFW.GLFW_KEY_TAB -> {
                if (replaceOpen) screen.focusFind(!replace);
                return true;
            }
            case GLFW.GLFW_KEY_DOWN -> {
                findNext(true);
                return true;
            }
            case GLFW.GLFW_KEY_UP -> {
                findNext(false);
                return true;
            }
            default -> {
                var field = replace ? replaceField : findField;
                var before = field.text();
                var used = field.keyPressed(key, scancode);
                if (!replace && !before.equals(field.text())) findAsYouType();
                return used;
            }
        }
    }

    boolean findCharTyped(char c, boolean replace) {
        var field = replace ? replaceField : findField;
        if (!field.charTyped(c)) return false;
        if (!replace) findAsYouType();
        return true;
    }

    private void updateSuggestions() {
        var file = this.file;
        var language = file == null ? null : file.language();
        if (file == null || file.loading || language == null || file.document.hasSelection()) {
            closeSuggestions();
            return;
        }
        var document = file.document;
        var cursor = document.cursor();
        var line = document.line(cursor.line());
        var inCode = new boolean[]{ true };
        var state = file.lex.stateAt(cursor.line());
        if (state != LuaLexer.NORMAL) {
            closeSuggestions();
            return;
        }
        language.lex(line, state, (start, end, kind) -> {
            if ((kind == LuaLexer.Kind.COMMENT || kind == LuaLexer.Kind.STRING) && cursor.column() > start && cursor.column() <= end) inCode[0] = false;
        });
        if (!inCode[0]) {
            closeSuggestions();
            return;
        }

        var context = QuillCompletion.context(line, cursor.column());
        if (context.api().isEmpty() && context.prefix().length() < 2) {
            closeSuggestions();
            return;
        }
        var found = QuillCompletion.suggest(context, document, MAX_SUGGESTIONS, language);
        if (found.isEmpty()) {
            closeSuggestions();
            return;
        }
        var previous = suggestions.isEmpty() ? null : suggestions.get(Math.min(suggestion, suggestions.size() - 1));
        suggestions = found;
        suggestion = previous == null ? 0 : Math.max(0, found.indexOf(previous));
        suggestionContext = context;
    }

    void closeSuggestions() {
        suggestions = List.of();
        suggestion = 0;
        suggestionContext = null;
    }

    private void acceptSuggestion() {
        var file = this.file;
        var context = suggestionContext;
        if (file == null || context == null || suggestions.isEmpty()) return;
        var document = file.document;
        var cursor = document.cursor();
        document.complete(new Pos(cursor.line(), context.start()), suggestions.get(suggestion));
        closeSuggestions();
        scrollToCursor();
    }

    private int[] suggestionBox(OpenFile file, int left) {
        var document = file.document;
        var cursor = document.cursor();
        var context = suggestionContext;
        var start = context == null ? cursor.column() : context.start();
        var visual = document.visualColumn(cursor.line(), start);
        var bx = left + (visual - file.scrollColumn) * CHAR_W - 4;
        var by = textTop() + (cursor.line() - file.scrollLine + 1) * LINE_H + 1;
        var font = screen.font();
        var bw = 80;
        for (var item : suggestions) bw = Math.max(bw, font.width(item) + 16);
        var bh = suggestions.size() * 11 + 4;
        if (by + bh > y + h) by = textTop() + (cursor.line() - file.scrollLine) * LINE_H - bh - 1;
        bx = Math.max(x, Math.min(bx, x + w - SCROLLBAR - bw));
        return new int[]{ bx, by, bw, bh };
    }

    private void renderSuggestions(GuiGraphics graphics, OpenFile file, int left) {
        var box = suggestionBox(file, left);
        var font = screen.font();
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200);
        graphics.fill(box[0], box[1], box[0] + box[2], box[1] + box[3], QuillTheme.MENU);
        QuillCanvas.outline(graphics, box[0], box[1], box[2], box[3], QuillTheme.MENU_BORDER);
        for (var i = 0; i < suggestions.size(); i++) {
            var iy = box[1] + 2 + i * 11;
            if (i == suggestion) graphics.fill(box[0] + 1, iy, box[0] + box[2] - 1, iy + 11, QuillTheme.ROW_SELECTED);
            graphics.drawString(font, suggestions.get(i), box[0] + 6, iy + 2, i == suggestion ? QuillTheme.TEXT : QuillTheme.TEXT_DIM, false);
        }
        graphics.pose().popPose();
    }

    private boolean suggestionClicked(double mx, double my) {
        var file = this.file;
        if (file == null || suggestions.isEmpty()) return false;
        var box = suggestionBox(file, textLeft(file.document));
        if (mx < box[0] || my < box[1] || mx >= box[0] + box[2] || my >= box[1] + box[3]) return false;
        var index = (int) ((my - box[1] - 2) / 11);
        if (index >= 0 && index < suggestions.size()) {
            suggestion = index;
            acceptSuggestion();
        }
        return true;
    }

    boolean mouseClicked(double mx, double my, int button) {
        lastMouseX = mx;
        lastMouseY = my;
        if (findContains(mx, my)) return findClicked(mx, my);
        if (suggestionClicked(mx, my)) return true;
        closeSuggestions();

        var file = this.file;
        if (file == null || file.loading || file.error != null) return contains(mx, my);
        var document = file.document;

        if (mx >= x + w - SCROLLBAR && button == 0) {
            var thumb = new int[2];
            var trackH = scrollbarThumb(rows(), document.lineCount(), thumb);
            if (my >= thumb[0] && my < thumb[0] + thumb[1]) {
                draggingScrollbar = true;
                dragGrabOffset = (int) my - thumb[0];
            } else {
                var page = rows() - 1;
                file.scrollLine += my < thumb[0] ? -page : page;
                clampScroll(file);
                if (trackH <= 0) return true;
            }
            return true;
        }

        var pos = positionAt(document, file, mx, my);
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            var inside = document.hasSelection() && !pos.isBefore(document.selectionStart()) && pos.isBefore(document.selectionEnd());
            if (!inside) document.moveTo(pos, false);
            screen.editorContextMenu(mx, my);
            return true;
        }
        if (button != 0) return true;

        if (mx < textLeft(document) - 2) {
            if (Screen.hasShiftDown()) {
                document.selectLines(document.anchor().line(), pos.line());
            } else {
                document.selectLines(pos.line(), pos.line());
            }
            dragging = true;
            clickCount = 3;
            blinkStart = Util.getMillis();
            return true;
        }

        var now = Util.getMillis();
        var near = lastClickPos != null && lastClickPos.line() == pos.line() && Math.abs(lastClickPos.column() - pos.column()) <= 1;
        clickCount = near && now - lastClick < 400 ? Math.min(3, clickCount + 1) : 1;
        lastClick = now;
        lastClickPos = pos;

        switch (clickCount) {
            case 2 -> document.selectWord(pos);
            case 3 -> document.selectLines(pos.line(), pos.line());
            default -> document.moveTo(pos, Screen.hasShiftDown());
        }
        dragging = true;
        blinkStart = now;
        return true;
    }

    void mouseDragged(double mx, double my) {
        lastMouseX = mx;
        lastMouseY = my;
        var file = this.file;
        if (file == null || file.loading) return;
        var document = file.document;

        if (draggingScrollbar) {
            var thumb = new int[2];
            var trackH = scrollbarThumb(rows(), document.lineCount(), thumb);
            var maxScroll = Math.max(1, document.lineCount() - Math.max(1, rows() / 2));
            var travel = Math.max(1, trackH - thumb[1]);
            file.scrollLine = (int) ((long) ((int) my - dragGrabOffset - (y + 2)) * maxScroll / travel);
            clampScroll(file);
            return;
        }
        if (!dragging) return;
        extendDrag(file, mx, my);
    }

    private void extendDrag(OpenFile file, double mx, double my) {
        var document = file.document;
        var pos = positionAt(document, file, mx, my);
        if (clickCount == 3) {
            document.selectLines(document.anchor().line(), pos.line());
            if (pos.line() < document.anchor().line()) document.select(document.selectionEnd(), new Pos(pos.line(), 0));
        } else {
            var anchor = document.anchor();
            document.select(anchor, pos);
        }
        blinkStart = Util.getMillis();
    }

    void mouseReleased() {
        dragging = false;
        draggingScrollbar = false;
    }

    boolean mouseScrolled(double mx, double my, double delta) {
        var file = this.file;
        if (file == null || file.loading) return contains(mx, my);
        if (Screen.hasShiftDown()) {
            file.scrollColumn = Math.max(0, file.scrollColumn - (int) Math.signum(delta) * 6);
        } else {
            file.scrollLine -= (int) Math.signum(delta) * 3;
        }
        clampScroll(file);
        closeSuggestions();
        return true;
    }

    void tick() {
        var file = this.file;
        if (!dragging || file == null || file.loading) return;
        if (lastMouseY < y) {
            file.scrollLine -= 1;
        } else if (lastMouseY >= y + h) {
            file.scrollLine += 1;
        } else {
            return;
        }
        clampScroll(file);
        extendDrag(file, lastMouseX, Math.max(y, Math.min(y + h - 1, lastMouseY)));
    }

    boolean keyPressed(int key, int scancode) {
        var file = this.file;
        if (file == null || file.loading || file.error != null) return false;
        var document = file.document;
        var ctrl = Screen.hasControlDown();
        var shift = Screen.hasShiftDown();
        var alt = Screen.hasAltDown();

        if (!suggestions.isEmpty()) {
            switch (key) {
                case GLFW.GLFW_KEY_UP -> {
                    suggestion = Math.floorMod(suggestion - 1, suggestions.size());
                    return true;
                }
                case GLFW.GLFW_KEY_DOWN -> {
                    suggestion = Math.floorMod(suggestion + 1, suggestions.size());
                    return true;
                }
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_TAB -> {
                    acceptSuggestion();
                    return true;
                }
                case GLFW.GLFW_KEY_ESCAPE -> {
                    closeSuggestions();
                    return true;
                }
                default -> {
                }
            }
        }

        var handled = true;
        var edited = false;
        if (ctrl && !alt) {
            switch (KeyConverter.physicalToActual(key, scancode)) {
                case GLFW.GLFW_KEY_A -> document.selectAll();
                case GLFW.GLFW_KEY_C -> copy(false);
                case GLFW.GLFW_KEY_X -> {
                    copy(true);
                    edited = true;
                }
                case GLFW.GLFW_KEY_V -> {
                    var clipboard = Minecraft.getInstance().keyboardHandler.getClipboard();
                    if (!clipboard.isEmpty()) document.paste(clipboard);
                    edited = true;
                }
                case GLFW.GLFW_KEY_Z -> {
                    if (shift) {
                        document.redo();
                    } else {
                        document.undo();
                    }
                }
                case GLFW.GLFW_KEY_Y -> document.redo();
                case GLFW.GLFW_KEY_D -> selectNextOccurrence(document);
                case GLFW.GLFW_KEY_L -> document.selectLines(document.selectionStart().line(), document.selectionEnd().line());
                case GLFW.GLFW_KEY_SLASH -> {
                    document.toggleComment();
                    edited = true;
                }
                case GLFW.GLFW_KEY_K -> {
                    if (!shift) return false;
                    document.deleteLines();
                    edited = true;
                }
                case GLFW.GLFW_KEY_RIGHT_BRACKET -> {
                    document.indent();
                    edited = true;
                }
                case GLFW.GLFW_KEY_LEFT_BRACKET -> {
                    document.outdent();
                    edited = true;
                }
                case GLFW.GLFW_KEY_SPACE -> {
                    forceSuggestions();
                    return true;
                }
                default -> handled = false;
            }
            if (handled) {
                after(edited);
                return true;
            }
        }

        handled = true;
        switch (key) {
            case GLFW.GLFW_KEY_LEFT -> document.moveLeft(ctrl, shift);
            case GLFW.GLFW_KEY_RIGHT -> document.moveRight(ctrl, shift);
            case GLFW.GLFW_KEY_UP -> {
                if (alt && shift) {
                    document.copyLines(-1);
                    edited = true;
                } else if (alt) {
                    document.moveLines(-1);
                    edited = true;
                } else if (ctrl) {
                    file.scrollLine = Math.max(0, file.scrollLine - 1);
                    return true;
                } else {
                    document.moveVertical(-1, shift);
                }
            }
            case GLFW.GLFW_KEY_DOWN -> {
                if (alt && shift) {
                    document.copyLines(1);
                    edited = true;
                } else if (alt) {
                    document.moveLines(1);
                    edited = true;
                } else if (ctrl) {
                    file.scrollLine += 1;
                    clampScroll(file);
                    return true;
                } else {
                    document.moveVertical(1, shift);
                }
            }
            case GLFW.GLFW_KEY_HOME -> {
                if (ctrl) {
                    document.moveTo(new Pos(0, 0), shift);
                } else {
                    document.home(shift);
                }
            }
            case GLFW.GLFW_KEY_END -> {
                if (ctrl) {
                    document.moveTo(document.end(), shift);
                } else {
                    document.lineEnd(shift);
                }
            }
            case GLFW.GLFW_KEY_PAGE_UP -> {
                document.moveVertical(-(rows() - 1), shift);
                file.scrollLine -= rows() - 1;
            }
            case GLFW.GLFW_KEY_PAGE_DOWN -> {
                document.moveVertical(rows() - 1, shift);
                file.scrollLine += rows() - 1;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (ctrl) {
                    document.insertLine(shift);
                } else {
                    document.newline();
                }
                edited = true;
            }
            case GLFW.GLFW_KEY_BACKSPACE -> {
                document.backspace(ctrl);
                edited = true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
                if (shift && !document.hasSelection()) {
                    copy(true);
                } else {
                    document.delete(ctrl);
                }
                edited = true;
            }
            case GLFW.GLFW_KEY_TAB -> {
                if (shift) {
                    document.outdent();
                } else {
                    document.indent();
                }
                edited = true;
            }
            case GLFW.GLFW_KEY_ESCAPE -> {
                if (findOpen) {
                    closeFind();
                    return true;
                }
                if (document.hasSelection()) {
                    document.moveTo(document.cursor(), false);
                    return true;
                }
                return false;
            }
            default -> handled = false;
        }
        if (!handled) return false;

        if (edited) {
            updateSuggestions();
        } else {
            closeSuggestions();
        }
        after(false);
        return true;
    }

    private void after(boolean edited) {
        if (edited) closeSuggestions();
        var file = this.file;
        if (file != null) clampScroll(file);
        scrollToCursor();
        blinkStart = Util.getMillis();
    }

    void clipboardAction(int action) {
        var file = this.file;
        if (file == null || file.loading || file.error != null) return;
        switch (action) {
            case 0 -> copy(true);
            case 1 -> copy(false);
            default -> {
                var clipboard = Minecraft.getInstance().keyboardHandler.getClipboard();
                if (!clipboard.isEmpty()) file.document.paste(clipboard);
            }
        }
        after(action != 1);
    }

    private void forceSuggestions() {
        var file = this.file;
        if (file == null || file.loading) return;
        var document = file.document;
        var cursor = document.cursor();
        var context = QuillCompletion.context(document.line(cursor.line()), cursor.column());
        var language = file.language();
        var found = QuillCompletion.suggest(context, document, MAX_SUGGESTIONS, language == null ? CodeLanguage.LUA : language);
        suggestions = found;
        suggestion = 0;
        suggestionContext = found.isEmpty() ? null : context;
    }

    private void selectNextOccurrence(QuillDocument document) {
        if (!document.hasSelection()) {
            document.selectWord(document.cursor());
            return;
        }
        var selected = document.selectedText();
        if (selected.indexOf('\n') >= 0) return;
        var match = document.find(selected, document.selectionEnd(), true, true);
        if (match != null) document.select(match.start(), match.end());
    }

    private void copy(boolean cut) {
        var file = this.file;
        if (file == null) return;
        var document = file.document;
        String text;
        if (document.hasSelection()) {
            text = document.selectedText();
            if (cut) document.deleteSelection();
        } else {
            text = document.line(document.cursor().line()) + "\n";
            if (cut) document.deleteLines();
        }
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
    }

    boolean charTyped(char c, int modifiers) {
        var file = this.file;
        if (file == null || file.loading || file.error != null) return false;
        if (c < ' ' || c == 127 || (Screen.hasControlDown() && !Screen.hasAltDown())) return false;
        file.document.type(String.valueOf(c), true);
        if (LuaLexer.isNamePart(c) || c == '.' || c == ':') {
            updateSuggestions();
        } else {
            closeSuggestions();
        }
        scrollToCursor();
        blinkStart = Util.getMillis();
        return true;
    }

    @Nullable
    String problemAt(double mx, double my) {
        var file = this.file;
        if (file == null || file.loading || file.problem == null || !contains(mx, my) || findContains(mx, my)) return null;
        var line = file.scrollLine + (int) Math.floor((my - textTop()) / LINE_H);
        return line == file.problem.line() - 1 ? file.problem.message() : null;
    }
}
