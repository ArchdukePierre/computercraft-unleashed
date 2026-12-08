// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class FormatString {
    record ArgRef(int index, @Nullable String name) {
    }

    record Spec(char fill, char align, boolean plus, boolean alternate, boolean zero, int width, @Nullable ArgRef widthArg,
                int precision, @Nullable ArgRef precArg, String type) {
    }

    record Piece(@Nullable String text, @Nullable ArgRef arg, @Nullable Spec spec, int start) {
    }

    record Parsed(List<Piece> pieces, @Nullable String error, int errorAt) {
    }

    private FormatString() {
    }

    static Parsed parse(String text) {
        var pieces = new ArrayList<Piece>();
        var literal = new StringBuilder();
        var literalStart = 0;
        var nextPositional = 0;
        var i = 0;
        while (i < text.length()) {
            var c = text.charAt(i);
            if (c == '{') {
                if (i + 1 < text.length() && text.charAt(i + 1) == '{') {
                    literal.append('{');
                    i += 2;
                    continue;
                }
                if (!literal.isEmpty()) pieces.add(new Piece(literal.toString(), null, null, literalStart));
                literal.setLength(0);
                var close = text.indexOf('}', i);
                if (close < 0) return new Parsed(pieces, "invalid format string: expected `}` but string was terminated", i);
                var inner = text.substring(i + 1, close);
                var colon = inner.indexOf(':');
                var argText = (colon < 0 ? inner : inner.substring(0, colon)).strip();
                var specText = colon < 0 ? "" : inner.substring(colon + 1);
                ArgRef arg;
                if (argText.isEmpty()) {
                    arg = new ArgRef(nextPositional++, null);
                } else if (Character.isDigit(argText.charAt(0))) {
                    try {
                        arg = new ArgRef(Integer.parseInt(argText), null);
                    } catch (NumberFormatException e) {
                        return new Parsed(pieces, "invalid format string: invalid argument index `" + argText + "`", i);
                    }
                } else if (isIdent(argText)) {
                    arg = new ArgRef(-1, argText);
                } else {
                    return new Parsed(pieces, "invalid format string: invalid argument name `" + argText + "`", i + 1);
                }
                var spec = parseSpec(specText);
                if (spec == null) return new Parsed(pieces, "invalid format string: unknown format spec `" + specText + "`", i);
                if (spec.precArg() != null && spec.precArg().index() == -2) {
                    var precIndex = argText.isEmpty() ? arg.index() : nextPositional++;
                    if (argText.isEmpty()) {
                        arg = new ArgRef(arg.index() + 1, null);
                        nextPositional++;
                    }
                    spec = new Spec(spec.fill(), spec.align(), spec.plus(), spec.alternate(), spec.zero(), spec.width(), spec.widthArg(),
                        -1, new ArgRef(precIndex, null), spec.type());
                }
                pieces.add(new Piece(null, arg, spec, i));
                i = close + 1;
                literalStart = i;
                continue;
            }
            if (c == '}') {
                if (i + 1 < text.length() && text.charAt(i + 1) == '}') {
                    literal.append('}');
                    i += 2;
                    continue;
                }
                return new Parsed(pieces, "invalid format string: unmatched `}` found", i);
            }
            if (literal.isEmpty()) literalStart = i;
            literal.append(c);
            i++;
        }
        if (!literal.isEmpty()) pieces.add(new Piece(literal.toString(), null, null, literalStart));
        return new Parsed(pieces, null, -1);
    }

    private static boolean isIdent(String s) {
        if (s.isEmpty() || !(Character.isLetter(s.charAt(0)) || s.charAt(0) == '_')) return false;
        for (var i = 1; i < s.length(); i++) {
            var c = s.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == '_')) return false;
        }
        return true;
    }

    private static @Nullable Spec parseSpec(String s) {
        var fill = ' ';
        var align = (char) 0;
        var i = 0;
        if (s.length() >= 2 && (s.charAt(1) == '<' || s.charAt(1) == '>' || s.charAt(1) == '^')) {
            fill = s.charAt(0);
            align = s.charAt(1);
            i = 2;
        } else if (!s.isEmpty() && (s.charAt(0) == '<' || s.charAt(0) == '>' || s.charAt(0) == '^')) {
            align = s.charAt(0);
            i = 1;
        }
        var plus = false;
        if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) {
            plus = s.charAt(i) == '+';
            i++;
        }
        var alternate = false;
        if (i < s.length() && s.charAt(i) == '#') {
            alternate = true;
            i++;
        }
        var zero = false;
        if (i < s.length() && s.charAt(i) == '0' && !(i + 1 < s.length() && s.charAt(i + 1) == '$')) {
            zero = true;
            i++;
        }
        var width = -1;
        ArgRef widthArg = null;
        var start = i;
        var digits = i < s.length() && Character.isDigit(s.charAt(i));
        while (i < s.length() && (digits ? Character.isDigit(s.charAt(i)) : Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_')) i++;
        if (i > start) {
            var word = s.substring(start, i);
            if (i < s.length() && s.charAt(i) == '$') {
                widthArg = digits ? new ArgRef(Integer.parseInt(word), null) : new ArgRef(-1, word);
                i++;
            } else if (digits) {
                width = Integer.parseInt(word);
            } else {
                i = start;
            }
        }
        var precision = -1;
        ArgRef precArg = null;
        if (i < s.length() && s.charAt(i) == '.') {
            i++;
            if (i < s.length() && s.charAt(i) == '*') {
                precArg = new ArgRef(-2, null);
                i++;
            } else {
                var pStart = i;
                var pDigits = i < s.length() && Character.isDigit(s.charAt(i));
                while (i < s.length() && (pDigits ? Character.isDigit(s.charAt(i)) : Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_')) i++;
                var word = s.substring(pStart, i);
                if (word.isEmpty()) return null;
                if (i < s.length() && s.charAt(i) == '$') {
                    precArg = pDigits ? new ArgRef(Integer.parseInt(word), null) : new ArgRef(-1, word);
                    i++;
                } else if (pDigits) {
                    precision = Integer.parseInt(word);
                } else {
                    return null;
                }
            }
        }
        var type = s.substring(i).strip();
        switch (type) {
            case "", "?", "x", "X", "o", "b", "e", "E", "x?", "X?", "p" -> {
            }
            default -> {
                return null;
            }
        }
        return new Spec(fill, align, plus, alternate, zero, width, widthArg, precision, precArg, type);
    }
}
