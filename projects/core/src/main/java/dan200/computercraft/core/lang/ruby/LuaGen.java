// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.ruby.Node.*;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class LuaGen {
    private static final Set<String> LUA_KEYWORDS = Set.of(
        "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto", "if", "in", "local", "nil",
        "not", "or", "repeat", "return", "then", "true", "until", "while"
    );

    private static final int MAX_DEPTH = 2000;

    private static final Set<String> KERNEL_DIRECT = Set.of(
        "puts", "print", "p", "pp", "require", "require_relative", "load", "raise", "fail", "format", "sprintf",
        "printf", "gets", "sleep", "rand", "srand", "Integer", "Float", "String", "Array", "Hash", "catch", "throw",
        "exit", "exit!", "abort", "at_exit", "putc", "warn", "lambda", "proc", "loop", "caller", "binding", "readline",
        "readlines"
    );

    static final class Out {
        final StringBuilder sb = new StringBuilder();
        int line;

        Out(int line) {
            this.line = line;
        }

        void at(int target) {
            while (line < target) {
                sb.append('\n');
                line++;
            }
        }

        void w(String s) {
            sb.append(s);
        }

        boolean isEmpty() {
            return sb.length() == 0;
        }

        void append(Out other) {
            sb.append(other.sb);
            if (other.line > line) line = other.line;
        }
    }

    enum FnKind { MAIN, DEF, CLASS, BLOCK, LAMBDA }

    static final class Loop {
        final int id;
        final int protect;
        final @Nullable String result;
        boolean usesNext;
        boolean usesRedo;
        boolean breakLabel;

        Loop(int id, int protect, @Nullable String result) {
            this.id = id;
            this.protect = protect;
            this.result = result;
        }
    }

    static final class Exit {
        final String code;
        final int level;
        final String action;

        Exit(String code, int level, String action) {
            this.code = code;
            this.level = level;
            this.action = action;
        }
    }

    static final class Region {
        final @Nullable Region outer;
        final Map<String, Exit> exits = new LinkedHashMap<>();

        Region(@Nullable Region outer) {
            this.outer = outer;
        }
    }

    static final class Fn {
        final @Nullable Fn parent;
        final FnKind kind;
        final Scope scope;
        int temp;
        boolean usesSD;
        boolean usesSelf;
        boolean needsRetCatch;
        int protect;
        @Nullable Region region;
        final ArrayDeque<Loop> loops = new ArrayDeque<>();
        @Nullable Def def;
        @Nullable String ownerVar;
        String label;
        @Nullable String breakTag;
        boolean tableLocals;
        int retryId = -1;
        int retryLevel;
        int inlineBlocks;
        @Nullable String eiRestore;

        Fn(@Nullable Fn parent, FnKind kind, Scope scope, String label) {
            this.parent = parent;
            this.kind = kind;
            this.scope = scope;
            this.label = label;
            if (parent != null && (kind == FnKind.BLOCK || kind == FnKind.LAMBDA)) {
                def = parent.def;
                ownerVar = parent.ownerVar;
            }
        }

        boolean isBlock() {
            return kind == FnKind.BLOCK || kind == FnKind.LAMBDA;
        }

        String temp() {
            temp++;
            return "T" + temp;
        }
    }

    static final class Ctx {
        static final int VOID = 0;
        static final int ASSIGN = 1;
        static final int RETURN = 2;
        static final int REGION = 3;

        static final Ctx VOID_CTX = new Ctx(VOID, "");
        static final Ctx RETURN_CTX = new Ctx(RETURN, "");
        static final Ctx REGION_CTX = new Ctx(REGION, "");

        final int kind;
        final String target;

        Ctx(int kind, String target) {
            this.kind = kind;
            this.target = target;
        }

        static Ctx assign(String target) {
            return new Ctx(ASSIGN, target);
        }

        boolean isVoid() {
            return kind == VOID;
        }

        boolean returns() {
            return kind == RETURN || kind == REGION;
        }
    }

    static final class Ex {
        final String code;
        final boolean pure;
        final char type;

        Ex(String code, boolean pure, char type) {
            this.code = code;
            this.pure = pure;
            this.type = type;
        }

        static Ex of(String code) {
            return new Ex(code, false, '?');
        }
    }

    static final class Raw extends Node {
        final String code;

        Raw(int line, String code) {
            super(line);
            this.code = code;
        }
    }

    private Out out = new Out(1);
    private Fn fn;
    private final Parser parser;
    private final String source;
    private final String chunkName;
    private final String fileName;
    private final boolean irb;
    private final boolean frozenLiterals;
    private final Set<String> userMethods = new HashSet<>();
    private final Map<String, String> aliases = new LinkedHashMap<>();
    private final List<String> floats = new ArrayList<>();
    private final Map<String, Integer> floatIndex = new HashMap<>();
    private final List<String> frozenStrings = new ArrayList<>();
    private final Map<String, Integer> frozenIndex = new HashMap<>();
    private final List<String> specs = new ArrayList<>();
    private final List<String> lineMap = new ArrayList<>();
    private final StringBuilder nativeOps = new StringBuilder();
    private final Set<String> ivarOrder = new LinkedHashSet<>();
    private int regexCount;
    private int labelCount;
    private int loopIds;
    private int depth;
    private final ArrayDeque<String> classPath = new ArrayDeque<>();

    LuaGen(Parser parser, String source, String chunkName, boolean irb) {
        this.parser = parser;
        this.source = source;
        this.chunkName = chunkName;
        this.irb = irb;
        this.frozenLiterals = parser.frozenLiterals();
        this.fileName = chunkName.startsWith("@") || chunkName.startsWith("=") ? chunkName.substring(1) : chunkName;
        fn = new Fn(null, FnKind.MAIN, parser.mainScope, "<main>");
    }

    private String breathe() {
        alias("BREATHE", "R.breathe");
        return "YC = YC + 1 if YC > 2048 then YC = 0 BREATHE() end ";
    }

    private String alias(String name, String expr) {
        aliases.putIfAbsent(name, expr);
        return name;
    }

    private String rt(String name) {
        return alias("R_" + name, "R." + name);
    }

    static String q(String s) {
        var out = new StringBuilder(s.length() + 2);
        out.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 32 || c >= 127) {
                        out.append('\\').append(String.format(Locale.ROOT, "%03d", c & 0xFF));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }

    static boolean isLuaIdent(String s) {
        if (s.isEmpty() || LUA_KEYWORDS.contains(s)) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || (i > 0 && c >= '0' && c <= '9');
            if (!ok) return false;
        }
        return true;
    }

    static String field(String obj, String name) {
        return isLuaIdent(name) ? obj + "." + name : obj + "[" + q(name) + "]";
    }

    static String number(double value) {
        if (Double.isNaN(value)) return "(0/0)";
        if (Double.isInfinite(value)) return value > 0 ? "math.huge" : "(-math.huge)";
        String text;
        if (value == Math.rint(value) && Math.abs(value) < 1e18) {
            text = Long.toString((long) value);
        } else if (value == Math.rint(value)) {
            text = new BigDecimal(value).toPlainString();
        } else {
            text = Double.toString(value).replace('E', 'e');
        }
        return value < 0 ? "(" + text + ")" : text;
    }

    private void enterDepth() {
        if (++depth > MAX_DEPTH) throw new CompileError(0, 1, "too deeply nested");
    }

    private void leaveDepth() {
        depth--;
    }

    private void stmtText(String text) {
        if (text.startsWith("(")) out.w(";");
        out.w(text);
        out.w(" ");
    }

    private Out capture() {
        var saved = out;
        out = new Out(saved.line);
        return saved;
    }

    private Out restore(Out saved) {
        var captured = out;
        out = saved;
        return captured;
    }

    String generate(Node program) {
        collectMethodNames(program);
        var main = fn;
        declareLocals(main);
        var saved = capture();
        if (irb) {
            emitBody(program, Ctx.RETURN_CTX);
        } else {
            emitBody(program, Ctx.VOID_CTX);
        }
        var body = restore(saved);
        if (main.needsRetCatch) {
            alias("PCALL", "pcall");
            out.w(functionPrologue(main, "") + "local RT = {} return " + rt("catchret") + "(RT, PCALL(function() ");
            out.append(body);
            out.w(" end)) ");
        } else {
            out.w(functionPrologue(main, ""));
            out.append(body);
        }
        int last = Math.max(out.line, parser.lastLine());
        out.at(last);
        lineMap.add("1, " + last + ", " + q("<main>"));

        var header = new StringBuilder();
        header.append("local R = require(\"cc.internal.ruby.runtime\") ");
        header.append("local M, TY, MISS, S, OBJ, CREF, KC, G = R.M, type, R.miss, R.str, R.Object, R.topcref, R.topcref.c, R.G ");
        for (var entry : aliases.entrySet()) {
            header.append("local ").append(entry.getKey()).append(" = ").append(entry.getValue()).append(' ');
        }
        header.append("local FL, FS, SP, RX = {}, {}, {}, {} ");
        header.append("local YC = 0 ");
        if (irb) {
            header.append("local IV = R.irbvars ");
            var names = new ArrayList<String>();
            for (var local : main.scope.locals) {
                if (!local.param && !local.hidden) names.add(q(local.name));
            }
            if (!names.isEmpty()) header.append("R.irb_declare(").append(String.join(", ", names)).append(") ");
        }
        header.append("local function MAIN(self, B) ");

        var tail = new StringBuilder(" end ");
        for (int i = 0; i < floats.size(); i++) tail.append("FL[").append(i + 1).append("] = R.float(").append(floats.get(i)).append(") ");
        for (int i = 0; i < frozenStrings.size(); i++) tail.append("FS[").append(i + 1).append("] = R.fstr(").append(frozenStrings.get(i)).append(") ");
        for (int i = 0; i < specs.size(); i++) tail.append("SP[").append(i + 1).append("] = ").append(specs.get(i)).append(' ');
        tail.append("R.lines(").append(q(chunkName)).append(", {");
        tail.append(String.join(", ", lineMap));
        tail.append("}, ").append(q(nativeOps.toString())).append(") ");
        if (!ivarOrder.isEmpty()) {
            var names = new ArrayList<String>();
            for (var name : ivarOrder) names.add(q(name));
            tail.append("R.ivars({").append(String.join(", ", names)).append("}) ");
        }
        int dataStart = parser.dataStart();
        String data = dataStart >= 0 && dataStart <= source.length() ? q(source.substring(dataStart)) : "nil";
        if (irb) {
            tail.append("return R.irb(MAIN, ").append(q(chunkName)).append(")");
        } else {
            tail.append("return R.main(MAIN, ").append(q(chunkName)).append(", ").append(data).append(", ...)");
        }
        return header + out.sb.toString() + tail;
    }

    private void collectMethodNames(Node node) {
        visitAll(node, n -> {
            if (n instanceof Def def) userMethods.add(def.name);
            if (n instanceof Alias alias && !alias.global) userMethods.add(alias.newName);
            if (n instanceof Call call && (call.name.equals("define_method") || call.name.equals("alias_method"))) {
                for (var arg : call.args) {
                    if (arg instanceof Sym sym) userMethods.add(sym.name);
                    if (arg instanceof Str str) userMethods.add(str.value);
                }
            }
        });
    }

    private static void visitAll(@Nullable Node node, java.util.function.Consumer<Node> visitor) {
        if (node == null) return;
        visitor.accept(node);
        for (var child : children(node)) visitAll(child, visitor);
    }

    static List<@Nullable Node> children(Node n) {
        var out = new ArrayList<@Nullable Node>();
        if (n instanceof Seq s) {
            out.addAll(s.stmts);
        } else if (n instanceof DStr d) {
            out.addAll(d.parts);
        } else if (n instanceof XStr d) {
            out.addAll(d.parts);
        } else if (n instanceof DSym d) {
            out.addAll(d.parts);
        } else if (n instanceof Regex d) {
            out.addAll(d.parts);
        } else if (n instanceof ArrayLit a) {
            out.addAll(a.elems);
        } else if (n instanceof HashLit h) {
            out.addAll(h.items);
        } else if (n instanceof Pair p) {
            out.add(p.key);
            out.add(p.value);
        } else if (n instanceof Splat s) {
            out.add(s.value);
        } else if (n instanceof DSplat s) {
            out.add(s.value);
        } else if (n instanceof BlockPass s) {
            out.add(s.value);
        } else if (n instanceof RangeLit r) {
            out.add(r.lo);
            out.add(r.hi);
        } else if (n instanceof VarAsgn v) {
            out.add(v.value);
        } else if (n instanceof Const c) {
            out.add(c.scope);
        } else if (n instanceof ConstAsgn c) {
            out.add(c.target);
            out.add(c.value);
        } else if (n instanceof Call c) {
            out.add(c.recv);
            out.addAll(c.args);
            out.add(c.blockArg);
            out.add(c.block);
        } else if (n instanceof Block b) {
            out.addAll(b.params.optionalDefaults);
            out.addAll(b.params.keywordDefaults);
            out.add(b.body);
        } else if (n instanceof Super s) {
            if (s.args != null) out.addAll(s.args);
            out.add(s.blockArg);
            out.add(s.block);
        } else if (n instanceof Yield y) {
            out.addAll(y.args);
        } else if (n instanceof Not x) {
            out.add(x.value);
        } else if (n instanceof And x) {
            out.add(x.left);
            out.add(x.right);
        } else if (n instanceof Or x) {
            out.add(x.left);
            out.add(x.right);
        } else if (n instanceof Defined x) {
            out.add(x.value);
        } else if (n instanceof OpAsgn x) {
            out.add(x.target);
            out.add(x.value);
        } else if (n instanceof MAsgn x) {
            out.add(x.targets);
            out.add(x.value);
        } else if (n instanceof Mlhs x) {
            out.addAll(x.targets);
        } else if (n instanceof If x) {
            out.add(x.cond);
            out.add(x.then);
            out.add(x.otherwise);
        } else if (n instanceof While x) {
            out.add(x.cond);
            out.add(x.body);
        } else if (n instanceof For x) {
            out.add(x.target);
            out.add(x.iter);
            out.add(x.body);
        } else if (n instanceof Case x) {
            out.add(x.subject);
            out.addAll(x.whens);
            out.add(x.otherwise);
        } else if (n instanceof When x) {
            out.addAll(x.values);
            out.add(x.body);
        } else if (n instanceof CaseIn x) {
            out.add(x.subject);
            out.addAll(x.clauses);
            out.add(x.otherwise);
        } else if (n instanceof InClause x) {
            out.add(x.pattern);
            out.add(x.guard);
            out.add(x.body);
        } else if (n instanceof MatchPattern x) {
            out.add(x.value);
            out.add(x.pattern);
        } else if (n instanceof Body x) {
            out.add(x.body);
            out.addAll(x.rescues);
            out.add(x.otherwise);
            out.add(x.ensure);
        } else if (n instanceof Rescue x) {
            out.addAll(x.classes);
            out.add(x.target);
            out.add(x.body);
        } else if (n instanceof BeginBlock x) {
            out.add(x.body);
        } else if (n instanceof Jump x) {
            out.add(x.value);
        } else if (n instanceof Def x) {
            out.add(x.singleton);
            out.addAll(x.params.optionalDefaults);
            out.addAll(x.params.keywordDefaults);
            out.add(x.body);
        } else if (n instanceof ClassDef x) {
            out.add(x.path);
            out.add(x.superclass);
            out.add(x.body);
        } else if (n instanceof PrePost x) {
            out.add(x.body);
        } else if (n instanceof PValue x) {
            out.add(x.value);
        } else if (n instanceof PPin x) {
            out.add(x.value);
        } else if (n instanceof PArray x) {
            out.add(x.constant);
            out.addAll(x.pre);
            out.addAll(x.post);
        } else if (n instanceof PFind x) {
            out.add(x.constant);
            out.addAll(x.middle);
        } else if (n instanceof PHash x) {
            out.add(x.constant);
            out.addAll(x.values);
        } else if (n instanceof PAlt x) {
            out.addAll(x.alts);
        } else if (n instanceof PAs x) {
            out.add(x.pattern);
        } else if (n instanceof Parser.StrLabel x) {
            out.add(x.key);
        }
        return out;
    }

    private static boolean contains(@Nullable Node node, Predicate<Node> test, boolean intoBlocks) {
        if (node == null) return false;
        if (test.test(node)) return true;
        if (node instanceof Def || node instanceof ClassDef) return false;
        if (!intoBlocks && node instanceof Block) return false;
        for (var child : children(node)) {
            if (contains(child, test, intoBlocks)) return true;
        }
        return false;
    }

    private void declareLocals(Fn f) {
        int count = 0;
        for (var local : f.scope.locals) {
            if (!local.param) count++;
        }
        f.tableLocals = count > 150;
        for (var local : f.scope.locals) {
            if (irb && f.kind == FnKind.MAIN) {
                local.lua = field("IV", local.name);
            } else if (local.hidden) {
                local.lua = switch (local.name) {
                    case "*" -> "FW_R";
                    case "**" -> "FW_K";
                    default -> "FW_B";
                };
            } else if (f.tableLocals && !local.param) {
                local.lua = field("LV", local.name);
            } else {
                local.lua = luaLocalName(local.name);
            }
        }
    }

    static String luaLocalName(String name) {
        if (isLuaIdent(name) && !name.equals("_ENV") && !name.equals("self")) return name;
        var out = new StringBuilder("L_");
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_') {
                out.append(c);
            } else {
                out.append(String.format(Locale.ROOT, "X%02x", (int) c));
            }
        }
        return out.toString();
    }

    private String functionPrologue(Fn f, String paramCode) {
        var sb = new StringBuilder();
        if (f.kind == FnKind.DEF || f.isBlock()) sb.append(breathe());
        if (f.isBlock() && (f.usesSelf || f.usesSD)) sb.append("local self = BS or self ");
        if (f.usesSD) {
            if (f.isBlock()) {
                sb.append("local SD = BS and (M[TY(BS)] or BS)[\"#all\"] or SD ");
            } else {
                sb.append("local SD = (M[TY(self)] or self)[\"#all\"] ");
            }
        }
        if (f.kind == FnKind.CLASS) sb.append("local KC = CREF.c ");
        if (f.tableLocals) sb.append("local LV = {} ");
        if (!(irb && f.kind == FnKind.MAIN) && !f.tableLocals) {
            var names = new ArrayList<String>();
            for (var local : f.scope.locals) {
                if (local.param || local.hidden) continue;
                names.add(local.lua);
            }
            for (int i = 0; i < names.size(); i += 100) {
                sb.append("local ").append(String.join(", ", names.subList(i, Math.min(names.size(), i + 100)))).append(' ');
            }
        }
        sb.append(paramCode);
        return sb.toString();
    }

    private void emitBody(Node body, Ctx ctx) {
        if (body instanceof Seq seq) {
            var stmts = seq.stmts;
            if (stmts.isEmpty()) {
                applyValue(ctx, new Ex("nil", true, 'n'));
                return;
            }
            for (int i = 0; i < stmts.size(); i++) statement(stmts.get(i), i == stmts.size() - 1 ? ctx : Ctx.VOID_CTX);
        } else {
            statement(body, ctx);
        }
    }

    private void statement(Node node, Ctx ctx) {
        out.at(node.line);
        int savedTemp = fn.temp;
        var saved = capture();
        emit(node, ctx);
        var captured = restore(saved);
        if (fn.temp > savedTemp && captured.sb.indexOf("local ") >= 0) {
            out.w("do ");
            out.append(captured);
            out.w(" end ");
        } else {
            out.append(captured);
        }
        fn.temp = savedTemp;
    }

    private void applyValue(Ctx ctx, Ex value) {
        switch (ctx.kind) {
            case Ctx.VOID -> {
                if (value.pure) return;
                if (isCallText(value.code)) {
                    stmtText(value.code);
                } else {
                    stmtText("TY(" + value.code + ")");
                }
            }
            case Ctx.ASSIGN -> {
                if (!ctx.target.equals(value.code)) out.w(ctx.target + " = " + value.code + " ");
            }
            case Ctx.RETURN -> {
                var restore = fn.eiRestore;
                if (restore != null) {
                    var t = fn.temp();
                    out.w("local " + t + " = " + value.code + " R.ei = " + restore + " return " + t + " ");
                } else {
                    out.w("return " + nonTail(value.code) + " ");
                }
            }
            default -> {
                var restore = fn.eiRestore;
                if (restore != null) {
                    var t = fn.temp();
                    out.w("local " + t + " = " + value.code + " R.ei = " + restore + " return nil, " + t + " ");
                } else {
                    out.w("return nil, " + value.code + " ");
                }
            }
        }
    }

    private static String nonTail(String code) {
        return isCallText(code) ? "(" + code + ")" : code;
    }

    static boolean isCallText(String code) {
        if (!code.endsWith(")") || code.startsWith("not ")) return false;
        int depth = 0;
        boolean inString = false;
        for (int i = code.length() - 1; i >= 0; i--) {
            char c = code.charAt(i);
            if (inString) {
                if (c == '"') {
                    int slashes = 0;
                    for (int j = i - 1; j >= 0 && code.charAt(j) == '\\'; j--) slashes++;
                    if (slashes % 2 == 0) inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == ')') {
                depth++;
            } else if (c == '(') {
                depth--;
                if (depth == 0) {
                    var before = code.substring(0, i).trim();
                    if (before.isEmpty()) return false;
                    char last = before.charAt(before.length() - 1);
                    return Character.isLetterOrDigit(last) || last == '_' || last == ')' || last == ']';
                }
            }
        }
        return false;
    }

    private void emit(Node node, Ctx ctx) {
        Languages.checkCancelled();
        enterDepth();
        try {
            emitInner(node, ctx);
        } finally {
            leaveDepth();
        }
    }

    private void emitInner(Node node, Ctx ctx) {
        if (node instanceof Seq seq) {
            emitBody(seq, ctx);
        } else if (node instanceof If n) {
            emitIf(n, ctx);
        } else if (node instanceof While n) {
            emitWhile(n, ctx);
        } else if (node instanceof For n) {
            emitFor(n, ctx);
        } else if (node instanceof Case n) {
            emitCase(n, ctx);
        } else if (node instanceof CaseIn n) {
            emitCaseIn(n, ctx);
        } else if (node instanceof Body n) {
            emitProtected(n, ctx);
        } else if (node instanceof BeginBlock n) {
            emit(n.body, ctx);
        } else if (node instanceof Jump n) {
            emitJump(n);
        } else if (node instanceof Lit n && (n.kind == LitKind.REDO || n.kind == LitKind.RETRY)) {
            emitRedoRetry(n);
        } else if (node instanceof Def n) {
            emitDef(n, ctx);
        } else if (node instanceof ClassDef n) {
            emitClass(n, ctx);
        } else if (node instanceof VarAsgn n) {
            emitVarAsgn(n, ctx);
        } else if (node instanceof ConstAsgn n) {
            var value = expr(nonNull(n.value));
            applyValue(ctx, constAssign(n.target, value));
        } else if (node instanceof OpAsgn n) {
            emitOpAsgn(n, ctx);
        } else if (node instanceof MAsgn n) {
            emitMasgn(n, ctx);
        } else if (node instanceof Call n && n.has(Node.ATTR_ASGN)) {
            emitAttrAsgn(n, ctx);
        } else if (node instanceof Call n && n.block != null) {
            emitBlockCall(n, ctx);
        } else if (node instanceof Super n && n.block != null) {
            emitSuperWithBlock(n, ctx);
        } else if (node instanceof And n) {
            emitAndOr(n.left, n.right, true, ctx);
        } else if (node instanceof Or n) {
            emitAndOr(n.left, n.right, false, ctx);
        } else if (node instanceof Alias n) {
            if (n.global) {
                stmtText(rt("galias") + "(" + q(n.newName) + ", " + q(n.oldName) + ")");
            } else {
                stmtText(rt("alias") + "(" + definee() + ", " + q(n.newName) + ", " + q(n.oldName) + ")");
            }
            applyValue(ctx, new Ex("nil", true, 'n'));
        } else if (node instanceof Undef n) {
            for (var name : n.names) stmtText(rt("undef") + "(" + definee() + ", " + q(name) + ")");
            applyValue(ctx, new Ex("nil", true, 'n'));
        } else if (node instanceof PrePost n) {
            var block = n.block;
            if (n.post && block != null) {
                out.w(rt("at_exit_fn") + "(");
                out.append(blockFunction(block, false, null));
                out.w(") ");
            } else {
                emit(n.body, Ctx.VOID_CTX);
            }
            applyValue(ctx, new Ex("nil", true, 'n'));
        } else if (node instanceof MatchPattern n) {
            emitMatchPattern(n, ctx);
        } else {
            applyValue(ctx, expr(node));
        }
    }

    private static <T> T nonNull(@Nullable T value) {
        if (value == null) throw new CompileError(0, 1, "internal error: missing value");
        return value;
    }

    Ex expr(Node node) {
        if (node instanceof Call call && call.recv instanceof Call && spineLength(call) > SPINE_LIMIT) return flatSpine(call);
        enterDepth();
        try {
            return exprInner(node);
        } finally {
            leaveDepth();
        }
    }

    private static final int SPINE_LIMIT = 12;

    private static int spineLength(Call call) {
        int length = 0;
        Node node = call;
        while (node instanceof Call c && c.recv != null && length <= SPINE_LIMIT) {
            length++;
            node = c.recv;
        }
        return length;
    }

    private Ex flatSpine(Call top) {
        var spine = new ArrayList<Call>();
        Node node = top;
        while (node instanceof Call c && c.recv != null) {
            spine.add(c);
            node = c.recv;
        }
        var first = expr(node);
        var t = fn.temp();
        out.w("local " + t + " = " + first.code + " ");
        for (int i = spine.size() - 1; i >= 0; i--) {
            var call = spine.get(i);
            var receiver = call.recv;
            call.recv = new Raw(call.line, t);
            try {
                var value = expr(call);
                if (!value.code.equals(t)) out.w(t + " = " + value.code + " ");
            } finally {
                call.recv = receiver;
            }
        }
        return new Ex(t, true, '?');
    }

    private Ex valueViaTemp(Node node) {
        var t = fn.temp();
        out.w("local " + t + " ");
        emit(node, Ctx.assign(t));
        return new Ex(t, true, '?');
    }

    private Ex exprInner(Node node) {
        if (node instanceof Raw raw) return new Ex(raw.code, true, '?');
        if (node instanceof Lit n) {
            return switch (n.kind) {
                case NIL -> new Ex("nil", true, 'n');
                case TRUE -> new Ex("true", true, 'b');
                case FALSE -> new Ex("false", true, 'b');
                case SELF -> {
                    useSelf();
                    yield new Ex("self", true, '?');
                }
                case FILE -> new Ex(strLit(fileName), false, 's');
                case ENCODING -> new Ex("R.ENCODING", true, 't');
                case DIR -> Ex.of(rt("dir_of") + "(" + q(fileName) + ")");
                default -> valueViaTemp(node);
            };
        }
        if (node instanceof Num n) {
            if (n.isFloat) return new Ex(floatConst(n.value), true, 'f');
            var big = n.bigText;
            if (big != null) return new Ex(rt("bigint") + "(" + q(big) + ")", false, 'i');
            return new Ex(number(n.value), true, 'i');
        }
        if (node instanceof Str n) return new Ex(strLit(n.value), frozenLiterals, 's');
        if (node instanceof DStr n) return new Ex("S(" + concatParts(n.parts) + ")", false, 's');
        if (node instanceof XStr n) return Ex.of(rt("xstr") + "(" + concatParts(n.parts) + ")");
        if (node instanceof Sym n) return new Ex(q(n.name), true, 'y');
        if (node instanceof DSym n) return new Ex("(" + concatParts(n.parts) + ")", false, 'y');
        if (node instanceof Regex n) return regex(n);
        if (node instanceof ArrayLit n) return arrayLit(n.elems);
        if (node instanceof HashLit n) return hashLit(n);
        if (node instanceof RangeLit n) {
            var parts = exprs(Arrays.asList(n.lo, n.hi));
            return new Ex(rt("range") + "(" + parts.get(0).code + ", " + parts.get(1).code + ", " + n.exclusive + ")", false, 't');
        }
        if (node instanceof Var n) return varRef(n);
        if (node instanceof NthRef n) return Ex.of(rt("nth") + "(" + n.n + ")");
        if (node instanceof BackRef n) return Ex.of(rt("backref") + "(" + q(String.valueOf(n.kind)) + ")");
        if (node instanceof Const n) return constRef(n);
        if (node instanceof Call n) return callExpr(n);
        if (node instanceof Block n) return lambdaLiteral(n);
        if (node instanceof Super n) {
            if (n.block != null) return valueViaTemp(n);
            return Ex.of(superCall(n, null));
        }
        if (node instanceof Yield n) return yieldExpr(n);
        if (node instanceof Not n) return new Ex("not " + paren(expr(n.value)), false, 'b');
        if (node instanceof And n) return andOrExpr(n.left, n.right, true);
        if (node instanceof Or n) return andOrExpr(n.left, n.right, false);
        if (node instanceof Defined n) return defined(n.value);
        if (node instanceof Parser.StrLabel n) return expr(n.key);
        if (node instanceof Seq seq && seq.stmts.size() == 1) return expr(seq.stmts.get(0));
        if (node instanceof Pair || node instanceof Splat || node instanceof DSplat || node instanceof BlockPass || node instanceof Forward) {
            throw new CompileError(0, 1, "syntax error, unexpected argument");
        }
        if (node instanceof Mlhs) throw new CompileError(0, 1, "syntax error, unexpected multiple assignment");
        return valueViaTemp(node);
    }

    private Ex andOrExpr(Node left, Node right, boolean and) {
        var l = expr(left);
        var saved = capture();
        var r = expr(right);
        var setup = restore(saved);
        if (setup.isEmpty()) return new Ex("(" + l.code + (and ? " and " : " or ") + r.code + ")", false, '?');
        var t = fn.temp();
        out.w("local " + t + " = " + l.code + " ");
        out.w((and ? "if " : "if not ") + t + " then ");
        out.append(setup);
        out.w(t + " = " + r.code + " end ");
        return new Ex(t, true, '?');
    }

    private static String paren(Ex e) {
        if (e.pure) return e.code;
        return "(" + e.code + ")";
    }

    private void useSelf() {
        for (var f = fn; f != null && f.isBlock(); f = f.parent) f.usesSelf = true;
    }

    private void useSD() {
        for (var f = fn; f != null; f = f.parent) {
            f.usesSD = true;
            if (!f.isBlock()) break;
        }
        useSelf();
    }

    List<Ex> exprs(List<? extends @Nullable Node> nodes) {
        var result = new ArrayList<Ex>();
        for (var node : nodes) {
            if (node == null) {
                result.add(new Ex("nil", true, 'n'));
                continue;
            }
            var saved = capture();
            var e = expr(node);
            var setup = restore(saved);
            if (!setup.isEmpty()) {
                for (int i = 0; i < result.size(); i++) result.set(i, forceTemp(result.get(i)));
                out.append(setup);
            }
            result.add(e);
        }
        return result;
    }

    private static boolean isConstantEx(Ex e) {
        var c = e.code;
        if (c.equals("nil") || c.equals("true") || c.equals("false") || c.equals("self")) return true;
        if (!c.isEmpty() && (Character.isDigit(c.charAt(0)) || c.charAt(0) == '"')) return e.pure;
        if (c.startsWith("(-") && e.type == 'i') return true;
        return c.startsWith("FL[") || c.startsWith("FS[");
    }

    private Ex forceTemp(Ex e) {
        if (isConstantEx(e)) return e;
        var t = fn.temp();
        out.w("local " + t + " = " + e.code + " ");
        return new Ex(t, true, e.type);
    }

    private Ex pure(Ex e) {
        if (e.pure) return e;
        var t = fn.temp();
        out.w("local " + t + " = " + e.code + " ");
        return new Ex(t, true, e.type);
    }

    private String cond(Node node) {
        return expr(node).code;
    }

    private String floatConst(double value) {
        String text;
        if (Double.isNaN(value)) {
            text = "0/0";
        } else if (Double.isInfinite(value)) {
            text = value > 0 ? "math.huge" : "-math.huge";
        } else if (value == 0 && 1 / value < 0) {
            text = "-1 / math.huge";
        } else {
            text = Double.toString(value).replace('E', 'e');
        }
        var index = floatIndex.get(text);
        if (index == null) {
            floats.add(text);
            index = floats.size();
            floatIndex.put(text, index);
        }
        return "FL[" + index + "]";
    }

    private String strLit(String value) {
        if (frozenLiterals) {
            var index = frozenIndex.get(value);
            if (index == null) {
                frozenStrings.add(q(value));
                index = frozenStrings.size();
                frozenIndex.put(value, index);
            }
            return "FS[" + index + "]";
        }
        return "S(" + q(value) + ")";
    }

    private String concatParts(List<Node> parts) {
        var values = new ArrayList<@Nullable Node>();
        for (var part : parts) values.add(part instanceof Str ? null : part);
        var compiled = exprs(values);
        var pieces = new ArrayList<String>();
        for (int i = 0; i < parts.size(); i++) {
            var part = parts.get(i);
            if (part instanceof Str str) {
                if (!str.value.isEmpty()) pieces.add(q(str.value));
            } else {
                var e = compiled.get(i);
                pieces.add(e.type == 'y' && e.code.startsWith("\"") ? e.code : alias("TOS", "R.tos") + "(" + e.code + ")");
            }
        }
        if (pieces.isEmpty()) return "\"\"";
        if (pieces.size() == 1) return pieces.get(0);
        var groups = new ArrayList<String>();
        for (int i = 0; i < pieces.size(); i += 40) {
            groups.add("(" + String.join(" .. ", pieces.subList(i, Math.min(pieces.size(), i + 40))) + ")");
        }
        return String.join(" .. ", groups);
    }

    private Ex regex(Regex n) {
        boolean dynamic = false;
        for (var part : n.parts) {
            if (!(part instanceof Str)) dynamic = true;
        }
        if (!dynamic) {
            var src = new StringBuilder();
            for (var part : n.parts) src.append(((Str) part).value);
            int index = ++regexCount;
            return new Ex("(RX[" + index + "] or " + rt("rxc") + "(RX, " + index + ", " + q(src.toString()) + ", " + q(n.flags) + "))", false, 't');
        }
        return new Ex(rt("regex") + "(" + concatParts(n.parts) + ", " + q(n.flags) + ")", false, 't');
    }

    private Ex arrayLit(List<Node> elems) {
        boolean splat = false;
        for (var elem : elems) {
            if (elem instanceof Splat || (elem instanceof HashLit h && !h.braces && hasDSplat(h))) splat = true;
        }
        var values = new ArrayList<@Nullable Node>();
        for (var elem : elems) {
            if (elem instanceof Splat s) {
                values.add(s.value == null ? hiddenVar(elem.line, "*") : s.value);
            } else {
                values.add(elem);
            }
        }
        var compiled = exprs(values);
        var items = new ArrayList<String>();
        for (int i = 0; i < elems.size(); i++) {
            var code = compiled.get(i).code;
            items.add(elems.get(i) instanceof Splat ? rt("spl") + "(" + code + ")" : code);
        }
        if (!items.isEmpty()) {
            var last = items.get(items.size() - 1);
            if (last.endsWith(")")) items.set(items.size() - 1, "(" + last + ")");
        }
        var body = "{n = " + items.size() + (items.isEmpty() ? "" : ", " + String.join(", ", items)) + "}";
        if (splat) return new Ex(rt("arr_splat") + "(" + body + ")", false, 'a');
        return new Ex(alias("ARR", "R.arr") + "(" + body + ")", false, 'a');
    }

    private static boolean hasDSplat(HashLit h) {
        for (var item : h.items) {
            if (item instanceof DSplat) return true;
        }
        return false;
    }

    private Ex hashLit(HashLit n) {
        var nodes = new ArrayList<@Nullable Node>();
        boolean dsplat = false;
        for (var item : n.items) {
            if (item instanceof Pair p) {
                nodes.add(p.key);
                nodes.add(p.value);
            } else if (item instanceof DSplat d) {
                dsplat = true;
                nodes.add(d.value == null ? hiddenVar(item.line, "**") : d.value);
            }
        }
        var compiled = exprs(nodes);
        var items = new ArrayList<String>();
        int i = 0;
        for (var item : n.items) {
            if (item instanceof Pair) {
                items.add(compiled.get(i++).code);
                items.add(compiled.get(i++).code);
            } else {
                items.add(rt("dspl") + "(" + compiled.get(i++).code + ")");
            }
        }
        if (!items.isEmpty()) {
            var last = items.get(items.size() - 1);
            if (last.endsWith(")")) items.set(items.size() - 1, "(" + last + ")");
        }
        var body = "{" + String.join(", ", items) + "}";
        if (dsplat) return new Ex(rt("hash_dsplat") + "(" + body + ", " + items.size() + ")", false, 'h');
        return new Ex(alias("HL", "R.hash_lit") + "(" + body + ", " + items.size() + ")", false, 'h');
    }

    private Ex varRef(Var n) {
        return switch (n.kind) {
            case LOCAL -> {
                var local = n.local;
                if (local == null) local = fn.scope.lookup(n.name);
                if (local == null) throw new CompileError(0, 1, "undefined local variable " + n.name);
                yield new Ex(local.lua, true, '?');
            }
            case IVAR -> {
                useSelf();
                yield Ex.of("self[" + q(n.name) + "]");
            }
            case GVAR -> Ex.of("G[" + q(n.name) + "]");
            default -> Ex.of(rt("cvget") + "(CREF, " + q(n.name) + ")");
        };
    }

    private Ex constRef(Const n) {
        if (n.top) return Ex.of(rt("const_in") + "(OBJ, " + q(n.name) + ")");
        if (n.scope != null) {
            var scope = expr(n.scope);
            return Ex.of(rt("const_in") + "(" + scope.code + ", " + q(n.name) + ")");
        }
        return Ex.of("(" + field("KC", n.name) + " or " + rt("const") + "(CREF, " + q(n.name) + "))");
    }

    private Ex constAssign(Const target, Ex value) {
        if (target.top) {
            var v = pure(value);
            stmtText(rt("const_set_in") + "(OBJ, " + q(target.name) + ", " + v.code + ")");
            return v;
        }
        var scopeNode = target.scope;
        if (scopeNode != null) {
            var scope = pure(expr(scopeNode));
            var v = pure(value);
            stmtText(rt("const_set_in") + "(" + scope.code + ", " + q(target.name) + ", " + v.code + ")");
            return v;
        }
        var v = pure(value);
        stmtText(rt("const_set") + "(CREF, " + q(target.name) + ", " + v.code + ")");
        return v;
    }

    private String definee() {
        if (fn.kind == FnKind.CLASS) return "self";
        if (fn.kind == FnKind.MAIN) return "OBJ";
        useSelf();
        return rt("definee") + "(self)";
    }

    private void emitVarAsgn(VarAsgn n, Ctx ctx) {
        var value = nonNull(n.value);
        switch (n.kind) {
            case LOCAL -> {
                var local = nonNull(n.local);
                if (isControl(value)) {
                    emit(value, Ctx.assign(local.lua));
                } else {
                    out.w(local.lua + " = " + expr(value).code + " ");
                }
                applyValue(ctx, new Ex(local.lua, true, '?'));
            }
            case IVAR -> {
                useSelf();
                var e = ctx.isVoid() ? expr(value) : pure(expr(value));
                ivarOrder.add(n.name);
                out.w("self[" + q(n.name) + "] = " + e.code + " ");
                if (!ctx.isVoid()) applyValue(ctx, e);
            }
            case GVAR -> {
                var e = pure(expr(value));
                out.w("G[" + q(n.name) + "] = " + e.code + " ");
                if (!ctx.isVoid()) applyValue(ctx, e);
            }
            default -> {
                var e = pure(expr(value));
                stmtText(rt("cvset") + "(CREF, " + q(n.name) + ", " + e.code + ")");
                if (!ctx.isVoid()) applyValue(ctx, e);
            }
        }
    }

    private static boolean isControl(Node node) {
        return node instanceof If || node instanceof Case || node instanceof CaseIn || node instanceof Body
            || node instanceof BeginBlock || node instanceof While || node instanceof For || node instanceof Seq
            || (node instanceof Call c && c.block != null);
    }

    private void assignTo(Node target, String value) {
        if (target instanceof VarAsgn v) {
            switch (v.kind) {
                case LOCAL -> out.w(nonNull(v.local).lua + " = " + value + " ");
                case IVAR -> {
                    useSelf();
                    ivarOrder.add(v.name);
                    out.w("self[" + q(v.name) + "] = " + value + " ");
                }
                case GVAR -> out.w("G[" + q(v.name) + "] = " + value + " ");
                default -> stmtText(rt("cvset") + "(CREF, " + q(v.name) + ", " + value + ")");
            }
        } else if (target instanceof ConstAsgn c) {
            constAssign(c.target, new Ex(value, true, '?'));
        } else if (target instanceof Call call) {
            var args = new ArrayList<>(call.args);
            args.add(new Raw(call.line, value));
            emitAttrAsgn(new Call(call.line, call.recv, call.name, args, call.flags), Ctx.VOID_CTX);
        } else if (target instanceof Mlhs mlhs) {
            var t = fn.temp();
            out.w("local " + t + " = " + rt("masgn") + "(" + value + ") ");
            destructure(mlhs, t);
        } else if (target instanceof Splat s) {
            if (s.value != null) assignTo(s.value, rt("to_a") + "(" + value + ")");
        } else {
            throw new CompileError(0, 1, "syntax error, unexpected assignment");
        }
    }

    private void destructure(Mlhs mlhs, String array) {
        int splat = -1;
        for (int i = 0; i < mlhs.targets.size(); i++) {
            if (mlhs.targets.get(i) instanceof Splat) splat = i;
        }
        int n = mlhs.targets.size();
        for (int i = 0; i < n; i++) {
            var target = mlhs.targets.get(i);
            if (splat < 0 || i < splat) {
                assignTo(target, array + "[" + (i + 1) + "]");
            } else if (i == splat) {
                var s = (Splat) target;
                if (s.value != null) assignTo(s.value, rt("mrest") + "(" + array + ", " + (splat + 1) + ", " + (n - splat - 1) + ")");
            } else {
                assignTo(target, rt("mpost") + "(" + array + ", " + splat + ", " + (n - splat - 1) + ", " + (i - splat - 1) + ")");
            }
        }
    }

    private void emitMasgn(MAsgn n, Ctx ctx) {
        var targets = n.targets;
        if (n.value instanceof ArrayLit list && !hasSplat(list.elems) && !hasSplatOrNested(targets)) {
            var values = exprs(list.elems);
            var temps = new ArrayList<String>();
            for (var v : values) {
                var t = fn.temp();
                out.w("local " + t + " = " + v.code + " ");
                temps.add(t);
            }
            for (int i = 0; i < targets.targets.size(); i++) assignTo(targets.targets.get(i), i < temps.size() ? temps.get(i) : "nil");
            if (!ctx.isVoid()) applyValue(ctx, Ex.of(alias("ARR", "R.arr") + "({n = " + temps.size() + (temps.isEmpty() ? "" : ", " + String.join(", ", temps)) + "})"));
            return;
        }
        var value = forceTemp(expr(n.value));
        var arr = fn.temp();
        out.w("local " + arr + " = " + rt("masgn") + "(" + value.code + ") ");
        destructure(targets, arr);
        applyValue(ctx, new Ex(n.value instanceof ArrayLit ? arr : value.code, true, '?'));
    }

    private static boolean hasSplat(List<Node> nodes) {
        for (var node : nodes) {
            if (node instanceof Splat) return true;
        }
        return false;
    }

    private static boolean hasSplatOrNested(Mlhs mlhs) {
        for (var node : mlhs.targets) {
            if (node instanceof Splat || node instanceof Mlhs) return true;
        }
        return false;
    }

    private void emitAttrAsgn(Call n, Ctx ctx) {
        var nodes = new ArrayList<@Nullable Node>();
        nodes.add(n.recv);
        nodes.addAll(n.args);
        var compiled = exprs(nodes);
        var recv = pure(compiled.get(0));
        var args = new ArrayList<String>();
        for (int i = 1; i < compiled.size(); i++) args.add(pure(compiled.get(i)).code);
        var value = args.get(args.size() - 1);
        boolean selfRecv = n.recv instanceof Lit lit && lit.kind == LitKind.SELF;
        String callee = selfRecv ? selfCallee(n.name, 1) : callee(recv, n.name);
        var call = callee + "(" + recv.code + ", nil, " + args.size() + ", " + String.join(", ", args) + ")";
        if (n.has(Node.SAFE_NAV)) {
            out.w("if " + recv.code + " ~= nil then ");
            stmtText(call);
            out.w("end ");
        } else {
            stmtText(call);
        }
        applyValue(ctx, new Ex(value, true, '?'));
    }

    private void emitOpAsgn(OpAsgn n, Ctx ctx) {
        var target = n.target;
        String op = n.op;
        if (target instanceof Var v && v.kind == VarKind.LOCAL) {
            var name = nonNull(v.local).lua;
            opAssignPlace(name, true, op, n.value, ctx);
            return;
        }
        if (target instanceof Var v && v.kind == VarKind.IVAR) {
            useSelf();
            ivarOrder.add(v.name);
            opAssignPlace("self[" + q(v.name) + "]", false, op, n.value, ctx);
            return;
        }
        if (target instanceof Var v && v.kind == VarKind.GVAR) {
            opAssignPlace("G[" + q(v.name) + "]", false, op, n.value, ctx);
            return;
        }
        if (target instanceof Var v) {
            var t = fn.temp();
            out.w("local " + t + " = " + rt(op.equals("||") ? "cvget_or_nil" : "cvget") + "(CREF, " + q(v.name) + ") ");
            emitOpTail(t, op, n.value, () -> stmtText(rt("cvset") + "(CREF, " + q(v.name) + ", " + t + ")"));
            applyValue(ctx, new Ex(t, true, '?'));
            return;
        }
        if (target instanceof Const c) {
            var t = fn.temp();
            var scopeNode = c.scope;
            if (scopeNode != null || c.top) {
                var scope = c.top ? "OBJ" : pure(expr(nonNull(scopeNode))).code;
                out.w("local " + t + " = " + rt(op.equals("||") ? "const_in_or_nil" : "const_in") + "(" + scope + ", " + q(c.name) + ") ");
                emitOpTail(t, op, n.value, () -> stmtText(rt("const_set_in") + "(" + scope + ", " + q(c.name) + ", " + t + ")"));
            } else {
                out.w("local " + t + " = " + rt(op.equals("||") ? "const_or_nil" : "const") + "(CREF, " + q(c.name) + ") ");
                emitOpTail(t, op, n.value, () -> stmtText(rt("const_set") + "(CREF, " + q(c.name) + ", " + t + ")"));
            }
            applyValue(ctx, new Ex(t, true, '?'));
            return;
        }
        if (target instanceof Call call) {
            boolean index = call.name.equals("[]");
            var nodes = new ArrayList<@Nullable Node>();
            nodes.add(call.recv);
            nodes.addAll(call.args);
            var compiled = exprs(nodes);
            var recv = forceTemp(compiled.get(0));
            var args = new ArrayList<String>();
            for (int i = 1; i < compiled.size(); i++) args.add(forceTemp(compiled.get(i)).code);
            var t = fn.temp();
            boolean safe = call.has(Node.SAFE_NAV);
            boolean selfRecv = call.recv instanceof Lit lit && lit.kind == LitKind.SELF;
            String getName = index ? "[]" : call.name;
            String setName = index ? "[]=" : call.name + "=";
            String argList = args.isEmpty() ? "" : ", " + String.join(", ", args);
            String getter = (selfRecv ? selfCallee(getName, 1) : callee(recv, getName)) + "(" + recv.code + ", nil, " + args.size() + argList + ")";
            out.w("local " + t + " ");
            if (safe) out.w("if " + recv.code + " ~= nil then ");
            out.w(t + " = " + getter + " ");
            emitOpTail(t, op, n.value, () -> stmtText((selfRecv ? selfCallee(setName, 1) : callee(recv, setName)) + "(" + recv.code + ", nil, " + (args.size() + 1) + argList + ", " + t + ")"));
            if (safe) out.w("end ");
            applyValue(ctx, new Ex(t, true, '?'));
            return;
        }
        throw new CompileError(0, 1, "syntax error, unexpected operator-assignment");
    }

    private void emitOpTail(String t, String op, Node valueNode, Runnable store) {
        if (op.equals("||") || op.equals("&&")) {
            out.w((op.equals("||") ? "if not " : "if ") + t + " then ");
            var value = expr(valueNode);
            out.w(t + " = " + value.code + " ");
            store.run();
            out.w("end ");
        } else {
            var value = expr(valueNode);
            out.w(t + " = " + binop(op, new Ex(t, true, '?'), value).code + " ");
            store.run();
        }
    }

    private void opAssignPlace(String place, boolean local, String op, Node valueNode, Ctx ctx) {
        if (op.equals("||") || op.equals("&&")) {
            out.w((op.equals("||") ? "if not " : "if ") + place + " then ");
            var value = expr(valueNode);
            out.w(place + " = " + value.code + " ");
            out.w("end ");
        } else {
            var value = expr(valueNode);
            out.w(place + " = " + binop(op, new Ex(place, local, '?'), value).code + " ");
        }
        applyValue(ctx, new Ex(place, local, '?'));
    }

    private static boolean isBinaryOperator(String name) {
        return switch (name) {
            case "+", "-", "*", "/", "%", "**", "==", "!=", "<", "<=", ">", ">=", "===", "=~", "!~", "<=>", "<<", ">>",
                "&", "|", "^" -> true;
            default -> false;
        };
    }

    private void noteOp(String op, String left, String right) {
        nativeOps.append(out.line).append(' ').append(op).append(' ')
            .append(operandName(left)).append(' ').append(operandName(right)).append('\n');
    }

    static String operandName(String code) {
        if (code.isEmpty()) return "-";
        char first = code.charAt(0);
        if (Character.isDigit(first)) return "#";
        int i = 0;
        while (i < code.length() && (Character.isLetterOrDigit(code.charAt(i)) || code.charAt(i) == '_')) i++;
        if (i == 0) return "-";
        if (i == code.length()) return code;
        if (code.startsWith("[\"", i) && code.endsWith("\"]")) {
            var name = code.substring(i + 2, code.length() - 2);
            for (int j = 0; j < name.length(); j++) {
                char c = name.charAt(j);
                if (c <= ' ' || c == '"' || c == '\\' || c >= 127) return "-";
            }
            return name.isEmpty() ? "-" : name;
        }
        return "-";
    }

    private Ex binop(String op, Ex left, Ex right) {
        var args = "(" + left.code + ", " + right.code + ")";
        return switch (op) {
            case "+", "-", "*" -> {
                boolean safe = op.equals("*")
                    ? smallLiteral(left, 1L << 26) && smallLiteral(right, 1L << 26)
                    : smallLiteral(left, 1L << 31) || smallLiteral(right, 1L << 31);
                if (!safe) {
                    var helper = op.equals("+") ? alias("ADD", "R.add") : op.equals("-") ? alias("SUB", "R.sub") : alias("MUL", "R.mul");
                    yield new Ex(helper + args, false, left.type == 'i' && right.type == 'i' ? 'i' : '?');
                }
                if (left.type != 'i' || right.type != 'i') noteOp(op, left.code, right.code);
                yield new Ex("(" + left.code + " " + op + " " + right.code + ")", false, left.type == 'i' && right.type == 'i' ? 'i' : '?');
            }
            case "<", "<=", ">", ">=" -> {
                noteOp(op, left.code, right.code);
                yield new Ex("(" + left.code + " " + op + " " + right.code + ")", false, 'b');
            }
            case "/" -> Ex.of(alias("DIV", "R.div") + args);
            case "%" -> {
                if (right.type == 'i' && !right.code.equals("0")) {
                    noteOp(op, left.code, right.code);
                    yield Ex.of("(" + left.code + " % " + right.code + ")");
                }
                yield Ex.of(alias("MOD", "R.mod") + args);
            }
            case "**" -> Ex.of(alias("POW", "R.pow") + args);
            case "==" -> isIdentityLiteral(right)
                ? new Ex("(" + left.code + " == " + right.code + ")", false, 'b')
                : new Ex(alias("EQ", "R.eq") + args, false, 'b');
            case "!=" -> isIdentityLiteral(right)
                ? new Ex("(" + left.code + " ~= " + right.code + ")", false, 'b')
                : new Ex(alias("NE", "R.ne") + args, false, 'b');
            case "===" -> new Ex(alias("EQQ", "R.eqq") + args, false, 'b');
            case "=~" -> Ex.of(alias("MATCH", "R.match_op") + args);
            case "!~" -> new Ex("not " + alias("MATCH", "R.match_op") + args, false, 'b');
            default -> {
                var recv = pure(left);
                yield Ex.of(callee(recv, op) + "(" + recv.code + ", nil, 1, " + right.code + ")");
            }
        };
    }

    private static boolean smallLiteral(Ex e, long limit) {
        if (e.type != 'i') return false;
        var code = e.code;
        if (code.startsWith("(-") && code.endsWith(")")) code = code.substring(2, code.length() - 1);
        if (code.isEmpty() || code.length() > 12 || !code.chars().allMatch(Character::isDigit)) return false;
        return Long.parseLong(code) < limit;
    }

    private static boolean isIdentityLiteral(Ex e) {
        return e.code.equals("nil") || e.code.equals("true") || e.code.equals("false") || (e.type == 'y' && e.code.startsWith("\""));
    }

    private String callee(Ex recv, String name) {
        String base = switch (recv.type) {
            case 'i' -> alias("MN", "R.M.number");
            case 'y' -> alias("MSY", "R.M.string");
            case 'n' -> alias("MNIL", "R.M[\"nil\"]");
            case 's', 'a', 'h', 'f', 't', 'p' -> recv.code;
            default -> "(M[TY(" + recv.code + ")] or " + recv.code + ")";
        };
        return "(" + field(base, name) + " or MISS(" + recv.code + ", " + q(name) + "))";
    }

    private String selfCallee(String name, int kind) {
        useSD();
        return "(" + field("SD", name) + " or MISS(self, " + q(name) + ", " + kind + "))";
    }

    static final class Args {
        final List<String> fixed;
        final String count;
        final @Nullable String dynamic;
        final @Nullable String block;

        Args(List<String> fixed, String count, @Nullable String dynamic, @Nullable String block) {
            this.fixed = fixed;
            this.count = count;
            this.dynamic = dynamic;
            this.block = block;
        }

        String list() {
            return fixed.isEmpty() ? "" : ", " + String.join(", ", fixed);
        }
    }

    private static boolean needsDynamic(List<Node> args) {
        for (var arg : args) {
            if (arg instanceof Splat || arg instanceof Forward) return true;
            if (arg instanceof HashLit h && !h.braces && hasDSplat(h)) return true;
        }
        return args.size() > 120;
    }

    private Args compileArgs(@Nullable Node recvNode, List<Node> args, @Nullable Node blockArg, Ex[] recvOut) {
        var nodes = new ArrayList<@Nullable Node>();
        if (recvNode != null) nodes.add(recvNode);
        boolean dynamic = needsDynamic(args);
        boolean hasForward = false;
        for (var arg : args) {
            if (arg instanceof Splat s) {
                nodes.add(s.value == null ? hiddenVar(arg.line, "*") : s.value);
            } else if (arg instanceof Forward) {
                hasForward = true;
            } else {
                nodes.add(arg);
            }
        }
        if (blockArg instanceof BlockPass pass) nodes.add(pass.value == null ? hiddenVar(blockArg.line, "&") : pass.value);
        var compiled = exprs(nodes);
        int i = 0;
        if (recvNode != null) recvOut[0] = compiled.get(i++);
        var items = new ArrayList<String>();
        boolean kw = false;
        for (var arg : args) {
            if (arg instanceof Splat) {
                items.add(rt("spl") + "(" + compiled.get(i++).code + ")");
            } else if (arg instanceof Forward) {
                var rest = fn.scope.lookup("*");
                var kwrest = fn.scope.lookup("**");
                if (rest == null || kwrest == null) throw new CompileError(0, 1, "unexpected ...");
                items.add(rt("spl") + "(" + rest.lua + ")");
                items.add(rt("kwh") + "(" + kwrest.lua + ")");
            } else if (arg instanceof HashLit h && !h.braces) {
                var code = compiled.get(i++).code;
                items.add(dynamic ? rt("kwh") + "(" + code + ")" : code);
                kw = true;
            } else {
                items.add(compiled.get(i++).code);
            }
        }
        String block = null;
        if (blockArg instanceof BlockPass pass) {
            var code = compiled.get(i).code;
            block = pass.value == null ? code : alias("BLKA", "R.blockarg") + "(" + code + ")";
        } else if (hasForward) {
            var blk = fn.scope.lookup("&");
            if (blk != null) block = blk.lua;
        }
        if (dynamic) {
            return new Args(List.of(), "", rt("va") + "({n = " + items.size() + (items.isEmpty() ? "" : ", " + String.join(", ", items)) + "})", block);
        }
        if (!items.isEmpty()) {
            var last = items.get(items.size() - 1);
            if (last.endsWith(")")) items.set(items.size() - 1, "(" + last + ")");
        }
        return new Args(items, kw ? "-" + items.size() : String.valueOf(items.size()), null, block);
    }

    private Node hiddenVar(int line, String name) {
        var local = fn.scope.lookup(name);
        if (local == null) {
            var what = name.equals("&") ? "block" : name.equals("*") ? "rest" : "keyword rest";
            throw new CompileError(0, 1, "no anonymous " + what + " parameter");
        }
        return new Var(line, VarKind.LOCAL, name, local);
    }

    private String invoke(String callee, String self, String block, Args args) {
        if (args.dynamic != null) return rt("callv") + "(" + callee + ", " + self + ", " + block + ", " + args.dynamic + ")";
        return callee + "(" + self + ", " + block + ", " + args.count + args.list() + ")";
    }

    private boolean isKernelDirect(Call n) {
        return n.recv == null && KERNEL_DIRECT.contains(n.name) && !userMethods.contains(n.name);
    }

    private String kernel(String name) {
        return alias("K_" + luaSafe(name), "R.K[" + q(name) + "]");
    }

    private Ex callExpr(Call n) {
        if (n.block != null || n.has(Node.ATTR_ASGN)) return valueViaTemp(n);

        if (n.recv == null && n.args.isEmpty() && n.blockArg == null && !userMethods.contains(n.name)) {
            switch (n.name) {
                case "block_given?", "iterator?" -> {
                    return new Ex("(B ~= nil)", false, 'b');
                }
                case "__method__" -> {
                    var def = fn.def;
                    return def == null ? new Ex("nil", true, 'n') : new Ex(q(def.name), true, 'y');
                }
                case "__dir__" -> {
                    return Ex.of(rt("dir_of") + "(" + q(fileName) + ")");
                }
                default -> {
                }
            }
        }

        var recvNode = n.recv;
        if (recvNode != null && n.args.size() == 1 && n.blockArg == null && !(n.args.get(0) instanceof Splat)
            && !(n.args.get(0) instanceof HashLit h && !h.braces) && isBinaryOperator(n.name) && !n.has(Node.SAFE_NAV)) {
            var parts = exprs(Arrays.asList(recvNode, n.args.get(0)));
            return binop(n.name, parts.get(0), parts.get(1));
        }
        if (recvNode != null && n.args.isEmpty() && n.blockArg == null && !n.has(Node.SAFE_NAV)) {
            if (n.name.equals("-@")) {
                var value = expr(recvNode);
                if (value.type != 'i') noteOp("-@", value.code, "-");
                return new Ex("(-" + paren(value) + ")", false, value.type == 'i' ? 'i' : '?');
            }
            if (n.name.equals("!")) return new Ex("not " + paren(expr(recvNode)), false, 'b');
        }

        var recvHolder = new Ex[1];
        var args = compileArgs(recvNode, n.args, n.blockArg, recvHolder);
        String block = args.block == null ? "nil" : args.block;

        if (recvNode == null) {
            if (isKernelDirect(n)) {
                useSelf();
                return Ex.of(invoke(kernel(n.name), "self", block, args));
            }
            return Ex.of(invoke(selfCallee(n.name, n.has(Node.VCALL) ? 2 : 1), "self", block, args));
        }
        if (recvNode instanceof Lit lit && lit.kind == LitKind.SELF) {
            return Ex.of(invoke(selfCallee(n.name, 1), "self", block, args));
        }
        var recv = pure(recvHolder[0]);
        if (n.has(Node.SAFE_NAV)) {
            var t = fn.temp();
            out.w("local " + t + " = nil if " + recv.code + " ~= nil then ");
            out.w(t + " = " + invoke(callee(recv, n.name), recv.code, block, args) + " end ");
            return new Ex(t, true, '?');
        }
        return Ex.of(invoke(callee(recv, n.name), recv.code, block, args));
    }

    static String luaSafe(String name) {
        var out = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_') {
                out.append(c);
            } else if (c == '?') {
                out.append("_p");
            } else if (c == '!') {
                out.append("_b");
            } else {
                out.append('_');
            }
        }
        return out.toString();
    }

    private void emitBlockCall(Call n, Ctx ctx) {
        var block = nonNull(n.block);
        if (n.recv == null && !userMethods.contains(n.name) && n.args.isEmpty() && n.blockArg == null) {
            switch (n.name) {
                case "loop" -> {
                    if (block.params.simple() && block.params.block == null) {
                        emitLoop(block, ctx);
                        return;
                    }
                }
                case "lambda" -> {
                    var t = fn.temp();
                    out.w("local " + t + " = " + alias("LAMBDA", "R.lambda") + "(");
                    out.append(blockFunction(block, true, null));
                    out.w(", " + block.params.arity(true) + ") ");
                    applyValue(ctx, new Ex(t, true, 'p'));
                    return;
                }
                case "proc" -> {
                    var t = fn.temp();
                    out.w("local " + t + " = " + alias("PROC", "R.proc") + "(");
                    out.append(blockFunction(block, false, null));
                    out.w(") ");
                    applyValue(ctx, new Ex(t, true, 'p'));
                    return;
                }
                default -> {
                }
            }
        }
        if (tryLoopize(n, block, ctx)) return;

        var recvHolder = new Ex[1];
        var args = compileArgs(n.recv, n.args, null, recvHolder);
        var fixed = new ArrayList<String>();
        for (var a : args.fixed) fixed.add(forceTemp(new Ex(a, false, '?')).code);
        String dynamic = args.dynamic;
        if (dynamic != null) {
            var t = fn.temp();
            out.w("local " + t + " = " + dynamic + " ");
            dynamic = t;
        }

        String calleeCode;
        String self;
        Ex recv = null;
        var recvNode = n.recv;
        if (recvNode == null) {
            calleeCode = isKernelDirect(n) ? kernel(n.name) : selfCallee(n.name, 1);
            useSelf();
            self = "self";
        } else if (recvNode instanceof Lit lit && lit.kind == LitKind.SELF) {
            calleeCode = selfCallee(n.name, 1);
            self = "self";
        } else {
            recv = forceTemp(recvHolder[0]);
            calleeCode = callee(recv, n.name);
            self = recv.code;
        }
        boolean safe = n.has(Node.SAFE_NAV) && recv != null;
        boolean breaks = breaksIn(block.body);

        String result = null;
        if (ctx.kind == Ctx.ASSIGN) {
            result = ctx.target;
        } else if (breaks || safe || ctx.kind == Ctx.REGION) {
            result = fn.temp();
            out.w("local " + result + " ");
        }
        if (safe) out.w("if " + self + " ~= nil then ");
        if (breaks) {
            alias("PCALL", "pcall");
            var tag = fn.temp();
            var ok = fn.temp();
            var v = fn.temp();
            out.w("local " + tag + " = {} ");
            out.w("local " + ok + ", " + v + " = PCALL(");
            if (dynamic != null) {
                out.w(rt("callv") + ", " + calleeCode + ", " + self + ", ");
                out.append(blockFunction(block, false, tag));
                out.w(", " + dynamic + ") ");
            } else {
                out.w(calleeCode + ", " + self + ", ");
                out.append(blockFunction(block, false, tag));
                out.w(", " + args.count + (fixed.isEmpty() ? "" : ", " + String.join(", ", fixed)) + ") ");
            }
            out.w("if " + ok + " then " + result + " = " + v + " elseif TY(" + v + ") == \"table\" and " + v + "[1] == " + tag
                + " then " + result + " = " + v + "[2] else error(" + v + ", 0) end ");
        } else {
            String prefix;
            String suffix;
            if (dynamic != null) {
                prefix = rt("callv") + "(" + calleeCode + ", " + self + ", ";
                suffix = ", " + dynamic + ")";
            } else {
                prefix = calleeCode + "(" + self + ", ";
                suffix = ", " + args.count + (fixed.isEmpty() ? "" : ", " + String.join(", ", fixed)) + ")";
            }
            if (result != null) {
                out.w(result + " = " + prefix);
            } else if (ctx.kind == Ctx.RETURN) {
                out.w("return (" + prefix);
                suffix += ")";
            } else {
                if (prefix.startsWith("(")) out.w(";");
                out.w(prefix);
            }
            out.append(blockFunction(block, false, null));
            out.w(suffix + " ");
        }
        if (safe) out.w("end ");
        if (result != null && !(ctx.kind == Ctx.ASSIGN && ctx.target.equals(result))) applyValue(ctx, new Ex(result, true, '?'));
    }

    private static boolean breaksIn(@Nullable Node node) {
        if (node == null) return false;
        if (node instanceof Jump j && j.kind == JumpKind.BREAK) return true;
        if (node instanceof While || node instanceof Def || node instanceof ClassDef || node instanceof Block) return false;
        if (node instanceof For f) return breaksIn(f.iter);
        for (var child : children(node)) {
            if (breaksIn(child)) return true;
        }
        return false;
    }

    private String blockLabel() {
        var f = fn;
        int level = 1 + f.inlineBlocks;
        while (f.isBlock() && f.parent != null) {
            f = f.parent;
            level += 1 + f.inlineBlocks;
        }
        return level == 1 ? "block in " + f.label : "block (" + level + " levels) in " + f.label;
    }

    private Out blockFunction(Block block, boolean lambda, @Nullable String breakTag) {
        boolean strict = lambda || block.lambda;
        var outer = fn;
        var inner = new Fn(outer, strict ? FnKind.LAMBDA : FnKind.BLOCK, block.scope, "");
        inner.label = blockLabel();
        inner.breakTag = breakTag;
        declareLocals(inner);
        fn = inner;
        var saved = capture();
        var sig = new StringBuilder("function(BS, BB, N");
        String paramCode;
        try {
            paramCode = paramBinding(block.params, strict, sig);
            sig.append(") ");
            emitBody(block.body, Ctx.RETURN_CTX);
            out.at(block.endLine);
        } finally {
            fn = outer;
        }
        var body = restore(saved);
        lineMap.add(block.line + ", " + block.endLine + ", " + q(inner.label));
        var result = new Out(out.line);
        result.w(sig.toString());
        if (inner.needsRetCatch) {
            alias("PCALL", "pcall");
            result.w(functionPrologue(inner, paramCode) + "local RT = {} return " + rt("catchret") + "(RT, PCALL(function() ");
            result.append(body);
            result.w(" end)) end");
        } else {
            result.w(functionPrologue(inner, paramCode));
            result.append(body);
            result.w(" end");
        }
        return result;
    }

    private Ex lambdaLiteral(Block block) {
        var t = fn.temp();
        out.w("local " + t + " = " + alias("LAMBDA", "R.lambda") + "(");
        out.append(blockFunction(block, true, null));
        out.w(", " + block.params.arity(true) + ") ");
        return new Ex(t, true, 'p');
    }

    private String paramBinding(Params params, boolean strict, StringBuilder sig) {
        var code = new StringBuilder();
        if (params.simple()) {
            int count = params.required.size();
            for (var item : params.required) sig.append(", ").append(((LocalVar) item).lua);
            if (strict) {
                code.append("if N ~= ").append(count).append(" then N = ").append(alias("ARGC", "R.argc")).append("(N, ").append(count).append(", ").append(count).append(") end ");
            } else if (count > 1 || (count == 1 && params.trailingComma)) {
                code.append("if N == 1 then local AS = ").append(alias("ARY", "R.ary")).append("(").append(((LocalVar) params.required.get(0)).lua).append(") if AS then ");
                var names = new ArrayList<String>();
                var values = new ArrayList<String>();
                for (int i = 0; i < count; i++) {
                    names.add(((LocalVar) params.required.get(i)).lua);
                    values.add("AS[" + (i + 1) + "]");
                }
                code.append(String.join(", ", names)).append(" = ").append(String.join(", ", values)).append(" end end ");
            }
            if (params.block != null) code.append(blockParamCode(params.block));
            return code.toString();
        }
        boolean optOnly = params.rest == null && params.post.isEmpty() && !params.hasKeywords() && !params.noKeywords && !params.forward
            && allLocals(params.required);
        if (optOnly) {
            int min = params.required.size();
            int max = min + params.optional.size();
            var names = new ArrayList<String>();
            for (var item : params.required) names.add(((LocalVar) item).lua);
            for (var local : params.optional) names.add(local.lua);
            for (var name : names) sig.append(", ").append(name);
            if (strict) {
                code.append("if N < ").append(min).append(" or N > ").append(max).append(" then N = ").append(alias("ARGC", "R.argc")).append("(N, ").append(min).append(", ").append(max).append(") end ");
            } else {
                code.append("if N < 0 then N = -N end if N > ").append(max).append(" then N = ").append(max).append(" end ");
                if (max > 1) {
                    code.append("if N == 1 then local AS = ").append(alias("ARY", "R.ary")).append("(").append(names.get(0)).append(") if AS then ");
                    var values = new ArrayList<String>();
                    for (int i = 0; i < names.size(); i++) values.add("AS[" + (i + 1) + "]");
                    code.append(String.join(", ", names)).append(" = ").append(String.join(", ", values)).append(" N = AS.n end end ");
                }
            }
            code.append(defaultsCode(params, min, "N"));
            if (params.block != null) code.append(blockParamCode(params.block));
            return code.toString();
        }
        sig.append(", ...");
        boolean autoSplat = !strict && (params.required.size() + params.post.size() + params.optional.size() > 1 || params.trailingComma
            || (params.rest != null && params.required.size() + params.post.size() > 0));
        var spec = new StringBuilder("{");
        spec.append(params.required.size()).append(", ").append(params.optional.size()).append(", ")
            .append(params.rest != null).append(", ").append(params.post.size()).append(", ")
            .append(params.hasKeywords() || params.noKeywords).append(", ").append(strict).append(", ").append(autoSplat);
        spec.append(", {");
        for (int i = 0; i < params.keywords.size(); i++) spec.append(i > 0 ? ", " : "").append(q(params.keywords.get(i)));
        spec.append("}, {");
        for (int i = 0; i < params.keywords.size(); i++) spec.append(i > 0 ? ", " : "").append(params.keywordDefaults.get(i) == null);
        spec.append("}, ").append(params.kwrest != null).append(", ").append(params.noKeywords).append("}");
        specs.add(spec.toString());
        String specRef = "SP[" + specs.size() + "]";

        var names = new ArrayList<String>();
        names.add("NO");
        var postBind = new StringBuilder();
        int tmp = 0;
        for (var item : params.required) names.add(paramTarget(item, postBind, ++tmp));
        for (var local : params.optional) names.add(local.lua);
        if (params.rest != null) names.add(params.rest.lua);
        for (var item : params.post) names.add(paramTarget(item, postBind, ++tmp));
        names.add("KW");
        code.append("local ").append(String.join(", ", names)).append(" = ").append(rt("bind")).append("(").append(specRef).append(", N, ...) ");
        code.append(postBind);
        code.append(defaultsCode(params, 0, "NO"));
        if (!params.keywords.isEmpty() || params.kwrest != null) {
            var kwNames = new ArrayList<String>();
            for (var local : params.keywordLocals) kwNames.add(local.lua);
            if (params.kwrest != null) kwNames.add(params.kwrest.lua);
            code.append("local ").append(String.join(", ", kwNames)).append(" = ").append(rt("kwargs")).append("(").append(specRef).append(", KW) ");
            for (int i = 0; i < params.keywords.size(); i++) {
                var def = params.keywordDefaults.get(i);
                if (def == null) continue;
                var local = params.keywordLocals.get(i);
                code.append("if ").append(local.lua).append(" == ").append(alias("NONE", "R.NONE")).append(" then ");
                code.append(compileDefault(def, local.lua));
                code.append("end ");
            }
        }
        if (params.block != null) code.append(blockParamCode(params.block));
        return code.toString();
    }

    private static boolean allLocals(List<Object> items) {
        for (var item : items) {
            if (!(item instanceof LocalVar)) return false;
        }
        return true;
    }

    private String paramTarget(Object item, StringBuilder postBind, int index) {
        if (item instanceof LocalVar local) return local.lua;
        var name = "PD" + index;
        var mlhs = (Mlhs) item;
        visitAll(mlhs, n -> {
            if (n instanceof VarAsgn v && v.local != null) v.local.param = false;
        });
        var saved = capture();
        var t = "PDA" + index;
        out.w("local " + t + " = " + rt("masgn") + "(" + name + ") ");
        destructure(mlhs, t);
        postBind.append(restore(saved).sb);
        return name;
    }

    private String defaultsCode(Params params, int firstPosition, String countVar) {
        var code = new StringBuilder();
        for (int i = 0; i < params.optional.size(); i++) {
            var local = params.optional.get(i);
            code.append("if ").append(countVar).append(" < ").append(firstPosition + i + 1).append(" then ");
            code.append(compileDefault(params.optionalDefaults.get(i), local.lua));
            code.append("end ");
        }
        return code.toString();
    }

    private String compileDefault(Node def, String target) {
        var saved = capture();
        int savedTemp = fn.temp;
        out.w("do ");
        emit(def, Ctx.assign(target));
        out.w("end ");
        fn.temp = savedTemp;
        return restore(saved).sb.toString().replace('\n', ' ');
    }

    private String blockParamCode(LocalVar local) {
        String raw = fn.kind == FnKind.DEF ? "B" : "BB";
        if (local.hidden) return "local " + local.lua + " = " + raw + " ";
        return "local " + local.lua + " = " + raw + " and " + alias("PROC", "R.proc") + "(" + raw + ") ";
    }

    private Ex yieldExpr(Yield n) {
        var args = compileArgs(null, n.args, null, new Ex[1]);
        return Ex.of(invoke("(B or " + alias("NOBLK", "R.noblock") + "())", "nil", "nil", args));
    }

    private void emitSuperWithBlock(Super n, Ctx ctx) {
        var t = fn.temp();
        out.w("local " + t + " = ");
        out.append(blockFunction(nonNull(n.block), false, null));
        out.w(" ");
        applyValue(ctx, Ex.of(superCall(n, t)));
    }

    private String superCall(Super n, @Nullable String blockFn) {
        var def = fn.def;
        useSelf();
        if (def == null) return rt("super_outside") + "()";
        var owner = fn.ownerVar == null ? "nil" : fn.ownerVar;
        String block = blockFn != null ? blockFn : "B";
        var nArgs = n.args;
        if (nArgs == null) {
            var params = def.params;
            var items = new ArrayList<String>();
            boolean dynamic = false;
            for (var item : params.required) items.add(item instanceof LocalVar local ? local.lua : "nil");
            for (var local : params.optional) items.add(local.lua);
            var rest = params.rest;
            if (rest != null) {
                items.add(rt("spl") + "(" + rest.lua + ")");
                dynamic = true;
            }
            for (var item : params.post) items.add(item instanceof LocalVar local ? local.lua : "nil");
            if (!params.keywords.isEmpty() || params.kwrest != null) {
                var kw = new StringBuilder("{");
                for (int i = 0; i < params.keywords.size(); i++) {
                    if (i > 0) kw.append(", ");
                    kw.append(q(params.keywords.get(i))).append(", ").append(params.keywordLocals.get(i).lua);
                }
                kw.append("}");
                String hash = alias("HL", "R.hash_lit") + "(" + kw + ", " + (params.keywords.size() * 2) + ")";
                var kwrest = params.kwrest;
                if (kwrest != null) hash = rt("hash_merge_kw") + "(" + hash + ", " + kwrest.lua + ")";
                items.add(rt("kwh") + "(" + hash + ")");
                dynamic = true;
            }
            var blockParam = params.block;
            if (blockParam != null && blockFn == null) block = blockParam.hidden ? blockParam.lua : alias("BLKA", "R.blockarg") + "(" + blockParam.lua + ")";
            if (dynamic) {
                return rt("super_v") + "(" + owner + ", " + q(def.name) + ", self, " + block + ", " + rt("va") + "({n = " + items.size() + ", " + String.join(", ", items) + "}))";
            }
            return alias("SUPER", "R.super") + "(" + owner + ", " + q(def.name) + ", self, " + block + ", " + items.size() + (items.isEmpty() ? "" : ", " + String.join(", ", items)) + ")";
        }
        var args = compileArgs(null, nArgs, n.blockArg, new Ex[1]);
        if (args.block != null) block = args.block;
        if (args.dynamic != null) return rt("super_v") + "(" + owner + ", " + q(def.name) + ", self, " + block + ", " + args.dynamic + ")";
        return alias("SUPER", "R.super") + "(" + owner + ", " + q(def.name) + ", self, " + block + ", " + args.count + args.list() + ")";
    }

    private void emitIf(If n, Ctx ctx) {
        out.w("if " + cond(n.cond) + " then ");
        emitBranch(n.then, ctx);
        int extraEnds = 0;
        var otherwise = n.otherwise;
        while (otherwise instanceof If elsif && elsif.line > n.line && !(otherwise == n.then)) {
            out.at(elsif.line);
            var saved = capture();
            var c = cond(elsif.cond);
            var setup = restore(saved);
            if (setup.isEmpty()) {
                out.w("elseif " + c + " then ");
            } else {
                out.w("else ");
                out.append(setup);
                out.w("if " + c + " then ");
                extraEnds++;
            }
            emitBranch(elsif.then, ctx);
            otherwise = elsif.otherwise;
        }
        if (otherwise != null) {
            out.w("else ");
            emitBranch(otherwise, ctx);
        } else if (ctx.kind == Ctx.ASSIGN) {
            out.w("else " + ctx.target + " = nil ");
        } else if (ctx.returns()) {
            out.w("else ");
            applyValue(ctx, new Ex("nil", true, 'n'));
        }
        out.w("end ");
        for (int i = 0; i < extraEnds; i++) out.w("end ");
    }

    private void emitBranch(@Nullable Node body, Ctx ctx) {
        if (body == null) {
            applyValue(ctx, new Ex("nil", true, 'n'));
            return;
        }
        emitBody(body, ctx);
    }

    private void emitWhile(While n, Ctx ctx) {
        var result = ctx.isVoid() ? null : fn.temp();
        if (result != null) out.w("local " + result + " = nil ");
        var loop = new Loop(++loopIds, fn.protect, result);
        fn.loops.push(loop);
        try {
            var saved = capture();
            var c = cond(n.cond);
            var condSetup = restore(saved);
            String test = n.until ? "not (" + c + ")" : c;
            saved = capture();
            if (n.body != null) emitBody(n.body, Ctx.VOID_CTX);
            var body = restore(saved);
            if (n.doWhile) {
                out.w("while true do " + breathe());
                if (loop.usesRedo) out.w("::D" + loop.id + ":: ");
                out.w("do ");
                out.append(body);
                out.w(" end ");
                if (loop.usesNext) out.w("::C" + loop.id + ":: ");
                out.w("do ");
                out.append(condSetup);
                out.w("if not (" + test + ") then break end end end ");
            } else if (condSetup.isEmpty()) {
                out.w("while " + test + " do " + breathe());
                if (loop.usesRedo) out.w("::D" + loop.id + ":: ");
                out.w("do ");
                out.append(body);
                out.w(" end ");
                if (loop.usesNext) out.w("::C" + loop.id + ":: ");
                out.w("end ");
            } else {
                out.w("while true do " + breathe() + "do ");
                out.append(condSetup);
                out.w("if not (" + test + ") then break end end ");
                if (loop.usesRedo) out.w("::D" + loop.id + ":: ");
                out.w("do ");
                out.append(body);
                out.w(" end ");
                if (loop.usesNext) out.w("::C" + loop.id + ":: ");
                out.w("end ");
            }
        } finally {
            fn.loops.pop();
        }
        if (result != null) applyValue(ctx, new Ex(result, true, '?'));
    }

    private void emitFor(For n, Ctx ctx) {
        var iter = forceTemp(expr(n.iter));
        var loop = new Loop(++loopIds, fn.protect, ctx.isVoid() ? null : fn.temp());
        if (loop.result != null) out.w("local " + loop.result + " = " + iter.code + " ");
        fn.loops.push(loop);
        try {
            var v = "FV" + loop.id;
            var saved = capture();
            if (n.target instanceof Mlhs mlhs) {
                var t = fn.temp();
                out.w("local " + t + " = " + rt("masgn") + "(" + v + ") ");
                destructure(mlhs, t);
            } else {
                assignTo(n.target, v);
            }
            if (n.body != null) emitBody(n.body, Ctx.VOID_CTX);
            var body = restore(saved);
            out.w("for IX" + loop.id + ", " + v + " in " + rt("forin") + "(" + iter.code + ") do " + breathe());
            if (loop.usesRedo) out.w("::D" + loop.id + ":: ");
            out.w("do ");
            out.append(body);
            out.w(" end ");
            if (loop.usesNext) out.w("::C" + loop.id + ":: ");
            out.w("end ");
        } finally {
            fn.loops.pop();
        }
        if (loop.result != null) applyValue(ctx, new Ex(loop.result, true, '?'));
    }

    private void emitLoop(Block block, Ctx ctx) {
        boolean stops = contains(block.body, node -> node instanceof Call c
            && (c.name.equals("next") || c.name.equals("peek") || c.name.equals("raise") || c.name.equals("fail") || c.name.equals("resume")), true);
        if (!stops) {
            var result = ctx.isVoid() ? null : fn.temp();
            if (result != null) out.w("local " + result + " = nil ");
            var loop = new Loop(++loopIds, fn.protect, result);
            fn.loops.push(loop);
            try {
                var body = loopBody(block);
                out.w("while true do " + breathe());
                if (loop.usesRedo) out.w("::D" + loop.id + ":: ");
                out.append(body);
                if (loop.usesNext) out.w("::C" + loop.id + ":: ");
                out.w("end ");
            } finally {
                fn.loops.pop();
            }
            if (result != null) applyValue(ctx, new Ex(result, true, '?'));
            return;
        }
        alias("PCALL", "pcall");
        var result = fn.temp();
        var ok = fn.temp();
        var code = fn.temp();
        var value = fn.temp();
        out.w("local " + result + " = nil ");
        var region = new Region(fn.region);
        fn.region = region;
        fn.protect++;
        var loop = new Loop(++loopIds, fn.protect, result);
        fn.loops.push(loop);
        Out body;
        try {
            body = loopBody(block);
        } finally {
            fn.loops.pop();
            fn.protect--;
            fn.region = region.outer;
        }
        out.w("local " + ok + ", " + code + ", " + value + " = PCALL(function() while true do " + breathe());
        if (loop.usesRedo) out.w("::D" + loop.id + ":: ");
        out.append(body);
        if (loop.usesNext) out.w("::C" + loop.id + ":: ");
        out.w("end end) ");
        out.w("if not " + ok + " then " + result + " = " + rt("loop_stop") + "(" + code + ") ");
        dispatchExits(region, code, value, true);
        out.w("end ");
        applyValue(ctx, new Ex(result, true, '?'));
    }

    private Out loopBody(Block block) {
        var names = new ArrayList<String>();
        for (var local : block.scope.locals) {
            local.lua = luaLocalName(local.name);
            names.add(local.lua);
        }
        var saved = capture();
        out.w("do ");
        if (!names.isEmpty()) out.w("local " + String.join(", ", names) + " ");
        emitBody(block.body, Ctx.VOID_CTX);
        out.at(block.endLine);
        out.w(" end ");
        return restore(saved);
    }

    private boolean tryLoopize(Call n, Block block, Ctx ctx) {
        var recvNode = n.recv;
        if (recvNode == null || n.blockArg != null || n.has(Node.SAFE_NAV) || block.lambda) return false;
        var params = block.params;
        if (!params.simple() || params.block != null) return false;
        if (recvNode instanceof Lit lit && lit.kind == LitKind.SELF) return false;
        int nparams = params.required.size();
        String iterFn;
        switch (n.name) {
            case "each", "each_pair" -> {
                if (!n.args.isEmpty()) return false;
                iterFn = "it_each";
            }
            case "times" -> {
                if (!n.args.isEmpty() || nparams > 1) return false;
                iterFn = "it_times";
            }
            case "each_with_index" -> {
                if (!n.args.isEmpty() || nparams > 2) return false;
                iterFn = "it_each_index";
            }
            case "upto", "downto" -> {
                if (n.args.size() != 1 || nparams > 1 || n.args.get(0) instanceof Splat || n.args.get(0) instanceof HashLit) return false;
                iterFn = n.name.equals("upto") ? "it_upto" : "it_downto";
            }
            case "each_char" -> {
                if (!n.args.isEmpty() || nparams > 1) return false;
                iterFn = "it_each_char";
            }
            default -> {
                return false;
            }
        }
        if (contains(block.body, node -> node instanceof Lit l && l.kind == LitKind.REDO, false)) return false;
        if (params.trailingComma) return false;
        var nodes = new ArrayList<@Nullable Node>();
        nodes.add(recvNode);
        nodes.addAll(n.args);
        var compiled = exprs(nodes);
        var recv = forceTemp(compiled.get(0));
        var extra = new StringBuilder();
        for (int i = 1; i < compiled.size(); i++) extra.append(", ").append(compiled.get(i).code);
        var result = ctx.isVoid() ? null : fn.temp();
        if (result != null) out.w("local " + result + " ");
        var loop = new Loop(++loopIds, fn.protect, result);
        loop.breakLabel = result != null;
        fn.loops.push(loop);
        try {
            var loopVars = new ArrayList<String>();
            loopVars.add("IX" + loop.id);
            for (var item : params.required) {
                var local = (LocalVar) item;
                local.lua = luaLocalName(local.name);
                loopVars.add(local.lua);
            }
            if (nparams == 0) loopVars.add("V_");
            var names = new ArrayList<String>();
            for (var local : block.scope.locals) {
                if (local.param) continue;
                local.lua = luaLocalName(local.name);
                names.add(local.lua);
            }
            lineMap.add(block.line + ", " + block.endLine + ", " + q("~" + blockLabel()));
            var saved = capture();
            fn.inlineBlocks++;
            try {
                emitBody(block.body, Ctx.VOID_CTX);
            } finally {
                fn.inlineBlocks--;
            }
            out.at(block.endLine);
            var body = restore(saved);
            out.w("for " + String.join(", ", loopVars) + " in " + rt(iterFn) + "(" + recv.code + extra + ", " + nparams + ") do " + breathe());
            if (loop.usesRedo) out.w("::D" + loop.id + ":: ");
            out.w("do ");
            if (!names.isEmpty()) out.w("local " + String.join(", ", names) + " ");
            out.append(body);
            out.w(" end ");
            if (loop.usesNext) out.w("::C" + loop.id + ":: ");
            out.w("end ");
            if (result != null) out.w(result + " = R.it_ret ::B" + loop.id + ":: ");
        } finally {
            fn.loops.pop();
        }
        if (result != null) applyValue(ctx, new Ex(result, true, '?'));
        return true;
    }

    private void emitJump(Jump n) {
        switch (n.kind) {
            case RETURN -> emitReturn(n);
            case BREAK -> emitBreak(n);
            default -> emitNext(n);
        }
    }

    private String jumpValue(@Nullable Node value) {
        if (value == null) return "nil";
        return pure(expr(value)).code;
    }

    private void emitReturn(Jump n) {
        if (fn.kind == FnKind.BLOCK) {
            var v = jumpValue(n.value);
            var target = fn;
            while (target.kind == FnKind.BLOCK && target.parent != null) target = target.parent;
            if (target.kind == FnKind.CLASS) {
                stmtText(rt("bad_return") + "()");
                return;
            }
            target.needsRetCatch = true;
            stmtText(rt("ret") + "(RT, " + v + ")");
            return;
        }
        var v = jumpValue(n.value);
        if (fn.protect > 0) {
            exitRegion("r", 0, "do return V end", v);
            return;
        }
        out.w("do return " + nonTail(v) + " end ");
    }

    private void exitRegion(String code, int level, String action, String value) {
        var region = nonNull(fn.region);
        region.exits.putIfAbsent(code, new Exit(code, level, action));
        out.w("do return " + q(code) + ", " + value + " end ");
    }

    private void dispatchExits(Region region, String code, String value, boolean elseif) {
        boolean first = !elseif;
        for (var exit : region.exits.values()) {
            out.w((first ? "if " : "elseif ") + code + " == " + q(exit.code) + " then ");
            first = false;
            if (exit.level >= fn.protect) {
                out.w(exit.action.replace("V", value) + " ");
            } else {
                nonNull(fn.region).exits.putIfAbsent(exit.code, exit);
                out.w("do return " + q(exit.code) + ", " + value + " end ");
            }
        }
        if (!first && !elseif) out.w("end ");
    }

    private void emitBreak(Jump n) {
        var loop = fn.loops.peek();
        if (loop == null) {
            if (fn.isBlock()) {
                var v = jumpValue(n.value);
                var tag = fn.breakTag;
                stmtText(tag != null ? rt("brk") + "(" + tag + ", " + v + ")" : rt("brk_orphan") + "(" + v + ")");
                return;
            }
            throw new CompileError(0, 1, "Invalid break");
        }
        var v = n.value == null ? "nil" : jumpValue(n.value);
        var leave = loop.breakLabel ? "goto B" + loop.id : "break";
        var action = (loop.result != null ? loop.result + " = V " : "") + leave;
        if (fn.protect > loop.protect) {
            exitRegion("b" + loop.id, loop.protect, action, v);
            return;
        }
        if (loop.result != null) out.w(loop.result + " = " + v + " ");
        out.w(leave + " ");
    }

    private void emitNext(Jump n) {
        var loop = fn.loops.peek();
        if (loop == null) {
            if (fn.isBlock()) {
                var v = jumpValue(n.value);
                if (fn.protect > 0) {
                    exitRegion("r", 0, "do return V end", v);
                } else {
                    out.w("do return " + v + " end ");
                }
                return;
            }
            throw new CompileError(0, 1, "Invalid next");
        }
        if (n.value != null) applyValue(Ctx.VOID_CTX, expr(n.value));
        loop.usesNext = true;
        if (fn.protect > loop.protect) {
            exitRegion("n" + loop.id, loop.protect, "goto C" + loop.id, "nil");
            return;
        }
        out.w("goto C" + loop.id + " ");
    }

    private void emitRedoRetry(Lit n) {
        if (n.kind == LitKind.REDO) {
            var loop = fn.loops.peek();
            if (loop == null) {
                if (fn.isBlock()) {
                    stmtText(rt("redo_block") + "()");
                    return;
                }
                throw new CompileError(0, 1, "Invalid redo");
            }
            loop.usesRedo = true;
            if (fn.protect > loop.protect) {
                exitRegion("d" + loop.id, loop.protect, "goto D" + loop.id, "nil");
                return;
            }
            out.w("goto D" + loop.id + " ");
            return;
        }
        if (fn.retryId < 0) throw new CompileError(0, 1, "Invalid retry");
        if (fn.protect > fn.retryLevel) {
            exitRegion("y" + fn.retryId, fn.retryLevel, "goto Y" + fn.retryId, "nil");
            return;
        }
        out.w("goto Y" + fn.retryId + " ");
    }

    private void emitCase(Case n, Ctx ctx) {
        var subjectNode = n.subject;
        labelCount++;
        var done = "CE" + labelCount;
        boolean needsDone = false;
        String subject = null;
        if (subjectNode != null) {
            var e = expr(subjectNode);
            subject = fn.temp();
            out.w("local " + subject + " = " + e.code + " ");
        }
        for (var when : n.whens) {
            out.at(when.line);
            out.w("do ");
            var saved = capture();
            var tests = new ArrayList<String>();
            for (var value : when.values) {
                if (subject == null) {
                    tests.add(paren(expr(value)));
                } else {
                    tests.add(whenTest(value, subject));
                }
            }
            var setup = restore(saved);
            out.append(setup);
            out.w("if " + String.join(" or ", tests) + " then ");
            emitBranch(when.body, ctx);
            if (!ctx.returns()) {
                out.w("goto " + done + " ");
                needsDone = true;
            }
            out.w("end end ");
        }
        if (n.otherwise != null) {
            emitBranch(n.otherwise, ctx);
        } else {
            applyValue(ctx, new Ex("nil", true, 'n'));
        }
        if (needsDone) out.w("::" + done + ":: ");
    }

    private String whenTest(Node value, String subject) {
        if (value instanceof Splat s) return rt("when_splat") + "(" + expr(nonNull(s.value)).code + ", " + subject + ")";
        if (value instanceof Num num && !num.isFloat) {
            var lit = number(num.value);
            return "(" + subject + " == " + lit + " or " + alias("EQ", "R.eq") + "(" + lit + ", " + subject + "))";
        }
        if (value instanceof Sym sym) return "(" + subject + " == " + q(sym.name) + ")";
        if (value instanceof Lit lit && (lit.kind == LitKind.NIL || lit.kind == LitKind.TRUE || lit.kind == LitKind.FALSE)) {
            return "(" + subject + " == " + lit.kind.name().toLowerCase(Locale.ROOT) + ")";
        }
        if (value instanceof Str str) return alias("EQS", "R.eqs") + "(" + subject + ", " + q(str.value) + ")";
        return alias("EQQ", "R.eqq") + "(" + expr(value).code + ", " + subject + ")";
    }

    private void emitCaseIn(CaseIn n, Ctx ctx) {
        var e = expr(n.subject);
        var subject = fn.temp();
        out.w("local " + subject + " = " + e.code + " ");
        labelCount++;
        var done = "CI" + labelCount;
        var matched = fn.temp();
        out.w("local " + matched + " ");
        boolean needsDone = false;
        for (var clause : n.clauses) {
            out.at(clause.line);
            out.w(matched + " = false repeat ");
            int savedTemp = fn.temp;
            pattern(clause.pattern, subject);
            var guard = clause.guard;
            if (guard != null) out.w("if " + (clause.unless ? "" : "not ") + "(" + cond(guard) + ") then break end ");
            fn.temp = savedTemp;
            out.w(matched + " = true until true ");
            out.w("if " + matched + " then ");
            emitBranch(clause.body, ctx);
            if (!ctx.returns()) {
                out.w("goto " + done + " ");
                needsDone = true;
            }
            out.w("end ");
        }
        if (n.hasElse) {
            emitBranch(n.otherwise, ctx);
        } else {
            stmtText(rt("no_match") + "(" + subject + ")");
            if (ctx.returns()) applyValue(ctx, new Ex("nil", true, 'n'));
        }
        if (needsDone) out.w("::" + done + ":: ");
    }

    private void emitMatchPattern(MatchPattern n, Ctx ctx) {
        var e = expr(n.value);
        var value = fn.temp();
        out.w("local " + value + " = " + e.code + " ");
        var matched = fn.temp();
        out.w("local " + matched + " = false repeat ");
        int savedTemp = fn.temp;
        pattern(n.pattern, value);
        fn.temp = savedTemp;
        out.w(matched + " = true until true ");
        if (n.raise) {
            out.w("if not " + matched + " then " + rt("no_match") + "(" + value + ") end ");
            applyValue(ctx, new Ex("nil", true, 'n'));
        } else {
            applyValue(ctx, new Ex(matched, true, 'b'));
        }
    }

    private void pattern(Node p, String v) {
        enterDepth();
        try {
            patternInner(p, v);
        } finally {
            leaveDepth();
        }
    }

    private void patternInner(Node p, String v) {
        if (p instanceof PValue pv) {
            if (pv.value instanceof Num num && !num.isFloat) {
                var lit = number(num.value);
                out.w("if not (" + v + " == " + lit + " or " + alias("EQ", "R.eq") + "(" + lit + ", " + v + ")) then break end ");
            } else if (pv.value instanceof Sym sym) {
                out.w("if " + v + " ~= " + q(sym.name) + " then break end ");
            } else if (pv.value instanceof Lit lit && (lit.kind == LitKind.NIL || lit.kind == LitKind.TRUE || lit.kind == LitKind.FALSE)) {
                out.w("if " + v + " ~= " + lit.kind.name().toLowerCase(Locale.ROOT) + " then break end ");
            } else {
                out.w("if not " + alias("EQQ", "R.eqq") + "(" + expr(pv.value).code + ", " + v + ") then break end ");
            }
        } else if (p instanceof PPin pin) {
            out.w("if not " + alias("EQQ", "R.eqq") + "(" + expr(pin.value).code + ", " + v + ") then break end ");
        } else if (p instanceof PBind bind) {
            if (bind.local != null) out.w(bind.local.lua + " = " + v + " ");
        } else if (p instanceof PAs as) {
            pattern(as.pattern, v);
            out.w(as.local.lua + " = " + v + " ");
        } else if (p instanceof PAlt alt) {
            var ok = fn.temp();
            out.w("local " + ok + " = false ");
            boolean first = true;
            for (var option : alt.alts) {
                if (!first) out.w("if not " + ok + " then ");
                out.w("repeat ");
                pattern(option, v);
                out.w(ok + " = true until true ");
                if (!first) out.w("end ");
                first = false;
            }
            out.w("if not " + ok + " then break end ");
        } else if (p instanceof PArray arr) {
            constantCheck(arr.constant, v);
            var a = fn.temp();
            out.w("local " + a + " = " + rt("decon") + "(" + v + ") if not " + a + " then break end ");
            int fixed = arr.pre.size() + arr.post.size();
            var rest = arr.rest;
            out.w("if " + a + ".n " + (rest == null ? "~=" : "<") + " " + fixed + " then break end ");
            for (int i = 0; i < arr.pre.size(); i++) {
                var e = fn.temp();
                out.w("local " + e + " = " + a + "[" + (i + 1) + "] ");
                pattern(arr.pre.get(i), e);
            }
            if (rest != null && rest.local != null) {
                out.w(rest.local.lua + " = " + rt("mrest") + "(" + a + ", " + (arr.pre.size() + 1) + ", " + arr.post.size() + ") ");
            }
            for (int i = 0; i < arr.post.size(); i++) {
                var e = fn.temp();
                out.w("local " + e + " = " + a + "[" + a + ".n - " + (arr.post.size() - i - 1) + "] ");
                pattern(arr.post.get(i), e);
            }
        } else if (p instanceof PFind find) {
            constantCheck(find.constant, v);
            var a = fn.temp();
            var found = fn.temp();
            var i = fn.temp();
            out.w("local " + a + " = " + rt("decon") + "(" + v + ") if not " + a + " then break end ");
            out.w("local " + found + " = false ");
            int size = find.middle.size();
            out.w("for " + i + " = 0, " + a + ".n - " + size + " do repeat ");
            for (int k = 0; k < size; k++) {
                var e = fn.temp();
                out.w("local " + e + " = " + a + "[" + i + " + " + (k + 1) + "] ");
                pattern(find.middle.get(k), e);
            }
            out.w(found + " = " + i + " until true if " + found + " then break end end ");
            out.w("if not " + found + " then break end ");
            if (find.before.local != null) out.w(find.before.local.lua + " = " + rt("slice_n") + "(" + a + ", 1, " + found + ") ");
            if (find.after.local != null) {
                out.w(find.after.local.lua + " = " + rt("slice_n") + "(" + a + ", " + found + " + " + (size + 1) + ", " + a + ".n - " + found + " - " + size + ") ");
            }
        } else if (p instanceof PHash hash) {
            constantCheck(hash.constant, v);
            var h = fn.temp();
            var keys = new ArrayList<String>();
            for (var key : hash.keys) keys.add(q(key));
            String keyList = hash.hasRest && !hash.restNil ? "nil" : "{" + String.join(", ", keys) + "}";
            out.w("local " + h + " = " + rt("deconk") + "(" + v + ", " + keyList + ") if not " + h + " then break end ");
            for (int i = 0; i < hash.keys.size(); i++) {
                var e = fn.temp();
                out.w("local " + e + " = " + rt("hget_none") + "(" + h + ", " + q(hash.keys.get(i)) + ") ");
                out.w("if " + e + " == " + alias("NONE", "R.NONE") + " then break end ");
                pattern(hash.values.get(i), e);
            }
            var rest = hash.rest;
            if (hash.restNil) {
                out.w("if " + rt("hsize") + "(" + h + ") ~= " + hash.keys.size() + " then break end ");
            } else if (rest != null) {
                out.w(rest.lua + " = " + rt("hexcept") + "(" + h + ", {" + String.join(", ", keys) + "}) ");
            } else if (hash.keys.isEmpty() && !hash.hasRest) {
                out.w("if " + rt("hsize") + "(" + h + ") ~= 0 then break end ");
            }
        } else {
            throw new CompileError(0, 1, "unsupported pattern");
        }
    }

    private void constantCheck(@Nullable Node constant, String v) {
        if (constant != null) out.w("if not " + alias("EQQ", "R.eqq") + "(" + expr(constant).code + ", " + v + ") then break end ");
    }

    private void emitProtected(Body n, Ctx ctx) {
        alias("PCALL", "pcall");
        var ensure = n.ensure;
        if (ensure == null) {
            emitRescue(n, ctx);
            return;
        }
        var ok = fn.temp();
        var code = fn.temp();
        var value = fn.temp();
        var region = new Region(fn.region);
        fn.region = region;
        fn.protect++;
        var saved = capture();
        try {
            if (n.rescues.isEmpty() && n.otherwise == null) {
                emitBody(n.body, Ctx.REGION_CTX);
            } else {
                emitRescue(n, Ctx.REGION_CTX);
            }
        } finally {
            fn.protect--;
            fn.region = region.outer;
        }
        var body = restore(saved);
        out.w("local " + ok + ", " + code + ", " + value + " = PCALL(function() ");
        out.append(body);
        out.w(" end) ");
        out.at(ensure.line);
        emitBody(ensure, Ctx.VOID_CTX);
        out.w("if not " + ok + " then error(" + code + ", 0) end ");
        if (!region.exits.isEmpty()) dispatchExits(region, code, value, false);
        applyValue(ctx, new Ex(value, true, '?'));
    }

    private void emitRescue(Body n, Ctx ctx) {
        var ok = fn.temp();
        var code = fn.temp();
        var value = fn.temp();
        int retryId = ++labelCount;
        boolean usesRetry = false;
        for (var rescue : n.rescues) {
            if (contains(rescue.body, node -> node instanceof Lit l && l.kind == LitKind.RETRY, false)) usesRetry = true;
        }
        out.w("local " + ok + ", " + code + ", " + value + " ");
        var eiSaved = fn.temp();
        out.w("local " + eiSaved + " = R.ei ");
        if (usesRetry) out.w("::Y" + retryId + ":: ");
        var region = new Region(fn.region);
        fn.region = region;
        fn.protect++;
        var saved = capture();
        try {
            emitBody(n.body, Ctx.REGION_CTX);
        } finally {
            fn.protect--;
            fn.region = region.outer;
        }
        var body = restore(saved);
        out.w(ok + ", " + code + ", " + value + " = PCALL(function() ");
        out.append(body);
        out.w(" end) ");
        out.w("if not " + ok + " then ");
        var ex = fn.temp();
        out.w("local " + ex + " = " + rt("exc") + "(" + code + ") ");
        int savedRetry = fn.retryId;
        int savedRetryLevel = fn.retryLevel;
        fn.retryId = retryId;
        fn.retryLevel = fn.protect;
        int ends = 0;
        try {
            for (var rescue : n.rescues) {
                out.at(rescue.line);
                var saved2 = capture();
                var classes = new ArrayList<String>();
                for (var cls : rescue.classes) {
                    if (cls instanceof Splat s) {
                        classes.add(rt("spl") + "(" + expr(nonNull(s.value)).code + ")");
                    } else {
                        classes.add(expr(cls).code);
                    }
                }
                var setup = restore(saved2);
                out.append(setup);
                String test = classes.isEmpty() ? rt("rescue_std") + "(" + ex + ")" : rt("rescue_match") + "(" + ex + ", " + String.join(", ", classes) + ")";
                out.w("if " + ex + " and " + test + " then R.ei = " + ex + " ");
                var target = rescue.target;
                if (target != null) assignTo(target, ex);
                var outerRestore = fn.eiRestore;
                fn.eiRestore = eiSaved;
                try {
                    emitBranch(rescue.body, ctx);
                } finally {
                    fn.eiRestore = outerRestore;
                }
                if (ctx.kind == Ctx.VOID || ctx.kind == Ctx.ASSIGN) out.w("R.ei = " + eiSaved + " ");
                out.w("else ");
                ends++;
            }
        } finally {
            fn.retryId = savedRetry;
            fn.retryLevel = savedRetryLevel;
        }
        out.w("error(" + code + ", 0) ");
        for (int i = 0; i < ends; i++) out.w("end ");
        out.w("else ");
        if (!region.exits.isEmpty()) dispatchExits(region, code, value, false);
        var otherwise = n.otherwise;
        if (otherwise != null) {
            out.at(otherwise.line);
            emitBody(otherwise, ctx);
        } else {
            applyValue(ctx, new Ex(value, true, '?'));
        }
        out.w("end ");
    }

    private String ownerLabel() {
        var top = classPath.peek();
        return top == null ? "Object" : top;
    }

    private void emitDef(Def n, Ctx ctx) {
        boolean usesSuper = contains(n.body, node -> node instanceof Super, true);
        String target;
        String defFn;
        String label;
        String ownerVar = null;
        var singleton = n.singleton;
        if (singleton != null) {
            var obj = forceTemp(expr(singleton));
            target = obj.code;
            defFn = rt("defs");
            String objLabel;
            if (singleton instanceof Lit lit && lit.kind == LitKind.SELF) {
                objLabel = fn.kind == FnKind.CLASS ? ownerLabel() : "main";
            } else if (singleton instanceof Const c) {
                objLabel = c.name;
            } else {
                objLabel = "obj";
            }
            label = objLabel + "." + n.name;
            if (usesSuper) {
                fn.temp();
                labelCount++;
                ownerVar = "OW" + labelCount;
                out.w("local " + ownerVar + " = " + rt("singleton_class") + "(" + target + ") ");
            }
        } else {
            target = definee();
            defFn = alias("DEF", "R.def");
            var top = classPath.peek();
            if (fn.kind == FnKind.CLASS && top != null && top.startsWith("#<Class:")) {
                label = top.substring(8, top.length() - 1) + "." + n.name;
            } else {
                label = ownerLabel() + "#" + n.name;
            }
            if (usesSuper) {
                fn.temp();
                labelCount++;
                ownerVar = "OW" + labelCount;
                out.w("local " + ownerVar + " = " + target + " ");
                target = ownerVar;
            }
        }
        var outer = fn;
        var inner = new Fn(outer, FnKind.DEF, n.scope, label);
        inner.def = n;
        inner.ownerVar = ownerVar;
        declareLocals(inner);
        fn = inner;
        var saved = capture();
        var sig = new StringBuilder("function(self, B, N");
        String paramCode;
        try {
            paramCode = paramBinding(n.params, true, sig);
            sig.append(") ");
            emitBody(n.body, Ctx.RETURN_CTX);
            out.at(n.endLine);
        } finally {
            fn = outer;
        }
        var body = restore(saved);
        lineMap.add(n.line + ", " + n.endLine + ", " + q(label));
        var head = defFn + "(" + target + ", " + q(n.name) + ", " + sig;
        String result = ctx.isVoid() ? null : fn.temp();
        if (result != null) {
            out.w("local " + result + " = " + head);
        } else {
            out.w(head);
        }
        if (inner.needsRetCatch) {
            alias("PCALL", "pcall");
            out.w(functionPrologue(inner, paramCode) + "local RT = {} return " + rt("catchret") + "(RT, PCALL(function() ");
            out.append(body);
            out.w(" end)) end, " + n.params.arity(true) + ") ");
        } else {
            out.w(functionPrologue(inner, paramCode));
            out.append(body);
            out.w(" end, " + n.params.arity(true) + ") ");
        }
        if (result != null) applyValue(ctx, new Ex(result, true, 'y'));
    }

    private void emitClass(ClassDef n, Ctx ctx) {
        String head;
        String name;
        if (n.kind == ClassKind.SCLASS) {
            var target = forceTemp(expr(nonNull(n.superclass)));
            head = rt("sclass") + "(CREF, " + target.code + ", ";
            name = "#<Class:" + (classPath.isEmpty() ? "main" : classPath.peek()) + ">";
        } else {
            var path = nonNull(n.path);
            String ns;
            var scopeNode = path.scope;
            if (path.top) {
                ns = "OBJ";
            } else if (scopeNode != null) {
                ns = forceTemp(expr(scopeNode)).code;
            } else {
                ns = "nil";
            }
            if (n.kind == ClassKind.CLASS) {
                var superNode = n.superclass;
                var sup = superNode == null ? "nil" : forceTemp(expr(superNode)).code;
                head = rt("class") + "(CREF, " + ns + ", " + q(path.name) + ", " + sup + ", ";
            } else {
                head = rt("module") + "(CREF, " + ns + ", " + q(path.name) + ", ";
            }
            var outerName = classPath.peek();
            name = outerName == null || path.top || outerName.startsWith("#<") ? path.name : outerName + "::" + path.name;
            if (scopeNode instanceof Const c) name = c.name + "::" + path.name;
        }
        var label = switch (n.kind) {
            case CLASS -> "<class:" + simpleName(name) + ">";
            case MODULE -> "<module:" + simpleName(name) + ">";
            default -> "singleton class";
        };
        var outer = fn;
        var inner = new Fn(outer, FnKind.CLASS, n.scope, label);
        declareLocals(inner);
        fn = inner;
        classPath.push(name);
        var saved = capture();
        try {
            emitBody(n.body, Ctx.RETURN_CTX);
            out.at(n.endLine);
        } finally {
            fn = outer;
            classPath.pop();
        }
        var body = restore(saved);
        lineMap.add(n.line + ", " + n.endLine + ", " + q(label));
        String result = ctx.isVoid() ? null : fn.temp();
        if (result != null) {
            out.w("local " + result + " = " + head);
        } else {
            out.w(head);
        }
        out.w("function(self, B, CREF) " + functionPrologue(inner, ""));
        out.append(body);
        out.w(" end) ");
        if (result != null) applyValue(ctx, new Ex(result, true, '?'));
    }

    private static String simpleName(String name) {
        int i = name.lastIndexOf("::");
        return i < 0 ? name : name.substring(i + 2);
    }

    private void emitAndOr(Node left, Node right, boolean and, Ctx ctx) {
        if (ctx.isVoid()) {
            var l = cond(left);
            out.w((and ? "if " : "if not ") + "(" + l + ") then ");
            emit(right, Ctx.VOID_CTX);
            out.w("end ");
            return;
        }
        var t = ctx.kind == Ctx.ASSIGN ? ctx.target : fn.temp();
        if (ctx.kind != Ctx.ASSIGN) out.w("local " + t + " ");
        var l = expr(left);
        out.w(t + " = " + l.code + " ");
        out.w((and ? "if " : "if not ") + t + " then ");
        emit(right, Ctx.assign(t));
        out.w("end ");
        if (ctx.kind != Ctx.ASSIGN) applyValue(ctx, new Ex(t, true, '?'));
    }

    private Ex defined(Node value) {
        if (value instanceof Var v) {
            return switch (v.kind) {
                case LOCAL -> new Ex(strLit("local-variable"), false, 's');
                case IVAR -> {
                    useSelf();
                    yield Ex.of(rt("defined_ivar") + "(self, " + q(v.name) + ")");
                }
                case GVAR -> Ex.of(rt("defined_gvar") + "(" + q(v.name) + ")");
                default -> Ex.of(rt("defined_cvar") + "(CREF, " + q(v.name) + ")");
            };
        }
        if (value instanceof VarAsgn || value instanceof OpAsgn || value instanceof MAsgn || value instanceof ConstAsgn
            || (value instanceof Call c && c.has(Node.ATTR_ASGN))) {
            return new Ex(strLit("assignment"), false, 's');
        }
        if (value instanceof Lit lit) return new Ex(strLit(lit.kind == LitKind.SELF ? "self" : "expression"), false, 's');
        if (value instanceof Yield) return Ex.of("(B ~= nil and " + strLit("yield") + " or nil)");
        if (value instanceof Super) {
            var def = fn.def;
            if (def == null) return new Ex("nil", true, 'n');
            useSelf();
            return Ex.of(rt("defined_super") + "(" + (fn.ownerVar == null ? "nil" : fn.ownerVar) + ", " + q(def.name) + ", self)");
        }
        if (value instanceof Const c) {
            if (c.top) return Ex.of(rt("defined_const_in") + "(OBJ, " + q(c.name) + ")");
            var scopeNode = c.scope;
            if (scopeNode != null) {
                var inner = defined(scopeNode);
                var t = fn.temp();
                out.w("local " + t + " = nil if " + inner.code + " then " + t + " = " + rt("defined_const_in") + "(" + expr(scopeNode).code + ", " + q(c.name) + ") end ");
                return new Ex(t, true, '?');
            }
            return Ex.of(rt("defined_const") + "(CREF, " + q(c.name) + ")");
        }
        if (value instanceof Call c) {
            var recvNode = c.recv;
            if (recvNode == null || (recvNode instanceof Lit lit && lit.kind == LitKind.SELF)) {
                useSelf();
                return Ex.of(rt("defined_method") + "(self, " + q(c.name) + ", true)");
            }
            var inner = defined(recvNode);
            var t = fn.temp();
            alias("PCALL", "pcall");
            out.w("local " + t + " = nil if " + inner.code + " then ");
            int savedTemp = fn.temp;
            var saved = capture();
            var recv = expr(recvNode);
            var setup = restore(saved);
            out.w("local OK, RV = PCALL(function() ");
            out.append(setup);
            out.w("return " + recv.code + " end) ");
            out.w("if OK then " + t + " = " + rt("defined_method") + "(RV, " + q(c.name) + ", false) end ");
            fn.temp = savedTemp;
            out.w("end ");
            return new Ex(t, true, '?');
        }
        if (value instanceof Seq seq && seq.stmts.size() == 1) return defined(seq.stmts.get(0));
        return new Ex(strLit("expression"), false, 's');
    }
}
