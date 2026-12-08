// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.function.LongSupplier;

public final class QuillDocument {
    public record Pos(int line, int column) implements Comparable<Pos> {
        @Override
        public int compareTo(Pos other) {
            return line != other.line ? Integer.compare(line, other.line) : Integer.compare(column, other.column);
        }

        public boolean isBefore(Pos other) {
            return compareTo(other) < 0;
        }
    }

    public enum Kind {
        TYPE,
        DELETE,
        OTHER,
    }

    private record Change(Pos start, String removed, String inserted) {
    }

    private static final class Group {
        final List<Change> changes = new ArrayList<>();
        final Kind kind;
        final Pos cursorBefore;
        final Pos anchorBefore;
        Pos cursorAfter;
        Pos anchorAfter;
        long time;

        Group(Kind kind, Pos cursor, Pos anchor, long time) {
            this.kind = kind;
            cursorBefore = cursorAfter = cursor;
            anchorBefore = anchorAfter = anchor;
            this.time = time;
        }
    }

    @FunctionalInterface
    public interface Listener {
        void changed(int firstLine, int oldLines, int newLines);
    }

    private static final long GROUP_TIME = 1200;
    private static final int MAX_UNDO = 500;

    private final List<String> lines = new ArrayList<>();
    private final Deque<Group> undo = new ArrayDeque<>();
    private final Deque<Group> redo = new ArrayDeque<>();
    private final LongSupplier clock;
    private @Nullable Listener listener;

    private Pos cursor = new Pos(0, 0);
    private Pos anchor = cursor;
    private int preferredVisual = -1;
    private int tabWidth = 4;
    private String indentUnit = "    ";

    private long version;
    private long savedVersion;
    private boolean sealed = true;
    private boolean readOnly;
    private @Nullable Group compound;

    public QuillDocument() {
        this(System::currentTimeMillis);
    }

    QuillDocument(LongSupplier clock) {
        this.clock = clock;
        lines.add("");
    }

    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    public void setText(String text) {
        var old = lines.size();
        lines.clear();
        lines.addAll(List.of(normalise(text).split("\n", -1)));
        undo.clear();
        redo.clear();
        cursor = anchor = new Pos(0, 0);
        preferredVisual = -1;
        detectIndent();
        version++;
        savedVersion = version;
        sealed = true;
        if (listener != null) listener.changed(0, old, lines.size());
    }

    public void setReadOnly(boolean readOnly) {
        this.readOnly = readOnly;
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public String getText() {
        return String.join("\n", lines);
    }

    public int lineCount() {
        return lines.size();
    }

    public String line(int index) {
        return lines.get(index);
    }

    public String getText(Pos from, Pos to) {
        if (to.isBefore(from)) {
            var swap = from;
            from = to;
            to = swap;
        }
        from = clamp(from);
        to = clamp(to);
        if (from.line == to.line) return lines.get(from.line).substring(from.column, to.column);
        var out = new StringBuilder(lines.get(from.line).substring(from.column));
        for (var i = from.line + 1; i < to.line; i++) out.append('\n').append(lines.get(i));
        out.append('\n').append(lines.get(to.line), 0, to.column);
        return out.toString();
    }

    private static String normalise(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    public Pos clamp(Pos pos) {
        var line = Math.max(0, Math.min(lines.size() - 1, pos.line));
        return new Pos(line, Math.max(0, Math.min(lines.get(line).length(), pos.column)));
    }

    public Pos end() {
        return new Pos(lines.size() - 1, lines.get(lines.size() - 1).length());
    }

    public boolean isDirty() {
        return version != savedVersion;
    }

    public void markSaved() {
        savedVersion = version;
    }

    public void markSavedAt(long savedAt) {
        savedVersion = savedAt;
    }

    public long version() {
        return version;
    }

    public int tabWidth() {
        return tabWidth;
    }

    public String indentUnit() {
        return indentUnit;
    }

    public boolean usesTabs() {
        return indentUnit.equals("\t");
    }

    private void detectIndent() {
        int tabs = 0, two = 0, four = 0;
        for (var line : lines) {
            if (line.startsWith("\t")) {
                tabs++;
            } else if (line.startsWith("    ") && !line.startsWith("     ")) {
                four++;
            } else if (line.startsWith("  ") && !line.startsWith("   ")) {
                two++;
            }
        }
        if (tabs > four + two) {
            indentUnit = "\t";
        } else if (two > four) {
            indentUnit = "  ";
        } else {
            indentUnit = "    ";
        }
    }

    public int visualColumn(int line, int column) {
        var text = lines.get(line);
        var visual = 0;
        for (var i = 0; i < Math.min(column, text.length()); i++) {
            visual = text.charAt(i) == '\t' ? (visual / tabWidth + 1) * tabWidth : visual + 1;
        }
        return visual;
    }

    public int columnAt(int line, int visual) {
        var text = lines.get(line);
        var x = 0;
        for (var i = 0; i < text.length(); i++) {
            var next = text.charAt(i) == '\t' ? (x / tabWidth + 1) * tabWidth : x + 1;
            if (visual < next) return visual - x < next - visual ? i : i + 1;
            x = next;
        }
        return text.length();
    }

    private static String leadingWhitespace(String line) {
        var i = 0;
        while (i < line.length() && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) i++;
        return line.substring(0, i);
    }

    public Pos replace(Pos from, Pos to, String text, Kind kind) {
        if (to.isBefore(from)) {
            var swap = from;
            from = to;
            to = swap;
        }
        from = clamp(from);
        to = clamp(to);
        if (readOnly) return from;
        text = normalise(text);

        var removed = getText(from, to);
        if (removed.isEmpty() && text.isEmpty()) return from;

        var group = compound != null ? compound : group(kind);
        group.changes.add(new Change(from, removed, text));
        redo.clear();

        var end = apply(from, to, text);
        group.time = clock.getAsLong();
        return end;
    }

    private Group group(Kind kind) {
        var now = clock.getAsLong();
        var last = undo.peekLast();
        if (!sealed && last != null && last.kind == kind && kind != Kind.OTHER && now - last.time < GROUP_TIME
            && last.cursorAfter.equals(cursor) && last.anchorAfter.equals(anchor)) {
            return last;
        }
        var group = new Group(kind, cursor, anchor, now);
        undo.addLast(group);
        while (undo.size() > MAX_UNDO) undo.removeFirst();
        sealed = false;
        return group;
    }

    private Pos apply(Pos from, Pos to, String text) {
        var before = lines.get(from.line).substring(0, from.column);
        var after = lines.get(to.line).substring(to.column);
        var parts = text.split("\n", -1);

        var replacement = new ArrayList<String>(parts.length);
        if (parts.length == 1) {
            replacement.add(before + parts[0] + after);
        } else {
            replacement.add(before + parts[0]);
            for (var i = 1; i < parts.length - 1; i++) replacement.add(parts[i]);
            replacement.add(parts[parts.length - 1] + after);
        }

        var oldCount = to.line - from.line + 1;
        lines.subList(from.line, to.line + 1).clear();
        lines.addAll(from.line, replacement);
        version++;
        if (listener != null) listener.changed(from.line, oldCount, replacement.size());

        var last = parts[parts.length - 1];
        return parts.length == 1 ? new Pos(from.line, from.column + last.length()) : new Pos(from.line + parts.length - 1, last.length());
    }

    private void beginCompound() {
        seal();
        var group = new Group(Kind.OTHER, cursor, anchor, clock.getAsLong());
        undo.addLast(group);
        while (undo.size() > MAX_UNDO) undo.removeFirst();
        compound = group;
        sealed = false;
    }

    private void endCompound() {
        var group = compound;
        compound = null;
        if (group == null) return;
        if (group.changes.isEmpty()) {
            undo.remove(group);
        } else {
            group.cursorAfter = cursor;
            group.anchorAfter = anchor;
        }
        sealed = true;
    }

    public void seal() {
        sealed = true;
        var last = undo.peekLast();
        if (last != null) {
            last.cursorAfter = cursor;
            last.anchorAfter = anchor;
        }
    }

    private void afterEdit(Pos newCursor) {
        cursor = anchor = newCursor;
        preferredVisual = -1;
        var last = undo.peekLast();
        if (last != null) {
            last.cursorAfter = cursor;
            last.anchorAfter = anchor;
        }
    }

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    public boolean canRedo() {
        return !redo.isEmpty();
    }

    public void undo() {
        var group = undo.pollLast();
        if (group == null) return;
        for (var i = group.changes.size() - 1; i >= 0; i--) {
            var change = group.changes.get(i);
            apply(change.start, end(change.start, change.inserted), change.removed);
        }
        redo.addLast(group);
        cursor = group.cursorBefore;
        anchor = group.anchorBefore;
        sealed = true;
    }

    public void redo() {
        var group = redo.pollLast();
        if (group == null) return;
        for (var change : group.changes) apply(change.start, end(change.start, change.removed), change.inserted);
        undo.addLast(group);
        cursor = group.cursorAfter;
        anchor = group.anchorAfter;
        sealed = true;
    }

    private static Pos end(Pos start, String text) {
        var newline = text.lastIndexOf('\n');
        if (newline < 0) return new Pos(start.line, start.column + text.length());
        var lineBreaks = 0;
        for (var i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') lineBreaks++;
        }
        return new Pos(start.line + lineBreaks, text.length() - newline - 1);
    }

    public Pos cursor() {
        return cursor;
    }

    public Pos anchor() {
        return anchor;
    }

    public boolean hasSelection() {
        return !cursor.equals(anchor);
    }

    public Pos selectionStart() {
        return cursor.isBefore(anchor) ? cursor : anchor;
    }

    public Pos selectionEnd() {
        return cursor.isBefore(anchor) ? anchor : cursor;
    }

    public String selectedText() {
        return getText(selectionStart(), selectionEnd());
    }

    public void moveTo(Pos pos, boolean select) {
        cursor = clamp(pos);
        if (!select) anchor = cursor;
        preferredVisual = -1;
        seal();
    }

    public void select(Pos from, Pos to) {
        anchor = clamp(from);
        cursor = clamp(to);
        preferredVisual = -1;
        seal();
    }

    public void selectAll() {
        select(new Pos(0, 0), end());
    }

    public void moveLeft(boolean word, boolean select) {
        if (hasSelection() && !select) {
            moveTo(selectionStart(), false);
            return;
        }
        moveTo(word ? wordLeft(cursor) : stepLeft(cursor), select);
    }

    public void moveRight(boolean word, boolean select) {
        if (hasSelection() && !select) {
            moveTo(selectionEnd(), false);
            return;
        }
        moveTo(word ? wordRight(cursor) : stepRight(cursor), select);
    }

    public void moveVertical(int lines, boolean select) {
        var visual = preferredVisual >= 0 ? preferredVisual : visualColumn(cursor.line, cursor.column);
        var target = cursor.line + lines;
        Pos pos;
        if (target < 0) {
            pos = new Pos(0, 0);
        } else if (target >= this.lines.size()) {
            pos = end();
        } else {
            pos = new Pos(target, columnAt(target, visual));
        }
        cursor = pos;
        if (!select) anchor = cursor;
        preferredVisual = visual;
        seal();
    }

    public void home(boolean select) {
        var indent = leadingWhitespace(lines.get(cursor.line)).length();
        moveTo(new Pos(cursor.line, cursor.column == indent ? 0 : indent), select);
    }

    public void lineEnd(boolean select) {
        moveTo(new Pos(cursor.line, lines.get(cursor.line).length()), select);
    }

    private Pos stepLeft(Pos pos) {
        if (pos.column > 0) return new Pos(pos.line, pos.column - 1);
        return pos.line > 0 ? new Pos(pos.line - 1, lines.get(pos.line - 1).length()) : pos;
    }

    private Pos stepRight(Pos pos) {
        if (pos.column < lines.get(pos.line).length()) return new Pos(pos.line, pos.column + 1);
        return pos.line < lines.size() - 1 ? new Pos(pos.line + 1, 0) : pos;
    }

    private static int charClass(char c) {
        if (LuaLexer.isNamePart(c)) return 2;
        if (Character.isWhitespace(c)) return 0;
        return 1;
    }

    Pos wordLeft(Pos pos) {
        if (pos.column == 0) return stepLeft(pos);
        var line = lines.get(pos.line);
        var i = pos.column;
        while (i > 0 && charClass(line.charAt(i - 1)) == 0) i--;
        if (i == 0) return new Pos(pos.line, 0);
        var cls = charClass(line.charAt(i - 1));
        while (i > 0 && charClass(line.charAt(i - 1)) == cls) i--;
        return new Pos(pos.line, i);
    }

    Pos wordRight(Pos pos) {
        var line = lines.get(pos.line);
        if (pos.column == line.length()) return stepRight(pos);
        var i = pos.column;
        while (i < line.length() && charClass(line.charAt(i)) == 0) i++;
        if (i == line.length()) return new Pos(pos.line, i);
        var cls = charClass(line.charAt(i));
        while (i < line.length() && charClass(line.charAt(i)) == cls) i++;
        return new Pos(pos.line, i);
    }

    public void selectWord(Pos pos) {
        pos = clamp(pos);
        var line = lines.get(pos.line);
        if (line.isEmpty()) {
            moveTo(pos, false);
            return;
        }
        var at = Math.min(pos.column, line.length() - 1);
        if (pos.column > 0 && (pos.column == line.length() || charClass(line.charAt(at)) == 0)) at = pos.column - 1;
        var cls = charClass(line.charAt(at));
        var start = at;
        var end = at + 1;
        while (start > 0 && charClass(line.charAt(start - 1)) == cls) start--;
        while (end < line.length() && charClass(line.charAt(end)) == cls) end++;
        select(new Pos(pos.line, start), new Pos(pos.line, end));
    }

    public void selectLines(int from, int to) {
        var first = Math.min(from, to);
        var last = Math.max(from, to);
        var end = last + 1 < lines.size() ? new Pos(last + 1, 0) : new Pos(last, lines.get(last).length());
        select(new Pos(first, 0), end);
    }

    public String wordAtCursor() {
        var line = lines.get(cursor.line);
        var start = cursor.column;
        while (start > 0 && LuaLexer.isNamePart(line.charAt(start - 1))) start--;
        var end = cursor.column;
        while (end < line.length() && LuaLexer.isNamePart(line.charAt(end))) end++;
        return line.substring(start, end);
    }

    public void type(String text, boolean autoClose) {
        if (text.isEmpty()) return;

        if (autoClose && text.length() == 1) {
            var c = text.charAt(0);
            var close = closing(c);
            var line = lines.get(cursor.line);

            if (hasSelection() && close != 0) {
                var start = selectionStart();
                var end = selectionEnd();
                var inner = getText(start, end);
                seal();
                var endPos = replace(start, end, c + inner + close, Kind.OTHER);
                var innerEnd = new Pos(endPos.line, endPos.column - 1);
                select(new Pos(start.line, start.column + 1), innerEnd);
                return;
            }

            if (!hasSelection() && (c == ')' || c == ']' || c == '}' || c == '"' || c == '\'')
                && cursor.column < line.length() && line.charAt(cursor.column) == c) {
                moveTo(new Pos(cursor.line, cursor.column + 1), false);
                return;
            }

            if (!hasSelection() && close != 0 && shouldPair(c, line, cursor.column)) {
                var at = replace(cursor, cursor, String.valueOf(c) + close, Kind.TYPE);
                afterEdit(new Pos(at.line, at.column - 1));
                return;
            }
        }

        var end = replace(selectionStart(), selectionEnd(), text, Kind.TYPE);
        afterEdit(end);
        if (text.length() == 1 && (LuaLexer.isNamePart(text.charAt(0)) || "})]".indexOf(text.charAt(0)) >= 0)) outdentClosingWord();
    }

    private @Nullable CodeLanguage language = CodeLanguage.LUA;

    public void setLanguage(@Nullable CodeLanguage language) {
        this.language = language;
    }

    private String lineComment() {
        var l = language;
        return l == null ? "--" : l.lineComment();
    }

    private boolean closesBlock(String trimmed) {
        var l = language;
        if (l == null || l == CodeLanguage.LUA) return trimmed.equals("end") || trimmed.equals("else") || trimmed.equals("elseif") || trimmed.equals("until");
        return l.closesBlock(trimmed);
    }

    boolean opensBlockHere(String line) {
        var l = language;
        if (l == null) return false;
        if (l == CodeLanguage.LUA) return opensBlock(line);
        return l.opensBlock(stripComment(line, l.lineComment()).strip());
    }

    private static char closing(char c) {
        return switch (c) {
            case '(' -> ')';
            case '[' -> ']';
            case '{' -> '}';
            case '"' -> '"';
            case '\'' -> '\'';
            default -> 0;
        };
    }

    private static boolean shouldPair(char c, String line, int column) {
        var next = column < line.length() ? line.charAt(column) : ' ';
        if (LuaLexer.isNamePart(next) || next == '"' || next == '\'') return false;
        if (c == '"' || c == '\'') {
            var previous = column > 0 ? line.charAt(column - 1) : ' ';
            if (LuaLexer.isNamePart(previous) || previous == c || previous == '\\') return false;
            var count = 0;
            var i = 0;
            while (i < column) {
                if (line.charAt(i) == '\\') {
                    i += 2;
                    continue;
                }
                if (line.charAt(i) == c) count++;
                i++;
            }
            return count % 2 == 0;
        }
        return true;
    }

    private void outdentClosingWord() {
        var line = lines.get(cursor.line);
        var trimmed = line.strip();
        if (!closesBlock(trimmed)) return;
        if (!line.endsWith(trimmed) || cursor.column != line.length()) return;

        var indent = leadingWhitespace(line);
        if (indent.isEmpty()) return;

        var previous = cursor.line - 1;
        while (previous >= 0 && lines.get(previous).isBlank()) previous--;
        if (previous < 0) return;
        var previousIndent = leadingWhitespace(lines.get(previous));
        if (visualWidth(indent) < visualWidth(previousIndent)) return;
        if (visualWidth(indent) == visualWidth(previousIndent) && opensBlockHere(lines.get(previous))) return;

        var reduced = removeOneLevel(indent);
        var end = replace(new Pos(cursor.line, 0), new Pos(cursor.line, indent.length()), reduced, Kind.TYPE);
        afterEdit(new Pos(cursor.line, end.column + trimmed.length()));
    }

    private int visualWidth(String whitespace) {
        var visual = 0;
        for (var i = 0; i < whitespace.length(); i++) {
            visual = whitespace.charAt(i) == '\t' ? (visual / tabWidth + 1) * tabWidth : visual + 1;
        }
        return visual;
    }

    private String removeOneLevel(String indent) {
        if (indent.endsWith("\t")) return indent.substring(0, indent.length() - 1);
        var spaces = 0;
        while (spaces < indent.length() && spaces < unitWidth() && indent.charAt(indent.length() - 1 - spaces) == ' ') spaces++;
        return indent.substring(0, indent.length() - Math.max(1, spaces));
    }

    private int unitWidth() {
        return usesTabs() ? tabWidth : indentUnit.length();
    }

    static boolean opensBlock(String line) {
        var code = stripComment(line).strip();
        if (code.isEmpty()) return false;
        if (code.endsWith("then") || code.endsWith(" do") || code.equals("do") || code.endsWith("repeat") || code.equals("else")
            || code.endsWith("{") || code.endsWith("(")) {
            return !code.endsWith(" end");
        }
        if (code.endsWith(")") && (code.startsWith("function") || code.startsWith("local function") || code.contains("= function")
            || code.contains("=function") || code.contains("(function"))) {
            return !code.contains(" end");
        }
        return false;
    }

    private static String stripComment(String line) {
        return stripComment(line, "--");
    }

    private static String stripComment(String line, String marker) {
        var inString = (char) 0;
        var i = 0;
        while (i < line.length() - 1) {
            var c = line.charAt(i);
            if (inString != 0) {
                if (c == '\\') {
                    i += 2;
                    continue;
                }
                if (c == inString) inString = 0;
            } else if (c == '"' || c == '\'') {
                inString = c;
            } else if (line.startsWith(marker, i)) {
                return line.substring(0, i);
            }
            i++;
        }
        return line;
    }

    public void newline() {
        var start = selectionStart();
        var line = lines.get(start.line);
        var before = line.substring(0, start.column);
        var indent = leadingWhitespace(line);
        if (indent.length() > before.length()) indent = before;

        var extra = opensBlockHere(before) ? indentUnit : "";
        var endSel = selectionEnd();
        var afterText = lines.get(endSel.line).substring(endSel.column);
        var nextChar = afterText.isEmpty() ? 0 : afterText.charAt(0);
        var prevChar = before.isEmpty() ? 0 : before.charAt(before.length() - 1);

        if ((prevChar == '(' && nextChar == ')') || (prevChar == '{' && nextChar == '}') || (prevChar == '[' && nextChar == ']')) {
            seal();
            replace(start, endSel, "\n" + indent + indentUnit + "\n" + indent, Kind.OTHER);
            afterEdit(new Pos(start.line + 1, indent.length() + indentUnit.length()));
            seal();
            return;
        }

        seal();
        var end = replace(start, endSel, "\n" + indent + extra, Kind.OTHER);
        afterEdit(end);
        seal();
    }

    public void backspace(boolean word) {
        if (hasSelection()) {
            deleteSelection();
            return;
        }
        if (cursor.line == 0 && cursor.column == 0) return;

        var line = lines.get(cursor.line);
        Pos from;
        if (word) {
            from = wordLeft(cursor);
        } else if (cursor.column > 0 && line.substring(0, cursor.column).isBlank() && !usesTabs() && line.charAt(cursor.column - 1) == ' ') {
            var visual = visualColumn(cursor.line, cursor.column);
            var target = (visual - 1) / unitWidth() * unitWidth();
            from = new Pos(cursor.line, Math.max(0, cursor.column - (visual - target)));
        } else {
            from = stepLeft(cursor);
            if (cursor.column > 0 && cursor.column < line.length()) {
                var open = line.charAt(cursor.column - 1);
                var close = line.charAt(cursor.column);
                if (closing(open) != 0 && closing(open) == close) {
                    var end = replace(new Pos(cursor.line, cursor.column - 1), new Pos(cursor.line, cursor.column + 1), "", Kind.DELETE);
                    afterEdit(end);
                    return;
                }
            }
        }
        var end = replace(from, cursor, "", Kind.DELETE);
        afterEdit(end);
    }

    public void delete(boolean word) {
        if (hasSelection()) {
            deleteSelection();
            return;
        }
        var to = word ? wordRight(cursor) : stepRight(cursor);
        if (to.equals(cursor)) return;
        replace(cursor, to, "", Kind.DELETE);
        afterEdit(cursor);
    }

    public void deleteSelection() {
        if (!hasSelection()) return;
        var end = replace(selectionStart(), selectionEnd(), "", Kind.OTHER);
        afterEdit(end);
        seal();
    }

    public void complete(Pos from, String text) {
        seal();
        var end = replace(from, cursor, text, Kind.OTHER);
        afterEdit(end);
        seal();
    }

    public void paste(String text) {
        seal();
        var end = replace(selectionStart(), selectionEnd(), text, Kind.OTHER);
        afterEdit(end);
        seal();
    }

    private record LineRange(int first, int last) {
    }

    private LineRange selectedLines() {
        var start = selectionStart();
        var end = selectionEnd();
        var last = end.line;
        if (end.column == 0 && end.line > start.line) last--;
        return new LineRange(start.line, last);
    }

    public void indent() {
        var range = selectedLines();
        if (!hasSelection() || range.first == range.last && selectionStart().line == selectionEnd().line) {
            if (usesTabs()) {
                type("\t", false);
            } else {
                var visual = visualColumn(cursor.line, selectionStart().column);
                var spaces = unitWidth() - visual % unitWidth();
                type(" ".repeat(spaces), false);
            }
            seal();
            return;
        }

        beginCompound();
        var anchorBefore = anchor;
        var cursorBefore = cursor;
        for (var i = range.first; i <= range.last; i++) {
            if (lines.get(i).isEmpty()) continue;
            replace(new Pos(i, 0), new Pos(i, 0), indentUnit, Kind.OTHER);
        }
        anchor = shift(anchorBefore, range, indentUnit.length());
        cursor = shift(cursorBefore, range, indentUnit.length());
        endCompound();
    }

    private Pos shift(Pos pos, LineRange range, int by) {
        if (pos.line < range.first || pos.line > range.last || lines.get(pos.line).isEmpty()) return clamp(pos);
        return clamp(new Pos(pos.line, pos.column == 0 && by > 0 ? 0 : Math.max(0, pos.column + by)));
    }

    public void outdent() {
        beginCompound();
        var range = hasSelection() ? selectedLines() : new LineRange(cursor.line, cursor.line);
        var anchorBefore = anchor;
        var cursorBefore = cursor;
        var anchorShift = 0;
        var cursorShift = 0;
        for (var i = range.first; i <= range.last; i++) {
            var line = lines.get(i);
            var indent = leadingWhitespace(line);
            if (indent.isEmpty()) continue;
            var reduced = removeOneLevel(indent);
            var removed = indent.length() - reduced.length();
            replace(new Pos(i, 0), new Pos(i, indent.length()), reduced, Kind.OTHER);
            if (i == anchorBefore.line) anchorShift = removed;
            if (i == cursorBefore.line) cursorShift = removed;
        }
        anchor = clamp(new Pos(anchorBefore.line, Math.max(0, anchorBefore.column - anchorShift)));
        cursor = clamp(new Pos(cursorBefore.line, Math.max(0, cursorBefore.column - cursorShift)));
        endCompound();
    }

    public void toggleComment() {
        var marker = lineComment();
        var range = hasSelection() ? selectedLines() : new LineRange(cursor.line, cursor.line);
        var allCommented = true;
        var minIndent = Integer.MAX_VALUE;
        for (var i = range.first; i <= range.last; i++) {
            var line = lines.get(i);
            if (line.isBlank()) continue;
            var indent = leadingWhitespace(line);
            minIndent = Math.min(minIndent, indent.length());
            if (!line.substring(indent.length()).startsWith(marker)) allCommented = false;
        }
        if (minIndent == Integer.MAX_VALUE) return;

        beginCompound();
        var anchorBefore = anchor;
        var cursorBefore = cursor;
        for (var i = range.first; i <= range.last; i++) {
            var line = lines.get(i);
            if (line.isBlank()) continue;
            int delta;
            if (allCommented) {
                var at = leadingWhitespace(line).length();
                var length = line.startsWith(marker + " ", at) ? marker.length() + 1 : marker.length();
                replace(new Pos(i, at), new Pos(i, at + length), "", Kind.OTHER);
                delta = -length;
            } else {
                replace(new Pos(i, minIndent), new Pos(i, minIndent), marker + " ", Kind.OTHER);
                delta = marker.length() + 1;
            }
            if (i == anchorBefore.line) anchorBefore = clamp(new Pos(i, Math.max(0, anchorBefore.column + delta)));
            if (i == cursorBefore.line) cursorBefore = clamp(new Pos(i, Math.max(0, cursorBefore.column + delta)));
        }
        anchor = anchorBefore;
        cursor = cursorBefore;
        endCompound();
    }

    public void moveLines(int direction) {
        var range = hasSelection() ? selectedLines() : new LineRange(cursor.line, cursor.line);
        if (direction < 0 && range.first == 0) return;
        if (direction > 0 && range.last >= lines.size() - 1) return;
        beginCompound();

        var block = new ArrayList<>(lines.subList(range.first, range.last + 1));
        if (direction < 0) {
            var above = lines.get(range.first - 1);
            var replacement = new ArrayList<>(block);
            replacement.add(above);
            replace(new Pos(range.first - 1, 0), new Pos(range.last, lines.get(range.last).length()), String.join("\n", replacement), Kind.OTHER);
        } else {
            var below = lines.get(range.last + 1);
            var replacement = new ArrayList<String>();
            replacement.add(below);
            replacement.addAll(block);
            replace(new Pos(range.first, 0), new Pos(range.last + 1, lines.get(range.last + 1).length()), String.join("\n", replacement), Kind.OTHER);
        }
        anchor = clamp(new Pos(anchor.line + direction, anchor.column));
        cursor = clamp(new Pos(cursor.line + direction, cursor.column));
        endCompound();
    }

    public void copyLines(int direction) {
        var range = hasSelection() ? selectedLines() : new LineRange(cursor.line, cursor.line);
        beginCompound();
        var block = String.join("\n", lines.subList(range.first, range.last + 1));
        var count = range.last - range.first + 1;
        replace(new Pos(range.last, lines.get(range.last).length()), new Pos(range.last, lines.get(range.last).length()), "\n" + block, Kind.OTHER);
        if (direction > 0) {
            anchor = clamp(new Pos(anchor.line + count, anchor.column));
            cursor = clamp(new Pos(cursor.line + count, cursor.column));
        }
        endCompound();
    }

    public void deleteLines() {
        var range = hasSelection() ? selectedLines() : new LineRange(cursor.line, cursor.line);
        seal();
        Pos from;
        Pos to;
        if (range.last + 1 < lines.size()) {
            from = new Pos(range.first, 0);
            to = new Pos(range.last + 1, 0);
        } else if (range.first > 0) {
            from = new Pos(range.first - 1, lines.get(range.first - 1).length());
            to = new Pos(range.last, lines.get(range.last).length());
        } else {
            from = new Pos(0, 0);
            to = end();
        }
        replace(from, to, "", Kind.OTHER);
        var line = Math.min(range.first, lines.size() - 1);
        afterEdit(new Pos(line, Math.min(cursor.column, lines.get(line).length())));
        seal();
    }

    public void insertLine(boolean above) {
        seal();
        var line = lines.get(cursor.line);
        var indent = leadingWhitespace(line);
        if (above) {
            replace(new Pos(cursor.line, 0), new Pos(cursor.line, 0), indent + "\n", Kind.OTHER);
            afterEdit(new Pos(cursor.line, indent.length()));
        } else {
            var extra = opensBlockHere(line) ? indentUnit : "";
            var end = replace(new Pos(cursor.line, line.length()), new Pos(cursor.line, line.length()), "\n" + indent + extra, Kind.OTHER);
            afterEdit(end);
        }
        seal();
    }

    public record Match(Pos start, Pos end) {
    }

    public @Nullable Match find(String query, Pos from, boolean forward, boolean matchCase) {
        if (query.isEmpty() || query.indexOf('\n') >= 0) return null;
        var needle = matchCase ? query : query.toLowerCase(Locale.ROOT);
        var count = lines.size();
        from = clamp(from);
        for (var step = 0; step <= count; step++) {
            var lineIndex = forward ? Math.floorMod(from.line + step, count) : Math.floorMod(from.line - step, count);
            var line = matchCase ? lines.get(lineIndex) : lines.get(lineIndex).toLowerCase(Locale.ROOT);
            int index;
            if (forward) {
                var startAt = step == 0 ? from.column : 0;
                index = line.indexOf(needle, startAt);
                if (step == count && index >= from.column) index = -1;
            } else {
                var startAt = step == 0 ? from.column - needle.length() : line.length();
                index = startAt < 0 ? -1 : line.lastIndexOf(needle, startAt);
            }
            if (index >= 0) return new Match(new Pos(lineIndex, index), new Pos(lineIndex, index + needle.length()));
        }
        return null;
    }

    public int countMatches(String query, boolean matchCase, int limit) {
        if (query.isEmpty() || query.indexOf('\n') >= 0) return 0;
        var needle = matchCase ? query : query.toLowerCase(Locale.ROOT);
        var count = 0;
        for (var line : lines) {
            var haystack = matchCase ? line : line.toLowerCase(Locale.ROOT);
            var index = haystack.indexOf(needle);
            while (index >= 0 && count < limit) {
                count++;
                index = haystack.indexOf(needle, index + needle.length());
            }
            if (count >= limit) break;
        }
        return count;
    }

    public int replaceAll(String query, String replacement, boolean matchCase) {
        if (query.isEmpty() || query.indexOf('\n') >= 0) return 0;
        beginCompound();
        var needle = matchCase ? query : query.toLowerCase(Locale.ROOT);
        var count = 0;
        var i = 0;
        while (i < lines.size()) {
            var line = lines.get(i);
            var haystack = matchCase ? line : line.toLowerCase(Locale.ROOT);
            var index = haystack.indexOf(needle);
            if (index < 0) {
                i++;
                continue;
            }
            var out = new StringBuilder();
            var last = 0;
            while (index >= 0) {
                out.append(line, last, index).append(replacement);
                last = index + needle.length();
                count++;
                index = haystack.indexOf(needle, last);
            }
            out.append(line.substring(last));
            replace(new Pos(i, 0), new Pos(i, line.length()), out.toString(), Kind.OTHER);
            i += 1 + (int) out.chars().filter(c -> c == '\n').count();
        }
        cursor = anchor = clamp(cursor);
        endCompound();
        return count;
    }
}
