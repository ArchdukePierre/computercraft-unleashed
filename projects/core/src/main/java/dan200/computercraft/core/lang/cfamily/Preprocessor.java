// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.Languages;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Preprocessor {
    private static final int MAX_INCLUDE_DEPTH = 200;
    private static final int MAX_OUTPUT = 4_000_000;
    private static final int MAX_EXPANSIONS = 2_000_000;

    static final class Macro {
        final String name;
        final boolean function;
        final List<String> params;
        final boolean variadic;
        final List<Token> body;
        final int special;

        Macro(String name, boolean function, List<String> params, boolean variadic, List<Token> body, int special) {
            this.name = name;
            this.function = function;
            this.params = params;
            this.variadic = variadic;
            this.body = body;
            this.special = special;
        }
    }

    private static final class Cond {
        boolean active;
        boolean taken;
        boolean sawElse;
        final boolean parentActive;

        Cond(boolean parentActive) {
            this.parentActive = parentActive;
        }
    }

    private static final class Frame {
        final List<Token> tokens;
        int index;
        final boolean main;
        int lfile;
        int lineDelta;
        final int condDepth;
        final String name;

        Frame(List<Token> tokens, boolean main, int lfile, int condDepth, String name) {
            this.tokens = tokens;
            this.main = main;
            this.lfile = lfile;
            this.condDepth = condDepth;
            this.name = name;
        }
    }

    private final Diags diags;
    private final boolean cpp;
    private final boolean checkMode;
    final List<String> fileNames = new ArrayList<>();
    private final Map<String, Integer> fileIds = new HashMap<>();
    private final Map<String, Macro> macros = new HashMap<>();
    private final List<Cond> conds = new ArrayList<>();
    private final ArrayList<Frame> frames = new ArrayList<>();
    private final ArrayDeque<Token> pending = new ArrayDeque<>();
    private final Set<String> onceFiles = new HashSet<>();
    private final Set<String> includedHeaders = new HashSet<>();
    private final Set<Integer> systemFiles = new HashSet<>();
    private final List<Token> out = new ArrayList<>();
    private final ArrayList<Integer> markerStack = new ArrayList<>();
    private int skipToMarkerDepth = -1;
    private int counter;
    private int expansions;
    boolean missingInclude;

    Preprocessor(Diags diags, boolean cpp, boolean checkMode, String mainFile) {
        this.diags = diags;
        this.cpp = cpp;
        this.checkMode = checkMode;
        fileId(mainFile);
        predefine();
    }

    int fileId(String name) {
        var id = fileIds.get(name);
        if (id != null) return id;
        fileNames.add(name);
        fileIds.put(name, fileNames.size() - 1);
        return fileNames.size() - 1;
    }

    private void define(String name, String body) {
        var lexer = new Lexer(body, diags, cpp, 0, false, true, 0, 0);
        var toks = lexer.tokenize();
        var bodyToks = new ArrayList<Token>();
        for (var t : toks) {
            if (t.kind == Token.Kind.NEWLINE || t.kind == Token.Kind.EOF) break;
            bodyToks.add(t);
        }
        if (!bodyToks.isEmpty()) bodyToks.get(0).spaceBefore = false;
        macros.put(name, new Macro(name, false, List.of(), false, bodyToks, 0));
    }

    private void predefine() {
        macros.put("__LINE__", new Macro("__LINE__", false, List.of(), false, List.of(), 1));
        macros.put("__FILE__", new Macro("__FILE__", false, List.of(), false, List.of(), 2));
        macros.put("__COUNTER__", new Macro("__COUNTER__", false, List.of(), false, List.of(), 3));
        macros.put("__INCLUDE_LEVEL__", new Macro("__INCLUDE_LEVEL__", false, List.of(), false, List.of(), 4));
        define("__DATE__", "\"Jan  1 2026\"");
        define("__TIME__", "\"00:00:00\"");
        define("__STDC__", "1");
        define("__STDC_HOSTED__", "1");
        if (cpp) {
            define("__cplusplus", "202002L");
        } else {
            define("__STDC_VERSION__", "201710L");
        }
        define("__GNUC__", "4");
        define("__GNUC_MINOR__", "2");
        define("__GNUC_PATCHLEVEL__", "1");
        define("__clang__", "1");
        define("__clang_major__", "21");
        define("__clang_minor__", "1");
        define("__clang_patchlevel__", "6");
        define("__x86_64__", "1");
        define("__x86_64", "1");
        define("__amd64__", "1");
        define("__linux__", "1");
        define("__linux", "1");
        define("__unix__", "1");
        define("__unix", "1");
        define("__ELF__", "1");
        define("__LP64__", "1");
        define("_LP64", "1");
        define("__CHAR_BIT__", "8");
        define("__SIZEOF_SHORT__", "2");
        define("__SIZEOF_INT__", "4");
        define("__SIZEOF_LONG__", "8");
        define("__SIZEOF_LONG_LONG__", "8");
        define("__SIZEOF_POINTER__", "8");
        define("__SIZEOF_FLOAT__", "4");
        define("__SIZEOF_DOUBLE__", "8");
        define("__SIZEOF_LONG_DOUBLE__", "16");
        define("__SIZEOF_SIZE_T__", "8");
        define("__SIZEOF_WCHAR_T__", "4");
        define("__SIZEOF_PTRDIFF_T__", "8");
        define("__SCHAR_MAX__", "127");
        define("__SHRT_MAX__", "32767");
        define("__INT_MAX__", "2147483647");
        define("__LONG_MAX__", "9223372036854775807L");
        define("__LONG_LONG_MAX__", "9223372036854775807LL");
        define("__WCHAR_MAX__", "2147483647");
        define("__SIZE_MAX__", "18446744073709551615UL");
        define("__ORDER_LITTLE_ENDIAN__", "1234");
        define("__ORDER_BIG_ENDIAN__", "4321");
        define("__BYTE_ORDER__", "__ORDER_LITTLE_ENDIAN__");
        define("__CC_TWEAKED__", "1");
        define("__computercraft__", "1");
        define("__STDC_UTF_16__", "1");
        define("__STDC_UTF_32__", "1");
    }

    private @Nullable Frame top() {
        return frames.isEmpty() ? null : frames.get(frames.size() - 1);
    }

    private Token rawNext() {
        while (true) {
            var f = top();
            if (f == null) return eofToken();
            var t = f.tokens.get(f.index);
            if (t.kind == Token.Kind.EOF) {
                if (conds.size() > f.condDepth) {
                    diags.error(t.line, t.col, t.col + 1, "unterminated conditional directive");
                    while (conds.size() > f.condDepth) conds.remove(conds.size() - 1);
                }
                frames.remove(frames.size() - 1);
                if (frames.isEmpty()) return t;
                continue;
            }
            f.index++;
            if (f.main) {
                t.file = f.lfile;
                t.lline = t.line + f.lineDelta;
            }
            return t;
        }
    }

    private Token peekRaw() {
        var f = top();
        if (f == null) return eofToken();
        return f.tokens.get(f.index);
    }

    private Token eofToken() {
        var last = out.isEmpty() ? null : out.get(out.size() - 1);
        return new Token(Token.Kind.EOF, "", last == null ? 1 : last.line, last == null ? 1 : last.col, 0, 1);
    }

    private boolean active() {
        return conds.isEmpty() || conds.get(conds.size() - 1).active;
    }

    private List<Token> restOfLine() {
        var list = new ArrayList<Token>();
        while (true) {
            var t = rawNext();
            if (t.kind == Token.Kind.NEWLINE || t.kind == Token.Kind.EOF) break;
            list.add(t);
        }
        return list;
    }

    private void skipLine() {
        while (true) {
            var t = rawNext();
            if (t.kind == Token.Kind.NEWLINE || t.kind == Token.Kind.EOF) break;
        }
    }

    List<Token> run(String source) {
        var lexer = new Lexer(source, diags, cpp, 0, true);
        frames.add(new Frame(lexer.tokenize(), true, 0, 0, fileNames.get(0)));
        try {
            loop();
        } catch (Diags.Fatal e) {
            throw e;
        }
        out.add(eofToken());
        return out;
    }

    private void loop() {
        while (true) {
            var t = nextToken();
            if (t.kind == Token.Kind.EOF) return;
            if (out.size() >= MAX_OUTPUT) diags.fatal(t, "the program is too large after macro expansion");
            out.add(t);
        }
    }

    private Token nextToken() {
        Languages.checkCancelled();
        while (true) {
            Token t;
            if (!pending.isEmpty()) {
                t = pending.removeFirst();
            } else {
                t = rawNext();
                if (t.kind == Token.Kind.EOF) return t;
                if (t.kind == Token.Kind.NEWLINE) continue;
                if (t.lineStart && t.kind == Token.Kind.PUNCT && t.text.equals("#")) {
                    directive(t);
                    continue;
                }
                if (!active() || skipToMarkerDepth >= 0) {
                    skipLineAfter(t);
                    continue;
                }
            }
            if (t.kind == Token.Kind.IDENT && !t.noExpand) {
                if (t.text.equals("_Pragma") && pragmaOperator(t)) continue;
                var m = macros.get(t.text);
                if (m != null) {
                    if (Token.HideSet.contains(t.hide, t.text)) {
                        t.noExpand = true;
                        return t;
                    }
                    if (expand(t, m, pending, true)) continue;
                }
            }
            return t;
        }
    }

    private void skipLineAfter(Token first) {
        if (first.kind == Token.Kind.NEWLINE) return;
        skipLine();
    }

    private boolean expand(Token name, Macro m, ArrayDeque<Token> into, boolean fromFile) {
        Languages.checkCancelled();
        if (++expansions > MAX_EXPANSIONS) diags.fatal(name, "macro expansion is too deep or too large");
        if (m.special != 0) {
            into.addFirst(special(name, m.special));
            return true;
        }
        List<Token> result;
        if (!m.function) {
            var hs = Token.HideSet.add(name.hide, m.name);
            result = subst(m, List.of(), hs, name);
        } else {
            var next = peekForParen(into, fromFile);
            if (next == null) return false;
            var args = collectArgs(name, m, into, fromFile);
            if (args == null) {
                var zero = name.withText(Token.Kind.NUMBER, "0");
                zero.noExpand = true;
                into.addFirst(zero);
                return true;
            }
            var hs = Token.HideSet.add(Token.HideSet.intersect(name.hide, args.closeHide), m.name);
            result = subst(m, args.args, hs, name);
        }
        for (var i = result.size() - 1; i >= 0; i--) into.addFirst(result.get(i));
        return true;
    }

    private Token special(Token name, int kind) {
        var text = switch (kind) {
            case 1 -> Integer.toString(name.lline);
            case 2 -> quote(name.file < fileNames.size() ? fileNames.get(name.file) : "?");
            case 3 -> Integer.toString(counter++);
            default -> Integer.toString(Math.max(0, frames.size() - 1));
        };
        var t = name.withText(kind == 2 ? Token.Kind.STRING : Token.Kind.NUMBER, text);
        t.noExpand = true;
        return t;
    }

    private static String quote(String s) {
        var sb = new StringBuilder("\"");
        for (var i = 0; i < s.length(); i++) {
            var c = s.charAt(i);
            if (c == '"' || c == '\\') sb.append('\\');
            sb.append(c);
        }
        return sb.append('"').toString();
    }

    private static final class Args {
        final List<List<Token>> args;
        final Token.@Nullable HideSet closeHide;

        Args(List<List<Token>> args, Token.@Nullable HideSet closeHide) {
            this.args = args;
            this.closeHide = closeHide;
        }
    }

    private @Nullable Token peekForParen(ArrayDeque<Token> into, boolean fromFile) {
        if (!into.isEmpty()) {
            var t = into.getFirst();
            return t.is("(") ? t : null;
        }
        if (!fromFile) return null;
        var f = top();
        if (f == null) return null;
        var i = f.index;
        while (i < f.tokens.size()) {
            var t = f.tokens.get(i);
            if (t.kind == Token.Kind.NEWLINE) {
                i++;
                continue;
            }
            if (t.kind == Token.Kind.PUNCT && t.text.equals("(")) return t;
            return null;
        }
        return null;
    }

    private Token nextArgToken(ArrayDeque<Token> into, boolean fromFile) {
        if (!into.isEmpty()) return into.removeFirst();
        if (!fromFile) return eofToken();
        while (true) {
            var t = rawNext();
            if (t.kind == Token.Kind.NEWLINE) continue;
            if (t.kind == Token.Kind.PUNCT && t.text.equals("#") && t.lineStart) {
                directive(t);
                continue;
            }
            return t;
        }
    }

    private @Nullable Args collectArgs(Token name, Macro m, ArrayDeque<Token> into, boolean fromFile) {
        nextArgToken(into, fromFile);
        var args = new ArrayList<List<Token>>();
        var cur = new ArrayList<Token>();
        var depth = 0;
        Token close;
        while (true) {
            var t = nextArgToken(into, fromFile);
            if (t.kind == Token.Kind.EOF) {
                diags.error(name, "unterminated function-like macro invocation");
                return null;
            }
            if (t.is("(")) {
                depth++;
            } else if (t.is(")")) {
                if (depth == 0) {
                    close = t;
                    break;
                }
                depth--;
            } else if (t.is(",") && depth == 0 && !(m.variadic && args.size() == m.params.size() - 1)) {
                args.add(cur);
                cur = new ArrayList<>();
                continue;
            }
            cur.add(t);
        }
        args.add(cur);
        var nparams = m.params.size();
        if (nparams == 0 && args.size() == 1 && args.get(0).isEmpty()) {
            args.clear();
        }
        if (m.variadic) {
            if (args.size() == nparams - 1) {
                args.add(new ArrayList<>());
            }
        }
        if (args.size() != nparams) {
            if (args.size() < nparams) {
                diags.error(close, "too few arguments provided to function-like macro invocation");
            } else {
                diags.error(close, "too many arguments provided to function-like macro invocation");
            }
            return null;
        }
        return new Args(args, close.hide);
    }

    private int argDepth;

    private List<Token> expandList(List<Token> tokens) {
        if (argDepth >= MAX_ARG_DEPTH) {
            diags.fatal(tokens.isEmpty() ? null : tokens.get(0), "too deeply nested");
        }
        argDepth++;
        try {
            return expandListHere(tokens);
        } finally {
            argDepth--;
        }
    }

    private static final int MAX_ARG_DEPTH = 256;

    private List<Token> expandListHere(List<Token> tokens) {
        var work = new ArrayDeque<Token>(tokens.size() + 4);
        for (var t : tokens) work.add(t.copy());
        var result = new ArrayList<Token>();
        while (!work.isEmpty()) {
            Languages.checkCancelled();
            var t = work.removeFirst();
            if (t.kind == Token.Kind.IDENT && !t.noExpand) {
                var m = macros.get(t.text);
                if (m != null) {
                    if (Token.HideSet.contains(t.hide, t.text)) {
                        t.noExpand = true;
                    } else if (expand(t, m, work, false)) {
                        continue;
                    }
                }
            }
            result.add(t);
        }
        return result;
    }

    private int paramIndex(Macro m, Token t) {
        if (t.kind != Token.Kind.IDENT) return -1;
        if (m.variadic && t.text.equals("__VA_ARGS__")) return m.params.size() - 1;
        for (var i = 0; i < m.params.size(); i++) {
            if (m.params.get(i).equals(t.text)) return i;
        }
        return -1;
    }

    private List<Token> subst(Macro m, List<List<Token>> args, Token.@Nullable HideSet hs, Token site) {
        var body = m.body;
        var outList = new ArrayList<Token>();
        var expandedArgs = new HashMap<Integer, List<Token>>();
        var n = body.size();
        var i = 0;
        for (; i < n; i++) {
            var t = body.get(i);
            if (m.function && t.is("#") && i + 1 < n && paramIndex(m, body.get(i + 1)) >= 0) {
                var arg = args.get(paramIndex(m, body.get(i + 1)));
                var s = site.withText(Token.Kind.STRING, stringize(arg));
                s.spaceBefore = t.spaceBefore;
                outList.add(s);
                i++;
                continue;
            }
            if (m.variadic && t.kind == Token.Kind.IDENT && t.text.equals("__VA_OPT__") && i + 1 < n && body.get(i + 1).is("(")) {
                var depth = 0;
                var j = i + 1;
                var inner = new ArrayList<Token>();
                for (; j < n; j++) {
                    var u = body.get(j);
                    if (u.is("(")) {
                        if (depth++ == 0) continue;
                    } else if (u.is(")")) {
                        if (--depth == 0) break;
                    }
                    inner.add(u);
                }
                if (!expandArg(args, expandedArgs, m.params.size() - 1).isEmpty()) {
                    var sub = new Macro(m.name, true, m.params, m.variadic, inner, 0);
                    outList.addAll(subst(sub, args, null, site));
                }
                i = j;
                continue;
            }
            var pi = paramIndex(m, t);
            var nextIsPaste = i + 1 < n && body.get(i + 1).is("##");
            if (t.is("##") && i > 0) {
                if (i + 1 >= n) break;
                var rhsTok = body.get(i + 1);
                var rpi = m.function ? paramIndex(m, rhsTok) : -1;
                List<Token> rhs;
                if (rpi >= 0) {
                    rhs = copyAll(args.get(rpi));
                    if (m.variadic && rpi == m.params.size() - 1 && !outList.isEmpty() && outList.get(outList.size() - 1).is(",")) {
                        if (rhs.isEmpty()) {
                            outList.remove(outList.size() - 1);
                        } else {
                            var expanded = copyAll(expandArg(args, expandedArgs, rpi));
                            if (!expanded.isEmpty()) expanded.get(0).spaceBefore = false;
                            outList.addAll(expanded);
                        }
                        i++;
                        continue;
                    }
                } else {
                    rhs = new ArrayList<>(List.of(rhsTok.copy()));
                }
                i++;
                if (rhs.isEmpty()) continue;
                if (outList.isEmpty() || outList.get(outList.size() - 1).kind == Token.Kind.PLACEMARKER) {
                    if (!outList.isEmpty()) outList.remove(outList.size() - 1);
                    outList.addAll(rhs);
                    continue;
                }
                var lhs = outList.remove(outList.size() - 1);
                var glued = paste(lhs, rhs.get(0), site);
                outList.add(glued);
                for (var k = 1; k < rhs.size(); k++) outList.add(rhs.get(k));
                continue;
            }
            if (pi >= 0 && m.function) {
                if (nextIsPaste) {
                    var arg = args.get(pi);
                    if (arg.isEmpty()) {
                        outList.add(site.withText(Token.Kind.PLACEMARKER, ""));
                    } else {
                        var copies = copyAll(arg);
                        copies.get(0).spaceBefore = t.spaceBefore;
                        outList.addAll(copies);
                    }
                    continue;
                }
                var expanded = expandArg(args, expandedArgs, pi);
                var copies = copyAll(expanded);
                if (!copies.isEmpty()) copies.get(0).spaceBefore = t.spaceBefore;
                outList.addAll(copies);
                continue;
            }
            var c = t.copy();
            c.line = site.line;
            c.col = site.col;
            c.file = site.file;
            c.lline = site.lline;
            outList.add(c);
        }
        var result = new ArrayList<Token>(outList.size());
        var first = true;
        for (var t : outList) {
            if (t.kind == Token.Kind.PLACEMARKER) continue;
            t.hide = Token.HideSet.union(t.hide, hs);
            if (t.fromMacro == null) t.fromMacro = m.name;
            if (first) {
                t.spaceBefore = site.spaceBefore;
                first = false;
            }
            t.lineStart = false;
            result.add(t);
        }
        return result;
    }

    private List<Token> expandArg(List<List<Token>> args, Map<Integer, List<Token>> cache, int i) {
        var r = cache.get(i);
        if (r == null) {
            r = expandList(args.get(i));
            cache.put(i, r);
        }
        return r;
    }

    private static List<Token> copyAll(List<Token> list) {
        var r = new ArrayList<Token>(list.size());
        for (var t : list) r.add(t.copy());
        return r;
    }

    private String stringize(List<Token> arg) {
        var sb = new StringBuilder("\"");
        var first = true;
        for (var t : arg) {
            if (!first && t.spaceBefore) sb.append(' ');
            first = false;
            if (t.kind == Token.Kind.STRING || t.kind == Token.Kind.CHAR) {
                for (var i = 0; i < t.text.length(); i++) {
                    var c = t.text.charAt(i);
                    if (c == '"' || c == '\\') sb.append('\\');
                    sb.append(c);
                }
            } else {
                sb.append(t.text);
            }
        }
        return sb.append('"').toString();
    }

    private Token paste(Token lhs, Token rhs, Token site) {
        var text = lhs.text + rhs.text;
        var lexer = new Lexer(text, diags, cpp, site.file, false, true, site.line, site.col);
        var toks = lexer.tokenize();
        var real = new ArrayList<Token>();
        for (var t : toks) {
            if (t.kind != Token.Kind.NEWLINE && t.kind != Token.Kind.EOF) real.add(t);
        }
        if (real.size() != 1) {
            diags.error(site, "pasting formed '" + text + "', an invalid preprocessing token");
            return lhs;
        }
        var t = real.get(0);
        t.line = lhs.line;
        t.col = lhs.col;
        t.file = lhs.file;
        t.lline = lhs.lline;
        t.spaceBefore = lhs.spaceBefore;
        t.hide = Token.HideSet.intersect(lhs.hide, rhs.hide);
        return t;
    }

    private boolean pragmaOperator(Token t) {
        var work = pending;
        Token open = !work.isEmpty() ? work.removeFirst() : nextNonNewline();
        if (!open.is("(")) {
            if (open.kind != Token.Kind.EOF) work.addFirst(open);
            return false;
        }
        Token str = !work.isEmpty() ? work.removeFirst() : nextNonNewline();
        Token close = !work.isEmpty() ? work.removeFirst() : nextNonNewline();
        if (str.kind != Token.Kind.STRING || !close.is(")")) {
            diags.error(t, "_Pragma takes a parenthesized string literal");
            return true;
        }
        var s = str.text;
        var start = s.indexOf('"');
        var body = s.substring(start + 1, s.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
        var lexer = new Lexer(body, diags, cpp, t.file, false, true, t.line, t.col);
        var toks = new ArrayList<Token>();
        for (var x : lexer.tokenize()) {
            if (x.kind != Token.Kind.NEWLINE && x.kind != Token.Kind.EOF) toks.add(x);
        }
        pragma(t, toks);
        return true;
    }

    private Token nextNonNewline() {
        while (true) {
            var t = rawNext();
            if (t.kind != Token.Kind.NEWLINE) return t;
        }
    }

    private void directive(Token hash) {
        var name = rawNext();
        if (name.kind == Token.Kind.NEWLINE || name.kind == Token.Kind.EOF) return;
        var f = top();
        if (name.kind == Token.Kind.NUMBER) {
            var rest = restOfLine();
            if (f != null && f.main) lineMarker(name, rest, f, true);
            return;
        }
        var d = name.text;
        var act = active() && skipToMarkerDepth < 0;
        switch (d) {
            case "if", "ifdef", "ifndef" -> {
                var c = new Cond(act);
                if (!act) {
                    skipLine();
                    c.active = false;
                    c.taken = true;
                } else {
                    var v = switch (d) {
                        case "ifdef" -> definedTest(name, restOfLine());
                        case "ifndef" -> !definedTest(name, restOfLine());
                        default -> evalIf(name, restOfLine());
                    };
                    c.active = v;
                    c.taken = v;
                }
                conds.add(c);
            }
            case "elif", "elifdef", "elifndef" -> {
                if (conds.isEmpty() || f != null && conds.size() <= f.condDepth) {
                    diags.error(name, "#" + d + " without #if");
                    skipLine();
                    return;
                }
                var c = conds.get(conds.size() - 1);
                if (c.sawElse) diags.error(name, "#" + d + " after #else");
                if (!c.parentActive || c.taken) {
                    skipLine();
                    c.active = false;
                } else {
                    var v = switch (d) {
                        case "elifdef" -> definedTest(name, restOfLine());
                        case "elifndef" -> !definedTest(name, restOfLine());
                        default -> evalIf(name, restOfLine());
                    };
                    c.active = v;
                    c.taken = v;
                }
            }
            case "else" -> {
                skipLine();
                if (conds.isEmpty() || f != null && conds.size() <= f.condDepth) {
                    diags.error(name, "#else without #if");
                    return;
                }
                var c = conds.get(conds.size() - 1);
                if (c.sawElse) diags.error(name, "#else after #else");
                c.sawElse = true;
                c.active = c.parentActive && !c.taken;
                c.taken = true;
            }
            case "endif" -> {
                skipLine();
                if (conds.isEmpty() || f != null && conds.size() <= f.condDepth) {
                    diags.error(name, "#endif without #if");
                    return;
                }
                conds.remove(conds.size() - 1);
            }
            default -> {
                if (!act) {
                    skipLine();
                    return;
                }
                switch (d) {
                    case "define" -> defineDirective(name, restOfLine());
                    case "undef" -> {
                        var rest = restOfLine();
                        if (rest.isEmpty() || rest.get(0).kind != Token.Kind.IDENT) {
                            diags.error(name, "macro name missing");
                        } else {
                            macros.remove(rest.get(0).text);
                        }
                    }
                    case "include", "include_next", "import" -> include(name, restOfLine(), d.equals("import"));
                    case "line" -> {
                        var rest = expandList(restOfLine());
                        if (rest.isEmpty() || rest.get(0).kind != Token.Kind.NUMBER) {
                            diags.error(name, "#line directive requires a positive integer argument");
                        } else if (f != null && f.main) {
                            lineMarker(rest.get(0), rest.subList(1, rest.size()), f, false);
                        }
                    }
                    case "error" -> diags.error(name, joinLine(restOfLine()));
                    case "warning" -> diags.warning(name, joinLine(restOfLine()));
                    case "pragma" -> pragma(name, restOfLine());
                    case "ident", "sccs", "assert", "unassert" -> skipLine();
                    default -> {
                        diags.error(name, "invalid preprocessing directive");
                        skipLine();
                    }
                }
            }
        }
    }

    private static String joinLine(List<Token> toks) {
        var sb = new StringBuilder();
        for (var t : toks) {
            if (sb.length() > 0 && t.spaceBefore) sb.append(' ');
            sb.append(t.text);
        }
        return sb.toString();
    }

    private void lineMarker(Token num, List<Token> rest, Frame f, boolean marker) {
        long n;
        try {
            n = Long.parseLong(num.text);
        } catch (NumberFormatException e) {
            diags.error(num, "#line directive requires a simple digit sequence");
            return;
        }
        var file = f.lfile;
        var flag = 0;
        if (!rest.isEmpty() && rest.get(0).kind == Token.Kind.STRING) {
            var s = rest.get(0).text;
            var name = unquote(s);
            file = fileId(name);
            if (marker && rest.size() > 1 && rest.get(1).kind == Token.Kind.NUMBER) {
                flag = rest.get(1).text.equals("1") ? 1 : rest.get(1).text.equals("2") ? 2 : 0;
            }
        }
        f.lfile = file;
        f.lineDelta = (int) n - (num.line + 1);
        if (flag == 1) {
            markerStack.add(file);
        } else if (flag == 2) {
            if (!markerStack.isEmpty()) markerStack.remove(markerStack.size() - 1);
            if (skipToMarkerDepth >= 0 && markerStack.size() <= skipToMarkerDepth) skipToMarkerDepth = -1;
        }
    }

    private static String unquote(String s) {
        var start = s.indexOf('"');
        if (start < 0 || s.length() < start + 2) return s;
        var body = s.substring(start + 1, s.length() - 1);
        var sb = new StringBuilder();
        var i = 0;
        for (; i < body.length(); i++) {
            var c = body.charAt(i);
            if (c == '\\' && i + 1 < body.length()) {
                c = body.charAt(++i);
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private void pragma(Token at, List<Token> rest) {
        if (rest.isEmpty()) return;
        var first = rest.get(0).text;
        if (first.equals("once")) {
            var f = top();
            if (f == null) return;
            if (!f.main) {
                onceFiles.add(f.name);
                return;
            }
            var lf = markerStack.isEmpty() ? f.lfile : markerStack.get(markerStack.size() - 1);
            var name = fileNames.get(lf);
            if (!onceFiles.add(name) && !markerStack.isEmpty() && lf != 0) {
                skipToMarkerDepth = markerStack.size() - 1;
            }
            return;
        }
        if (first.equals("pack")) {
            var t = at.withText(Token.Kind.IDENT, "__pragma_pack");
            t.noExpand = true;
            out.add(t);
            for (var i = 1; i < rest.size(); i++) {
                var x = rest.get(i).copy();
                x.noExpand = true;
                out.add(x);
            }
            var semi = at.withText(Token.Kind.PUNCT, ";");
            out.add(semi);
        }
    }

    private boolean definedTest(Token at, List<Token> rest) {
        if (rest.isEmpty() || rest.get(0).kind != Token.Kind.IDENT) {
            diags.error(at, "macro name missing");
            return false;
        }
        return macros.containsKey(rest.get(0).text);
    }

    private void defineDirective(Token at, List<Token> rest) {
        if (rest.isEmpty() || rest.get(0).kind != Token.Kind.IDENT) {
            diags.error(rest.isEmpty() ? at : rest.get(0), "macro name must be an identifier");
            return;
        }
        var nameTok = rest.get(0);
        var name = nameTok.text;
        if (name.equals("defined")) {
            diags.error(nameTok, "'defined' cannot be used as a macro name");
            return;
        }
        var i = 1;
        var function = false;
        var params = new ArrayList<String>();
        var variadic = false;
        if (rest.size() > 1 && rest.get(1).is("(") && !rest.get(1).spaceBefore) {
            function = true;
            i = 2;
            var expectParam = true;
            while (true) {
                if (i >= rest.size()) {
                    diags.error(nameTok, "missing ')' in macro parameter list");
                    return;
                }
                var t = rest.get(i++);
                if (t.is(")")) break;
                if (t.is(",") && !expectParam) {
                    expectParam = true;
                    continue;
                }
                if (t.is("...") && expectParam) {
                    variadic = true;
                    params.add("__VA_ARGS__");
                    if (i >= rest.size() || !rest.get(i).is(")")) {
                        diags.error(t, "missing ')' in macro parameter list");
                        return;
                    }
                    i++;
                    break;
                }
                if (t.kind == Token.Kind.IDENT && expectParam) {
                    if (i < rest.size() && rest.get(i).is("...")) {
                        variadic = true;
                        params.add(t.text);
                        i++;
                        if (i >= rest.size() || !rest.get(i).is(")")) {
                            diags.error(t, "missing ')' in macro parameter list");
                            return;
                        }
                        i++;
                        break;
                    }
                    if (params.contains(t.text)) {
                        diags.error(t, "duplicate macro parameter name '" + t.text + "'");
                        return;
                    }
                    params.add(t.text);
                    expectParam = false;
                    continue;
                }
                diags.error(t, "invalid token in macro parameter list");
                return;
            }
        }
        var body = new ArrayList<Token>();
        for (; i < rest.size(); i++) body.add(rest.get(i));
        if (!body.isEmpty()) {
            body.get(0).spaceBefore = false;
            if (body.get(0).is("##")) {
                diags.error(body.get(0), "'##' cannot appear at either end of a macro expansion");
                return;
            }
            if (body.get(body.size() - 1).is("##")) {
                diags.error(body.get(body.size() - 1), "'##' cannot appear at either end of a macro expansion");
                return;
            }
        }
        if (function) {
            for (var j = 0; j < body.size(); j++) {
                if (body.get(j).is("#")) {
                    var ok = j + 1 < body.size() && (params.contains(body.get(j + 1).text)
                        || variadic && body.get(j + 1).text.equals("__VA_ARGS__"));
                    if (!ok) {
                        diags.error(body.get(j), "'#' is not followed by a macro parameter");
                        return;
                    }
                }
            }
        }
        var m = new Macro(name, function, params, variadic, body, 0);
        var old = macros.get(name);
        if (old != null && old.special == 0 && !sameMacro(old, m)) {
            diags.warning(nameTok, "'" + name + "' macro redefined");
        }
        macros.put(name, m);
    }

    private static boolean sameMacro(Macro a, Macro b) {
        if (a.function != b.function || a.variadic != b.variadic || !a.params.equals(b.params)) return false;
        if (a.body.size() != b.body.size()) return false;
        for (var i = 0; i < a.body.size(); i++) {
            var x = a.body.get(i);
            var y = b.body.get(i);
            if (!x.text.equals(y.text) || i > 0 && x.spaceBefore != y.spaceBefore) return false;
        }
        return true;
    }

    private void include(Token at, List<Token> rest, boolean once) {
        if (rest.isEmpty()) {
            diags.error(at, "expected \"FILENAME\" or <FILENAME>");
            return;
        }
        String name;
        boolean angled;
        var first = rest.get(0);
        if (first.kind == Token.Kind.STRING && first.text.startsWith("\"")) {
            name = unquote(first.text);
            angled = false;
        } else if (first.is("<")) {
            var sb = new StringBuilder();
            var closed = false;
            for (var i = 1; i < rest.size(); i++) {
                var t = rest.get(i);
                if (t.is(">")) {
                    closed = true;
                    break;
                }
                if (t.spaceBefore && sb.length() > 0) sb.append(' ');
                sb.append(t.text);
            }
            if (!closed) {
                diags.error(at, "expected \"FILENAME\" or <FILENAME>");
                return;
            }
            name = sb.toString();
            angled = true;
        } else {
            var expanded = expandList(rest);
            if (expanded.isEmpty() || expanded.get(0).kind == Token.Kind.IDENT && rest.get(0) == expanded.get(0)) {
                diags.error(at, "expected \"FILENAME\" or <FILENAME>");
                return;
            }
            include(at, expanded, once);
            return;
        }
        var site = first;
        var f = top();
        if (frames.size() > MAX_INCLUDE_DEPTH) {
            diags.fatal(site, "#include nested too deeply");
            return;
        }
        var text = Headers.text(name, cpp);
        if (text == null && !angled && name.startsWith("./")) text = Headers.text(name.substring(2), cpp);
        if (text == null) {
            if (!angled && checkMode) {
                missingInclude = true;
                diags.lenient = true;
                return;
            }
            if (!cpp && Headers.cppOnly(name)) {
                diags.fatal(site, "'" + name + "' file not found (it is a C++ header: name the file .cpp to use C++)");
            }
            diags.fatal(site, "'" + name + "' file not found");
            return;
        }
        if (onceFiles.contains(name) || once && includedHeaders.contains(name)) return;
        includedHeaders.add(name);
        var lineAt = site.line;
        var colAt = site.col;
        if (f != null && !f.main && !f.tokens.isEmpty()) {
            lineAt = f.tokens.get(0).line;
            colAt = f.tokens.get(0).col;
        }
        var id = fileId(name);
        systemFiles.add(id);
        var lexer = new Lexer(text, diags, cpp, id, false, true, lineAt, colAt);
        var toks = lexer.tokenize();
        frames.add(new Frame(toks, false, id, conds.size(), name));
    }

    private boolean evalIf(Token at, List<Token> line) {
        var pre = new ArrayList<Token>();
        var i = 0;
        for (; i < line.size(); i++) {
            var t = line.get(i);
            if (t.kind == Token.Kind.IDENT && t.text.equals("defined")) {
                var j = i + 1;
                var paren = j < line.size() && line.get(j).is("(");
                if (paren) j++;
                if (j >= line.size() || line.get(j).kind != Token.Kind.IDENT) {
                    diags.error(t, "macro name missing");
                    return false;
                }
                var def = macros.containsKey(line.get(j).text);
                if (paren) {
                    j++;
                    if (j >= line.size() || !line.get(j).is(")")) {
                        diags.error(t, "missing ')' after 'defined'");
                        return false;
                    }
                }
                pre.add(number(t, def ? "1" : "0"));
                i = j;
                continue;
            }
            if (t.kind == Token.Kind.IDENT && (t.text.equals("__has_include") || t.text.equals("__has_include_next"))) {
                var j = i + 1;
                if (j >= line.size() || !line.get(j).is("(")) {
                    diags.error(t, "missing '(' after '__has_include'");
                    return false;
                }
                j++;
                var sb = new StringBuilder();
                var angled = false;
                if (j < line.size() && line.get(j).kind == Token.Kind.STRING) {
                    sb.append(unquote(line.get(j).text));
                    j++;
                } else if (j < line.size() && line.get(j).is("<")) {
                    angled = true;
                    j++;
                    while (j < line.size() && !line.get(j).is(">")) sb.append(line.get(j++).text);
                    j++;
                }
                while (j < line.size() && !line.get(j).is(")")) j++;
                var found = Headers.text(sb.toString(), cpp) != null || !angled && sb.length() > 0 && !checkMode
                    && includedHeaders.contains(sb.toString());
                pre.add(number(t, found ? "1" : "0"));
                i = j;
                continue;
            }
            if (t.kind == Token.Kind.IDENT && (t.text.equals("__has_attribute") || t.text.equals("__has_builtin")
                || t.text.equals("__has_feature") || t.text.equals("__has_extension") || t.text.equals("__has_cpp_attribute")
                || t.text.equals("__has_warning") || t.text.equals("__has_c_attribute") || t.text.equals("__has_declspec_attribute"))) {
                var j = i + 1;
                if (j < line.size() && line.get(j).is("(")) {
                    var depth = 0;
                    var arg = "";
                    for (; j < line.size(); j++) {
                        if (line.get(j).is("(")) depth++;
                        if (line.get(j).is(")") && --depth == 0) break;
                        if (line.get(j).kind == Token.Kind.IDENT && arg.isEmpty()) arg = line.get(j).text;
                    }
                    var yes = t.text.equals("__has_builtin") && Builtins.has(arg);
                    pre.add(number(t, yes ? "1" : "0"));
                    i = j;
                    continue;
                }
            }
            pre.add(t);
        }
        var toks = expandList(pre);
        if (toks.isEmpty()) {
            diags.error(at, "expected value in expression");
            return false;
        }
        var ev = new IfEval(toks, at);
        var v = ev.parse();
        return v != null && v.value != 0;
    }

    private Token number(Token at, String v) {
        var t = at.withText(Token.Kind.NUMBER, v);
        t.noExpand = true;
        return t;
    }

    private static final class Val {
        final long value;
        final boolean unsigned;

        Val(long value, boolean unsigned) {
            this.value = value;
            this.unsigned = unsigned;
        }
    }

    private final class IfEval {
        private final List<Token> toks;
        private final Token at;
        private int i;
        private boolean failed;

        IfEval(List<Token> toks, Token at) {
            this.toks = toks;
            this.at = at;
        }

        @Nullable Val parse() {
            var v = cond();
            if (!failed && i < toks.size()) {
                var t = toks.get(i);
                diags.error(t, "token is not a valid binary operator in a preprocessor subexpression");
                return null;
            }
            return failed ? null : v;
        }

        private @Nullable Token peekTok() {
            return i < toks.size() ? toks.get(i) : null;
        }

        private boolean accept(String s) {
            var t = peekTok();
            if (t != null && t.kind == Token.Kind.PUNCT && t.text.equals(s)) {
                i++;
                return true;
            }
            return false;
        }

        private Val fail(String msg, @Nullable Token t) {
            if (!failed) diags.error(t == null ? at : t, msg);
            failed = true;
            return new Val(0, false);
        }

        private Val cond() {
            var c = binary(0);
            if (accept("?")) {
                var a = cond();
                if (!accept(":")) return fail("expected ':' in preprocessor expression", peekTok());
                var b = cond();
                var uns = a.unsigned || b.unsigned;
                return c.value != 0 ? new Val(a.value, uns) : new Val(b.value, uns);
            }
            return c;
        }

        private static int prec(String op) {
            return switch (op) {
                case "||" -> 1;
                case "&&" -> 2;
                case "|" -> 3;
                case "^" -> 4;
                case "&" -> 5;
                case "==", "!=" -> 6;
                case "<", ">", "<=", ">=" -> 7;
                case "<<", ">>" -> 8;
                case "+", "-" -> 9;
                case "*", "/", "%" -> 10;
                default -> -1;
            };
        }

        private Val binary(int minPrec) {
            var lhs = unary();
            while (true) {
                var t = peekTok();
                if (t == null || t.kind != Token.Kind.PUNCT) return lhs;
                var p = prec(t.text);
                if (p < 0 || p < minPrec) return lhs;
                i++;
                var rhs = binary(p + 1);
                lhs = apply(t, lhs, rhs);
            }
        }

        private Val apply(Token t, Val a, Val b) {
            var op = t.text;
            if (op.equals("&&")) return new Val(a.value != 0 && b.value != 0 ? 1 : 0, false);
            if (op.equals("||")) return new Val(a.value != 0 || b.value != 0 ? 1 : 0, false);
            var uns = a.unsigned || b.unsigned;
            long x = a.value;
            long y = b.value;
            switch (op) {
                case "+":
                    return new Val(x + y, uns);
                case "-":
                    return new Val(x - y, uns);
                case "*":
                    return new Val(x * y, uns);
                case "/":
                case "%":
                    if (y == 0) return fail("division by zero in preprocessor expression", t);
                    if (uns) {
                        return new Val(op.equals("/") ? Long.divideUnsigned(x, y) : Long.remainderUnsigned(x, y), true);
                    }
                    if (x == Long.MIN_VALUE && y == -1) return new Val(op.equals("/") ? x : 0, false);
                    return new Val(op.equals("/") ? x / y : x % y, false);
                case "<<":
                    return new Val(y >= 64 || y < 0 ? 0 : x << y, a.unsigned);
                case ">>":
                    if (y >= 64 || y < 0) return new Val(a.unsigned || x >= 0 ? 0 : -1, a.unsigned);
                    return new Val(a.unsigned ? x >>> y : x >> y, a.unsigned);
                case "<":
                    return new Val((uns ? Long.compareUnsigned(x, y) < 0 : x < y) ? 1 : 0, false);
                case ">":
                    return new Val((uns ? Long.compareUnsigned(x, y) > 0 : x > y) ? 1 : 0, false);
                case "<=":
                    return new Val((uns ? Long.compareUnsigned(x, y) <= 0 : x <= y) ? 1 : 0, false);
                case ">=":
                    return new Val((uns ? Long.compareUnsigned(x, y) >= 0 : x >= y) ? 1 : 0, false);
                case "==":
                    return new Val(x == y ? 1 : 0, false);
                case "!=":
                    return new Val(x != y ? 1 : 0, false);
                case "&":
                    return new Val(x & y, uns);
                case "|":
                    return new Val(x | y, uns);
                case "^":
                    return new Val(x ^ y, uns);
                default:
                    return fail("invalid preprocessor operator", t);
            }
        }

        private Val unary() {
            var t = peekTok();
            if (t == null) return fail("expected value in expression", toks.isEmpty() ? at : toks.get(toks.size() - 1));
            i++;
            if (t.kind == Token.Kind.PUNCT) {
                switch (t.text) {
                    case "(" -> {
                        var v = cond();
                        if (!accept(")")) return fail("expected ')' in preprocessor expression", peekTok());
                        return v;
                    }
                    case "!" -> {
                        var v = unary();
                        return new Val(v.value == 0 ? 1 : 0, false);
                    }
                    case "-" -> {
                        var v = unary();
                        return new Val(-v.value, v.unsigned);
                    }
                    case "+" -> {
                        return unary();
                    }
                    case "~" -> {
                        var v = unary();
                        return new Val(~v.value, v.unsigned);
                    }
                    default -> {
                        return fail("invalid token at start of a preprocessor expression", t);
                    }
                }
            }
            if (t.kind == Token.Kind.NUMBER) {
                var lit = Literals.parseInteger(t.text);
                if (lit == null) {
                    if (Literals.looksFloat(t.text)) return fail("floating point literal in preprocessor expression", t);
                    return fail("invalid integer constant in preprocessor expression", t);
                }
                return new Val(lit.value, lit.unsigned || lit.value < 0);
            }
            if (t.kind == Token.Kind.CHAR) {
                var c = Literals.parseChar(t.text, cpp);
                return new Val(c == null ? 0 : c.value, false);
            }
            if (t.kind == Token.Kind.IDENT) {
                if (cpp && t.text.equals("true")) return new Val(1, false);
                if (i < toks.size() && toks.get(i).is("(")) {
                    return fail("function-like macro '" + t.text + "' is not defined", t);
                }
                return new Val(0, false);
            }
            return fail("invalid token at start of a preprocessor expression", t);
        }
    }

    boolean isSystemFile(int id) {
        return systemFiles.contains(id);
    }

    boolean isMacro(String name) {
        return macros.containsKey(name);
    }
}
