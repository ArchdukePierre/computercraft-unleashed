// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.Languages;

import java.util.ArrayList;
import java.util.List;

final class LuaWriter {
    private record Line(String text, int sourceLine, int indent) {
    }

    private final List<Line> lines = new ArrayList<>();
    private int indent;
    int sourceLine = 1;

    void line(String text) {
        Languages.checkCancelled();
        lines.add(new Line(text, sourceLine, indent));
    }

    void indent() {
        indent++;
    }

    void dedent() {
        indent--;
    }

    int mark() {
        return lines.size();
    }

    void insert(int at, String text) {
        var indentAt = at < lines.size() ? lines.get(at).indent : indent;
        lines.add(at, new Line(text, sourceLine, indentAt));
    }

    boolean grewSince(int mark) {
        return lines.size() > mark;
    }

    void convertLocalsSince(int mark) {
        for (var i = mark; i < lines.size(); i++) {
            var line = lines.get(i);
            if (line.indent != indent || !line.text.startsWith("local ")) continue;
            var rest = line.text.substring(6);
            var eq = rest.indexOf(" = ");
            if (eq < 0) continue;
            var name = rest.substring(0, eq);
            if (name.matches("t_[0-9]+")) continue;
            lines.set(i, new Line(rest, line.sourceLine, line.indent));
        }
    }

    boolean declaredSince(int mark) {
        for (var i = mark; i < lines.size(); i++) {
            var line = lines.get(i);
            if (line.indent == indent && (line.text.startsWith("local ") || line.text.startsWith("::"))) return true;
        }
        return false;
    }

    void wrapSince(int mark) {
        wrapSince(mark, null, null);
    }

    void wrapSince(int mark, @org.jspecify.annotations.Nullable String before, @org.jspecify.annotations.Nullable String last) {
        for (var i = mark; i < lines.size(); i++) {
            var line = lines.get(i);
            lines.set(i, new Line(line.text, line.sourceLine, line.indent + 1));
        }
        var source = mark < lines.size() ? lines.get(mark).sourceLine : sourceLine;
        if (last != null) lines.add(new Line(last, sourceLine, indent + 1));
        lines.add(mark, new Line("do", source, indent));
        if (before != null) lines.add(mark, new Line(before, source, indent));
        lines.add(new Line("end", sourceLine, indent));
    }

    void appendTo(StringBuilder out, List<Integer> lineMap, int base) {
        for (var line : lines) {
            out.append("  ".repeat(Math.max(0, base + line.indent))).append(line.text).append('\n');
            var extra = 0;
            for (var i = 0; i < line.text.length(); i++) {
                if (line.text.charAt(i) == '\n') extra++;
            }
            for (var i = 0; i <= extra; i++) lineMap.add(line.sourceLine);
        }
    }
}
