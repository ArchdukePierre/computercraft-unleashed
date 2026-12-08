// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.python.Node.Expr;
import dan200.computercraft.core.lang.python.Node.Stmt;
import org.jspecify.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

@SuppressWarnings("StringConcatToTextBlock")
final class CodeGen {
    private static final BigInteger MAX_SMALL = BigInteger.valueOf((1L << 53) - 1);
    private static final BigInteger MIN_SMALL = MAX_SMALL.negate();

    static final Set<String> HELPERS = Set.of(
        "P", "K", "R", "G", "Y", "None", "MQ", "INF", "Ellipsis", "SMT", "LISTC", "TUPC", "ETUP",
        "UNB", "FREEUNB", "RECERR", "ARGERR", "KWBIND", "TUP",
        "ADD", "SUB", "MUL", "DIV", "FDIV", "MOD", "POW", "MATMUL", "SHL", "SHR", "BAND", "BOR", "BXOR", "NEG", "POS", "INV",
        "IADD", "ISUB", "IMUL", "IDIV", "IFDIV", "IMOD", "IPOW", "IMATMUL", "ISHL", "ISHR", "IBAND", "IBOR", "IBXOR",
        "EQ", "NE", "LT", "LE", "GT", "GE", "BEQ", "BNE", "BLT", "BLE", "BGT", "BGE", "IN", "T",
        "STR", "REPR", "ASCII", "FMT",
        "CALLKW", "CALLX", "CM0", "CM1", "CM2", "CM3", "CMN", "CMKW", "CMX",
        "GA", "SA", "DA", "GI", "SI", "DI", "GS", "SS", "DS", "SLICE",
        "LISTX", "TUPLEX", "SETX", "DICTX", "DICTKV", "SETN", "SETC", "LISTN",
        "ITER", "UNPACK", "UNPACKS", "LUNPACK", "FSJOIN", "GENMARK", "GENCLOSE", "ITEMS", "ZIP2", "RANGEN", "RANGE2", "RANGE3", "ITEROBJ",
        "GEN", "YIELD", "YIELDFROM",
        "CLASS", "NSGET", "NSGETF", "NSSET", "NSDEL", "SUPER", "ANNOT", "FANNOT", "FDEF",
        "TRY", "RAISE", "RERAISE", "EXCM", "EXCPUSH", "EXCPOP", "EXCRETHROW", "ASSERTF",
        "WENTER", "WEXIT",
        "IMPORT", "IMPORTFROM", "IMPORTSTAR", "DELG", "DISPLAY", "LOCALS", "GLOBALS", "DIRLOCALS",
        "MSEQ", "MMAP", "MGET", "MREST", "MCLS", "MATTR", "MLEN", "MSTAR",
        "FLT", "BIG", "BYTES", "COMPLEX", "NZ",
        "LEN", "ISINST", "PRINT", "RANGE", "ABS", "MIN", "MAX", "SUM", "ORD", "CHR", "INT", "FLOAT", "BOOL", "TYPE", "SORTED",
        "LISTF", "TUPLEF", "DICTF", "SETF", "STRF", "REPRF", "ISINSTF", "CALLABLE", "HASATTR", "GETATTR", "ENUMERATE", "ZIP",
        "ROUND", "DIVMOD", "ANY", "ALL", "REVERSED", "MAP", "FILTER", "ID", "HASH", "ITERF", "NEXT", "INPUT", "SETATTR",
        "MINF", "MAXF", "SUMF"
    );

    private static final Map<String, String> FAST_BUILTINS = Map.ofEntries(
        Map.entry("len", "LEN"), Map.entry("isinstance", "ISINSTF"), Map.entry("print", "PRINT"), Map.entry("range", "RANGE"),
        Map.entry("abs", "ABS"), Map.entry("min", "MINF"), Map.entry("max", "MAXF"), Map.entry("sum", "SUMF"),
        Map.entry("ord", "ORD"), Map.entry("chr", "CHR"), Map.entry("int", "INT"), Map.entry("float", "FLOAT"),
        Map.entry("bool", "BOOL"), Map.entry("type", "TYPE"), Map.entry("sorted", "SORTED"), Map.entry("list", "LISTF"),
        Map.entry("tuple", "TUPLEF"), Map.entry("dict", "DICTF"), Map.entry("set", "SETF"), Map.entry("str", "STRF"),
        Map.entry("repr", "REPRF"), Map.entry("callable", "CALLABLE"), Map.entry("hasattr", "HASATTR"),
        Map.entry("getattr", "GETATTR"), Map.entry("enumerate", "ENUMERATE"), Map.entry("zip", "ZIP"),
        Map.entry("round", "ROUND"), Map.entry("divmod", "DIVMOD"), Map.entry("any", "ANY"), Map.entry("all", "ALL"),
        Map.entry("reversed", "REVERSED"), Map.entry("map", "MAP"), Map.entry("filter", "FILTER"), Map.entry("id", "ID"),
        Map.entry("hash", "HASH"), Map.entry("iter", "ITERF"), Map.entry("next", "NEXT"), Map.entry("input", "INPUT"),
        Map.entry("setattr", "SETATTR")
    );

    private final String chunkName;
    private final String mode;
    private final List<String> konsts = new ArrayList<>();
    private final Map<String, Integer> konstIndex = new HashMap<>();
    private final Map<Integer, List<String>> names = new LinkedHashMap<>();
    private final Set<String> globalBindings = new HashSet<>();
    private int labelCounter;

    private Func fs;
    private StringBuilder out;

    private static final class Func {
        final @Nullable Func parent;
        final Scope scope;
        final Map<String, String> luaNames = new HashMap<>();
        final Set<String> luaUsed = new HashSet<>();
        Set<String> bound = new HashSet<>();
        final List<Loop> loops = new ArrayList<>();
        int closures;
        int temps;
        @Nullable String depthVar;
        @Nullable String nsVar;
        @Nullable String selfVar;
        @Nullable String firstArg;
        @Nullable String classCell;
        boolean isGenerator;
        boolean tableLocals;
        final List<Handler> handlers = new ArrayList<>();
        final Map<String, Integer> helperUses = new HashMap<>();
        int loopNest;
        int depth;

        Func(@Nullable Func parent, Scope scope) {
            this.parent = parent;
            this.scope = scope;
            this.depth = parent == null ? 0 : parent.depth + 1;
        }

        String table() {
            return "_L" + depth;
        }
    }

    private static final class Handler {
        final String saved;
        final int loops;
        final int closures;

        Handler(String saved, int loops, int closures) {
            this.saved = saved;
            this.loops = loops;
            this.closures = closures;
        }
    }

    private static final class Loop {
        final int closures;
        @Nullable String breakLabel;
        @Nullable String continueLabel;
        boolean hasElse;
        @Nullable String closeGen;
        @Nullable String closeMark;

        Loop(int closures) {
            this.closures = closures;
        }
    }

    CodeGen(String chunkName, String mode) {
        this.chunkName = chunkName;
        this.mode = mode;
        this.out = new StringBuilder();
        this.fs = new Func(null, new Scope(Scope.Kind.MODULE, null, "", new Node.Pass()));
    }

    private static final char HMARK = '';
    private static final Set<String> CHUNK_LOCALS = Set.of("R", "None", "MQ", "K", "H", "Y");

    private static final String STEP = "local _t0=Y+1 Y=_t0 if _t0>2048 then Y=H.BREATHE()end ";

    private static String loopSteps(String count) {
        return "do local _t0=Y+" + count + " Y=_t0 if _t0>2048 then Y=H.BREATHE()end end ";
    }

    private static String indexStep(String index) {
        return "if " + index + "%2048==2047 then H.BREATHE()end ";
    }

    private String helper(String name) {
        if (CHUNK_LOCALS.contains(name)) return name;
        fs.helperUses.merge(name, fs.loopNest > 0 ? 8 : 1, Integer::sum);
        return HMARK + name + HMARK;
    }

    private static String cold(String name) {
        return "H." + name;
    }

    private static String finishHelpers(Func f, String code, StringBuilder decl) {
        var entries = new ArrayList<>(f.helperUses.entrySet());
        entries.sort((a, b) -> {
            var c = Integer.compare(b.getValue(), a.getValue());
            return c != 0 ? c : a.getKey().compareTo(b.getKey());
        });
        var chosen = new LinkedHashSet<String>();
        for (var e : entries) {
            if (e.getValue() < 3 || chosen.size() >= 24) break;
            chosen.add(e.getKey());
        }
        if (!chosen.isEmpty()) {
            decl.append("local ").append(String.join(", ", chosen)).append(" = ");
            var first = true;
            for (var name : chosen) {
                if (!first) decl.append(", ");
                first = false;
                decl.append("H.").append(name);
            }
            decl.append(' ');
        }
        if (code.indexOf(HMARK) < 0) return code;
        var sb = new StringBuilder(code.length() + 64);
        var i = 0;
        while (i < code.length()) {
            var c = code.charAt(i);
            if (c == HMARK) {
                var end = code.indexOf(HMARK, i + 1);
                var name = code.substring(i + 1, end);
                if (chosen.contains(name)) {
                    sb.append(name);
                } else {
                    sb.append("H.").append(name);
                }
                i = end + 1;
            } else {
                sb.append(c);
                i++;
            }
        }
        return sb.toString();
    }

    private String konst(String lua) {
        if (lua.indexOf(HMARK) >= 0) lua = finishHelpers(new Func(null, fs.scope), lua, new StringBuilder());
        var index = konstIndex.get(lua);
        if (index == null) {
            konsts.add(lua);
            index = konsts.size();
            konstIndex.put(lua, index);
        }
        return "K[" + index + "]";
    }

    private void emit(String code) {
        Languages.checkCancelled();
        out.append(code).append(' ');
    }

    private static String mark(Node n) {
        return LuaText.mark(n.line);
    }

    private String temp() {
        var name = "_t" + (++fs.temps);
        return name;
    }

    private String newLabel(String prefix) {
        return prefix + (++labelCounter);
    }

    String compile(Node.Module module) {
        var scope = module.scope;
        if (scope == null) throw new IllegalStateException("No scope");
        collectGlobalBindings(scope);
        fs = new Func(null, scope);
        out = new StringBuilder();
        var body = module.body;
        if (mode.equals("eval")) {
            if (body.size() == 1 && body.get(0) instanceof Node.ExprStmt e) {
                var code = expr(e.value);
                emit(mark(e) + "do return " + code + " end");
            }
        } else {
            var docstring = mode.equals("single") ? null : docstring(body);
            if (docstring != null) {
                emit(mark(body.get(0)) + "G.__doc__ = " + LuaText.quote(docstring));
                body = body.subList(1, body.size());
            }
            stmts(body);
        }
        var decl = new StringBuilder();
        var bodyText = finishHelpers(fs, out.toString(), decl);

        var header = new StringBuilder();
        header.append("local P = require(\"cc.internal.python.core\") local H, R, None, MQ, K, Y = P, P.R, P.None, P.MQ, nil, 0 ");
        header.append("local function BODY(G) ").append(decl);

        var trailer = new StringBuilder();
        trailer.append(" end ");
        trailer.append("K = {} ");
        for (var i = 0; i < konsts.size(); i++) {
            trailer.append("K[").append(i + 1).append("] = ").append(LuaText.stripMarks(konsts.get(i))).append(' ');
        }
        trailer.append("return P.chunk(BODY, ").append(LuaText.quote(chunkName)).append(", {");
        var firstName = true;
        for (var entry : names.entrySet()) {
            if (!firstName) trailer.append(", ");
            firstName = false;
            trailer.append('[').append(entry.getKey()).append("] = ");
            var list = entry.getValue();
            if (list.size() == 1) {
                trailer.append(LuaText.quote(list.get(0)));
            } else {
                trailer.append('{');
                for (var i = 0; i < list.size(); i++) {
                    if (i > 0) trailer.append(", ");
                    trailer.append(LuaText.quote(list.get(i)));
                }
                trailer.append('}');
            }
        }
        trailer.append("}, ").append(LuaText.quote(mode)).append(", ...)");
        return LuaText.resolveMarks(header + bodyText + trailer);
    }

    private void collectGlobalBindings(Scope module) {
        globalBindings.addAll(module.assigned);
        collectGlobalDecls(module);
    }

    private void collectGlobalDecls(Scope scope) {
        for (var name : scope.globals) {
            if (scope.assigned.contains(name)) globalBindings.add(name);
        }
        for (var child : scope.children) collectGlobalDecls(child);
    }

    private void addName(int line, String tagged) {
        names.computeIfAbsent(line, k -> new ArrayList<>()).add(tagged);
    }

    private static @Nullable String docstring(List<Stmt> body) {
        if (!body.isEmpty() && body.get(0) instanceof Node.ExprStmt e && e.value instanceof Node.StrLit s) return s.value;
        return null;
    }

    private String localName(Func f, String name) {
        var lua = f.luaNames.get(name);
        if (lua != null) return lua;
        lua = name;
        if (!LuaText.isIdentifier(name) || HELPERS.contains(name) || name.startsWith("_t") || name.equals("BODY")
            || name.equals("self_") || name.equals("ns")) {
            lua = sanitize(name);
        }
        while (isLuaNameTaken(f, lua, name)) lua = lua + "_";
        f.luaNames.put(name, lua);
        f.luaUsed.add(lua);
        return lua;
    }

    private static boolean isLuaNameTaken(Func f, String lua, String python) {
        for (var g = f; g != null; g = g.parent) {
            for (var entry : g.luaNames.entrySet()) {
                if (entry.getValue().equals(lua) && !(g == f && entry.getKey().equals(python))) {
                    if (g == f) return true;
                    if (f.scope.lookup(entry.getKey()) == Scope.NameKind.FREE) return true;
                }
            }
        }
        return false;
    }

    private static String sanitize(String name) {
        var sb = new StringBuilder("v_");
        for (var i = 0; i < name.length(); i++) {
            var c = name.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || (c >= '0' && c <= '9')) {
                sb.append(c);
            } else {
                sb.append('x').append(Integer.toHexString(c));
            }
        }
        return sb.toString();
    }

    private String freeName(String name) {
        var owner = fs.scope.owner(name);
        for (var f = fs.parent; f != null; f = f.parent) {
            if (f.scope == owner || owner == null && f.scope.lookup(name) == Scope.NameKind.LOCAL) {
                if (f.tableLocals) return LuaText.index(f.table(), name);
                return localName(f, name);
            }
        }
        return "G" + "[" + LuaText.quote(name) + "]";
    }

    private Func ownerFunc(String name) {
        var owner = fs.scope.owner(name);
        for (var f = fs.parent; f != null; f = f.parent) {
            if (f.scope == owner) return f;
        }
        return fs;
    }

    private String loadName(Node.Name n) {
        var name = n.id;
        var kind = fs.scope.lookup(name);
        switch (kind) {
            case LOCAL: {
                var lua = localRef(fs, name);
                if (fs.bound.contains(name)) return lua;
                return "(" + lua + " == nil and " + helper("UNB") + "(" + LuaText.quote(name) + ") or " + lua + ")";
            }
            case FREE: {
                var lua = freeRef(name);
                var owner = ownerFunc(name);
                if (owner != fs && owner.bound.contains(name) && !owner.scope.deleted.contains(name) && fs.nsVar == null) return lua;
                if (fs.nsVar != null) {
                    return helper("NSGETF") + "(" + fs.nsVar + ", " + LuaText.quote(name) + ", " + lua + ")";
                }
                return "(" + lua + " == nil and " + helper("FREEUNB") + "(" + LuaText.quote(name) + ") or " + lua + ")";
            }
            case CLASS:
                return helper("NSGET") + "(" + fs.nsVar + ", " + LuaText.quote(name) + ", G)";
            default: {
                if (fs.nsVar != null && !fs.scope.globals.contains(name)) {
                    return helper("NSGET") + "(" + fs.nsVar + ", " + LuaText.quote(name) + ", G)";
                }
                var fast = FAST_BUILTINS.get(name);
                if (fast != null && !globalBindings.contains(name)) return helper(fast);
                return LuaText.index("G", name);
            }
        }
    }

    private String localRef(Func f, String name) {
        if (f.tableLocals) return LuaText.index(f.table(), name);
        return localName(f, name);
    }

    private String freeRef(String name) {
        return freeName(name);
    }

    private void storeName(String name, String value) {
        var kind = fs.scope.lookup(name);
        switch (kind) {
            case LOCAL -> {
                emit(localRef(fs, name) + " = " + value);
                fs.bound.add(name);
            }
            case FREE -> emit(freeRef(name) + " = " + value);
            case CLASS -> emit(helper("NSSET") + "(" + fs.nsVar + ", " + LuaText.quote(name) + ", " + value + ")");
            default -> {
                if (fs.nsVar != null && !fs.scope.globals.contains(name)) {
                    emit(helper("NSSET") + "(" + fs.nsVar + ", " + LuaText.quote(name) + ", " + value + ")");
                } else {
                    emit(LuaText.index("G", name) + " = " + value);
                }
            }
        }
    }

    private void deleteName(Node.Name n) {
        var name = n.id;
        var kind = fs.scope.lookup(name);
        switch (kind) {
            case LOCAL -> {
                var lua = localRef(fs, name);
                if (!fs.bound.contains(name)) {
                    emit("if " + lua + " == nil then " + helper("UNB") + "(" + LuaText.quote(name) + ") end");
                }
                emit(lua + " = nil");
                fs.bound.remove(name);
            }
            case FREE -> {
                var lua = freeRef(name);
                emit("if " + lua + " == nil then " + helper("FREEUNB") + "(" + LuaText.quote(name) + ") end");
                emit(lua + " = nil");
            }
            case CLASS -> emit(helper("NSDEL") + "(" + fs.nsVar + ", " + LuaText.quote(name) + ")");
            default -> {
                if (fs.nsVar != null && !fs.scope.globals.contains(name)) {
                    emit(helper("NSDEL") + "(" + fs.nsVar + ", " + LuaText.quote(name) + ")");
                } else {
                    emit(helper("DELG") + "(G, " + LuaText.quote(name) + ")");
                }
            }
        }
    }

    private void stmts(List<Stmt> body) {
        for (var stmt : body) stmt(stmt);
    }

    private void stmt(Stmt s) {
        var saved = out;
        var savedTemps = fs.temps;
        out = new StringBuilder();
        out.append(mark(s));
        stmtInner(s);
        var code = out;
        out = saved;
        if (fs.temps != savedTemps) {
            out.append("do ").append(code).append("end ");
        } else {
            out.append(code);
        }
        fs.temps = savedTemps;
    }

    private void stmtInner(Stmt s) {
        if (s instanceof Node.ExprStmt e) {
            exprStmt(e);
        } else if (s instanceof Node.Assign a) {
            assign(a);
        } else if (s instanceof Node.AugAssign a) {
            augAssign(a);
        } else if (s instanceof Node.AnnAssign a) {
            annAssign(a);
        } else if (s instanceof Node.Pass) {
            return;
        } else if (s instanceof Node.Return r) {
            returnStmt(r);
        } else if (s instanceof Node.If i) {
            ifStmt(i);
        } else if (s instanceof Node.While w) {
            whileStmt(w);
        } else if (s instanceof Node.For f) {
            forStmt(f);
        } else if (s instanceof Node.Break b) {
            breakStmt(b);
        } else if (s instanceof Node.Continue c) {
            continueStmt(c);
        } else if (s instanceof Node.FunctionDef f) {
            functionDef(f);
        } else if (s instanceof Node.ClassDef c) {
            classDef(c);
        } else if (s instanceof Node.Try t) {
            tryStmt(t);
        } else if (s instanceof Node.Raise r) {
            raiseStmt(r);
        } else if (s instanceof Node.With w) {
            withStmt(w, 0);
        } else if (s instanceof Node.Delete d) {
            for (var t : d.targets) deleteTarget(t);
        } else if (s instanceof Node.Global || s instanceof Node.Nonlocal) {
            return;
        } else if (s instanceof Node.Import imp) {
            importStmt(imp);
        } else if (s instanceof Node.ImportFrom imp) {
            importFrom(imp);
        } else if (s instanceof Node.Assert a) {
            assertStmt(a);
        } else if (s instanceof Node.Match m) {
            matchStmt(m);
        } else {
            throw PySyntaxError.at("unsupported statement", s);
        }
    }

    private void exprStmt(Node.ExprStmt e) {
        var display = mode.equals("single") && fs.parent == null;
        if (!display && (e.value instanceof Node.StrLit || e.value instanceof Node.IntLit || e.value instanceof Node.FloatLit
            || e.value instanceof Node.EllipsisLit || e.value instanceof Node.NoneLit || e.value instanceof Node.BoolLit)) {
            return;
        }
        var code = expr(e.value);
        if (mode.equals("single") && fs.parent == null) {
            emit(helper("DISPLAY") + "(" + code + ")");
            return;
        }
        if (isCall(code)) {
            emit(code);
        } else {
            emit("local _ = " + code);
            fs.temps++;
        }
    }

    private static boolean isCall(String code) {
        var c = LuaText.stripMarks(code).trim();
        if (!c.endsWith(")") || c.startsWith("(")) return false;
        var depth = 0;
        var inString = false;
        var firstOpen = -1;
        var i = -1;
        while (++i < c.length()) {
            var ch = c.charAt(i);
            if (inString) {
                if (ch == '\\') {
                    i++;
                } else if (ch == '"') {
                    inString = false;
                }
                continue;
            }
            if (ch == '"') {
                inString = true;
            } else if (ch == '(') {
                if (firstOpen < 0) firstOpen = i;
                depth++;
            } else if (ch == ')') {
                depth--;
            } else if (depth == 0 && (ch == ' ' || ch == '=' || ch == '~' || ch == '<' || ch == '>' || ch == '+' || ch == '-'
                || ch == '*' || ch == '/')) {
                return false;
            }
        }
        if (firstOpen <= 0) return false;
        var head = c.substring(0, firstOpen);
        return head.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*|\\[[^\\]]*\\])*") || c.contains(")(");
    }

    private void assign(Node.Assign a) {
        if (a.targets.size() == 1) {
            assignTo(a.targets.get(0), a.value);
            return;
        }
        var value = spill(expr(a.value));
        for (var target : a.targets) assignValue(target, value);
    }

    private void assignTo(Expr target, Expr value) {
        if ((target instanceof Node.TupleExpr || target instanceof Node.ListExpr)
            && (value instanceof Node.TupleExpr || value instanceof Node.ListExpr) && !hasStar(target) && !hasStar(value)) {
            var targets = elements(target);
            var values = elements(value);
            if (targets.size() == values.size()) {
                var temps = new ArrayList<String>();
                for (var v : values) temps.add(spillAlways(expr(v)));
                for (var i = 0; i < targets.size(); i++) assignValue(targets.get(i), temps.get(i));
                return;
            }
        }
        if (target instanceof Node.Name n) {
            storeName(n.id, expr(value));
            return;
        }
        if (target instanceof Node.Attribute attr) {
            var v = expr(value);
            if (isSimple(attr.value) || isPure(v)) {
                setAttr(attr, expr(attr.value), v);
            } else {
                var t = spillAlways(v);
                setAttr(attr, expr(attr.value), t);
            }
            return;
        }
        if (target instanceof Node.Subscript sub) {
            var v = expr(value);
            if (!(isSimple(sub.value) && isSimpleIndex(sub.slice)) && !isPure(v)) v = spillAlways(v);
            setItem(sub, v);
            return;
        }
        assignValue(target, spill(expr(value)));
    }

    private static boolean hasStar(Expr e) {
        for (var elt : elements(e)) {
            if (elt instanceof Node.Starred) return true;
        }
        return false;
    }

    private static List<Expr> elements(Expr e) {
        if (e instanceof Node.TupleExpr t) return t.elts;
        if (e instanceof Node.ListExpr l) return l.elts;
        return List.of(e);
    }

    private void assignValue(Expr target, String value) {
        if (target instanceof Node.Name n) {
            storeName(n.id, value);
        } else if (target instanceof Node.Attribute attr) {
            setAttr(attr, expr(attr.value), value);
        } else if (target instanceof Node.Subscript sub) {
            setItem(sub, value);
        } else if (target instanceof Node.TupleExpr || target instanceof Node.ListExpr) {
            var elts = elements(target);
            var star = -1;
            for (var i = 0; i < elts.size(); i++) {
                if (elts.get(i) instanceof Node.Starred) star = i;
            }
            var temps = new ArrayList<String>();
            for (var i = 0; i < elts.size(); i++) temps.add(temp());
            if (star < 0) {
                emit("local " + String.join(", ", temps) + " = " + helper("UNPACK") + "(" + value + ", " + elts.size() + ")");
            } else {
                emit("local " + String.join(", ", temps) + " = " + helper("UNPACKS") + "(" + value + ", " + star + ", "
                    + (elts.size() - star - 1) + ")");
            }
            for (var i = 0; i < elts.size(); i++) {
                var elt = elts.get(i);
                if (elt instanceof Node.Starred s) elt = s.value;
                assignValue(elt, temps.get(i));
            }
        } else if (target instanceof Node.Starred s) {
            assignValue(s.value, value);
        } else {
            throw PySyntaxError.at("cannot assign to expression", target);
        }
    }

    private boolean isSelf(Expr e) {
        return e instanceof Node.Name n && fs.selfVar != null && fs.scope.lookup(n.id) == Scope.NameKind.LOCAL
            && localName(fs, n.id).equals(fs.selfVar) && fs.bound.contains(n.id);
    }

    private void setAttr(Node.Attribute attr, String obj, String value) {
        var name = mangle(attr.attr);
        if (isSelf(attr.value) && LuaText.isIdentifier(name)) {
            emit(obj + "." + name + " = " + value);
            return;
        }
        emit(helper("SA") + "(" + obj + ", " + LuaText.quote(name) + ", " + value + ")");
    }

    private void setItem(Node.Subscript sub, String value) {
        var obj = expr(sub.value);
        if (sub.slice instanceof Node.Slice slice) {
            if (!isPure(obj)) obj = spillAlways(obj);
            var lo = optExpr(slice.lower);
            var hi = optExpr(slice.upper);
            var step = optExpr(slice.step);
            emit(helper("SS") + "(" + obj + ", " + lo + ", " + hi + ", " + step + ", " + value + ")");
            return;
        }
        var index = expr(sub.slice);
        emit(helper("SI") + "(" + obj + ", " + index + ", " + value + ")");
    }

    private String optExpr(@Nullable Expr e) {
        return e == null ? "nil" : expr(e);
    }

    private void deleteTarget(Expr t) {
        if (t instanceof Node.Name n) {
            deleteName(n);
        } else if (t instanceof Node.Attribute a) {
            emit(helper("DA") + "(" + expr(a.value) + ", " + LuaText.quote(mangle(a.attr)) + ")");
        } else if (t instanceof Node.Subscript s) {
            var obj = expr(s.value);
            if (s.slice instanceof Node.Slice slice) {
                emit(helper("DS") + "(" + obj + ", " + optExpr(slice.lower) + ", " + optExpr(slice.upper) + ", " + optExpr(slice.step) + ")");
            } else {
                emit(helper("DI") + "(" + obj + ", " + expr(s.slice) + ")");
            }
        } else if (t instanceof Node.TupleExpr tuple) {
            for (var e : tuple.elts) deleteTarget(e);
        } else if (t instanceof Node.ListExpr list) {
            for (var e : list.elts) deleteTarget(e);
        }
    }

    private static final Map<String, String> AUG_HELPERS = Map.ofEntries(
        Map.entry("+", "IADD"), Map.entry("-", "ISUB"), Map.entry("*", "IMUL"), Map.entry("/", "IDIV"),
        Map.entry("//", "IFDIV"), Map.entry("%", "IMOD"), Map.entry("**", "IPOW"), Map.entry("@", "IMATMUL"),
        Map.entry("<<", "ISHL"), Map.entry(">>", "ISHR"), Map.entry("&", "IBAND"), Map.entry("|", "IBOR"),
        Map.entry("^", "IBXOR")
    );

    private void augAssign(Node.AugAssign a) {
        var op = helper(Objects.requireNonNull(AUG_HELPERS.get(a.op)));
        if (a.target instanceof Node.Name n) {
            var current = loadName(n);
            var value = expr(a.value);
            storeName(n.id, op + "(" + current + ", " + value + ")");
        } else if (a.target instanceof Node.Attribute attr) {
            var obj = spill(expr(attr.value));
            var name = mangle(attr.attr);
            var value = expr(a.value);
            var get = isSelf(attr.value) && LuaText.isIdentifier(name)
                ? "(" + obj + "." + name + " or " + helper("GA") + "(" + obj + ", " + LuaText.quote(name) + "))"
                : helper("GA") + "(" + obj + ", " + LuaText.quote(name) + ")";
            var result = op + "(" + get + ", " + value + ")";
            if (isSelf(attr.value) && LuaText.isIdentifier(name)) {
                emit(obj + "." + name + " = " + result);
            } else {
                emit(helper("SA") + "(" + obj + ", " + LuaText.quote(name) + ", " + result + ")");
            }
        } else if (a.target instanceof Node.Subscript sub) {
            var obj = spill(expr(sub.value));
            if (sub.slice instanceof Node.Slice slice) {
                var lo = spill(optExpr(slice.lower));
                var hi = spill(optExpr(slice.upper));
                var step = spill(optExpr(slice.step));
                var value = expr(a.value);
                var result = op + "(" + helper("GS") + "(" + obj + ", " + lo + ", " + hi + ", " + step + "), " + value + ")";
                emit(helper("SS") + "(" + obj + ", " + lo + ", " + hi + ", " + step + ", " + result + ")");
            } else {
                var index = spill(expr(sub.slice));
                var value = expr(a.value);
                var result = op + "(" + helper("GI") + "(" + obj + ", " + index + "), " + value + ")";
                emit(helper("SI") + "(" + obj + ", " + index + ", " + result + ")");
            }
        }
    }

    private void annAssign(Node.AnnAssign a) {
        if (a.value != null) assignTo(a.target, a.value);
        if (a.simple && a.target instanceof Node.Name n && fs.scope.kind != Scope.Kind.FUNCTION) {
            var annotation = expr(a.annotation);
            var ns = fs.nsVar != null ? fs.nsVar : "G";
            emit(helper("ANNOT") + "(" + ns + ", " + LuaText.quote(n.id) + ", " + annotation + ")");
        } else if (fs.scope.kind != Scope.Kind.FUNCTION) {
            var annotation = expr(a.annotation);
            if (!isPure(annotation)) emit("local _ = " + annotation);
            fs.temps++;
        }
    }

    private String restoreHandlers(boolean loopJump) {
        for (var h : fs.handlers) {
            if (h.closures != fs.closures) continue;
            if (loopJump && h.loops != fs.loops.size()) continue;
            return helper("EXCPOP") + "(" + h.saved + ") ";
        }
        return "";
    }

    private void returnStmt(Node.Return r) {
        var value = r.value == null ? "None" : expr(r.value);
        var restore = restoreHandlers(false);
        var closes = new StringBuilder();
        if (fs.closures == 0) {
            for (var i = fs.loops.size() - 1; i >= 0; i--) {
                var loop = fs.loops.get(i);
                if (loop.closeGen != null) {
                    closes.append(helper("GENCLOSE")).append("(").append(loop.closeGen).append(", ").append(loop.closeMark).append(") ");
                }
            }
        }
        if ((!restore.isEmpty() || !closes.isEmpty()) && !isPure(value)) {
            value = spillAlways(value);
        }
        restore = restore + closes;
        if (fs.closures > 0) {
            emit("do " + restore + "return 1, " + value + " end");
            return;
        }
        if (fs.isGenerator || fs.depthVar == null) {
            emit("do " + restore + "return " + value + " end");
            return;
        }
        if (isPure(value)) {
            emit("do " + restore + "R[1] = " + fs.depthVar + " + 1 return " + value + " end");
        } else {
            emit("do local _r = " + value + " R[1] = " + fs.depthVar + " + 1 return _r end");
        }
    }

    private void ifStmt(Node.If i) {
        var test = test(i.test);
        emit("if " + test + " then");
        var before = new HashSet<>(fs.bound);
        block(i.body);
        var afterBody = fs.bound;
        fs.bound = new HashSet<>(before);
        if (!i.orelse.isEmpty()) {
            if (i.isElif && i.orelse.size() == 1 && i.orelse.get(0) instanceof Node.If elif && !needsHoist(elif.test)) {
                out.append(mark(elif));
                emit("else");
                out.setLength(out.length() - 5);
                emit("elseif " + test(elif.test) + " then");
                var beforeElif = new HashSet<>(fs.bound);
                block(elif.body);
                var afterElif = fs.bound;
                fs.bound = new HashSet<>(beforeElif);
                elseChain(elif);
                afterElif.retainAll(fs.bound);
                fs.bound = afterElif;
            } else {
                emit("else");
                block(i.orelse);
            }
            afterBody.retainAll(fs.bound);
            fs.bound = afterBody;
        } else {
            afterBody.retainAll(before);
            fs.bound = afterBody;
        }
        emit("end");
    }

    private void elseChain(Node.If elif) {
        if (elif.orelse.isEmpty()) return;
        if (elif.isElif && elif.orelse.size() == 1 && elif.orelse.get(0) instanceof Node.If next && !needsHoist(next.test)) {
            out.append(mark(next));
            emit("elseif " + test(next.test) + " then");
            var before = new HashSet<>(fs.bound);
            block(next.body);
            var afterNext = fs.bound;
            fs.bound = new HashSet<>(before);
            elseChain(next);
            afterNext.retainAll(fs.bound);
            fs.bound = afterNext;
            return;
        }
        emit("else");
        block(elif.orelse);
    }

    private void block(List<Stmt> body) {
        stmts(body);
    }

    private void whileStmt(Node.While w) {
        var loop = new Loop(fs.closures);
        loop.hasElse = !w.orelse.isEmpty();
        var before = new HashSet<>(fs.bound);
        var hoist = needsHoist(w.test);
        if (hoist) {
            emit("while true do");
            var saved = out;
            var savedTemps = fs.temps;
            out = new StringBuilder();
            var test = test(w.test);
            var pre = out;
            out = saved;
            if (fs.temps != savedTemps) {
                var flag = "_c";
                emit("local " + flag + " do " + pre + flag + " = " + test + " end if not " + flag + " then break end");
            } else {
                emit(pre + "if not (" + test + ") then break end");
            }
            fs.temps = savedTemps;
        } else {
            emit("while " + test(w.test) + " do");
        }
        loopBody(loop, w.body);
        emit("end");
        fs.bound = before;
        loopElse(loop, w.orelse);
    }

    private void loopBody(Loop loop, List<Stmt> body) {
        loopBody(loop, body, STEP);
    }

    private void loopBody(Loop loop, List<Stmt> body, String step) {
        fs.loops.add(loop);
        fs.loopNest++;
        var saved = out;
        out = new StringBuilder();
        out.append(step);
        stmts(body);
        var code = out;
        out = saved;
        fs.loopNest--;
        fs.loops.remove(fs.loops.size() - 1);
        out.append(code);
        if (loop.continueLabel != null) emit("::" + loop.continueLabel + "::");
    }

    private void loopElse(Loop loop, List<Stmt> orelse) {
        if (!orelse.isEmpty()) {
            emit("do");
            stmts(orelse);
            emit("end");
        }
        if (loop.breakLabel != null) emit("::" + loop.breakLabel + "::");
    }

    private void forStmt(Node.For f) {
        var loop = new Loop(fs.closures);
        loop.hasElse = !f.orelse.isEmpty();
        var before = new HashSet<>(fs.bound);
        var iter = f.iter;
        var target = f.target;
        if (iter instanceof Node.Call call && call.func instanceof Node.Name fn && isBuiltin(fn, "range") && call.keywords.isEmpty()
            && call.args.size() >= 1 && call.args.size() <= 3 && noStar(call.args)) {
            var k = "_k" + (++labelCounter);
            if (call.args.size() == 1) {
                var n = expr(call.args.get(0));
                var count = temp();
                emit("local " + count + " = " + helper("RANGEN") + "(" + n + ") " + loopSteps(count));
                emit("for " + k + " = 0, " + count + " - 1 do");
                assignLoopTarget(target, k);
            } else {
                var args = exprList(call.args);
                var start = temp();
                var count = temp();
                if (call.args.size() == 2) {
                    emit("local " + start + ", " + count + " = " + helper("RANGE2") + "(" + args.get(0) + ", " + args.get(1) + ") "
                        + loopSteps(count));
                    emit("for " + k + " = 0, " + count + " - 1 do");
                    assignLoopTarget(target, start + " + " + k);
                } else {
                    var step = temp();
                    emit("local " + start + ", " + count + ", " + step + " = " + helper("RANGE3") + "(" + args.get(0) + ", "
                        + args.get(1) + ", " + args.get(2) + ") " + loopSteps(count));
                    emit("for " + k + " = 0, " + count + " - 1 do");
                    assignLoopTarget(target, start + " + " + k + " * " + step);
                }
            }
            loopBody(loop, f.body, indexStep(k));
            emit("end");
            fs.bound = before;
            loopElse(loop, f.orelse);
            return;
        }
        if (iter instanceof Node.Call call && call.func instanceof Node.Name fn && isBuiltin(fn, "enumerate") && call.keywords.isEmpty()
            && (call.args.size() == 1 || call.args.size() == 2) && noStar(call.args) && target instanceof Node.TupleExpr tt
            && tt.elts.size() == 2 && !hasStar(tt)) {
            var closable = closable(call.args.get(0));
            if (closable) {
                emit("do");
                loop.closeMark = temp();
                emit("local " + loop.closeMark + " = " + helper("GENMARK") + "()");
            }
            var args = exprList(call.args);
            var iterable = args.get(0);
            if (closable) {
                loop.closeGen = temp();
                emit("local " + loop.closeGen + " = " + iterable);
                iterable = loop.closeGen;
            }
            var counter = temp();
            emit("local " + counter + " = " + (args.size() == 2 ? helper("INT") + "(" + args.get(1) + ")" : "0"));
            var v = "_v" + (++labelCounter);
            emit("for _, " + v + " in " + helper("ITER") + "(" + iterable + ") do");
            assignValue(tt.elts.get(0), counter);
            emit(counter + " = " + counter + " + 1");
            assignValue(tt.elts.get(1), v);
            loopBody(loop, f.body);
            emit("end");
            fs.bound = before;
            loopElse(loop, f.orelse);
            if (closable) emit(helper("GENCLOSE") + "(" + loop.closeGen + ", " + loop.closeMark + ") end");
            return;
        }
        if (target instanceof Node.TupleExpr tt && tt.elts.size() == 2 && !hasStar(tt)) {
            String triple = null;
            if (iter instanceof Node.Call call && call.func instanceof Node.Attribute attr && attr.attr.equals("items")
                && call.args.isEmpty() && call.keywords.isEmpty()) {
                triple = helper("ITEMS") + "(" + expr(attr.value) + ")";
            } else if (iter instanceof Node.Call call && call.func instanceof Node.Name fn && isBuiltin(fn, "zip")
                && call.keywords.isEmpty() && call.args.size() == 2 && noStar(call.args)) {
                var args = exprList(call.args);
                triple = helper("ZIP2") + "(" + args.get(0) + ", " + args.get(1) + ")";
            }
            if (triple != null) {
                var a = "_a" + (++labelCounter);
                var b = "_b" + labelCounter;
                emit("for _, " + a + ", " + b + " in " + triple + " do");
                assignValue(tt.elts.get(0), a);
                assignValue(tt.elts.get(1), b);
                loopBody(loop, f.body);
                emit("end");
                fs.bound = before;
                loopElse(loop, f.orelse);
                return;
            }
        }
        var closable = closable(iter);
        if (closable) {
            emit("do");
            loop.closeMark = temp();
            emit("local " + loop.closeMark + " = " + helper("GENMARK") + "()");
        }
        var it = expr(iter);
        if (closable) {
            loop.closeGen = temp();
            emit("local " + loop.closeGen + " = " + it);
            it = loop.closeGen;
        }
        var v = "_v" + (++labelCounter);
        emit("for _, " + v + " in " + helper("ITER") + "(" + it + ") do");
        assignLoopTarget(target, v);
        loopBody(loop, f.body);
        emit("end");
        fs.bound = before;
        loopElse(loop, f.orelse);
        if (closable) emit(helper("GENCLOSE") + "(" + loop.closeGen + ", " + loop.closeMark + ") end");
    }

    private static boolean closable(Expr iter) {
        return iter instanceof Node.Call || iter instanceof Node.Comp c && c.kind.equals("gen");
    }

    private void assignLoopTarget(Expr target, String value) {
        if (target instanceof Node.Name n) {
            storeName(n.id, value);
        } else {
            assignValue(target, value);
        }
    }

    private boolean isBuiltin(Node.Name n, String name) {
        return n.id.equals(name) && fs.scope.lookup(name) == Scope.NameKind.GLOBAL && !globalBindings.contains(name)
            && fs.nsVar == null;
    }

    private static boolean noStar(List<Expr> args) {
        for (var a : args) {
            if (a instanceof Node.Starred) return false;
        }
        return true;
    }

    private Loop currentLoop(Node at) {
        if (fs.loops.isEmpty()) throw PySyntaxError.at("'break' outside loop", at);
        return fs.loops.get(fs.loops.size() - 1);
    }

    private void breakStmt(Node.Break b) {
        var loop = currentLoop(b);
        var restore = restoreHandlers(true);
        if (fs.closures > loop.closures) {
            emit("do " + restore + "return 2 end");
            return;
        }
        if (loop.hasElse) {
            if (loop.breakLabel == null) loop.breakLabel = newLabel("brk");
            emit(restore + "goto " + loop.breakLabel);
        } else {
            emit("do " + restore + "break end");
        }
    }

    private void continueStmt(Node.Continue c) {
        var loop = currentLoop(c);
        var restore = restoreHandlers(true);
        if (fs.closures > loop.closures) {
            emit("do " + restore + "return 3 end");
            return;
        }
        if (loop.continueLabel == null) loop.continueLabel = newLabel("cont");
        emit(restore + "goto " + loop.continueLabel);
    }

    private void dispatchStatus(String status, String value, boolean mayReturn, boolean mayBreak, boolean mayContinue) {
        if (mayReturn) {
            var restore = restoreHandlers(false);
            if (fs.closures > 0) {
                emit("if " + status + " == 1 then " + restore + "return 1, " + value + " end");
            } else if (fs.isGenerator || fs.depthVar == null) {
                emit("if " + status + " == 1 then " + restore + "return " + value + " end");
            } else {
                emit("if " + status + " == 1 then " + restore + "R[1] = " + fs.depthVar + " + 1 return " + value + " end");
            }
        }
        if (mayBreak) {
            var loop = fs.loops.get(fs.loops.size() - 1);
            var restore = restoreHandlers(true);
            if (fs.closures > loop.closures) {
                emit("if " + status + " == 2 then " + restore + "return 2 end");
            } else if (loop.hasElse) {
                if (loop.breakLabel == null) loop.breakLabel = newLabel("brk");
                emit("if " + status + " == 2 then " + restore + "goto " + loop.breakLabel + " end");
            } else {
                emit("if " + status + " == 2 then " + restore + "break end");
            }
        }
        if (mayContinue) {
            var loop = fs.loops.get(fs.loops.size() - 1);
            var restore = restoreHandlers(true);
            if (fs.closures > loop.closures) {
                emit("if " + status + " == 3 then " + restore + "return 3 end");
            } else {
                if (loop.continueLabel == null) loop.continueLabel = newLabel("cont");
                emit("if " + status + " == 3 then " + restore + "goto " + loop.continueLabel + " end");
            }
        }
    }

    private static final class Jumps {
        boolean ret;
        boolean brk;
        boolean cont;
    }

    private static Jumps jumps(List<? extends Node> body) {
        var j = new Jumps();
        var visitor = new NodeVisitor() {
            int loopDepth;

            @Override
            void visitNode(Node node) {
            }

            @Override
            void visit(Node n) {
                if (n instanceof Node.FunctionDef || n instanceof Node.ClassDef || n instanceof Node.Lambda || n instanceof Node.Comp) return;
                if (n instanceof Node.Return) j.ret = true;
                if (n instanceof Node.Break && loopDepth == 0) j.brk = true;
                if (n instanceof Node.Continue && loopDepth == 0) j.cont = true;
                if (n instanceof Node.While w) {
                    visit(w.test);
                    loopDepth++;
                    visitAll(w.body);
                    loopDepth--;
                    visitAll(w.orelse);
                    return;
                }
                if (n instanceof Node.For f) {
                    visit(f.iter);
                    loopDepth++;
                    visitAll(f.body);
                    loopDepth--;
                    visitAll(f.orelse);
                    return;
                }
                visitChildren(n);
            }
        };
        visitor.visitAll(body);
        return j;
    }

    private String closure(List<Stmt> body) {
        var saved = out;
        var savedTemps = fs.temps;
        out = new StringBuilder();
        fs.closures++;
        stmts(body);
        fs.closures--;
        var code = out;
        out = saved;
        fs.temps = savedTemps;
        return "function() " + code + "end";
    }

    private void tryStmt(Node.Try t) {
        var bodyJumps = jumps(t.body);
        var elseJumps = jumps(t.orelse);
        var handlerJumps = jumps(t.handlers);
        var finallyJumps = jumps(t.finalbody);
        var hasFinally = !t.finalbody.isEmpty();
        var inLoop = !fs.loops.isEmpty();
        var ok = temp();
        var st = temp();
        var rv = temp();
        var before = new HashSet<>(fs.bound);
        emit("local " + ok + ", " + st + ", " + rv + " = " + helper("TRY") + "(" + closure(t.body) + ")");
        if (t.handlers.isEmpty()) {
            fs.bound = new HashSet<>(before);
        } else {
            if (!t.orelse.isEmpty()) {
                emit("if " + ok + " then if " + st + " == nil then");
                fs.bound = new HashSet<>(before);
                if (hasFinally) {
                    emit(ok + ", " + st + ", " + rv + " = " + helper("TRY") + "(" + closure(t.orelse) + ")");
                } else {
                    stmts(t.orelse);
                }
                emit("end else");
            } else {
                emit("if not " + ok + " then");
            }
            var e = temp();
            emit("local " + e + " = " + st);
            var firstHandler = true;
            for (var h : t.handlers) {
                out.append(mark(h));
                var type = h.type == null ? "nil" : expr(h.type);
                emit((firstHandler ? "if " : "elseif ") + helper("EXCM") + "(" + e + ", " + type + ") then");
                firstHandler = false;
                fs.bound = new HashSet<>(before);
                var saved = temp();
                emit("local " + saved + " = " + helper("EXCPUSH") + "(" + e + ")");
                if (h.name != null) storeName(h.name, e);
                if (hasFinally) {
                    emit(ok + ", " + st + ", " + rv + " = " + helper("TRY") + "(" + closure(h.body) + ")");
                } else {
                    fs.handlers.add(new Handler(saved, fs.loops.size(), fs.closures));
                    stmts(h.body);
                    fs.handlers.remove(fs.handlers.size() - 1);
                    emit(ok + " = true " + st + " = nil");
                }
                emit(helper("EXCPOP") + "(" + saved + ")");
                if (h.name != null) clearName(h.name);
            }
            if (!hasFinally) emit("else " + helper("RERAISE") + "(" + e + ")");
            emit("end");
            emit("end");
        }
        if (hasFinally) {
            fs.bound = new HashSet<>(before);
            var saved = temp();
            emit("local " + saved + " = not " + ok + " and " + helper("EXCPUSH") + "(" + st + ")");
            fs.handlers.add(new Handler(saved, fs.loops.size(), fs.closures));
            stmts(t.finalbody);
            fs.handlers.remove(fs.handlers.size() - 1);
            emit("if not " + ok + " then " + helper("EXCPOP") + "(" + saved + ") " + helper("RERAISE") + "(" + st + ") end");
        } else if (t.handlers.isEmpty()) {
            emit("if not " + ok + " then " + helper("RERAISE") + "(" + st + ") end");
        }
        var mayReturn = bodyJumps.ret || elseJumps.ret || hasFinally && handlerJumps.ret;
        var mayBreak = inLoop && (bodyJumps.brk || elseJumps.brk || hasFinally && handlerJumps.brk);
        var mayContinue = inLoop && (bodyJumps.cont || elseJumps.cont || hasFinally && handlerJumps.cont);
        if (finallyJumps.ret && !mayReturn) mayReturn = false;
        dispatchStatus(st, rv, mayReturn, mayBreak, mayContinue);
        fs.bound = before;
    }

    private void clearName(String name) {
        var kind = fs.scope.lookup(name);
        switch (kind) {
            case LOCAL -> {
                emit(localRef(fs, name) + " = nil");
                fs.bound.remove(name);
            }
            case FREE -> emit(freeRef(name) + " = nil");
            case CLASS -> emit(helper("NSDEL") + "(" + fs.nsVar + ", " + LuaText.quote(name) + ", true)");
            default -> {
                if (fs.nsVar != null && !fs.scope.globals.contains(name)) {
                    emit(helper("NSDEL") + "(" + fs.nsVar + ", " + LuaText.quote(name) + ", true)");
                } else {
                    emit(LuaText.index("G", name) + " = nil");
                }
            }
        }
    }

    private void raiseStmt(Node.Raise r) {
        if (r.exc == null) {
            emit(helper("RAISE") + "()");
            return;
        }
        var exc = expr(r.exc);
        if (r.cause != null) {
            var cause = expr(r.cause);
            emit(helper("RAISE") + "(" + exc + ", " + cause + ", true)");
        } else {
            emit(helper("RAISE") + "(" + exc + ")");
        }
    }

    private void withStmt(Node.With w, int index) {
        var item = w.items.get(index);
        var mgr = temp();
        var exit = temp();
        var value = temp();
        emit("local " + mgr + " = " + expr(item.contextExpr));
        emit("local " + exit + ", " + value + " = " + helper("WENTER") + "(" + mgr + ")");
        if (item.optionalVars != null) assignValue(item.optionalVars, value);
        var jumps = jumps(w.body);
        var inLoop = !fs.loops.isEmpty();
        var ok = temp();
        var st = temp();
        var rv = temp();
        String body;
        if (index + 1 < w.items.size()) {
            var saved = out;
            var savedTemps = fs.temps;
            out = new StringBuilder();
            fs.closures++;
            withStmt(w, index + 1);
            fs.closures--;
            var code = out;
            out = saved;
            fs.temps = savedTemps;
            body = "function() " + code + "end";
        } else {
            body = closure(w.body);
        }
        emit("local " + ok + ", " + st + ", " + rv + " = " + helper("TRY") + "(" + body + ")");
        emit(ok + ", " + st + " = " + helper("WEXIT") + "(" + mgr + ", " + exit + ", " + ok + ", " + st + ")");
        dispatchStatus(st, rv, jumps.ret, inLoop && jumps.brk, inLoop && jumps.cont);
    }

    private void assertStmt(Node.Assert a) {
        var test = test(a.test);
        var saved = out;
        var savedTemps = fs.temps;
        out = new StringBuilder();
        var msg = a.msg == null ? "nil" : expr(a.msg);
        var pre = out;
        out = saved;
        fs.temps = savedTemps;
        emit("if not (" + test + ") then " + pre + helper("ASSERTF") + "(" + msg + ") end");
    }

    private void importStmt(Node.Import imp) {
        for (var alias : imp.names) {
            out.append(mark(alias));
            if (alias.asname != null) {
                storeName(alias.asname, helper("IMPORT") + "(G, " + LuaText.quote(alias.name) + ", nil, 0, true)");
            } else {
                var top = alias.name.split("\\.")[0];
                storeName(top, helper("IMPORT") + "(G, " + LuaText.quote(alias.name) + ", nil, 0, false)");
            }
        }
    }

    private void importFrom(Node.ImportFrom imp) {
        var module = imp.module == null ? "" : imp.module;
        var names = new StringBuilder("{");
        for (var i = 0; i < imp.names.size(); i++) {
            if (i > 0) names.append(", ");
            names.append(LuaText.quote(imp.names.get(i).name));
        }
        names.append('}');
        var mod = temp();
        emit("local " + mod + " = " + helper("IMPORT") + "(G, " + LuaText.quote(module) + ", " + konst(names.toString()) + ", "
            + imp.level + ", true)");
        for (var alias : imp.names) {
            if (alias.name.equals("*")) {
                emit(helper("IMPORTSTAR") + "(G, " + mod + ")");
                continue;
            }
            out.append(mark(alias));
            storeName(alias.asname != null ? alias.asname : alias.name,
                helper("IMPORTFROM") + "(" + mod + ", " + LuaText.quote(alias.name) + ")");
        }
    }

    private void functionDef(Node.FunctionDef f) {
        var decorators = new ArrayList<String>();
        for (var d : f.decorators) {
            out.append(mark(d));
            decorators.add(spillAlways(expr(d)));
        }
        out.append(LuaText.mark(f.line));
        var scope = f.scope;
        if (scope == null) throw new IllegalStateException("No scope");
        var doc = docstring(f.body);
        var body = doc != null ? f.body.subList(1, f.body.size()) : f.body;
        var fn = function(scope, f.args, f.name, body, null, f.line, doc, false);
        var annotations = new ArrayList<String>();
        var allArgs = new ArrayList<Node.Arg>(f.args.positional());
        if (f.args.vararg != null) allArgs.add(f.args.vararg);
        allArgs.addAll(f.args.kwonly);
        if (f.args.kwarg != null) allArgs.add(f.args.kwarg);
        for (var a : allArgs) {
            if (a.annotation != null) annotations.add(LuaText.quote(a.name) + ", " + spillAlways(expr(a.annotation)));
        }
        if (f.returns != null) annotations.add("\"return\", " + spillAlways(expr(f.returns)));
        if (!annotations.isEmpty()) fn = helper("FANNOT") + "(" + fn + ", " + String.join(", ", annotations) + ")";
        for (var i = decorators.size() - 1; i >= 0; i--) fn = decorators.get(i) + "(" + fn + ")";
        storeName(f.bindName, fn);
    }

    private String function(Scope scope, Node.Arguments args, String name, List<Stmt> body, @Nullable Expr lambdaBody, int line,
                            @Nullable String doc, boolean isLambda) {
        var positional = args.positional();
        var defaults = new ArrayList<String>();
        for (var d : args.defaults) defaults.add(spillAlways(expr(d)));
        var kwDefaults = new ArrayList<@Nullable String>();
        for (var d : args.kwDefaults) kwDefaults.add(d == null ? null : spillAlways(expr(d)));

        var meta = metadata(scope, args, name, line, doc, scope.isGenerator);
        var tag = isLambda ? "<lambda>" : name;
        addName(line, (scope.isGenerator ? "g:" : "f:") + tag);
        var metaRef = konst(meta);

        var parent = fs;
        var savedOut = out;
        var f = new Func(parent, scope);
        fs = f;
        out = new StringBuilder();
        f.isGenerator = scope.isGenerator;
        var inClass = parent.scope.kind == Scope.Kind.CLASS;
        if (scope.usesClassCell) {
            for (var p = parent; p != null; p = p.parent) {
                if (p.classCell != null) {
                    f.classCell = p.classCell;
                    break;
                }
            }
        }

        var locals = new ArrayList<String>();
        for (var n : scope.assigned) {
            if (scope.lookup(n) == Scope.NameKind.LOCAL && !scope.parameters.contains(n)) locals.add(n);
        }
        f.tableLocals = locals.size() + scope.parameters.size() > 150 || closureLocals(scope, body, lambdaBody) > 28;

        var params = new ArrayList<String>();
        for (var a : positional) params.add(localName(f, a.name));
        var firstName = positional.isEmpty() ? "" : positional.get(0).name;
        if (!positional.isEmpty() && (inClass || scope.usesClassCell)) {
            f.firstArg = f.tableLocals ? localRef(f, firstName) : params.get(0);
            if (firstName.equals("self") || firstName.equals("cls")) f.selfVar = f.firstArg;
        }

        var prologue = new StringBuilder();
        var first = params.isEmpty() ? "..." : params.get(0);
        prologue.append("if ").append(first).append(" == MQ then return ").append(metaRef).append(" end ");
        var hasKw = !args.kwonly.isEmpty() || args.kwarg != null;
        if (hasKw) prologue.append("local _kw = R.kw R.kw = nil ");
        if (!f.isGenerator) {
            f.depthVar = "_d";
            prologue.append("local _d = R[1] - 1 R[1] = _d if _d < 0 then ").append(cold("RECERR")).append("() end ");
        }
        prologue.append(STEP);
        var firstDefault = positional.size() - defaults.size();
        for (var i = 0; i < defaults.size(); i++) {
            var p = params.get(firstDefault + i);
            prologue.append("if ").append(p).append(" == nil then ").append(p).append(" = ").append(defaults.get(i)).append(" end ");
        }
        var all = String.join(", ", params) + (params.isEmpty() ? "..." : ", ...");
        if (firstDefault > 0) {
            var cond = new StringBuilder();
            for (var i = 0; i < firstDefault; i++) {
                if (i > 0) cond.append(" or ");
                cond.append(params.get(i)).append(" == nil");
            }
            prologue.append("if ").append(cond).append(" then ").append(cold("ARGERR")).append("(").append(metaRef).append(", ")
                .append(all).append(") end ");
        }
        var extraParams = new ArrayList<String>();
        if (args.vararg != null) {
            var va = localName(f, args.vararg.name);
            prologue.append("local ").append(va).append(" = ").append(cold("TUP")).append("(...) ");
            extraParams.add(args.vararg.name);
        } else {
            prologue.append("if (...) ~= nil then ").append(cold("ARGERR")).append("(").append(metaRef).append(", ").append(all)
                .append(") end ");
        }
        if (hasKw) {
            var names = new ArrayList<String>();
            for (var a : args.kwonly) {
                names.add(localName(f, a.name));
                extraParams.add(a.name);
            }
            if (args.kwarg != null) {
                names.add(localName(f, args.kwarg.name));
                extraParams.add(args.kwarg.name);
            }
            prologue.append("local ").append(String.join(", ", names)).append(" = ").append(cold("KWBIND")).append("(_kw, ")
                .append(metaRef).append(") ");
            for (var i = 0; i < args.kwonly.size(); i++) {
                var d = kwDefaults.get(i);
                if (d != null) {
                    var p = names.get(i);
                    prologue.append("if ").append(p).append(" == nil then ").append(p).append(" = ").append(d).append(" end ");
                }
            }
        }
        f.bound.addAll(scope.parameters);
        var localDecl = new StringBuilder();
        if (f.tableLocals) {
            localDecl.append("local ").append(f.table()).append(" = {} ");
            for (var a : positional) {
                localDecl.append(LuaText.index(f.table(), a.name)).append(" = ").append(localName(f, a.name)).append(' ');
            }
            for (var n : extraParams) {
                localDecl.append(LuaText.index(f.table(), n)).append(" = ").append(localName(f, n)).append(' ');
            }
        } else if (!locals.isEmpty()) {
            var luaLocals = new ArrayList<String>();
            for (var n : locals) luaLocals.add(localName(f, n));
            localDecl.append("local ").append(String.join(", ", luaLocals)).append(' ');
        }

        if (lambdaBody != null) {
            var value = expr(lambdaBody);
            if (f.isGenerator) {
                emit("do return " + value + " end");
            } else {
                emit("do local _r = " + value + " R[1] = _d + 1 return _r end");
            }
        } else {
            stmts(body);
            if (!f.isGenerator) {
                emit("R[1] = _d + 1 return None");
            }
        }
        var decl = new StringBuilder();
        var bodyCode = finishHelpers(f, out.toString(), decl);
        out = savedOut;
        fs = parent;

        var sb = new StringBuilder();
        sb.append("function(").append(String.join(", ", params)).append(params.isEmpty() ? "..." : ", ...").append(") ");
        sb.append(prologue);
        if (f.isGenerator) {
            sb.append("return ").append(cold("GEN")).append("(function() ").append(decl).append(localDecl).append(bodyCode)
                .append("end, ").append(metaRef).append(") ");
        } else {
            sb.append(decl).append(localDecl).append(bodyCode);
        }
        sb.append("end");
        if (!defaults.isEmpty() || kwDefaults.stream().anyMatch(d -> d != null)) {
            var kw = new StringBuilder();
            for (var i = 0; i < kwDefaults.size(); i++) {
                var d = kwDefaults.get(i);
                if (d != null) kw.append(LuaText.quote(args.kwonly.get(i).name)).append(", ").append(d).append(", ");
            }
            return helper("FDEF") + "(" + sb + ", {" + String.join(", ", defaults) + "}, {" + kw + "})";
        }
        return sb.toString();
    }

    private static int closureLocals(Scope scope, List<Stmt> body, @Nullable Expr lambdaBody) {
        if (lambdaBody != null) return 0;
        var names = new HashSet<String>();
        var visitor = new NodeVisitor() {
            int inClosure;

            @Override
            void visitNode(Node node) {
                if (inClosure > 0 && node instanceof Node.Name n && scope.lookup(n.id) == Scope.NameKind.LOCAL) names.add(n.id);
            }

            @Override
            void visit(Node n) {
                if (n instanceof Node.FunctionDef || n instanceof Node.ClassDef || n instanceof Node.Lambda || n instanceof Node.Comp) {
                    if (inClosure > 0 && n instanceof Node.FunctionDef fd) names.add(fd.bindName);
                    if (inClosure > 0 && n instanceof Node.ClassDef cd) names.add(cd.bindName);
                    return;
                }
                var closure = n instanceof Node.Try || n instanceof Node.With;
                if (closure) inClosure++;
                super.visit(n);
                if (closure) inClosure--;
            }
        };
        visitor.visitAll(body);
        return names.size();
    }

    private String metadata(Scope scope, Node.Arguments args, String name, int line, @Nullable String doc, boolean gen) {
        var sb = new StringBuilder("{name = ");
        sb.append(LuaText.quote(name)).append(", qualname = ").append(LuaText.quote(scope.qualname));
        sb.append(", args = {");
        var positional = args.positional();
        for (var i = 0; i < positional.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(LuaText.quote(positional.get(i).name));
        }
        sb.append("}, posonly = ").append(args.posonly.size());
        sb.append(", ndefaults = ").append(args.defaults.size());
        if (args.vararg != null) sb.append(", vararg = ").append(LuaText.quote(args.vararg.name));
        if (!args.kwonly.isEmpty()) {
            sb.append(", kwonly = {");
            for (var i = 0; i < args.kwonly.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(LuaText.quote(args.kwonly.get(i).name));
            }
            sb.append("}, kwreq = {");
            var firstReq = true;
            for (var i = 0; i < args.kwonly.size(); i++) {
                if (args.kwDefaults.get(i) != null) continue;
                if (!firstReq) sb.append(", ");
                firstReq = false;
                sb.append(LuaText.index("", args.kwonly.get(i).name).substring(LuaText.isIdentifier(args.kwonly.get(i).name) ? 1 : 0))
                    .append(" = true");
            }
            sb.append('}');
        }
        if (args.kwarg != null) sb.append(", kwarg = ").append(LuaText.quote(args.kwarg.name));
        if (gen) sb.append(", gen = true");
        if (doc != null) sb.append(", doc = ").append(LuaText.quote(doc));
        sb.append(", line = ").append(line).append('}');
        return sb.toString();
    }

    private void classDef(Node.ClassDef c) {
        var decorators = new ArrayList<String>();
        for (var d : c.decorators) {
            out.append(mark(d));
            decorators.add(spillAlways(expr(d)));
        }
        out.append(LuaText.mark(c.line));
        var bases = new ArrayList<String>();
        var anyStar = false;
        for (var b : c.bases) {
            if (b instanceof Node.Starred) anyStar = true;
        }
        String basesCode;
        if (anyStar) {
            basesCode = starList("TUPLEX", c.bases);
        } else {
            for (var b : c.bases) bases.add(expr(b));
            basesCode = "{" + String.join(", ", lastSingle(bases)) + "}";
        }
        String kwCode = "nil";
        if (!c.keywords.isEmpty()) kwCode = kwDict(c.keywords);
        var scope = c.scope;
        if (scope == null) throw new IllegalStateException("No scope");
        addName(c.line, "k:" + c.name);

        var parent = fs;
        var savedOut = out;
        var f = new Func(parent, scope);
        f.nsVar = "ns";
        fs = f;
        out = new StringBuilder();
        var doc = docstring(c.body);
        var body = c.body;
        if (doc != null) {
            emit(mark(c.body.get(0)) + helper("NSSET") + "(ns, \"__doc__\", " + LuaText.quote(doc) + ")");
            body = body.subList(1, body.size());
        }
        if (scope.needsClassCell) f.classCell = "_cls";
        stmts(body);
        var decl = new StringBuilder();
        var bodyCode = finishHelpers(f, out.toString(), decl);
        out = savedOut;
        fs = parent;
        var fn = new StringBuilder("function(ns, _) ");
        fn.append(decl);
        if (scope.needsClassCell) fn.append("local _cls ");
        fn.append(bodyCode);
        if (scope.needsClassCell) fn.append("return function(c) _cls = c end ");
        fn.append("end");
        var attrs = instanceAttributes(c);
        var attrCode = attrs.isEmpty() ? "" : ", {" + String.join(", ", attrs.stream().map(LuaText::quote).toList()) + "}";
        String cls = helper("CLASS") + "(" + fn + ", " + LuaText.quote(c.name) + ", " + LuaText.quote(scope.qualname) + ", " + basesCode
            + ", " + kwCode + ", G" + attrCode + ")";
        for (var i = decorators.size() - 1; i >= 0; i--) cls = decorators.get(i) + "(" + cls + ")";
        storeName(c.bindName, cls);
    }

    private static List<String> instanceAttributes(Node.ClassDef c) {
        var methods = new ArrayList<Node.FunctionDef>();
        for (var s : c.body) {
            if (s instanceof Node.FunctionDef fd) {
                if (fd.name.equals("__init__")) {
                    methods.add(0, fd);
                } else {
                    methods.add(fd);
                }
            }
        }
        var out = new ArrayList<String>();
        for (var m : methods) {
            var params = m.args.positional();
            if (params.isEmpty()) continue;
            collectAttributes(params.get(0).name, m.body, out, m.name.equals("__init__"));
        }
        return out;
    }

    private static void collectAttributes(String self, List<Stmt> body, List<String> out, boolean init) {
        for (var s : body) {
            if (s instanceof Node.Assign a) {
                for (var t : a.targets) collectTarget(self, t, out);
            } else if (s instanceof Node.AugAssign a) {
                collectTarget(self, a.target, out);
            } else if (s instanceof Node.AnnAssign a) {
                if (a.value != null) collectTarget(self, a.target, out);
            } else if (s instanceof Node.ExprStmt e) {
                if (init && e.value instanceof Node.Call call && call.func instanceof Node.Attribute attr && attr.attr.equals("__init__")
                    && attr.value instanceof Node.Call sup && sup.func instanceof Node.Name n && n.id.equals("super")
                    && !out.contains("*super*")) {
                    out.add("*super*");
                }
            } else if (s instanceof Node.If i) {
                collectAttributes(self, i.body, out, init);
                collectAttributes(self, i.orelse, out, init);
            } else if (s instanceof Node.For f) {
                collectAttributes(self, f.body, out, init);
                collectAttributes(self, f.orelse, out, init);
            } else if (s instanceof Node.While w) {
                collectAttributes(self, w.body, out, init);
                collectAttributes(self, w.orelse, out, init);
            } else if (s instanceof Node.With w) {
                collectAttributes(self, w.body, out, init);
            } else if (s instanceof Node.Try t) {
                collectAttributes(self, t.body, out, init);
                for (var h : t.handlers) collectAttributes(self, h.body, out, init);
                collectAttributes(self, t.orelse, out, init);
                collectAttributes(self, t.finalbody, out, init);
            } else if (s instanceof Node.Match m) {
                for (var k : m.cases) collectAttributes(self, k.body, out, init);
            }
        }
    }

    private static void collectTarget(String self, Expr target, List<String> out) {
        if (target instanceof Node.Attribute a && a.value instanceof Node.Name n && n.id.equals(self)) {
            if (!out.contains(a.attr)) out.add(a.attr);
        } else if (target instanceof Node.TupleExpr t) {
            for (var e : t.elts) collectTarget(self, e, out);
        } else if (target instanceof Node.ListExpr l) {
            for (var e : l.elts) collectTarget(self, e, out);
        } else if (target instanceof Node.Starred st) {
            collectTarget(self, st.value, out);
        }
    }

    private String mangle(String name) {
        if (!name.startsWith("__") || name.endsWith("__") || name.contains(".")) return name;
        for (var s = fs.scope; s != null; s = s.parent) {
            if (s.kind == Scope.Kind.CLASS) {
                var cls = s.name;
                var i = 0;
                while (i < cls.length() && cls.charAt(i) == '_') i++;
                if (i == cls.length()) return name;
                return "_" + cls.substring(i) + name;
            }
        }
        return name;
    }

    private void matchStmt(Node.Match m) {
        var subject = spillAlways(expr(m.subject));
        var end = newLabel("mend");
        var irrefutableSeen = false;
        for (var i = 0; i < m.cases.size(); i++) {
            var c = m.cases.get(i);
            var next = newLabel("mnext");
            out.append(mark(c));
            emit("do");
            var captures = new LinkedHashMap<String, String>();
            pattern(c.pattern, subject, next, captures);
            for (var entry : captures.entrySet()) storeName(entry.getKey(), entry.getValue());
            if (c.guard != null) {
                var saved = out;
                var savedTemps = fs.temps;
                out = new StringBuilder();
                var g = test(c.guard);
                var pre = out;
                out = saved;
                fs.temps = savedTemps;
                emit("do " + pre + "if not (" + g + ") then goto " + next + " end end");
            }
            stmts(c.body);
            emit("goto " + end);
            emit("end");
            emit("::" + next + "::");
            if (c.guard == null && isIrrefutable(c.pattern) && i < m.cases.size() - 1) {
                irrefutableSeen = true;
                var what = c.pattern instanceof Node.MatchAs as && as.name != null ? "name capture '" + as.name + "'" : "wildcard";
                throw PySyntaxError.at(what + " makes remaining patterns unreachable", c.pattern);
            }
        }
        emit("::" + end + "::");
        if (irrefutableSeen) return;
    }

    private static boolean isIrrefutable(Node.Pattern p) {
        if (p instanceof Node.MatchAs as) return as.pattern == null || isIrrefutable(as.pattern);
        if (p instanceof Node.MatchOr or) {
            for (var q : or.patterns) {
                if (isIrrefutable(q)) return true;
            }
        }
        return false;
    }

    private void pattern(Node.Pattern p, String value, String fail, Map<String, String> captures) {
        if (p instanceof Node.MatchAs as) {
            if (as.pattern != null) pattern(as.pattern, value, fail, captures);
            if (as.name != null) capture(as.name, value, captures, p);
        } else if (p instanceof Node.MatchValue v) {
            emit("if not " + helper("BEQ") + "(" + value + ", " + expr(v.value) + ") then goto " + fail + " end");
        } else if (p instanceof Node.MatchSingleton s) {
            emit("if " + value + " ~= " + expr(s.value) + " then goto " + fail + " end");
        } else if (p instanceof Node.MatchSequence seq) {
            var star = -1;
            for (var i = 0; i < seq.patterns.size(); i++) {
                if (seq.patterns.get(i) instanceof Node.MatchStar) star = i;
            }
            var n = seq.patterns.size();
            var len = temp();
            emit("local " + len + " = " + helper("MSEQ") + "(" + value + ")");
            if (star < 0) {
                emit("if " + len + " ~= " + n + " then goto " + fail + " end");
            } else {
                emit("if not " + len + " or " + len + " < " + (n - 1) + " then goto " + fail + " end");
            }
            for (var i = 0; i < n; i++) {
                var sub = seq.patterns.get(i);
                if (sub instanceof Node.MatchStar ms) {
                    if (ms.name != null) {
                        var t = temp();
                        emit("local " + t + " = " + helper("MSTAR") + "(" + value + ", " + i + ", " + (n - i - 1) + ")");
                        capture(ms.name, t, captures, sub);
                    }
                    continue;
                }
                if (sub instanceof Node.MatchAs as && as.pattern == null && as.name == null) continue;
                var item = temp();
                var index = star >= 0 && i > star ? len + " - " + (n - i) : Integer.toString(i);
                emit("local " + item + " = " + helper("GI") + "(" + value + ", " + index + ")");
                pattern(sub, item, fail, captures);
            }
        } else if (p instanceof Node.MatchMapping map) {
            emit("if not " + helper("MMAP") + "(" + value + ") then goto " + fail + " end");
            var keys = new ArrayList<String>();
            for (var i = 0; i < map.keys.size(); i++) {
                var key = spillAlways(expr(map.keys.get(i)));
                keys.add(key);
                var item = temp();
                emit("local " + item + " = " + helper("MGET") + "(" + value + ", " + key + ")");
                emit("if " + item + " == nil then goto " + fail + " end");
                pattern(map.patterns.get(i), item, fail, captures);
            }
            if (map.rest != null) {
                var t = temp();
                emit("local " + t + " = " + helper("MREST") + "(" + value + ", {" + String.join(", ", keys) + "})");
                capture(map.rest, t, captures, p);
            }
        } else if (p instanceof Node.MatchClass cls) {
            var c = spillAlways(expr(cls.cls));
            emit("if not " + helper("MCLS") + "(" + value + ", " + c + ", " + cls.patterns.size() + ") then goto " + fail + " end");
            for (var i = 0; i < cls.patterns.size(); i++) {
                var item = temp();
                emit("local " + item + " = " + helper("MATTR") + "(" + value + ", " + c + ", " + i + ")");
                emit("if " + item + " == nil then goto " + fail + " end");
                pattern(cls.patterns.get(i), item, fail, captures);
            }
            for (var i = 0; i < cls.kwdAttrs.size(); i++) {
                var item = temp();
                emit("local " + item + " = " + helper("MATTR") + "(" + value + ", " + c + ", " + LuaText.quote(cls.kwdAttrs.get(i)) + ")");
                emit("if " + item + " == nil then goto " + fail + " end");
                pattern(cls.kwdPatterns.get(i), item, fail, captures);
            }
        } else if (p instanceof Node.MatchOr or) {
            var ok = newLabel("mok");
            var names = new LinkedHashSet<String>();
            collectCaptures(or.patterns.get(0), names);
            for (var i = 1; i < or.patterns.size(); i++) {
                var other = new LinkedHashSet<String>();
                collectCaptures(or.patterns.get(i), other);
                if (!other.equals(names)) throw PySyntaxError.at("alternative patterns bind different names", or.patterns.get(i));
            }
            var slots = new LinkedHashMap<String, String>();
            for (var name : names) {
                var t = temp();
                slots.put(name, t);
            }
            if (!slots.isEmpty()) emit("local " + String.join(", ", slots.values()));
            for (var i = 0; i < or.patterns.size(); i++) {
                var next = newLabel("malt");
                emit("do");
                var inner = new LinkedHashMap<String, String>();
                pattern(or.patterns.get(i), value, next, inner);
                for (var entry : inner.entrySet()) emit(slots.get(entry.getKey()) + " = " + entry.getValue());
                emit("goto " + ok);
                emit("end");
                emit("::" + next + "::");
            }
            emit("goto " + fail);
            emit("::" + ok + "::");
            for (var entry : slots.entrySet()) captures.put(entry.getKey(), entry.getValue());
        } else if (p instanceof Node.MatchStar) {
            throw PySyntaxError.at("can't use starred name here", p);
        }
    }

    private void capture(String name, String value, Map<String, String> captures, Node at) {
        if (captures.containsKey(name)) throw PySyntaxError.at("multiple assignments to name '" + name + "' in pattern", at);
        var t = temp();
        emit("local " + t + " = " + value);
        captures.put(name, t);
    }

    private static void collectCaptures(Node.Pattern p, Set<String> names) {
        if (p instanceof Node.MatchAs as) {
            if (as.pattern != null) collectCaptures(as.pattern, names);
            if (as.name != null) names.add(as.name);
        } else if (p instanceof Node.MatchSequence s) {
            for (var q : s.patterns) collectCaptures(q, names);
        } else if (p instanceof Node.MatchMapping m) {
            for (var q : m.patterns) collectCaptures(q, names);
            if (m.rest != null) names.add(m.rest);
        } else if (p instanceof Node.MatchClass c) {
            for (var q : c.patterns) collectCaptures(q, names);
            for (var q : c.kwdPatterns) collectCaptures(q, names);
        } else if (p instanceof Node.MatchStar s) {
            if (s.name != null) names.add(s.name);
        } else if (p instanceof Node.MatchOr o) {
            collectCaptures(o.patterns.get(0), names);
        }
    }

    private static boolean needsHoist(@Nullable Expr e) {
        if (e == null) return false;
        var found = new boolean[1];
        new NodeVisitor() {
            @Override
            void visitNode(Node node) {
                if (node instanceof Node.BoolOp || node instanceof Node.IfExp || node instanceof Node.NamedExpr) found[0] = true;
                if (node instanceof Node.Compare c && c.ops.size() > 1) found[0] = true;
            }

            @Override
            void visit(Node n) {
                if (found[0] || n instanceof Node.Lambda || n instanceof Node.Comp) return;
                super.visit(n);
            }
        }.visit(e);
        return found[0];
    }

    private static boolean isSimple(Expr e) {
        return e instanceof Node.Name || e instanceof Node.IntLit || e instanceof Node.StrLit || e instanceof Node.FloatLit
            || e instanceof Node.NoneLit || e instanceof Node.BoolLit;
    }

    private static boolean isSimpleIndex(Expr e) {
        return isSimple(e) || e instanceof Node.UnaryOp u && u.operand instanceof Node.IntLit;
    }

    private static boolean isPure(String code) {
        var c = LuaText.stripMarks(code);
        if (c.equals("None") || c.equals("true") || c.equals("false") || c.equals("nil")) return true;
        if (c.matches("-?[0-9][0-9.eE+-]*") || c.matches("K\\[[0-9]+\\]")) return true;
        if (c.startsWith("\"") && c.endsWith("\"") && c.indexOf('"', 1) == c.length() - 1) return true;
        return c.matches("_t[0-9]+");
    }

    private String spill(String code) {
        if (isPure(code)) return code;
        return spillAlways(code);
    }

    private String spillAlways(String code) {
        if (LuaText.stripMarks(code).matches("_t[0-9]+")) return code;
        var t = temp();
        emit("local " + t + " = " + code);
        return t;
    }

    private List<String> exprList(List<? extends Expr> exprs) {
        var last = -1;
        for (var i = 0; i < exprs.size(); i++) {
            if (needsHoist(exprs.get(i))) last = i;
        }
        var result = new ArrayList<String>(exprs.size());
        for (var i = 0; i < exprs.size(); i++) {
            var code = expr(exprs.get(i));
            if (i < last) code = spill(code);
            result.add(code);
        }
        return result;
    }

    private static List<String> lastSingle(List<String> codes) {
        if (codes.isEmpty()) return codes;
        var lastCode = codes.get(codes.size() - 1);
        var stripped = LuaText.stripMarks(lastCode).trim();
        if (stripped.endsWith(")") || stripped.endsWith("...")) {
            var copy = new ArrayList<>(codes);
            copy.set(copy.size() - 1, "(" + lastCode + ")");
            return copy;
        }
        return codes;
    }

    private static final int MAX_CALL_VALUES = 100;

    private String argList(List<String> codes) {
        var single = lastSingle(codes);
        if (single.size() <= MAX_CALL_VALUES) return String.join(", ", single);
        return helper("LUNPACK") + "({" + String.join(", ", single) + "}, 1, " + single.size() + ")";
    }

    private String expr(Expr e) {
        Languages.checkCancelled();
        var code = exprInner(e);
        return mark(e) + code;
    }

    private String exprInner(Expr e) {
        if (e instanceof Node.Name n) return loadName(n);
        if (e instanceof Node.IntLit i) return intLit(new BigInteger(i.value));
        if (e instanceof Node.FloatLit f) return floatLit(f.value);
        if (e instanceof Node.StrLit s) return LuaText.quote(s.value);
        if (e instanceof Node.BoolLit b) return b.value ? "true" : "false";
        if (e instanceof Node.NoneLit) return "None";
        if (e instanceof Node.EllipsisLit) return helper("Ellipsis");
        if (e instanceof Node.BytesLit b) return konst(helper("BYTES") + "(" + LuaText.quote(b.value) + ")");
        if (e instanceof Node.ImagLit im) return konst(helper("COMPLEX") + "(0, " + luaDouble(im.value) + ")");
        if (e instanceof Node.JoinedStr j) return joinedStr(j);
        if (e instanceof Node.BinOp b) return binOp(b);
        if (e instanceof Node.UnaryOp u) return unaryOp(u);
        if (e instanceof Node.BoolOp b) return boolOp(b);
        if (e instanceof Node.Compare c) return compare(c);
        if (e instanceof Node.IfExp i) return ifExp(i);
        if (e instanceof Node.Lambda l) return lambda(l);
        if (e instanceof Node.NamedExpr ne) return namedExpr(ne);
        if (e instanceof Node.Call c) return call(c);
        if (e instanceof Node.Attribute a) return attribute(a);
        if (e instanceof Node.Subscript s) return subscript(s);
        if (e instanceof Node.Slice s) {
            return helper("SLICE") + "(" + optExpr(s.lower) + ", " + optExpr(s.upper) + ", " + optExpr(s.step) + ")";
        }
        if (e instanceof Node.ListExpr l) return listExpr(l);
        if (e instanceof Node.TupleExpr t) return tupleExpr(t);
        if (e instanceof Node.SetExpr s) return setExpr(s);
        if (e instanceof Node.DictExpr d) return dictExpr(d);
        if (e instanceof Node.Comp c) return comprehension(c);
        if (e instanceof Node.Yield y) return helper("YIELD") + "(" + (y.value == null ? "None" : expr(y.value)) + ")";
        if (e instanceof Node.YieldFrom y) return helper("YIELDFROM") + "(" + expr(y.value) + ")";
        if (e instanceof Node.Starred) throw PySyntaxError.at("can't use starred expression here", e);
        throw PySyntaxError.at("unsupported expression", e);
    }

    private String intLit(BigInteger v) {
        if (v.compareTo(MAX_SMALL) <= 0 && v.compareTo(MIN_SMALL) >= 0) {
            var s = v.toString();
            return v.signum() < 0 ? "(" + s + ")" : s;
        }
        return konst(helper("BIG") + "(" + LuaText.quote(v.toString()) + ")");
    }

    private String floatLit(double v) {
        if (Double.isInfinite(v)) return v > 0 ? helper("INF") : "(-" + helper("INF") + ")";
        if (v == Math.rint(v)) {
            if (v == 0 && 1 / v < 0) return helper("NZ");
            return konst(helper("FLT") + "(" + luaDouble(v) + ")");
        }
        var s = luaDouble(v);
        return v < 0 ? "(" + s + ")" : s;
    }

    private static String luaDouble(double v) {
        if (Double.isInfinite(v)) return v > 0 ? "1/0" : "-1/0";
        if (Double.isNaN(v)) return "0/0";
        if (v == Math.rint(v) && Math.abs(v) < 1e15) return Long.toString((long) v);
        return Double.toString(v);
    }

    private String joinedStr(Node.JoinedStr j) {
        if (j.values.isEmpty()) return "\"\"";
        var parts = new ArrayList<String>();
        var last = -1;
        for (var i = 0; i < j.values.size(); i++) {
            if (needsHoist(j.values.get(i))) last = i;
        }
        for (var i = 0; i < j.values.size(); i++) {
            var part = j.values.get(i);
            String code;
            if (part instanceof Node.StrLit s) {
                code = LuaText.quote(s.value);
            } else if (part instanceof Node.FormattedValue fv) {
                code = formattedValue(fv);
                if (i < last) code = spill(code);
            } else {
                code = helper("STR") + "(" + expr(part) + ")";
            }
            parts.add(code);
        }
        if (parts.size() == 1) {
            return j.values.get(0) instanceof Node.StrLit ? parts.get(0) : parts.get(0);
        }
        if (parts.size() > MAX_CONCAT) return helper("FSJOIN") + "({" + String.join(", ", parts) + "})";
        return "(" + String.join(" .. ", parts) + ")";
    }

    private static final int MAX_CONCAT = 40;

    private String formattedValue(Node.FormattedValue fv) {
        var value = expr(fv.value);
        if (fv.conversion == 'r') value = helper("REPR") + "(" + value + ")";
        if (fv.conversion == 's') value = helper("STR") + "(" + value + ")";
        if (fv.conversion == 'a') value = helper("ASCII") + "(" + value + ")";
        var spec = fv.formatSpec == null ? "\"\"" : joinedStr(fv.formatSpec);
        return helper("FMT") + "(" + value + ", " + spec + ")";
    }

    private static final Map<String, String> BIN_HELPERS = Map.ofEntries(
        Map.entry("+", "ADD"), Map.entry("-", "SUB"), Map.entry("*", "MUL"), Map.entry("/", "DIV"),
        Map.entry("//", "FDIV"), Map.entry("%", "MOD"), Map.entry("**", "POW"), Map.entry("@", "MATMUL"),
        Map.entry("<<", "SHL"), Map.entry(">>", "SHR"), Map.entry("&", "BAND"), Map.entry("|", "BOR"),
        Map.entry("^", "BXOR")
    );

    private String binOp(Node.BinOp b) {
        var folded = fold(b);
        if (folded != null) return intLit(folded);
        var operands = exprList(List.of(b.left, b.right));
        return helper(Objects.requireNonNull(BIN_HELPERS.get(b.op))) + "(" + operands.get(0) + ", " + operands.get(1) + ")";
    }

    private static @Nullable BigInteger fold(Expr e) {
        if (e instanceof Node.IntLit i) return new BigInteger(i.value);
        if (e instanceof Node.UnaryOp u) {
            var v = fold(u.operand);
            if (v == null) return null;
            return switch (u.op) {
                case "-" -> v.negate();
                case "+" -> v;
                case "~" -> v.not();
                default -> null;
            };
        }
        if (e instanceof Node.BinOp b) {
            var l = fold(b.left);
            if (l == null) return null;
            var r = fold(b.right);
            if (r == null) return null;
            BigInteger result;
            switch (b.op) {
                case "+" -> result = l.add(r);
                case "-" -> result = l.subtract(r);
                case "*" -> result = l.multiply(r);
                case "//" -> {
                    if (r.signum() == 0) return null;
                    var qr = l.divideAndRemainder(r);
                    result = qr[1].signum() != 0 && qr[1].signum() != r.signum() ? qr[0].subtract(BigInteger.ONE) : qr[0];
                }
                case "%" -> {
                    if (r.signum() == 0) return null;
                    var m = l.mod(r.abs());
                    result = r.signum() < 0 && m.signum() != 0 ? m.add(r) : m;
                }
                case "**" -> {
                    if (r.signum() < 0 || r.compareTo(BigInteger.valueOf(64)) > 0) return null;
                    result = l.pow(r.intValue());
                }
                case "<<" -> {
                    if (r.signum() < 0 || r.compareTo(BigInteger.valueOf(64)) > 0) return null;
                    result = l.shiftLeft(r.intValue());
                }
                case ">>" -> {
                    if (r.signum() < 0 || r.compareTo(BigInteger.valueOf(64)) > 0) return null;
                    result = l.shiftRight(r.intValue());
                }
                case "&" -> result = l.and(r);
                case "|" -> result = l.or(r);
                case "^" -> result = l.xor(r);
                default -> {
                    return null;
                }
            }
            if (result.compareTo(MAX_SMALL) > 0 || result.compareTo(MIN_SMALL) < 0) return null;
            return result;
        }
        return null;
    }

    private String unaryOp(Node.UnaryOp u) {
        if (u.op.equals("not")) return "not " + test(u.operand);
        var folded = fold(u);
        if (folded != null) return intLit(folded);
        if (u.op.equals("-") && u.operand instanceof Node.FloatLit f) return floatLit(-f.value);
        var operand = expr(u.operand);
        return switch (u.op) {
            case "-" -> helper("NEG") + "(" + operand + ")";
            case "+" -> helper("POS") + "(" + operand + ")";
            default -> helper("INV") + "(" + operand + ")";
        };
    }

    private String boolOp(Node.BoolOp b) {
        var t = temp();
        emit("local " + t + " = " + expr(b.values.get(0)));
        var closing = new StringBuilder();
        for (var i = 1; i < b.values.size(); i++) {
            emit("if " + (b.isAnd ? "" : "not ") + helper("T") + "(" + t + ") then");
            var value = expr(b.values.get(i));
            emit(t + " = " + value);
            closing.append("end ");
        }
        out.append(closing);
        return t;
    }

    private String compare(Node.Compare c) {
        if (c.ops.size() == 1) {
            var operands = exprList(List.of(c.left, c.comparators.get(0)));
            return compareOp(c.ops.get(0), operands.get(0), operands.get(1), false);
        }
        var t = temp();
        var left = spill(expr(c.left));
        var right = spill(expr(c.comparators.get(0)));
        emit("local " + t + " = " + compareOp(c.ops.get(0), left, right, false));
        var closing = new StringBuilder();
        for (var i = 1; i < c.ops.size(); i++) {
            emit("if " + helper("T") + "(" + t + ") then");
            left = right;
            right = spill(expr(c.comparators.get(i)));
            emit(t + " = " + compareOp(c.ops.get(i), left, right, false));
            closing.append("end ");
        }
        out.append(closing);
        return t;
    }

    private String compareOp(String op, String left, String right, boolean asTest) {
        return switch (op) {
            case "==" -> helper(asTest ? "BEQ" : "EQ") + "(" + left + ", " + right + ")";
            case "!=" -> helper(asTest ? "BNE" : "NE") + "(" + left + ", " + right + ")";
            case "<" -> helper(asTest ? "BLT" : "LT") + "(" + left + ", " + right + ")";
            case "<=" -> helper(asTest ? "BLE" : "LE") + "(" + left + ", " + right + ")";
            case ">" -> helper(asTest ? "BGT" : "GT") + "(" + left + ", " + right + ")";
            case ">=" -> helper(asTest ? "BGE" : "GE") + "(" + left + ", " + right + ")";
            case "is" -> "(" + left + " == " + right + ")";
            case "is not" -> "(" + left + " ~= " + right + ")";
            case "in" -> helper("IN") + "(" + right + ", " + left + ")";
            default -> "not " + helper("IN") + "(" + right + ", " + left + ")";
        };
    }

    private String test(Expr e) {
        return mark(e) + testInner(e);
    }

    private String testInner(Expr e) {
        if (e instanceof Node.BoolLit b) return b.value ? "true" : "false";
        if (e instanceof Node.UnaryOp u && u.op.equals("not")) return "not " + test(u.operand);
        if (e instanceof Node.Compare c && c.ops.size() == 1) {
            var operands = exprList(List.of(c.left, c.comparators.get(0)));
            return compareOp(c.ops.get(0), operands.get(0), operands.get(1), true);
        }
        if (e instanceof Node.Compare c && !needsHoistComparators(c)) {
            var left = spill(expr(c.left));
            var parts = new ArrayList<String>();
            for (var i = 0; i < c.ops.size(); i++) {
                var right = i < c.ops.size() - 1 ? spill(expr(c.comparators.get(i))) : expr(c.comparators.get(i));
                parts.add(compareOp(c.ops.get(i), left, right, true));
                left = right;
            }
            if (parts.size() > 2) {
                return "(" + String.join(" and ", parts) + ")";
            }
            return "(" + String.join(" and ", parts) + ")";
        }
        if (e instanceof Node.BoolOp b) {
            var anyHoist = false;
            for (var v : b.values) {
                if (needsHoist(v)) anyHoist = true;
            }
            if (!anyHoist) {
                var parts = new ArrayList<String>();
                for (var v : b.values) parts.add(test(v));
                return "(" + String.join(b.isAnd ? " and " : " or ", parts) + ")";
            }
            var t = temp();
            emit("local " + t + " = " + test(b.values.get(0)));
            var closing = new StringBuilder();
            for (var i = 1; i < b.values.size(); i++) {
                emit("if " + (b.isAnd ? "" : "not ") + t + " then");
                var value = test(b.values.get(i));
                emit(t + " = " + value);
                closing.append("end ");
            }
            out.append(closing);
            return t;
        }
        if (e instanceof Node.Call call && call.func instanceof Node.Name fn && call.keywords.isEmpty() && call.args.size() == 2
            && noStar(call.args) && (isBuiltin(fn, "isinstance") || isBuiltin(fn, "hasattr") || isBuiltin(fn, "callable"))) {
            return expr(e);
        }
        return helper("T") + "(" + expr(e) + ")";
    }

    private static boolean needsHoistComparators(Node.Compare c) {
        if (needsHoist(c.left)) return true;
        for (var e : c.comparators) {
            if (needsHoist(e)) return true;
        }
        for (var i = 0; i < c.comparators.size() - 1; i++) {
            if (!isSimple(c.comparators.get(i))) return true;
        }
        return false;
    }

    private String ifExp(Node.IfExp i) {
        var test = test(i.test);
        if (!needsHoist(i.body) && !needsHoist(i.orelse) && neverFalse(i.body)) {
            return "(" + test + " and " + expr(i.body) + " or " + expr(i.orelse) + ")";
        }
        var t = temp();
        emit("local " + t);
        emit("if " + test + " then");
        emit(t + " = " + expr(i.body));
        emit("else");
        emit(t + " = " + expr(i.orelse));
        emit("end");
        return t;
    }

    private static boolean neverFalse(Expr e) {
        return e instanceof Node.IntLit || e instanceof Node.FloatLit || e instanceof Node.StrLit || e instanceof Node.NoneLit
            || e instanceof Node.BoolLit b && b.value || e instanceof Node.ListExpr || e instanceof Node.DictExpr
            || e instanceof Node.TupleExpr || e instanceof Node.JoinedStr
            || e instanceof Node.BinOp bin && bin.left instanceof Node.StrLit;
    }

    private String lambda(Node.Lambda l) {
        var scope = l.scope;
        if (scope == null) throw new IllegalStateException("No scope");
        return function(scope, l.args, "<lambda>", List.of(), l.body, l.line, null, true);
    }

    private String namedExpr(Node.NamedExpr ne) {
        var value = spillAlways(expr(ne.value));
        storeName(ne.target.id, value);
        return value;
    }

    private String attribute(Node.Attribute a) {
        var name = mangle(a.attr);
        var obj = expr(a.value);
        if (isSelf(a.value) && LuaText.isIdentifier(name)) {
            return "(" + obj + "." + name + " or " + helper("GA") + "(" + obj + ", " + LuaText.quote(name) + "))";
        }
        return helper("GA") + "(" + obj + ", " + LuaText.quote(name) + ")";
    }

    private String subscript(Node.Subscript s) {
        if (s.slice instanceof Node.Slice slice) {
            var parts = new ArrayList<Expr>();
            parts.add(s.value);
            if (slice.lower != null) parts.add(slice.lower);
            if (slice.upper != null) parts.add(slice.upper);
            if (slice.step != null) parts.add(slice.step);
            var codes = exprList(parts);
            var k = 1;
            var lo = slice.lower != null ? codes.get(k++) : "nil";
            var hi = slice.upper != null ? codes.get(k++) : "nil";
            var step = slice.step != null ? codes.get(k) : "nil";
            return helper("GS") + "(" + codes.get(0) + ", " + lo + ", " + hi + ", " + step + ")";
        }
        var codes = exprList(List.of(s.value, s.slice));
        return helper("GI") + "(" + codes.get(0) + ", " + codes.get(1) + ")";
    }

    private String listExpr(Node.ListExpr l) {
        if (!noStar(l.elts)) return starList("LISTX", l.elts);
        var codes = lastSingle(exprList(l.elts));
        return helper("SMT") + "({" + String.join(", ", codes) + "}, " + helper("LISTC") + ")";
    }

    private String tupleExpr(Node.TupleExpr t) {
        if (t.elts.isEmpty()) return helper("ETUP");
        if (!noStar(t.elts)) return starList("TUPLEX", t.elts);
        var codes = lastSingle(exprList(t.elts));
        return helper("SMT") + "({" + String.join(", ", codes) + "}, " + helper("TUPC") + ")";
    }

    private String starList(String builder, List<Expr> elts) {
        var flags = new StringBuilder();
        var values = new ArrayList<Expr>();
        for (var e : elts) {
            if (e instanceof Node.Starred s) {
                flags.append('*');
                values.add(s.value);
            } else {
                flags.append('.');
                values.add(e);
            }
        }
        var codes = exprList(values);
        return helper(builder) + "(" + LuaText.quote(flags.toString()) + (codes.isEmpty() ? "" : ", " + argList(codes)) + ")";
    }

    private String setExpr(Node.SetExpr s) {
        if (!noStar(s.elts)) return starList("SETX", s.elts);
        if (s.elts.size() > 2 && allConstant(s.elts)) {
            var codes = exprList(s.elts);
            return helper("SETC") + "(" + konst("{" + String.join(", ", codes) + "}") + ")";
        }
        return helper("SETN") + "(" + argList(exprList(s.elts)) + ")";
    }

    private static boolean allConstant(List<Expr> elts) {
        for (var e : elts) {
            if (!isConstant(e)) return false;
        }
        return true;
    }

    private static boolean isConstant(Expr e) {
        if (e instanceof Node.IntLit || e instanceof Node.FloatLit || e instanceof Node.StrLit || e instanceof Node.BytesLit
            || e instanceof Node.NoneLit || e instanceof Node.BoolLit || e instanceof Node.EllipsisLit || e instanceof Node.ImagLit) {
            return true;
        }
        if (e instanceof Node.UnaryOp u && !u.op.equals("not")) return isConstant(u.operand) && fold(e) != null
            || u.op.equals("-") && u.operand instanceof Node.FloatLit;
        if (e instanceof Node.BinOp) return fold(e) != null;
        if (e instanceof Node.TupleExpr t) return allConstant(t.elts);
        return false;
    }

    private String dictExpr(Node.DictExpr d) {
        var anyStar = false;
        for (var k : d.keys) {
            if (k == null) anyStar = true;
        }
        var all = new ArrayList<Expr>();
        var flags = new StringBuilder();
        for (var i = 0; i < d.keys.size(); i++) {
            var k = d.keys.get(i);
            if (k == null) {
                flags.append('*');
                all.add(d.values.get(i));
            } else {
                flags.append('.');
                all.add(k);
                all.add(d.values.get(i));
            }
        }
        var codes = exprList(all);
        if (anyStar) {
            return helper("DICTX") + "(" + LuaText.quote(flags.toString()) + (codes.isEmpty() ? "" : ", " + argList(codes)) + ")";
        }
        return helper("DICTKV") + "(" + argList(codes) + ")";
    }

    private String localsDict() {
        var order = new LinkedHashSet<String>();
        var node = fs.scope.node;
        var args = node instanceof Node.FunctionDef fd ? fd.args : node instanceof Node.Lambda l ? l.args : null;
        if (args != null) {
            for (var a : args.positional()) order.add(a.name);
            for (var a : args.kwonly) order.add(a.name);
            if (args.vararg != null) order.add(args.vararg.name);
            if (args.kwarg != null) order.add(args.kwarg.name);
        }
        order.addAll(fs.scope.parameters);
        order.addAll(fs.scope.assigned);
        order.addAll(fs.scope.used);
        var cells = new TreeSet<String>();
        collectCells(fs.scope, fs.scope, cells);
        var frees = new TreeSet<String>();
        var names = new ArrayList<String>();
        var values = new ArrayList<String>();
        for (var name : order) {
            var param = fs.scope.parameters.contains(name);
            var kind = param ? Scope.NameKind.LOCAL : fs.scope.lookup(name);
            if (kind == Scope.NameKind.LOCAL && (param || !cells.contains(name))) {
                names.add(LuaText.quote(name));
                values.add(localRef(fs, name));
            } else if (kind == Scope.NameKind.FREE) {
                frees.add(name);
            }
        }
        for (var name : cells) {
            if (fs.scope.parameters.contains(name) || fs.scope.lookup(name) != Scope.NameKind.LOCAL) continue;
            names.add(LuaText.quote(name));
            values.add(localRef(fs, name));
        }
        for (var name : frees) {
            names.add(LuaText.quote(name));
            values.add(freeRef(name));
        }
        var sb = new StringBuilder(helper("LOCALS")).append("({").append(String.join(", ", names)).append("}");
        for (var v : values) sb.append(", ").append(v);
        return sb.append(")").toString();
    }

    private static void collectCells(Scope scope, Scope target, Set<String> cells) {
        for (var child : scope.children) {
            for (var entry : child.resolved.entrySet()) {
                if (entry.getValue() == Scope.NameKind.FREE && child.owner(entry.getKey()) == target) cells.add(entry.getKey());
            }
            collectCells(child, target, cells);
        }
    }

    private String call(Node.Call c) {
        var func = c.func;
        var hasStar = !noStar(c.args);
        var hasDoubleStar = false;
        for (var k : c.keywords) {
            if (k.arg == null) hasDoubleStar = true;
        }
        if (func instanceof Node.Name n && n.id.equals("super") && c.args.isEmpty() && c.keywords.isEmpty()
            && fs.scope.lookup("super") == Scope.NameKind.GLOBAL && !globalBindings.contains("super")) {
            var cell = fs.classCell;
            if (cell == null || fs.firstArg == null) {
                return helper("SUPER") + "(nil, nil)";
            }
            return helper("SUPER") + "(" + cell + ", " + fs.firstArg + ")";
        }
        if (func instanceof Node.Name n && c.args.isEmpty() && c.keywords.isEmpty()
            && (isBuiltin(n, "locals") || isBuiltin(n, "vars"))) {
            if (fs.scope.kind == Scope.Kind.MODULE) return helper("GLOBALS") + "(G)";
            if (fs.scope.kind == Scope.Kind.FUNCTION) return localsDict();
        }
        if (func instanceof Node.Name n && c.args.isEmpty() && c.keywords.isEmpty() && isBuiltin(n, "dir")
            && fs.scope.kind == Scope.Kind.FUNCTION) {
            return helper("DIRLOCALS") + "(" + localsDict() + ")";
        }
        if (func instanceof Node.Attribute attr && !hasStar && !hasDoubleStar) {
            var name = mangle(attr.attr);
            var parts = new ArrayList<Expr>();
            parts.add(attr.value);
            parts.addAll(c.args);
            for (var k : c.keywords) parts.add(k.value);
            var codes = exprList(parts);
            var obj = codes.get(0);
            var args = codes.subList(1, 1 + c.args.size());
            var kwValues = codes.subList(1 + c.args.size(), codes.size());
            if (c.keywords.isEmpty()) {
                var n = args.size();
                var list = new ArrayList<String>();
                list.add(obj);
                list.add(LuaText.quote(name));
                list.addAll(args);
                if (n <= 3) return helper("CM" + n) + "(" + String.join(", ", lastSingle(list)) + ")";
                return helper("CMN") + "(" + argList(list) + ")";
            }
            var list = new ArrayList<String>();
            list.add(obj);
            list.add(LuaText.quote(name));
            list.add(kwNames(c.keywords));
            list.addAll(args);
            list.addAll(kwValues);
            return helper("CMKW") + "(" + argList(list) + ")";
        }
        if (func instanceof Node.Attribute attr) {
            var name = mangle(attr.attr);
            var obj = spill(expr(attr.value));
            var args = starList("LISTX", c.args);
            var kw = c.keywords.isEmpty() ? "nil" : kwDict(c.keywords);
            return helper("CMX") + "(" + obj + ", " + LuaText.quote(name) + ", " + args + ", " + kw + ")";
        }
        if (hasStar || hasDoubleStar) {
            var f = spill(expr(func));
            var args = starList("LISTX", c.args);
            var kw = c.keywords.isEmpty() ? "nil" : kwDict(c.keywords);
            return helper("CALLX") + "(" + f + ", " + args + ", " + kw + ")";
        }
        var parts = new ArrayList<Expr>();
        parts.add(func);
        parts.addAll(c.args);
        for (var k : c.keywords) parts.add(k.value);
        var codes = exprList(parts);
        var f = codes.get(0);
        var args = new ArrayList<>(codes.subList(1, 1 + c.args.size()));
        var kwValues = codes.subList(1 + c.args.size(), codes.size());
        if (c.keywords.isEmpty()) {
            var stripped = LuaText.stripMarks(f);
            if (!LuaText.isIdentifier(stripped) && !stripped.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*|\\[\"[^\"]*\"\\])+")) {
                f = "(" + f + ")";
            }
            return f + "(" + argList(args) + ")";
        }
        var list = new ArrayList<String>();
        list.add(f);
        list.add(kwNames(c.keywords));
        list.addAll(args);
        list.addAll(kwValues);
        return helper("CALLKW") + "(" + argList(list) + ")";
    }

    private String kwNames(List<Node.Keyword> keywords) {
        var sb = new StringBuilder("{");
        for (var i = 0; i < keywords.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(LuaText.quote(Objects.requireNonNull(keywords.get(i).arg)));
        }
        sb.append('}');
        return konst(sb.toString());
    }

    private String kwDict(List<Node.Keyword> keywords) {
        var flags = new StringBuilder();
        var values = new ArrayList<String>();
        var exprs = new ArrayList<Expr>();
        for (var k : keywords) exprs.add(k.value);
        var codes = exprList(exprs);
        for (var i = 0; i < keywords.size(); i++) {
            var k = keywords.get(i);
            if (k.arg == null) {
                flags.append('*');
                values.add(codes.get(i));
            } else {
                flags.append('.');
                values.add(LuaText.quote(k.arg));
                values.add(codes.get(i));
            }
        }
        return helper("DICTX") + "(" + LuaText.quote(flags.toString()) + ", " + argList(values) + ", true)";
    }

    private String comprehension(Node.Comp c) {
        var scope = c.scope;
        if (scope == null) throw new IllegalStateException("No scope");
        var first = c.generators.get(0);
        var firstIter = expr(first.iter);
        var tag = switch (c.kind) {
            case "list" -> "<listcomp>";
            case "set" -> "<setcomp>";
            case "dict" -> "<dictcomp>";
            default -> "<genexpr>";
        };
        addName(c.line, (c.kind.equals("gen") ? "g:" : "c:") + tag);

        var parent = fs;
        var savedOut = out;
        var f = new Func(parent, scope);
        f.isGenerator = c.kind.equals("gen");
        f.selfVar = parent.selfVar;
        f.firstArg = parent.firstArg;
        f.classCell = parent.classCell;
        fs = f;
        out = new StringBuilder();
        var locals = new ArrayList<String>();
        for (var n : scope.assigned) {
            if (scope.lookup(n) == Scope.NameKind.LOCAL) locals.add(localName(f, n));
        }
        var result = "_res";
        var count = "_n";
        if (!f.isGenerator) {
            switch (c.kind) {
                case "list" -> emit("local " + result + ", " + count + " = " + helper("SMT") + "({}, " + helper("LISTC") + "), 0");
                case "set" -> emit("local " + result + " = " + helper("SETN") + "()");
                default -> emit("local " + result + " = " + helper("DICTKV") + "()");
            }
        }
        var closing = new StringBuilder();
        for (var i = 0; i < c.generators.size(); i++) {
            var gen = c.generators.get(i);
            var iter = i == 0 ? "_it" : expr(gen.iter);
            var v = "_v" + (++labelCounter);
            emit("for _, " + v + " in " + helper("ITER") + "(" + iter + ") do");
            emit(STEP);
            fs.loopNest++;
            assignLoopTarget(gen.target, v);
            for (var cond : gen.ifs) {
                var saved = out;
                var savedTemps = fs.temps;
                out = new StringBuilder();
                var t = test(cond);
                var pre = out;
                out = saved;
                if (fs.temps != savedTemps) {
                    emit("local _c do " + pre + "_c = " + t + " end if _c then");
                } else {
                    emit(pre + "if " + t + " then");
                }
                fs.temps = savedTemps;
                closing.append("end ");
            }
            closing.append("end ");
        }
        var saved = out;
        var savedTemps = fs.temps;
        out = new StringBuilder();
        switch (c.kind) {
            case "list" -> {
                var value = expr(c.elt);
                emit(count + " = " + count + " + 1 " + result + "[" + count + "] = " + value);
            }
            case "set" -> emit(helper("CM1") + "(" + result + ", \"add\", " + expr(c.elt) + ")");
            case "dict" -> {
                var kv = exprList(List.of(c.elt, Objects.requireNonNull(c.value)));
                emit(helper("SI") + "(" + result + ", " + kv.get(0) + ", " + kv.get(1) + ")");
            }
            default -> emit(helper("YIELD") + "(" + expr(c.elt) + ")");
        }
        var inner = out;
        out = saved;
        if (fs.temps != savedTemps) {
            emit("do " + inner + "end");
        } else {
            out.append(inner);
        }
        fs.temps = savedTemps;
        out.append(closing);
        var decl = new StringBuilder();
        var bodyCode = finishHelpers(f, out.toString(), decl);
        out = savedOut;
        fs = parent;
        var localDecl = locals.isEmpty() ? "" : "local " + String.join(", ", locals) + " ";
        if (c.kind.equals("gen")) {
            return cold("GEN") + "(function(_it) " + decl + localDecl + bodyCode + "end, nil, " + helper("ITEROBJ") + "(" + firstIter
                + "), " + LuaText.quote(tag) + ")";
        }
        return "(function(_it) " + decl + localDecl + bodyCode + "return " + result + " end)(" + firstIter + ")";
    }
}
