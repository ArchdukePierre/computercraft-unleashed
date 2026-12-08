// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.cfamily.Ir.E;
import dan200.computercraft.core.lang.cfamily.Ir.Op;
import dan200.computercraft.core.lang.cfamily.Ir.S;
import dan200.computercraft.core.lang.cfamily.Ir.SOp;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

final class LuaGen {
    static final long TEXT_BASE = 0x10000;
    static final long DATA_BASE = 0x100000;
    private static final int MAX_LUA_LOCALS = 120;
    static final long STACK_BASE = 1L << 44;
    static final long STACK_SPACING = 1L << 43;
    static final long STACK_LIMIT = 8L << 20;
    static final int DEPTH_SEGMENT = 12000;
    static final double TWO53 = 9007199254740992.0;

    private static final Set<String> LUA_KEYWORDS = Set.of(
        "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto", "if", "in", "local", "nil",
        "not", "or", "repeat", "return", "then", "true", "until", "while"
    );

    final Sema sema;
    final Diags diags;
    final boolean cpp;
    private final Set<String> reserved = new HashSet<>();
    private final Set<String> chunkNames = new HashSet<>();
    private final LinkedHashMap<String, String> runtimeAliases = new LinkedHashMap<>();
    private final List<String> constDecls = new ArrayList<>();
    private final Map<String, String> constNames = new HashMap<>();
    private final LuaOut mainOut = new LuaOut();
    private final LuaOut lateOut = new LuaOut();
    final LuaOut initOut = new LuaOut();
    private final List<String> constTableDecls = new ArrayList<>();
    private final List<String> forward = new ArrayList<>();
    private final Map<Record, String> copyFuncs = new IdentityHashMap<>();
    private final LuaOut helperOut = new LuaOut();
    private long dataTop = DATA_BASE;
    private int stackRegions;
    private int chunkLocals;
    private boolean useFuncTable;
    private boolean useGlobalTable;
    private int nextFuncIndex = 1;
    private int nextGlobalIndex = 1;
    boolean anyRecursive;
    private boolean usesVlaAlloc;

    LuaGen(Sema sema) {
        this.sema = sema;
        this.diags = sema.diags;
        this.cpp = sema.cpp;
        reserved.addAll(LUA_KEYWORDS);
        for (var n : List.of("L", "M8", "M16", "I32", "U32", "F32", "I64", "U64", "F64", "FN", "F", "G", "D", "DLIM", "SU",
            "DEEP", "string", "math", "table", "type", "error", "pcall", "select", "tostring", "tonumber", "setmetatable",
            "getmetatable", "rawget", "rawset", "next", "pairs", "ipairs", "coroutine", "bit32", "os", "fs", "term",
            "print", "write", "read", "printError", "require", "load", "_ENV", "_G", "self", "arg", "unpack", "R", "band", "bor", "bxor", "INIT", "status", "sret", "this", "fp", "va", "VT", "CS", "TI", "KT", "Y", "YL", "BR")) {
            reserved.add(n);
        }
    }

    String sanitize(String name) {
        var sb = new StringBuilder();
        for (var i = 0; i < name.length(); i++) {
            var c = name.charAt(i);
            if (Character.isLetterOrDigit(c) && c < 128 || c == '_') {
                sb.append(c);
            } else {
                sb.append('_');
            }
        }
        if (sb.length() == 0 || Character.isDigit(sb.charAt(0))) sb.insert(0, '_');
        return sb.toString();
    }

    String chunkName(String base) {
        var n = sanitize(base);
        if (reserved.contains(n) || n.startsWith("K_") || n.startsWith("t_") || n.startsWith("c_") || n.startsWith("rt_")) n = n + "_";
        var candidate = n;
        var i = 2;
        while (chunkNames.contains(candidate) || reserved.contains(candidate)) candidate = n + "_" + i++;
        chunkNames.add(candidate);
        return candidate;
    }

    String rt(String name) {
        var alias = runtimeAliases.get(name);
        if (alias != null) return alias;
        if (runtimeAliases.size() >= 20) return "L." + sanitizeField(name);
        alias = "rt_" + sanitize(name);
        runtimeAliases.put(name, alias);
        return alias;
    }

    String hoistConst(String key, String init) {
        var n = constNames.get(key);
        if (n != null) return n;
        if (constNames.size() >= 12) {
            n = "KT[" + (constNames.size() + 1) + "]";
            constNames.put(key, n);
            constTableDecls.add(n + " = " + init);
            return n;
        }
        n = "K_" + (constNames.size() + 1);
        constNames.put(key, n);
        constDecls.add(n + " = " + init);
        return n;
    }

    long allocData(long size, int align) {
        var a = Math.max(1, Math.min(16, align));
        dataTop = Sema.alignUp(dataTop, a);
        var at = dataTop;
        dataTop += Math.max(size, 1);
        return at;
    }

    void layoutStatics() {
        for (var s : sema.strings) {
            s.addr = allocData((long) (s.units.length + 1) * s.elemSize, s.elemSize);
        }
        for (var v : sema.globals) {
            if (v.runtime != null) continue;
            if (v.isExtern && !v.defined) continue;
            var needMem = v.addrTaken || !v.type.isScalar() || v.type.isError();
            if (!needMem && v.type.isScalar() && !v.isExtern) {
                v.luaLocal = true;
                continue;
            }
            v.memResident = true;
            v.addr = allocData(v.type.size(), v.type.align());
            v.placed = true;
        }
    }

    @Nullable String generate(String mainName) {
        Ir.Func main = null;
        for (var f : sema.funcs) {
            if (f.name.equals("main") && f.owner == null && f.defined) main = f;
        }
        if (main == null) {
            diags.error(1, 1, 2, "undefined reference to `main'");
            return null;
        }
        markUsed(main);
        analyzeRecursion();
        layoutStatics();
        var nfuncs = 0;
        for (var f : sema.funcs) {
            if (f.defined && f.used && f.body != null) nfuncs++;
        }
        var nglobals = 0;
        for (var v : sema.globals) {
            if (v.luaLocal) nglobals++;
        }
        useFuncTable = nfuncs > 24;
        useGlobalTable = nglobals > 16;
        for (var f : sema.funcs) {
            if (!f.defined || f.body == null || !f.used) continue;
            if (useFuncTable) {
                f.index = nextFuncIndex++;
                f.lua = "F[" + f.index + "]";
            } else {
                f.lua = chunkName(f.owner == null ? f.name : f.display.replace("::", "_"));
                forward.add(f.lua);
            }
            f.addr = TEXT_BASE + 16L * (f.index > 0 ? f.index : forward.size() + 1000);
        }
        var k = 0;
        for (var f : sema.funcs) {
            if (!f.defined || f.body == null || !f.used) continue;
            f.addr = TEXT_BASE + 16L * (++k);
        }
        for (var v : sema.globals) {
            if (!v.luaLocal) continue;
            if (useGlobalTable) {
                v.index = nextGlobalIndex++;
                v.lua = "G[" + v.index + "]";
            } else {
                v.lua = chunkName(v.name);
                forward.add(v.lua);
            }
        }
        genStaticInit();
        for (var f : sema.funcs) {
            if (!f.defined || f.body == null || !f.used) continue;
            var out = f.tok.file == 0 ? mainOut : lateOut;
            genFunction(f, out);
        }
        if (diags.hasErrors()) return null;
        var lineMap = new ArrayList<int[]>();
        var all = new ArrayList<LuaOut.Piece>();
        all.addAll(mainOut.pieces);
        all.addAll(helperOut.pieces);
        all.addAll(lateOut.pieces);
        var tail = new StringBuilder();
        tail.append("local function INIT() ");
        for (var p : initOut.pieces) tail.append(p.code).append(' ');
        tail.append("end ");
        all.add(new LuaOut.Piece(tail.toString(), -1, 0));
        var header = header(main);
        var text = LuaOut.assemble(header, all, lineMap);
        var sb = new StringBuilder(text);
        sb.append('\n');
        sb.append("local status = L.run(").append(main.lua).append(", INIT, ").append(main.params.size()).append(", ");
        sb.append(lineMapLiteral(lineMap)).append(", ").append(fileNamesLiteral()).append(", ...) return status\n");
        return sb.toString();
    }

    String header(Ir.Func main) {
        var sb = new StringBuilder();
        sb.append("local L = require(\"cc.internal.cfamily.rt\").new(").append(cpp ? "true" : "false").append(", ")
            .append(dataTop).append(") ");
        sb.append("local M8, M16, I32, U32, F32, I64, U64, F64, FN = L.M8, L.M16, L.I32, L.U32, L.F32, L.I64, L.U64, L.F64, L.FN ");
        sb.append("local Y, BR = 0, L.breathe ");
        if (useFuncTable) sb.append("local F = {} ");
        if (useGlobalTable) sb.append("local G = {} ");
        if (anyRecursive) {
            sb.append("local D, DLIM, SU = 0, ").append(DEPTH_SEGMENT).append(", 0 ");
            sb.append("local function DEEP(f, ...) D = D - 1 local saved = DLIM DLIM = D + ").append(DEPTH_SEGMENT)
                .append(" local r = table.pack(L.cocall(f, ...)) DLIM = saved if not r[1] then error(r[2], 0) end return table.unpack(r, 2, r.n) end ");
        }
        if (bit32Used) sb.append("local band, bor, bxor = bit32.band, bit32.bor, bit32.bxor ");
        if (cxxGen != null) sb.append(cxxGen.headerLocals());
        for (var e : runtimeAliases.entrySet()) {
            sb.append("local ").append(e.getValue()).append(" = L.").append(sanitizeField(e.getKey())).append(' ');
        }
        if (!constDecls.isEmpty()) {
            sb.append("local ");
            for (var i = 0; i < constDecls.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(constDecls.get(i), 0, constDecls.get(i).indexOf(' '));
            }
            sb.append(' ');
            for (var d : constDecls) sb.append(d).append(' ');
        }
        if (!constTableDecls.isEmpty()) {
            sb.append("local KT = {} ");
            for (var d : constTableDecls) sb.append(d).append(' ');
        }
        for (var i = 0; i < forward.size(); i += 50) {
            sb.append("local ");
            var end = Math.min(forward.size(), i + 50);
            for (var j = i; j < end; j++) {
                if (j > i) sb.append(", ");
                sb.append(forward.get(j));
            }
            sb.append(' ');
        }
        for (var v : sema.globals) {
            if (v.luaLocal) sb.append(v.lua).append(" = ").append(zeroOf(v.type)).append(' ');
        }
        for (var f : sema.funcs) {
            if (f.defined && f.body != null && f.used && f.addrTaken) {
                break;
            }
        }
        return sb.toString();
    }

    static String sanitizeField(String name) {
        if (name.matches("[A-Za-z_][A-Za-z0-9_]*")) return name;
        return "[\"" + name + "\"]";
    }

    String lineMapLiteral(List<int[]> map) {
        var sb = new StringBuilder("\"");
        for (var e : map) sb.append(e[0]).append(',').append(e[1]).append(',').append(e[2]).append(';');
        return sb.append('"').toString();
    }

    String fileNamesLiteral() {
        var sb = new StringBuilder("{");
        for (var i = 0; i < sema.fileNames.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(luaString(sema.fileNames.get(i)));
        }
        return sb.append('}').toString();
    }

    static String luaString(String s) {
        var sb = new StringBuilder("\"");
        for (var i = 0; i < s.length(); i++) {
            var c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 32 || c >= 127) {
                        sb.append('\\').append((int) (c & 0xFF));
                        if (i + 1 < s.length() && Character.isDigit(s.charAt(i + 1))) {
                            var len = String.valueOf((int) (c & 0xFF)).length();
                            if (len < 3) {
                                sb.setLength(sb.length() - len);
                                sb.append(String.format("%03d", (int) (c & 0xFF)));
                            }
                        }
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }

    void markUsed(Ir.Func main) {
        var work = new ArrayList<Ir.Func>();
        work.add(main);
        for (var f : sema.funcs) {
            if (f.defined && (f.addrTaken || f.isVirtual || f.used && f.isCtor || f.isDtor && f.used)) work.add(f);
        }
        var seen = new HashSet<Ir.Func>();
        while (!work.isEmpty()) {
            var f = work.remove(work.size() - 1);
            if (!seen.add(f)) continue;
            f.used = true;
            for (var g : f.calls) work.add(g);
        }
        for (var f : sema.funcs) {
            if (f.defined && f.used) continue;
            if (f.defined && f.addrTaken) f.used = true;
        }
    }

    void analyzeRecursion() {
        var funcs = new ArrayList<Ir.Func>();
        for (var f : sema.funcs) {
            if (f.defined && f.body != null) funcs.add(f);
        }
        var addrTaken = new ArrayList<Ir.Func>();
        for (var f : funcs) {
            if (f.addrTaken || f.isVirtual) addrTaken.add(f);
        }
        var index = new IdentityHashMap<Ir.Func, Integer>();
        var low = new IdentityHashMap<Ir.Func, Integer>();
        var onStack = new HashSet<Ir.Func>();
        var stack = new ArrayList<Ir.Func>();
        var counter = new int[]{ 0 };
        for (var root : funcs) {
            if (index.containsKey(root)) continue;
            var callStack = new ArrayList<Object[]>();
            callStack.add(new Object[]{ root, 0 });
            index.put(root, counter[0]);
            low.put(root, counter[0]);
            counter[0]++;
            stack.add(root);
            onStack.add(root);
            while (!callStack.isEmpty()) {
                var frame = callStack.get(callStack.size() - 1);
                var f = (Ir.Func) frame[0];
                var succ = successors(f, addrTaken);
                var i = (int) frame[1];
                if (i < succ.size()) {
                    frame[1] = i + 1;
                    var g = succ.get(i);
                    if (!g.defined || g.body == null) continue;
                    if (!index.containsKey(g)) {
                        index.put(g, counter[0]);
                        low.put(g, counter[0]);
                        counter[0]++;
                        stack.add(g);
                        onStack.add(g);
                        callStack.add(new Object[]{ g, 0 });
                    } else if (onStack.contains(g)) {
                        low.put(f, Math.min(Objects.requireNonNull(low.get(f)), Objects.requireNonNull(index.get(g))));
                    }
                    continue;
                }
                callStack.remove(callStack.size() - 1);
                if (!callStack.isEmpty()) {
                    var parent = (Ir.Func) callStack.get(callStack.size() - 1)[0];
                    low.put(parent, Math.min(Objects.requireNonNull(low.get(parent)), Objects.requireNonNull(low.get(f))));
                }
                if (Objects.equals(low.get(f), index.get(f))) {
                    var comp = new ArrayList<Ir.Func>();
                    while (true) {
                        var x = stack.remove(stack.size() - 1);
                        onStack.remove(x);
                        comp.add(x);
                        if (x == f) break;
                    }
                    var rec = comp.size() > 1 || successors(f, addrTaken).contains(f);
                    if (rec) {
                        for (var x : comp) x.recursive = true;
                        anyRecursive = true;
                    }
                }
            }
        }
    }

    private final Map<Ir.Func, List<Ir.Func>> succCache = new IdentityHashMap<>();

    List<Ir.Func> successors(Ir.Func f, List<Ir.Func> addrTaken) {
        var cached = succCache.get(f);
        if (cached != null) return cached;
        var out = new ArrayList<>(f.calls);
        var indirect = f.hasIndirectCall;
        for (var g : f.calls) {
            if (g.runtime != null && callsBack(g.runtime)) indirect = true;
        }
        if (indirect) out.addAll(addrTaken);
        succCache.put(f, out);
        return out;
    }

    static boolean callsBack(String name) {
        return switch (name) {
            case "qsort", "bsearch", "atexit", "signal", "lfind", "lsearch", "tsearch", "twalk", "pthread_create",
                 "cc_on_event", "qsort_r" -> true;
            default -> name.startsWith("__cxx_");
        };
    }

    final class Fn {
        final Ir.Func f;
        LuaOut out;
        int tempCounter;
        int luaLocals;
        int maxLuaLocals;
        final ArrayList<Loop> loops = new ArrayList<>();
        int labels;
        boolean flat;
        boolean hoist;
        final List<String> hoisted = new ArrayList<>();
        final Map<Ir.Var, String> names = new IdentityHashMap<>();
        final Map<Ir.Var, double[]> loopRanges = new IdentityHashMap<>();
        final Set<String> usedNames = new HashSet<>();
        String frame = "0";
        boolean recursive;
        long frameSize;
        String varargs = "";
        final List<String> vlas = new ArrayList<>();
        @Nullable String sret;
        final ArrayList<CxxGen.TryCtx> tries = new ArrayList<>();

        Fn(Ir.Func f, LuaOut out) {
            this.f = f;
            this.out = out;
        }
    }

    static final class Loop {
        String breakLabel = "";
        String continueLabel = "";
        boolean isSwitch;
        boolean usedContinue;
        boolean usedBreak;
        boolean luaLoop;
    }

    @Nullable Fn fn;

    Fn fn() {
        return Objects.requireNonNull(fn);
    }

    String localName(Ir.Var v) {
        var f = fn();
        var n = f.names.get(v);
        if (n != null) return n;
        var base = sanitize(v.name);
        if (reserved.contains(base) || chunkNames.contains(base) || base.startsWith("t_") || base.startsWith("K_")
            || base.startsWith("rt_") || base.equals("fp") || base.equals("va")) {
            base = base + "_";
        }
        var candidate = base;
        var i = 2;
        while (f.usedNames.contains(candidate) || chunkNames.contains(candidate) || reserved.contains(candidate)) {
            candidate = base + "_" + i++;
        }
        f.usedNames.add(candidate);
        f.names.put(v, candidate);
        return candidate;
    }

    String newTemp() {
        var f = fn();
        return "t_" + ++f.tempCounter;
    }

    String temp(String value, @Nullable Token pos) {
        var t = newTemp();
        emit("local " + t + " = " + value, pos);
        return t;
    }

    void emit(String code, @Nullable Token pos) {
        fn().out.add(code, pos);
    }

    void genFunction(Ir.Func f, LuaOut out) {
        var state = new Fn(f, out);
        fn = state;
        try {
            state.recursive = f.recursive;
            var params = new ArrayList<String>();
            if (f.ret().isRecord()) {
                state.sret = "sret";
                state.usedNames.add("sret");
                params.add("sret");
            }
            if (f.owner != null && !f.isStaticMember) {
                params.add("this");
                state.usedNames.add("this");
            }
            for (var p : f.params) params.add(localName(p));
            if (f.type.variadic) params.add("...");
            long frame = 0;
            var align = 8;
            for (var p : f.params) {
                if (p.byAddr) {
                    p.memResident = true;
                    continue;
                }
                if (p.addrTaken || p.type.isRecord()) {
                    p.memResident = true;
                    frame = Sema.alignUp(frame, p.type.align());
                    p.addr = frame;
                    frame += p.type.size();
                    align = Math.max(align, p.type.align());
                }
            }
            var luaLocals = 0;
            for (var v : f.locals) {
                if (v.nrvo && f.ret().isRecord()) {
                    v.memResident = true;
                    continue;
                }
                var mem = v.addrTaken || !v.type.isScalar() || v.kind == Ir.Var.TEMP;
                if (!mem && ++luaLocals > MAX_LUA_LOCALS) mem = true;
                if (v.type.isArray() && v.type.len == -2) {
                    v.memResident = true;
                    continue;
                }
                if (!mem) continue;
                v.memResident = true;
                frame = Sema.alignUp(frame, Math.max(1, v.type.align()));
                v.addr = frame;
                frame += Math.max(1, v.type.size());
                align = Math.max(align, v.type.align());
            }
            frame = Sema.alignUp(frame, 16);
            state.frameSize = frame;
            String frameBase;
            if (frame > 0 && !state.recursive) {
                var base = allocData(frame, Math.max(16, align));
                frameBase = Long.toString(base);
            } else if (frame > 0) {
                frameBase = "fp";
            } else {
                frameBase = "0";
            }
            state.frame = frameBase;
            var head = new StringBuilder();
            head.append(f.lua).append(" = function(").append(String.join(", ", params)).append(")");
            out.add(head.toString(), f.tok);
            if (state.recursive) {
                var region = STACK_BASE + STACK_SPACING * stackRegions++;
                var cost = frame + 48;
                emit("D = D + 1 if D > DLIM then return (DEEP(" + f.lua + (params.isEmpty() ? "" : ", " + String.join(", ", params)) + ")) end", f.tok);
                emit("SU = SU + " + cost + " if SU > " + STACK_LIMIT + " then L.stack_overflow() end", f.tok);
                if (frame > 0) emit("local fp = " + region + " + D * " + frame, f.tok);
            }
            if (f.usesVarargs) {
                emit("local va = table.pack(...)", f.tok);
                state.varargs = "va";
            }
            for (var p : f.params) {
                if (!p.memResident || p.byAddr) continue;
                var addr = varAddr(p);
                var name = localName(p);
                if (p.type.isRecord()) {
                    emit(copyRecord(p.type, addr, name), f.tok);
                } else {
                    emit(store(p.type, addr, new Code(name, P_ATOM, p.type.k == CType.K.BOOL, true)), f.tok);
                }
            }
            var body = Objects.requireNonNull(f.body);
            state.flat = needsFlat(f, body);
            state.hoist = f.usesGoto || state.flat;
            var bodyStart = out.mark();
            if (state.flat) {
                genFlat(body);
            } else {
                genStmt(body, true);
            }
            if (!isLeaf(out, bodyStart)) out.insert(bodyStart, STEP, f.tok);
            if (!state.hoisted.isEmpty()) {
                for (var i = 0; i < state.hoisted.size(); i += 100) {
                    var end = Math.min(state.hoisted.size(), i + 100);
                    out.insert(bodyStart, "local " + String.join(", ", state.hoisted.subList(i, end)), f.tok);
                }
            }
            emitReturnEpilogue(f.tok);
            if (f.name.equals("main") && f.owner == null) {
                emit("do return 0 end", f.syntax != null && f.syntax.body != null ? f.syntax.body.close : f.tok);
            }
            out.add("end", f.syntax != null && f.syntax.body != null ? f.syntax.body.close : f.tok);
            if (f.addrTaken || f.isVirtual) {
                initOut.add("FN[" + f.addr + "] = " + f.lua, null);
            }
        } finally {
            fn = null;
        }
    }

    void emitReturnEpilogue(@Nullable Token pos) {
        var f = fn();
        var parts = new ArrayList<String>();
        for (var v : f.vlas) parts.add("L.vfree(" + v + ")");
        if (f.recursive) {
            parts.add("D = D - 1");
            parts.add("SU = SU - " + (f.frameSize + 48));
        }
        if (!parts.isEmpty()) emit(String.join(" ", parts), pos);
    }

    boolean needsFlat(Ir.Func f, S body) {
        var check = new FlatCheck();
        check.walk(body, 0, null);
        if (check.irregularCase) return true;
        if (!f.usesGoto) return false;
        for (var g : check.gotos) {
            var targetBlock = check.labelBlocks.get(g.label);
            if (targetBlock == null) continue;
            if (!g.enclosing.contains(targetBlock)) return true;
        }
        return false;
    }

    private static final class GotoInfo {
        final String label;
        final Set<S> enclosing;

        GotoInfo(String label, Set<S> enclosing) {
            this.label = label;
            this.enclosing = enclosing;
        }
    }

    private static final class FlatCheck {
        boolean irregularCase;
        final List<GotoInfo> gotos = new ArrayList<>();
        final Map<String, S> labelBlocks = new HashMap<>();
        private final ArrayList<S> blocks = new ArrayList<>();

        void walk(@Nullable S s, int switchDepth, @Nullable S switchBody) {
            if (s == null) return;
            switch (s.op) {
                case BLOCK -> {
                    var transparent = s.lo == 1;
                    if (!transparent) blocks.add(s);
                    for (var c : s.body) walk(c, switchDepth, switchBody);
                    if (!transparent) blocks.remove(blocks.size() - 1);
                }
                case CASE, DEFAULT -> {
                    if (switchBody == null || blocks.isEmpty() || blocks.get(blocks.size() - 1) != switchBody) irregularCase = true;
                }
                case LABEL -> labelBlocks.put(Objects.requireNonNull(s.label), blocks.isEmpty() ? s : blocks.get(blocks.size() - 1));
                case GOTO -> gotos.add(new GotoInfo(Objects.requireNonNull(s.label), new HashSet<>(blocks)));
                case SWITCH -> {
                    var b = s.s1;
                    if (b != null && b.op == SOp.BLOCK && b.lo != 1) {
                        blocks.add(b);
                        for (var c : b.body) walk(c, switchDepth + 1, b);
                        blocks.remove(blocks.size() - 1);
                    } else {
                        var wrapper = b;
                        if (wrapper != null) {
                            blocks.add(wrapper);
                            walk(wrapper, switchDepth + 1, wrapper);
                            blocks.remove(blocks.size() - 1);
                        }
                    }
                }
                case IF -> {
                    walkSub(s.s1, switchDepth);
                    walkSub(s.s2, switchDepth);
                }
                case WHILE, DO -> walkSub(s.s1, switchDepth);
                case FOR -> {
                    walkSub(s.s1, switchDepth);
                    walkSub(s.s2, switchDepth);
                }
                case TRY -> {
                    walkSub(s.s1, switchDepth);
                    for (var h : s.handlers) walkSub(h.body, switchDepth);
                }
                default -> {
                }
            }
        }

        private void walkSub(@Nullable S s, int switchDepth) {
            if (s == null) return;
            var marker = new S(SOp.BLOCK, s.tok);
            blocks.add(marker);
            walk(s, switchDepth, null);
            blocks.remove(blocks.size() - 1);
        }
    }

    void genStmt(@Nullable S s, boolean inPlace) {
        if (s == null) return;
        switch (s.op) {
            case BLOCK -> {
                var transparent = inPlace || s.lo == 1;
                if (!transparent) emit("do", s.tok);
                for (var c : s.body) genStmt(c, false);
                if (s.cleanups != null && !endsInJump(s)) emitCleanups(s.cleanups);
                if (!transparent) emit("end", s.tok);
            }
            case EXPR -> genExprStmt(Objects.requireNonNull(s.e), s.tok);
            case DECL -> genDecl(s);
            case IF -> genIf(s);
            case WHILE -> genWhile(s);
            case DO -> genDo(s);
            case FOR -> genFor(s);
            case SWITCH -> genSwitch(s);
            case CASE, DEFAULT -> emit("::" + caseLabel(s) + "::", s.tok);
            case BREAK -> genBreak(s);
            case CONTINUE -> genContinue(s);
            case RETURN -> genReturn(s);
            case GOTO -> {
                emit(STEP, s.tok);
                emit("goto L_" + sanitize(Objects.requireNonNull(s.label)), s.tok);
            }
            case LABEL -> emit("::L_" + sanitize(Objects.requireNonNull(s.label)) + "::", s.tok);
            case NOP -> {
            }
            default -> genStmtExtra(s);
        }
    }

    void genStmtExtra(S s) {
        if (cxxGen != null) {
            cxxGen.stmt(s);
            return;
        }
        diags.error(s.tok, "unsupported statement");
    }

    @Nullable CxxGen cxxGen;

    private final Map<S, String> caseLabels = new IdentityHashMap<>();

    String caseLabel(S s) {
        var l = caseLabels.get(s);
        if (l == null) {
            l = "C_" + (caseLabels.size() + 1);
            caseLabels.put(s, l);
        }
        return l;
    }

    void genExprStmt(E e, Token tok) {
        var f = fn();
        var mark = f.out.mark();
        var save = f.tempCounter;
        var code = exprEffect(e);
        if (code != null && !code.isEmpty()) emit(code, tok);
        if (f.tempCounter != save && !f.hoist) {
            f.out.insert(mark, "do", tok);
            emit("end", tok);
        }
    }

    @Nullable String exprEffect(E e) {
        switch (e.op) {
            case ASSIGN -> {
                return assignStmt(e);
            }
            case CASSIGN -> {
                return compoundAssignStmt(e, false);
            }
            case PREINC, PREDEC, POSTINC, POSTDEC -> {
                return incDecStmt(e);
            }
            case CALL, VCALL, BUILTIN -> {
                var c = expr(e);
                if (c.s.isEmpty()) return null;
                if (c.isCall) return c.s;
                return discard(c);
            }
            case COMMA -> {
                var a = exprEffect(Objects.requireNonNull(e.a));
                if (a != null) emit(a, e.tok);
                return exprEffect(Objects.requireNonNull(e.b));
            }
            case CAST -> {
                if (e.type.isVoid()) return exprEffect(Objects.requireNonNull(e.a));
                return discard(expr(e));
            }
            case COND -> {
                var cond = condCode(Objects.requireNonNull(e.a));
                var f = fn();
                emit("if " + cond + " then", e.tok);
                var a = exprEffect(Objects.requireNonNull(e.b));
                if (a != null) emit(a, e.tok);
                emit("else", e.tok);
                var b = exprEffect(Objects.requireNonNull(e.c));
                if (b != null) emit(b, e.tok);
                emit("end", e.tok);
                if (f.f == null) return null;
                return null;
            }
            case LAND, LOR -> {
                var cond = condCode(Objects.requireNonNull(e.a));
                emit("if " + (e.op == Op.LAND ? cond : "not (" + cond + ")") + " then", e.tok);
                var b = exprEffect(Objects.requireNonNull(e.b));
                if (b != null) emit(b, e.tok);
                emit("end", e.tok);
                return null;
            }
            case ICONST, FCONST, VAR, STR -> {
                return null;
            }
            default -> {
                var c = expr(e);
                return discard(c);
            }
        }
    }

    @Nullable String discard(Code c) {
        if (c.simple || c.s.isEmpty()) return null;
        if (c.isCall) return c.s;
        return "local _ = " + c.s;
    }

    void genDecl(S s) {
        var v = Objects.requireNonNull(s.var);
        var f = fn();
        if (v.type.isArray() && v.type.len == -2) {
            genVla(v, s.tok);
            return;
        }
        if (!v.memResident) {
            var name = localName(v);
            String init;
            if (v.init != null && v.init.expr != null && cxxGen != null && v.type.isRef()) {
                init = cxxGen.refValue(v.init.expr);
                if (v.init.after != null) {
                    var t = temp(init, s.tok);
                    for (var a : v.init.after) genExprStmt(a, s.tok);
                    init = t;
                }
            } else if (v.init != null && v.init.expr != null) {
                init = value(v.init.expr, v.type).s;
            } else if (v.init != null && !v.init.elems.isEmpty()) {
                var el = v.init.elems.get(0);
                init = el.value == null ? zeroOf(v.type) : value(el.value, v.type).s;
            } else {
                init = zeroOf(v.type);
            }
            if (f.hoist) {
                f.hoisted.add(name);
                emit(name + " = " + init, s.tok);
            } else {
                emit("local " + name + " = " + init, s.tok);
            }
            return;
        }
        var addr = varAddr(v);
        if (v.init != null) {
            if (v.nrvo && cxxGen != null && !f.flat) {
                genInit(v.init, v.type, addr, s.tok, true);
                return;
            }
            genInit(v.init, v.type, addr, s.tok, true);
        } else if (cxxGen != null) {
            cxxGen.defaultInit(v, addr, s.tok);
        }
    }

    void genVla(Ir.Var v, Token tok) {
        var f = fn();
        var name = localName(v);
        var lenExpr = Objects.requireNonNull(v.type.vla);
        var n = value(lenExpr, CType.ULONG);
        var elemSize = sizeExpr(v.type.elem());
        var lenName = name + "_n";
        f.usedNames.add(lenName);
        if (f.hoist) {
            f.hoisted.add(name);
            f.hoisted.add(lenName);
            emit(lenName + " = " + n.s + " " + name + " = L.valloc(" + lenName + " * " + elemSize + ")", tok);
        } else {
            emit("local " + lenName + " = " + n.s + " local " + name + " = L.valloc(" + lenName + " * " + elemSize + ")", tok);
        }
        f.vlas.add(name);
        vlaNames.put(v, name);
        usesVlaAlloc = true;
    }

    private final Map<Ir.Var, String> vlaNames = new IdentityHashMap<>();

    String sizeExpr(CType t) {
        if (t.isArray() && t.len == -2) {
            var n = value(Objects.requireNonNull(t.vla), CType.ULONG);
            return "(" + n.s + " * " + sizeExpr(t.elem()) + ")";
        }
        if (t.isArray() && t.base != null && t.base.isArray() && t.base.len == -2) {
            return "(" + t.len + " * " + sizeExpr(t.elem()) + ")";
        }
        return Long.toString(t.size());
    }

    void genIf(S s) {
        var cond = Objects.requireNonNull(s.e);
        if (cond.op == Op.ICONST && !cond.type.isError()) {
            var live = cond.i != 0 ? s.s1 : s.s2;
            var dead = cond.i != 0 ? s.s2 : s.s1;
            if (!containsLabels(dead)) {
                if (live != null) {
                    emit("do", s.tok);
                    genStmt(live, true);
                    emit("end", s.tok);
                }
                return;
            }
        }
        var c = condCode(cond);
        emit("if " + c + " then", s.tok);
        genStmt(s.s1, true);
        if (s.s2 != null) {
            var e = s.s2;
            while (e.op == SOp.IF && !fn().hoist) {
                var mark = fn().out.mark();
                var tempsBefore = fn().tempCounter;
                var cc = condCode(Objects.requireNonNull(e.e));
                if (fn().out.mark() != mark || fn().tempCounter != tempsBefore) {
                    var moved = new ArrayList<LuaOut.Piece>(fn().out.pieces.subList(mark, fn().out.pieces.size()));
                    while (fn().out.pieces.size() > mark) fn().out.pieces.remove(fn().out.pieces.size() - 1);
                    emit("else", e.tok);
                    fn().out.pieces.addAll(moved);
                    emit("if " + cc + " then", e.tok);
                    genStmt(e.s1, true);
                    if (e.s2 != null) {
                        emit("else", e.tok);
                        genStmt(e.s2, true);
                    }
                    emit("end", e.tok);
                    emit("end", s.tok);
                    return;
                }
                emit("elseif " + cc + " then", e.tok);
                genStmt(e.s1, true);
                if (e.s2 == null) {
                    emit("end", s.tok);
                    return;
                }
                e = e.s2;
            }
            emit("else", e.tok);
            genStmt(e, true);
        }
        emit("end", s.tok);
    }

    boolean containsLabels(@Nullable S s) {
        if (s == null) return false;
        if (s.op == SOp.LABEL || s.op == SOp.CASE || s.op == SOp.DEFAULT) return true;
        for (var c : s.body) {
            if (containsLabels(c)) return true;
        }
        return containsLabels(s.s1) || containsLabels(s.s2) || containsLabels(s.s3);
    }

    Loop pushLoop(boolean isSwitch) {
        var l = new Loop();
        l.isSwitch = isSwitch;
        var f = fn();
        var id = ++f.labels;
        l.breakLabel = (isSwitch ? "SB_" : "B_") + id;
        l.continueLabel = "N_" + id;
        f.loops.add(l);
        return l;
    }

    void popLoop() {
        var f = fn();
        f.loops.remove(f.loops.size() - 1);
    }

    @Nullable String tryPureCond(E cond) {
        var f = fn();
        var mark = f.out.mark();
        var temps = f.tempCounter;
        var c = condCode(cond);
        if (f.out.mark() != mark) {
            while (f.out.pieces.size() > mark) f.out.pieces.remove(f.out.pieces.size() - 1);
            f.tempCounter = temps;
            return null;
        }
        return c;
    }

    private void chunkStart(Token tok) {
        emit("while true do for YL = 1, 2048 do", tok);
    }

    private void chunkEnd(Loop loop, Token tok) {
        emit("end BR() end", tok);
        emit("::" + loop.breakLabel + "::", tok);
    }

    private void chunkExit(String cond, Loop loop, Token tok) {
        emit("if not (" + cond + ") then Y = Y + YL if Y > 2048 then Y = 0 BR() end goto " + loop.breakLabel + " end", tok);
    }

    void genWhile(S s) {
        var loop = pushLoop(false);
        loop.luaLoop = false;
        try {
            chunkStart(s.tok);
            chunkExit(condCode(Objects.requireNonNull(s.e)), loop, s.tok);
            genLoopBody(s.s1, loop, s.tok);
            chunkEnd(loop, s.tok);
        } finally {
            popLoop();
        }
    }

    static final String STEP = "Y = Y + 1 if Y > 2048 then Y = 0 BR() end";

    static boolean isLeaf(LuaOut out, int from) {
        for (var i = from; i < out.pieces.size(); i++) {
            var code = out.pieces.get(i).code;
            if (code.contains("while ") || code.contains("repeat") || code.contains("goto ") || code.startsWith("for ")
                || code.contains(" for ")) {
                return false;
            }
            if (CALL.matcher(code).find()) return false;
        }
        return true;
    }

    private static final java.util.regex.Pattern CALL = java.util.regex.Pattern.compile("[A-Za-z0-9_\\]\\)]\\(");

    void genLoopBody(@Nullable S body, Loop loop, Token tok) {
        var f = fn();
        var mark = f.out.mark();
        emit("do", tok);
        genStmt(body, true);
        emit("end", tok);
        if (loop.usedContinue) {
            emit("::" + loop.continueLabel + "::", tok);
        }
    }

    void genDo(S s) {
        var loop = pushLoop(false);
        loop.luaLoop = false;
        try {
            chunkStart(s.tok);
            genLoopBody(s.s1, loop, s.tok);
            chunkExit(condCode(Objects.requireNonNull(s.e)), loop, s.tok);
            chunkEnd(loop, s.tok);
        } finally {
            popLoop();
        }
    }

    void genFor(S s) {
        var f = fn();
        var scoped = !f.hoist;
        if (scoped) emit("do", s.tok);
        if (tryNumericFor(s)) {
            if (scoped) emit("end", s.tok);
            return;
        }
        if (s.s1 != null) genStmt(s.s1, true);
        var loop = pushLoop(false);
        loop.luaLoop = false;
        try {
            chunkStart(s.tok);
            if (s.e != null) chunkExit(condCode(s.e), loop, s.tok);
            genLoopBody(s.s2, loop, s.tok);
            if (s.e2 != null) genExprStmt(s.e2, s.e2.tok);
            chunkEnd(loop, s.tok);
        } finally {
            popLoop();
        }
        if (scoped) emit("end", s.tok);
    }

    boolean tryNumericFor(S s) {
        var f = fn();
        if (f.hoist || s.s1 == null || s.e == null || s.e2 == null) return false;
        var init = s.s1;
        if (init.op != SOp.DECL) return false;
        var v = Objects.requireNonNull(init.var);
        if (v.memResident || v.addrTaken || !v.type.isInteger() || v.type.k == CType.K.BOOL) return false;
        var bits = v.type.arith().bits();
        if (bits < 32) return false;
        if (v.init == null || v.init.expr == null) return false;
        var cond = s.e;
        if (!(cond.op == Op.LT || cond.op == Op.LE || cond.op == Op.GT || cond.op == Op.GE || cond.op == Op.NE)) return false;
        var lhs = stripCast(Objects.requireNonNull(cond.a));
        if (lhs.op != Op.VAR || lhs.ref != v) return false;
        var bound = Objects.requireNonNull(cond.b);
        if (!Objects.requireNonNull(cond.a).type.unqual().noAlias().equals(v.type.unqual().noAlias())) {
            if (!(cond.a.op == Op.CAST && cond.a.type.isSigned() == v.type.isSigned() && cond.a.type.bits() >= bits && v.type.isSigned())) return false;
        }
        if (!isInvariant(bound, s.s2, v)) return false;
        var step = s.e2;
        long delta;
        switch (step.op) {
            case PREINC, POSTINC -> delta = 1;
            case PREDEC, POSTDEC -> delta = -1;
            case CASSIGN -> {
                var b = stripCast(Objects.requireNonNull(step.b));
                if (b.op != Op.ICONST || !("+".equals(step.s) || "-".equals(step.s))) return false;
                delta = "+".equals(step.s) ? b.i : -b.i;
                if (delta == 0) return false;
            }
            default -> {
                return false;
            }
        }
        var target = stripCast(Objects.requireNonNull(step.a));
        if (target.op != Op.VAR || target.ref != v) return false;
        if (assigns(s.s2, v)) return false;
        var up = delta > 0;
        if (up && !(cond.op == Op.LT || cond.op == Op.LE || cond.op == Op.NE && delta == 1)) return false;
        if (!up && !(cond.op == Op.GT || cond.op == Op.GE || cond.op == Op.NE && delta == -1)) return false;
        if (v.type.isUnsigned()) {
            if (!up && cond.op == Op.GE) return false;
            if (up && cond.op == Op.LE && !(bound.op == Op.ICONST)) return false;
            if (!up && cond.op == Op.NE) return false;
        }
        if (cond.op == Op.NE) {
            var startC = stripCast(Objects.requireNonNull(v.init.expr));
            var bc = stripCast(bound);
            if (startC.op != Op.ICONST || bc.op != Op.ICONST) return false;
            if (up ? startC.i > bc.i : startC.i < bc.i) return false;
        }
        if (bits >= 64) {
            var bb = value(bound, bound.type);
            if (bb.bits() > 52) {
                return false;
            }
        }
        var name = localName(v);
        var startCode = value(Objects.requireNonNull(v.init.expr), v.type);
        var boundCode = value(bound, bound.type);
        var limit = boundCode.s;
        switch (cond.op) {
            case LT -> limit = paren(boundCode, P_ADD) + " - 1";
            case GT -> limit = paren(boundCode, P_ADD) + " + 1";
            case NE -> limit = up ? paren(boundCode, P_ADD) + " - 1" : paren(boundCode, P_ADD) + " + 1";
            default -> {
            }
        }
        if (boundCode.bool) return false;
        var lo = up ? startCode.lo : (cond.op == Op.GT ? boundCode.lo + 1 : boundCode.lo);
        var hi = up ? (cond.op == Op.LT || cond.op == Op.NE ? boundCode.hi - 1 : boundCode.hi) : startCode.hi;
        if (!(lo >= tmin(v.type) && hi <= tmax(v.type))) {
            lo = tmin(v.type);
            hi = tmax(v.type);
        }
        f.loopRanges.put(v, new double[]{ lo, hi });
        var loop = pushLoop(false);
        var startConst = constOf(Objects.requireNonNull(v.init.expr));
        var boundConst = constOf(bound);
        var shortLoop = startConst != null && boundConst != null && Math.abs(boundConst - startConst) <= 2048;
        loop.luaLoop = shortLoop;
        try {
            if (shortLoop) {
                emit("for " + name + " = " + startCode.s + ", " + limit + (delta == 1 ? "" : ", " + delta) + " do", s.tok);
                genLoopBody(s.s2, loop, s.tok);
                emit("end", s.tok);
            } else {
                var id = ++f.tempCounter;
                var c1 = "c_" + id + "a";
                var c2 = "c_" + id + "b";
                var c3 = "c_" + id + "c";
                emit("do local " + c1 + ", " + c2 + " = " + startCode.s + ", " + limit + " while true do", s.tok);
                if (delta > 0) {
                    emit("local " + c3 + " = " + c1 + " + " + 2047 * delta + " if " + c3 + " > " + c2 + " then " + c3 + " = " + c2 + " end", s.tok);
                } else {
                    emit("local " + c3 + " = " + c1 + " - " + 2047 * -delta + " if " + c3 + " < " + c2 + " then " + c3 + " = " + c2 + " end", s.tok);
                }
                emit("for " + name + " = " + c1 + ", " + c3 + (delta == 1 ? "" : ", " + delta) + " do", s.tok);
                genLoopBody(s.s2, loop, s.tok);
                emit("end", s.tok);
                emit("if " + c3 + " == " + c2 + " then break end " + c1 + " = " + c3 + (delta > 0 ? " + " + delta : " - " + -delta) + " BR() end end", s.tok);
            }
        } finally {
            popLoop();
        }
        if (loop.usedBreak) emit("::" + loop.breakLabel + "::", s.tok);
        return true;
    }

    static @Nullable Long constOf(E e) {
        var c = stripCast(e);
        if (c.op == Op.ICONST && !c.type.isError()) return c.i;
        if (c.op == Op.VAR && c.ref instanceof Ir.Var v && v.constValue != null && v.type.cnst && !v.addrTaken && v.type.isInteger()) {
            return v.constValue;
        }
        return null;
    }

    static E stripCast(E e) {
        while (e.op == Op.CAST && e.implicit && e.a != null && e.a.type.isInteger() && e.type.isInteger()
            && e.a.type.bits() <= e.type.bits() && e.a.type.isSigned() == e.type.isSigned()) {
            e = e.a;
        }
        return e;
    }

    boolean isInvariant(E e, @Nullable S body, Ir.Var loopVar) {
        switch (e.op) {
            case ICONST, FCONST -> {
                return true;
            }
            case VAR -> {
                var v = (Ir.Var) Objects.requireNonNull(e.ref);
                if (v == loopVar) return false;
                if (v.memResident || v.addrTaken) return false;
                if (v.isStatic() && callsAnything(body)) return false;
                return !assigns(body, v);
            }
            case CAST, NEG, BNOT -> {
                return isInvariant(Objects.requireNonNull(e.a), body, loopVar);
            }
            case ADD, SUB, MUL, DIV, SHL, SHR, AND, OR, XOR, MOD -> {
                return isInvariant(Objects.requireNonNull(e.a), body, loopVar) && isInvariant(Objects.requireNonNull(e.b), body, loopVar);
            }
            default -> {
                return false;
            }
        }
    }

    boolean callsAnything(@Nullable S s) {
        if (s == null) return false;
        var found = new boolean[]{ false };
        walkExprs(s, e -> {
            if (e.op == Op.CALL || e.op == Op.VCALL || e.op == Op.CTOR || e.op == Op.DTOR) found[0] = true;
        });
        return found[0];
    }

    private interface ExprVisitor {
        void visit(E e);
    }

    void walkExprs(@Nullable S s, ExprVisitor v) {
        if (s == null) return;
        if (s.e != null) walkExpr(s.e, v);
        if (s.e2 != null) walkExpr(s.e2, v);
        if (s.e3 != null) walkExpr(s.e3, v);
        if (s.var != null && s.var.init != null) walkInit(s.var.init, v);
        for (var c : s.body) walkExprs(c, v);
        walkExprs(s.s1, v);
        walkExprs(s.s2, v);
        walkExprs(s.s3, v);
        for (var h : s.handlers) walkExprs(h.body, v);
    }

    void walkInit(Ir.Init init, ExprVisitor v) {
        if (init.expr != null) walkExpr(init.expr, v);
        if (init.ctor != null) walkExpr(init.ctor, v);
        for (var el : init.elems) {
            if (el.value != null) walkExpr(el.value, v);
        }
    }

    void walkExpr(@Nullable E e, ExprVisitor v) {
        if (e == null) return;
        v.visit(e);
        walkExpr(e.a, v);
        walkExpr(e.b, v);
        walkExpr(e.c, v);
        for (var x : e.args) walkExpr(x, v);
        if (e.op == Op.STMTEXPR && e.ref instanceof S s) walkExprs(s, v);
        if (e.op == Op.COMPLIT && e.ref instanceof Ir.Init init) walkInit(init, v);
        if (e.s2 instanceof Ir.Var tv && tv.init != null && e.op == Op.TEMP) walkInit(tv.init, v);
    }

    boolean assigns(@Nullable S s, Ir.Var v) {
        if (s == null) return false;
        var found = new boolean[]{ false };
        walkExprs(s, e -> {
            switch (e.op) {
                case ASSIGN, CASSIGN, PREINC, PREDEC, POSTINC, POSTDEC -> {
                    var t = e.a;
                    while (t != null && t.op == Op.CAST) t = t.a;
                    if (t != null && t.op == Op.VAR && t.ref == v) found[0] = true;
                }
                case ADDR -> {
                    var t = e.a;
                    if (t != null && t.op == Op.VAR && t.ref == v) found[0] = true;
                }
                default -> {
                }
            }
        });
        if (found[0]) return true;
        return false;
    }

    void genSwitch(S s) {
        var f = fn();
        var loop = pushLoop(true);
        try {
            var cond = value(Objects.requireNonNull(s.e), Objects.requireNonNull(s.e).type);
            var scoped = !f.hoist;
            if (scoped) emit("do", s.tok);
            var sv = "sw_" + ++f.tempCounter;
            emit("local " + sv + " = " + cond.s, s.tok);
            var cases = s.cases == null ? List.<S>of() : s.cases;
            var body = s.s1;
            var hoistHere = new ArrayList<String>();
            var oldHoist = f.hoist;
            var oldHoisted = new ArrayList<>(f.hoisted);
            if (!f.hoist) {
                f.hoist = true;
                f.hoisted.clear();
            }
            var hoistMark = f.out.mark();
            S dflt = null;
            var plain = new ArrayList<S>();
            for (var c : cases) {
                if (c.op == SOp.DEFAULT) dflt = c;
                else plain.add(c);
            }
            var endTarget = dflt != null ? caseLabel(dflt) : loop.breakLabel;
            loop.usedBreak = true;
            if (!plain.isEmpty()) {
                var sorted = new ArrayList<>(plain);
                var ranges = false;
                for (var c : sorted) {
                    if (c.lo != c.hi) ranges = true;
                }
                var ct = Objects.requireNonNull(s.e).type;
                if (sorted.size() > 8 && !ranges && !Fold.isUnsigned64(ct) && ct.bits() <= 32) {
                    sorted.sort((a, b) -> Long.compare(a.lo, b.lo));
                    dispatchTree(sv, sorted, 0, sorted.size(), endTarget, s.tok);
                } else {
                    var sb = new StringBuilder();
                    var first = true;
                    for (var c : plain) {
                        sb.append(first ? "if " : " elseif ");
                        first = false;
                        if (c.lo == c.hi) {
                            sb.append(sv).append(" == ").append(intLiteral(c.lo, ct));
                        } else {
                            sb.append(sv).append(" >= ").append(intLiteral(c.lo, ct)).append(" and ").append(sv).append(" <= ").append(intLiteral(c.hi, ct));
                        }
                        sb.append(" then goto ").append(caseLabel(c));
                    }
                    sb.append(" end");
                    emit(sb.toString(), s.tok);
                }
            }
            emit("goto " + endTarget, s.tok);
            genStmt(body, true);
            if (!oldHoist) {
                hoistHere.addAll(f.hoisted);
                f.hoisted.clear();
                f.hoisted.addAll(oldHoisted);
                f.hoist = false;
                for (var i = 0; i < hoistHere.size(); i += 100) {
                    var end = Math.min(hoistHere.size(), i + 100);
                    f.out.insert(hoistMark, "local " + String.join(", ", hoistHere.subList(i, end)), s.tok);
                }
            }
            emit("::" + loop.breakLabel + "::", s.tok);
            if (scoped) emit("end", s.tok);
        } finally {
            popLoop();
        }
    }

    void dispatchTree(String sv, List<S> cases, int lo, int hi, String fallback, Token tok) {
        if (hi - lo <= 4) {
            var sb = new StringBuilder();
            for (var i = lo; i < hi; i++) {
                var c = cases.get(i);
                sb.append(i == lo ? "if " : " elseif ").append(sv).append(" == ").append(c.lo).append(" then goto ").append(caseLabel(c));
            }
            sb.append(" end goto ").append(fallback);
            emit(sb.toString(), tok);
            return;
        }
        var mid = (lo + hi) / 2;
        emit("if " + sv + " < " + cases.get(mid).lo + " then", tok);
        dispatchTree(sv, cases, lo, mid, fallback, tok);
        emit("else", tok);
        dispatchTree(sv, cases, mid, hi, fallback, tok);
        emit("end", tok);
    }

    void genBreak(S s) {
        var f = fn();
        if (s.cleanups != null) emitCleanups(s.cleanups);
        if (cxxGen != null && cxxGen.jumpOutOfTry(false)) return;
        if (f.loops.isEmpty()) return;
        var l = f.loops.get(f.loops.size() - 1);
        if (l.luaLoop && !f.flat) {
            emit("do break end", s.tok);
        } else {
            l.usedBreak = true;
            emit("goto " + l.breakLabel, s.tok);
        }
    }

    void genContinue(S s) {
        var f = fn();
        if (s.cleanups != null) emitCleanups(s.cleanups);
        if (cxxGen != null && cxxGen.jumpOutOfTry(true)) return;
        for (var i = f.loops.size() - 1; i >= 0; i--) {
            var l = f.loops.get(i);
            if (l.isSwitch) continue;
            l.usedContinue = true;
            emit("goto " + l.continueLabel, s.tok);
            return;
        }
    }

    void genReturn(S s) {
        if (cxxGen != null) {
            cxxGen.genReturn(s);
            return;
        }
        var f = fn();
        var e = s.e;
        if (e == null || f.f.ret().isVoid()) {
            if (e != null) {
                var eff = exprEffect(e);
                if (eff != null) emit(eff, s.tok);
            }
            emitReturnEpilogue(s.tok);
            emit(f.f.name.equals("main") && f.f.owner == null ? "do return 0 end" : "do return end", s.tok);
            return;
        }
        var ret = f.f.ret();
        if (ret.isRecord()) {
            var src = expr(e);
            emit(copyRecord(ret, "sret", src.s), s.tok);
            emitReturnEpilogue(s.tok);
            emit("do return sret end", s.tok);
            return;
        }
        if (cxxGen != null && ret.isRef()) {
            var a = cxxGen.refValue(e);
            if (f.recursive || !f.vlas.isEmpty()) {
                var t = temp(a, s.tok);
                emitReturnEpilogue(s.tok);
                emit("do return " + t + " end", s.tok);
            } else {
                emit("do return " + a + " end", s.tok);
            }
            return;
        }
        var c = value(e, ret);
        if (f.recursive || !f.vlas.isEmpty()) {
            var t = c.simple ? c.s : temp(c.s, s.tok);
            emitReturnEpilogue(s.tok);
            emit("do return " + t + " end", s.tok);
            return;
        }
        emit("do return " + (c.simple ? c.s : "(" + c.s + ")") + " end", s.tok);
    }

    void emitCleanups(List<S> cleanups) {
        for (var c : cleanups) genStmt(c, false);
    }

    static boolean endsInJump(S s) {
        if (s.body.isEmpty()) return false;
        var last = s.body.get(s.body.size() - 1);
        return last.op == SOp.RETURN || last.op == SOp.BREAK || last.op == SOp.CONTINUE || last.op == SOp.GOTO;
    }

    void genFlat(S body) {
        flatStmt(body);
    }

    String flatLabel(String kind) {
        return kind + "_" + ++fn().labels;
    }

    void flatStmt(@Nullable S s) {
        if (s == null) return;
        var f = fn();
        switch (s.op) {
            case BLOCK -> {
                for (var c : s.body) flatStmt(c);
                if (s.cleanups != null && !endsInJump(s)) emitCleanups(s.cleanups);
            }
            case IF -> {
                var elseL = flatLabel("FE");
                var endL = flatLabel("FI");
                var c = condCode(Objects.requireNonNull(s.e));
                emit("if not (" + c + ") then goto " + elseL + " end", s.tok);
                flatStmt(s.s1);
                emit("goto " + endL, s.tok);
                emit("::" + elseL + "::", s.tok);
                flatStmt(s.s2);
                emit("::" + endL + "::", s.tok);
            }
            case WHILE, FOR -> {
                if (s.op == SOp.FOR && s.s1 != null) flatStmt(s.s1);
                var loop = pushLoop(false);
                loop.luaLoop = false;
                var top = flatLabel("FT");
                try {
                    emit("::" + top + "::", s.tok);
                    emit(STEP, s.tok);
                    if (s.e != null) {
                        var c = condCode(s.e);
                        emit("if not (" + c + ") then goto " + loop.breakLabel + " end", s.tok);
                    }
                    flatStmt(s.op == SOp.FOR ? s.s2 : s.s1);
                    emit("::" + loop.continueLabel + "::", s.tok);
                    if (s.op == SOp.FOR && s.e2 != null) genExprStmt(s.e2, s.tok);
                    emit("goto " + top, s.tok);
                    emit("::" + loop.breakLabel + "::", s.tok);
                } finally {
                    popLoop();
                }
            }
            case DO -> {
                var loop = pushLoop(false);
                loop.luaLoop = false;
                var top = flatLabel("FT");
                try {
                    emit("::" + top + "::", s.tok);
                    emit(STEP, s.tok);
                    flatStmt(s.s1);
                    emit("::" + loop.continueLabel + "::", s.tok);
                    var c = condCode(Objects.requireNonNull(s.e));
                    emit("if " + c + " then goto " + top + " end", s.tok);
                    emit("::" + loop.breakLabel + "::", s.tok);
                } finally {
                    popLoop();
                }
            }
            case SWITCH -> {
                var loop = pushLoop(true);
                try {
                    var cond = value(Objects.requireNonNull(s.e), Objects.requireNonNull(s.e).type);
                    var sv = "sw_" + ++f.tempCounter;
                    f.hoisted.add(sv);
                    emit(sv + " = " + cond.s, s.tok);
                    var cases = s.cases == null ? List.<S>of() : s.cases;
                    S dflt = null;
                    var sb = new StringBuilder();
                    var first = true;
                    var ct = Objects.requireNonNull(s.e).type;
                    for (var c : cases) {
                        if (c.op == SOp.DEFAULT) {
                            dflt = c;
                            continue;
                        }
                        sb.append(first ? "if " : " elseif ");
                        first = false;
                        if (c.lo == c.hi) {
                            sb.append(sv).append(" == ").append(intLiteral(c.lo, ct));
                        } else {
                            sb.append(sv).append(" >= ").append(intLiteral(c.lo, ct)).append(" and ").append(sv).append(" <= ").append(intLiteral(c.hi, ct));
                        }
                        sb.append(" then goto ").append(caseLabel(c));
                    }
                    if (!first) {
                        sb.append(" end");
                        emit(sb.toString(), s.tok);
                    }
                    emit("goto " + (dflt != null ? caseLabel(dflt) : loop.breakLabel), s.tok);
                    flatStmt(s.s1);
                    emit("::" + loop.breakLabel + "::", s.tok);
                } finally {
                    popLoop();
                }
            }
            case BREAK -> {
                if (f.loops.isEmpty()) return;
                if (s.cleanups != null) emitCleanups(s.cleanups);
                emit("goto " + f.loops.get(f.loops.size() - 1).breakLabel, s.tok);
            }
            case CONTINUE -> genContinue(s);
            default -> genStmt(s, false);
        }
    }

    void genInit(Ir.Init init, CType t, String addr, Token tok, boolean local) {
        genInitPlan(init, t, addr, tok, local);
        if (init.after != null) {
            for (var a : init.after) genExprStmt(a, tok);
        }
    }

    void genInitPlan(Ir.Init init, CType t, String addr, Token tok, boolean local) {
        if (init.ctor != null && cxxGen != null) {
            cxxGen.ctorInit(init.ctor, addr, tok);
            return;
        }
        if (init.expr != null && t.isRef() && cxxGen != null) {
            emit("U64[" + addr + "] = " + cxxGen.refValue(init.expr), tok);
            return;
        }
        if (init.expr != null) {
            var e = init.expr;
            if (t.isRecord()) {
                if (cxxGen != null && cxxGen.constructsInPlace(e)) {
                    cxxGen.initFrom(e, t, addr, tok);
                    return;
                }
                var src = expr(e);
                emit(copyRecord(t, addr, src.s), tok);
                return;
            }
            if (t.isArray() && e.op == Op.STR) {
                var sl = (Ir.StrLit) Objects.requireNonNull(e.ref);
                emitStringInit(addr, t, sl.units, tok, local);
                return;
            }
            var v = value(e, t);
            emit(store(t, addr, v), tok);
            return;
        }
        var a = addr;
        if (!isSimpleAddr(a)) a = temp(addr, tok);
        if (init.zero && local) {
            emit(zeroCode(a, t, tok), tok);
        }
        for (var el : init.elems) {
            var at = el.offset == 0 ? a : a + " + " + el.offset;
            if (el.units != null) {
                emitStringInit(at, el.type, el.units, tok, false);
                continue;
            }
            if (el.value == null) continue;
            if (el.bitWidth >= 0) {
                emit(bitfieldStore(at, el.type, el.bitOffset, el.bitWidth, value(el.value, el.type)), tok);
                continue;
            }
            if (el.type.isRecord()) {
                if (cxxGen != null && cxxGen.constructsInPlace(el.value)) {
                    cxxGen.initFrom(el.value, el.type, at, tok);
                    continue;
                }
                var src = expr(el.value);
                emit(copyRecord(el.type, at, src.s), tok);
                continue;
            }
            var v = value(el.value, el.type);
            emit(store(el.type, at, v), tok);
        }
    }

    static boolean isSimpleAddr(String a) {
        return a.matches("[A-Za-z_][A-Za-z0-9_]*|\\d+|fp( \\+ \\d+)?");
    }

    void emitStringInit(String addr, CType t, long[] units, Token tok, boolean clearRest) {
        var es = t.isArray() ? (int) t.elem().size() : 1;
        var n = t.isArray() && t.len >= 0 ? (int) Math.min(units.length, t.len) : units.length;
        if (es == 1) {
            var sb = new StringBuilder();
            for (var i = 0; i < n; i++) sb.append((char) (units[i] & 0xFF));
            emit("L.bytes(" + addr + ", " + luaString(sb.toString()) + ")", tok);
        } else {
            var store = es == 2 ? "M16" : "U32";
            for (var i = 0; i < n; i++) {
                var v = units[i];
                if (es == 2 && v >= 32768) v -= 65536;
                emit(store + "[" + addr + " + " + (long) i * es + "] = " + v, tok);
            }
        }
        if (clearRest && t.isArray() && t.len > n) {
            emit("L.zero(" + addr + " + " + (long) n * es + ", " + (t.len - n) * es + ")", tok);
        }
    }

    String zeroCode(String addr, CType t, Token tok) {
        var size = t.size();
        if (t.isScalar()) return store(t, addr, new Code(zeroOf(t), P_ATOM, t.k == CType.K.BOOL, true));
        return "L.zero(" + addr + ", " + size + ")";
    }

    void genStaticInit() {
        var saved = fn;
        var initFn = new Ir.Func("(init)", CType.func(CType.VOID, List.of(), false, false), new Token(Token.Kind.IDENT, "init", 1, 1, 0, 1));
        initFn.body = new S(SOp.BLOCK, initFn.tok);
        fn = new Fn(initFn, initOut);
        try {
            if (cxxGen != null) cxxGen.preInit();
            for (var s : sema.strings) {
                if (s.elemSize == 1) {
                    var sb = new StringBuilder();
                    for (var u : s.units) sb.append((char) (u & 0xFF));
                    initOut.add("L.bytes(" + s.addr + ", " + luaString(sb.toString()) + ")", null);
                } else {
                    for (var i = 0; i < s.units.length; i++) {
                        var v = s.units[i];
                        var at = s.addr + (long) i * s.elemSize;
                        if (s.elemSize == 2) {
                            initOut.add("M16[" + at + "] = " + (v >= 32768 ? v - 65536 : v), null);
                        } else {
                            initOut.add("U32[" + at + "] = " + v, null);
                        }
                    }
                }
            }
            var ordered = new ArrayList<Ir.Var>();
            if (cxxGen != null) {
                for (var v : sema.globals) {
                    if (v.init != null && Cxx.isConstantPlan(v.init)) ordered.add(v);
                }
                for (var v : sema.globals) {
                    if (v.init == null || !Cxx.isConstantPlan(v.init)) ordered.add(v);
                }
            } else {
                ordered.addAll(sema.globals);
            }
            for (var v : ordered) {
                if (v.init == null || v.runtime != null) continue;
                if (v.luaLocal) {
                    var init = v.init;
                    if (init.expr != null) {
                        var c = value(init.expr, v.type);
                        initOut.add(v.lua + " = " + c.s, null);
                    } else if (!init.elems.isEmpty() && init.elems.get(0).value != null) {
                        var c = value(Objects.requireNonNull(init.elems.get(0).value), v.type);
                        initOut.add(v.lua + " = " + c.s, null);
                    }
                    continue;
                }
                if (!v.memResident) continue;
                genInit(v.init, v.type, Long.toString(v.addr), v.tok, false);
                if (cxxGen != null && v.dtor != null) cxxGen.exitDtor(v);
            }
            if (cxxGen != null) cxxGen.staticInit();
        } finally {
            fn = saved;
        }
    }

    static final int P_OR = 1;
    static final int P_AND = 2;
    static final int P_CMP = 3;
    static final int P_CONCAT = 4;
    static final int P_ADD = 5;
    static final int P_MUL = 6;
    static final int P_UNARY = 7;
    static final int P_POW = 8;
    static final int P_ATOM = 9;

    static final class Code {
        final String s;
        final int prec;
        final boolean bool;
        final boolean simple;
        double lo = Double.NEGATIVE_INFINITY;
        double hi = Double.POSITIVE_INFINITY;
        boolean isCall;
        boolean plain;

        Code(String s, int prec, boolean bool, boolean simple) {
            this.s = s;
            this.prec = prec;
            this.bool = bool;
            this.simple = simple;
        }

        Code bits(int b) {
            if (b >= 63) {
                lo = Double.NEGATIVE_INFINITY;
                hi = Double.POSITIVE_INFINITY;
            } else {
                hi = Math.pow(2, b) - 1;
                lo = -hi;
            }
            return this;
        }

        Code range(double l, double h) {
            lo = l;
            hi = h;
            return this;
        }

        Code rangeOf(Code other) {
            lo = other.lo;
            hi = other.hi;
            return this;
        }

        int bits() {
            var m = Math.max(Math.abs(lo), Math.abs(hi));
            if (Double.isInfinite(m) || Double.isNaN(m)) return 64;
            if (m < 1) return 0;
            return Math.min(64, 64 - Long.numberOfLeadingZeros((long) m));
        }

        @Override
        public String toString() {
            return s;
        }
    }

    static String paren(Code c, int prec) {
        return c.prec < prec ? "(" + c.s + ")" : c.s;
    }

    static Code atom(String s) {
        return new Code(s, P_ATOM, false, true);
    }

    static Code num(String s, int prec) {
        return new Code(s, prec, false, false);
    }

    String zeroOf(CType t) {
        if (t.k == CType.K.BOOL) return "false";
        return "0";
    }

    Code snapshot(Code c, Token tok) {
        if (c.s.matches("-?[0-9.]+|true|false")) return c;
        var t = temp(c.s, tok);
        var r = new Code(t, P_ATOM, c.bool, true);
        r.bits(c.bits());
        r.plain = c.plain;
        return r;
    }

    static final double TWO53D = 9007199254740992.0;

    static double tmin(CType t) {
        var a = t.arith();
        if (a.k == CType.K.BOOL) return 0;
        if (a.isPointer() || a.k == CType.K.NULLPTR || a.k == CType.K.MEMPTR) return 0;
        if (!a.isInteger()) return Double.NEGATIVE_INFINITY;
        if (a.isUnsigned()) return 0;
        return -Math.pow(2, a.bits() - 1);
    }

    static double tmax(CType t) {
        var a = t.arith();
        if (a.k == CType.K.BOOL) return 1;
        if (a.isPointer() || a.k == CType.K.NULLPTR || a.k == CType.K.MEMPTR) return TWO53D;
        if (!a.isInteger()) return Double.POSITIVE_INFINITY;
        if (a.isUnsigned()) return Math.pow(2, a.bits()) - 1;
        return Math.pow(2, a.bits() - 1) - 1;
    }

    static Code typed(Code c, CType t) {
        if (t.isInteger() || t.isPointer()) {
            c.range(tmin(t), tmax(t));
            c.plain = t.isPointer() || t.arith().bits() < 64;
        }
        return c;
    }

    static boolean fits(Code c, CType t) {
        return c.lo >= tmin(t) && c.hi <= tmax(t);
    }

    static boolean exact(Code c) {
        return c.lo > -TWO53D && c.hi < TWO53D;
    }

    Code canon(Code c, CType t) {
        var a = t.arith();
        if (c.bool || !a.isInteger() || a.k == CType.K.BOOL || a.bits() >= 64) return c;
        if (fits(c, a)) return c;
        return wrapInt(c, a.bits(), a.isUnsigned(), 64, null);
    }

    Code simple(Code c, Token tok) {
        if (c.simple) return c;
        var t = temp(c.s, tok);
        var r = new Code(t, P_ATOM, c.bool, true);
        r.bits(c.bits());
        r.plain = c.plain;
        return r;
    }

    String truth(Code c, CType t) {
        if (c.bool) return c.s;
        if (t.k == CType.K.BOOL) return c.s;
        var v = canon(c, t);
        return paren(v, P_CMP + 1) + " ~= 0";
    }

    String condCode(E e) {
        var c = expr(e);
        return truth(c, e.type);
    }

    Code condC(E e) {
        var c = expr(e);
        if (c.bool || e.type.k == CType.K.BOOL) return new Code(c.s, c.prec, true, false);
        return new Code(paren(canon(c, e.type), P_CMP + 1) + " ~= 0", P_CMP, true, false);
    }

    Code numeric(Code c) {
        if (!c.bool) return c;
        return new Code(paren(c, P_AND + 1) + " and 1 or 0", P_OR, false, false).range(0, 1);
    }

    Code value(E e, CType target) {
        var c = expr(e);
        if (target.k == CType.K.BOOL) {
            if (c.bool) return c;
            return new Code(paren(canon(c, e.type), P_CMP + 1) + " ~= 0", P_CMP, true, false);
        }
        return canon(numeric(c), target);
    }

    Code expr(E e) {
        var c = exprInner(e);
        return c;
    }

    String intLiteral(long v, CType t) {
        if (Fold.isUnsigned64(t) && v < 0 || t.bits() >= 64 && (v >= (1L << 53) || v <= -(1L << 53))) {
            var text = Fold.text(v, t);
            return hoistConst((t.isUnsigned() ? "u" : "s") + text, "L.K64(\"" + text + "\", " + (t.isUnsigned() ? "true" : "false") + ")");
        }
        return Long.toString(v);
    }

    Code intConst(long v, CType t) {
        if (t.k == CType.K.BOOL) return new Code(v != 0 ? "true" : "false", P_ATOM, true, true);
        var s = intLiteral(v, t);
        var c = new Code(s, v < 0 ? P_UNARY : P_ATOM, false, true);
        if (Fold.isUnsigned64(t) && v < 0 || v >= (1L << 53) || v <= -(1L << 53)) {
            c.plain = false;
            return c;
        }
        c.range(v, v);
        c.plain = true;
        return c;
    }

    static String floatLiteral(double d) {
        if (Double.isNaN(d)) return "(0/0)";
        if (Double.isInfinite(d)) return d > 0 ? "(1/0)" : "(-1/0)";
        if (d == 0) return "0.0";
        if (d == Math.rint(d) && Math.abs(d) < 1e15) {
            return Long.toString((long) d) + ".0";
        }
        var s = Double.toString(d);
        return s;
    }

    static int typeBits(CType t) {
        var a = t.arith();
        if (a.k == CType.K.BOOL) return 1;
        if (!a.isInteger()) return 64;
        if (a.isSigned()) return a.bits() - 1 + 1;
        return a.bits();
    }

    Code exprInner(E e) {
        switch (e.op) {
            case ICONST -> {
                if (e.type.isError()) return atom("0");
                if (e.type.isFloat()) return atom(floatLiteral(e.i));
                return intConst(e.i, e.type);
            }
            case FCONST -> {
                var s = floatLiteral(e.f);
                return new Code(s, s.startsWith("-") ? P_UNARY : P_ATOM, false, true);
            }
            case STR -> {
                var sl = (Ir.StrLit) Objects.requireNonNull(e.ref);
                return atom(Long.toString(sl.addr)).bits(53);
            }
            case VAR -> {
                return varValue(e);
            }
            case FUNC -> {
                var f = (Ir.Func) Objects.requireNonNull(e.ref);
                return atom(Long.toString(funcAddr(f, e.tok)));
            }
            case ADDR -> {
                return address(Objects.requireNonNull(e.a));
            }
            case DEREF, MEMBER -> {
                return loadLvalue(e);
            }
            case CAST -> {
                return castCode(e);
            }
            case ADD, SUB, MUL, DIV, MOD, SHL, SHR, AND, OR, XOR -> {
                return arithCode(e);
            }
            case NEG, BNOT -> {
                return unaryCode(e);
            }
            case NOT -> {
                var c = expr(Objects.requireNonNull(e.a));
                return new Code("not " + paren(new Code(truth(c, e.a.type), c.bool ? c.prec : P_CMP, true, false), P_UNARY), P_UNARY, true, false);
            }
            case EQ, NE, LT, LE, GT, GE -> {
                return compareCode(e);
            }
            case LAND, LOR -> {
                return logicalCode(e);
            }
            case PADD, PSUB -> {
                return pointerArith(e);
            }
            case PDIFF -> {
                var a = expr(Objects.requireNonNull(e.a));
                var b = expr(Objects.requireNonNull(e.b));
                var size = Math.max(1, e.a.type.elem().size());
                var diff = paren(a, P_ADD) + " - " + paren(b, P_ADD + 1);
                if (size == 1) return num(diff, P_ADD).bits(53);
                return num("(" + diff + ") / " + size, P_MUL).bits(53);
            }
            case ASSIGN -> {
                return assignValue(e);
            }
            case CASSIGN -> {
                return compoundAssignValue(e);
            }
            case PREINC, PREDEC, POSTINC, POSTDEC -> {
                return incDecValue(e);
            }
            case COND -> {
                return condValue(e);
            }
            case COMMA -> {
                var eff = exprEffect(Objects.requireNonNull(e.a));
                if (eff != null) emit(eff, e.tok);
                return expr(Objects.requireNonNull(e.b));
            }
            case CALL, VCALL -> {
                return callCode(e);
            }
            case BUILTIN -> {
                return builtinCode(e);
            }
            case COMPLIT -> {
                var v = (Ir.Var) Objects.requireNonNull(e.s2);
                var addr = varAddr(v);
                genInit((Ir.Init) Objects.requireNonNull(e.ref), e.type, addr, e.tok, true);
                if (e.type.isArray()) return atom(addr);
                if (e.type.isRecord()) return atom(addr);
                return load(e.type, addr);
            }
            case VA_START -> {
                var f = fn();
                var lv = lvalue(Objects.requireNonNull(e.a));
                var nfixed = f.f.params.size();
                emit(lv.set("L.va_start(" + (f.varargs.isEmpty() ? "table.pack(...)" : f.varargs) + ", " + nfixed + ")"), e.tok);
                return atom("");
            }
            case VA_ARG -> {
                var ap = expr(Objects.requireNonNull(e.a));
                var t = e.type;
                if (t.isRecord()) {
                    return new Code("L.va_arg(" + ap.s + ")", P_ATOM, false, false);
                }
                var kind = t.k == CType.K.BOOL ? "b" : t.isFloat() ? "d" : t.isPointer() ? "p" : t.isUnsigned() ? "u" + t.bits() : "i" + t.bits();
                var c = new Code("L.va_arg(" + ap.s + ", \"" + kind + "\")", P_ATOM, t.k == CType.K.BOOL, false);
                c.bits(typeBits(t));
                return c;
            }
            case VA_END -> {
                var ap = expr(Objects.requireNonNull(e.a));
                emit("L.va_end(" + ap.s + ")", e.tok);
                return atom("");
            }
            case VA_COPY -> {
                var lv = lvalue(Objects.requireNonNull(e.a));
                var src = expr(Objects.requireNonNull(e.b));
                emit(lv.set("L.va_copy(" + src.s + ")"), e.tok);
                return atom("");
            }
            case STMTEXPR -> {
                var blk = (S) Objects.requireNonNull(e.ref);
                var f = fn();
                var hoistedHere = !f.hoist;
                String result = null;
                if (e.a != null) {
                    result = newTemp();
                    emit("local " + result, e.tok);
                }
                emit("do", e.tok);
                genStmt(blk, true);
                if (e.a != null) {
                    var v = expr(e.a);
                    emit(result + " = " + v.s, e.tok);
                }
                emit("end", e.tok);
                if (result == null) return atom("");
                var c = new Code(result, P_ATOM, e.type.k == CType.K.BOOL, true);
                if (hoistedHere) c.bits(typeBits(e.type));
                return c;
            }
            case SIZEOF_VLA -> {
                return num(sizeExpr(Objects.requireNonNull(e.t2)), P_MUL).bits(53);
            }
            default -> {
                if (cxxGen != null) return cxxGen.expr(e);
                diags.error(e.tok, "unsupported expression");
                return atom("0");
            }
        }
    }

    long funcAddr(Ir.Func f, Token tok) {
        if (f.runtime != null && !f.defined) {
            var addr = runtimeFuncAddr(f);
            return addr;
        }
        return f.addr;
    }

    private final Map<String, Long> runtimeFuncAddrs = new HashMap<>();

    long runtimeFuncAddr(Ir.Func f) {
        var name = Objects.requireNonNull(f.runtime);
        var a = runtimeFuncAddrs.get(name);
        if (a != null) return a;
        a = TEXT_BASE + 0x80000 + 16L * (runtimeFuncAddrs.size() + 1);
        runtimeFuncAddrs.put(name, a);
        initOut.add("FN[" + a + "] = " + rt(name), null);
        return a;
    }

    String varAddr(Ir.Var v) {
        if (v.runtime != null) return "L.addr_" + v.runtime;
        if (v.byAddr && v.kind == Ir.Var.PARAM) return localName(v);
        if (v.nrvo && fn != null && fn().sret != null) return "sret";
        if (v.isStatic()) {
            if (!v.placed) {
                v.addr = allocData(v.type.size(), v.type.align());
                v.placed = true;
                v.memResident = true;
            }
            return Long.toString(v.addr);
        }
        var vla = vlaNames.get(v);
        if (vla != null) return vla;
        var f = fn();
        if (f.frame.equals("fp")) return v.addr == 0 ? "fp" : "fp + " + v.addr;
        if (f.frame.equals("0")) {
            v.addr = allocData(v.type.size(), v.type.align());
            return Long.toString(v.addr);
        }
        return Long.toString(Long.parseLong(f.frame) + v.addr);
    }

    Code varValue(E e) {
        var v = (Ir.Var) Objects.requireNonNull(e.ref);
        if (v.constValue != null && v.type.cnst && !v.addrTaken && v.type.isInteger() && !v.type.isRef()) {
            return intConst(v.constValue, v.type);
        }
        if (cxxGen != null && (v.type.isRef() || v.aliasOf != null)) return cxxGen.refVar(e, v);
        if (v.type.isArray() || v.type.isRecord()) {
            return atom(varAddr(v)).bits(53);
        }
        if (v.runtime != null) {
            return load(v.type, "L.addr_" + v.runtime);
        }
        if (v.memResident || v.isStatic() && !v.luaLocal) {
            return load(v.type, varAddr(v));
        }
        String name;
        if (v.isStatic()) {
            name = v.lua;
        } else {
            name = localName(v);
        }
        var c = new Code(name, P_ATOM, v.type.k == CType.K.BOOL, true);
        typed(c, v.type);
        var loop = fn == null ? null : fn().loopRanges.get(v);
        if (loop != null) {
            c.range(loop[0], loop[1]);
            c.plain = true;
        }
        return c;
    }

    abstract static class LV {
        abstract Code get();

        abstract String set(String value);

        @Nullable String addr() {
            return null;
        }
    }

    final class LocalLV extends LV {
        final String name;
        final CType type;

        LocalLV(String name, CType type) {
            this.name = name;
            this.type = type;
        }

        @Override
        Code get() {
            return typed(new Code(name, P_ATOM, type.k == CType.K.BOOL, true), type);
        }

        @Override
        String set(String value) {
            return name + " = " + value;
        }
    }

    final class MemLV extends LV {
        final String address;
        final CType type;

        MemLV(String address, CType type) {
            this.address = address;
            this.type = type;
        }

        @Override
        Code get() {
            return load(type, address);
        }

        @Override
        String set(String value) {
            return store(type, address, new Code(value, P_OR, type.k == CType.K.BOOL, false));
        }

        @Override
        String addr() {
            return address;
        }
    }

    final class BitLV extends LV {
        final String address;
        final CType type;
        final int off;
        final int width;

        BitLV(String address, CType type, int off, int width) {
            this.address = address;
            this.type = type;
            this.off = off;
            this.width = width;
        }

        @Override
        Code get() {
            return bitfieldLoad(address, type, off, width);
        }

        @Override
        String set(String value) {
            return bitfieldStore(address, type, off, width, new Code(value, P_OR, type.k == CType.K.BOOL, false));
        }
    }

    LV lvalue(E e) {
        switch (e.op) {
            case VAR -> {
                var v = (Ir.Var) Objects.requireNonNull(e.ref);
                if (cxxGen != null && (v.type.isRef() || v.aliasOf != null)) return cxxGen.refLvalue(e, v);
                if (!v.memResident && !(v.isStatic() && !v.luaLocal) && v.runtime == null) {
                    var name = v.isStatic() ? v.lua : localName(v);
                    return new LocalLV(name, v.type);
                }
                return new MemLV(varAddr(v), v.type);
            }
            case DEREF -> {
                var p = expr(Objects.requireNonNull(e.a));
                var a = p.simple ? p.s : temp(p.s, e.tok);
                return new MemLV(a, e.type);
            }
            case MEMBER -> {
                var f = (Record.Field) Objects.requireNonNull(e.ref);
                var baseAddr = address(Objects.requireNonNull(e.a));
                var b = baseAddr.simple ? baseAddr.s : temp(baseAddr.s, e.tok);
                var addr = f.offset == 0 ? b : addOffset(b, f.offset);
                if (f.bitWidth >= 0) return new BitLV(addr, f.type, f.bitOffset, f.bitWidth);
                return new MemLV(addr, e.type);
            }
            case STR, COMPLIT -> {
                return new MemLV(expr(e).s, e.type);
            }
            case CAST -> {
                return lvalue(Objects.requireNonNull(e.a));
            }
            case COMMA -> {
                var eff = exprEffect(Objects.requireNonNull(e.a));
                if (eff != null) emit(eff, e.tok);
                return lvalue(Objects.requireNonNull(e.b));
            }
            default -> {
                if (cxxGen != null) return cxxGen.lvalue(e);
                var c = expr(e);
                return new MemLV(c.s, e.type);
            }
        }
    }

    static String addOffset(String base, long off) {
        if (off == 0) return base;
        if (base.matches("\\d+")) return Long.toString(Long.parseLong(base) + off);
        var m = base.lastIndexOf(" + ");
        if (m > 0 && base.substring(m + 3).matches("\\d+") && !base.contains("(") && base.indexOf(" + ") == m) {
            return base.substring(0, m) + " + " + (Long.parseLong(base.substring(m + 3)) + off);
        }
        return base + " + " + off;
    }

    Code address(E e) {
        switch (e.op) {
            case VAR -> {
                var v = (Ir.Var) Objects.requireNonNull(e.ref);
                if (cxxGen != null && (v.type.isRef() || v.aliasOf != null)) return cxxGen.refAddress(e, v);
                return atom(varAddr(v)).bits(53);
            }
            case DEREF -> {
                return expr(Objects.requireNonNull(e.a));
            }
            case MEMBER -> {
                var f = (Record.Field) Objects.requireNonNull(e.ref);
                var base = address(Objects.requireNonNull(e.a));
                if (f.offset == 0) return base;
                if (base.simple) return num(addOffset(base.s, f.offset), P_ADD).bits(53);
                return num(paren(base, P_ADD) + " + " + f.offset, P_ADD).bits(53);
            }
            case STR -> {
                return expr(e);
            }
            case FUNC -> {
                return expr(e);
            }
            case COMPLIT -> {
                return expr(e);
            }
            case CALL, VCALL -> {
                return expr(e);
            }
            case COMMA -> {
                var eff = exprEffect(Objects.requireNonNull(e.a));
                if (eff != null) emit(eff, e.tok);
                return address(Objects.requireNonNull(e.b));
            }
            case COND -> {
                return condValue(e);
            }
            case ASSIGN -> {
                if (e.type.isRecord()) return assignValue(e);
                var lv = lvalue(e);
                var a = lv.addr();
                if (a == null) {
                    diags.error(e.tok, "cannot take the address of this expression");
                    return atom("0");
                }
                return atom(a);
            }
            case VA_ARG -> {
                return expr(e);
            }
            case STMTEXPR -> {
                return expr(e);
            }
            default -> {
                if (cxxGen != null) return cxxGen.address(e);
                if (e.type.isRecord()) return expr(e);
                var lv = lvalue(e);
                var a = lv.addr();
                if (a == null) {
                    diags.error(e.tok, "cannot take the address of this expression");
                    return atom("0");
                }
                return atom(a);
            }
        }
    }

    Code loadLvalue(E e) {
        if (e.type.isArray() || e.type.isRecord() || e.type.isFunc()) return address(e);
        if (e.op == Op.MEMBER) {
            var f = (Record.Field) Objects.requireNonNull(e.ref);
            if (f.bitWidth >= 0) {
                var base = address(Objects.requireNonNull(e.a));
                return bitfieldLoad(addOffset(base.simple ? base.s : paren(base, P_ADD), f.offset), f.type, f.bitOffset, f.bitWidth);
            }
            var base = address(Objects.requireNonNull(e.a));
            var addr = base.simple ? addOffset(base.s, f.offset) : f.offset == 0 ? base.s : paren(base, P_ADD) + " + " + f.offset;
            return load(e.type, addr);
        }
        var p = expr(Objects.requireNonNull(e.a));
        return load(e.type, p.s);
    }

    Code load(CType t, String addr) {
        var a = t.arith();
        switch (a.k) {
            case BOOL -> {
                return new Code("M8[" + addr + "] ~= 0", P_CMP, true, false);
            }
            case CHAR, SCHAR -> {
                return typed(new Code("M8[" + addr + "]", P_ATOM, false, false), a);
            }
            case UCHAR, CHAR8 -> {
                return typed(new Code("M8[" + addr + "] % 256", P_MUL, false, false), a);
            }
            case SHORT -> {
                return typed(new Code("M16[" + addr + "]", P_ATOM, false, false), a);
            }
            case USHORT, CHAR16 -> {
                return typed(new Code("M16[" + addr + "] % 65536", P_MUL, false, false), a);
            }
            case INT, WCHAR -> {
                return typed(new Code("I32[" + addr + "]", P_ATOM, false, false), a);
            }
            case UINT, CHAR32 -> {
                return typed(new Code("U32[" + addr + "]", P_ATOM, false, false), a);
            }
            case LONG, LLONG -> {
                return new Code("I64[" + addr + "]", P_ATOM, false, false);
            }
            case ULONG, ULLONG -> {
                return new Code("U64[" + addr + "]", P_ATOM, false, false);
            }
            case INT128, UINT128 -> {
                return new Code("L.load128(" + addr + ", " + (a.k == CType.K.UINT128) + ")", P_ATOM, false, false);
            }
            case FLOAT -> {
                return new Code("F32[" + addr + "]", P_ATOM, false, false);
            }
            case DOUBLE, LDOUBLE -> {
                return new Code("F64[" + addr + "]", P_ATOM, false, false);
            }
            case PTR, NULLPTR, MEMPTR -> {
                return typed(new Code("U64[" + addr + "]", P_ATOM, false, false), a);
            }
            default -> {
                if (t.isRef()) return typed(new Code("U64[" + addr + "]", P_ATOM, false, false), CType.ptr(CType.VOID));
                return atom(addr);
            }
        }
    }

    String store(CType t, String addr, Code v) {
        var a = t.arith();
        switch (a.k) {
            case BOOL -> {
                if (v.s.equals("true")) return "M8[" + addr + "] = 1";
                if (v.s.equals("false")) return "M8[" + addr + "] = 0";
                if (!v.bool) return "M8[" + addr + "] = " + v.s;
                return "M8[" + addr + "] = " + paren(v, P_AND + 1) + " and 1 or 0";
            }
            case CHAR, SCHAR -> {
                return "M8[" + addr + "] = " + v.s;
            }
            case UCHAR, CHAR8 -> {
                if (v.bits() <= 7) return "M8[" + addr + "] = " + v.s;
                if (v.s.matches("\\d+")) {
                    var n = Long.parseLong(v.s);
                    return "M8[" + addr + "] = " + (n >= 128 ? n - 256 : n);
                }
                return "M8[" + addr + "] = (" + v.s + " + 128) % 256 - 128";
            }
            case SHORT -> {
                return "M16[" + addr + "] = " + v.s;
            }
            case USHORT, CHAR16 -> {
                if (v.bits() <= 15) return "M16[" + addr + "] = " + v.s;
                return "M16[" + addr + "] = (" + v.s + " + 32768) % 65536 - 32768";
            }
            case INT, WCHAR -> {
                return "I32[" + addr + "] = " + v.s;
            }
            case UINT, CHAR32 -> {
                return "U32[" + addr + "] = " + v.s;
            }
            case LONG, LLONG -> {
                return "I64[" + addr + "] = " + v.s;
            }
            case ULONG, ULLONG -> {
                return "U64[" + addr + "] = " + v.s;
            }
            case INT128, UINT128 -> {
                return "L.store128(" + addr + ", " + v.s + ")";
            }
            case FLOAT -> {
                return "F32[" + addr + "] = " + v.s;
            }
            case DOUBLE, LDOUBLE -> {
                return "F64[" + addr + "] = " + v.s;
            }
            case PTR, NULLPTR, MEMPTR -> {
                return "U64[" + addr + "] = " + v.s;
            }
            default -> {
                if (t.isRef()) return "U64[" + addr + "] = " + v.s;
                if (t.isRecord()) return copyRecord(t, addr, v.s);
                return "-- store " + t;
            }
        }
    }

    static int unitSize(int off, int width) {
        for (var size = 1; size <= 8; size *= 2) {
            if (off + width <= size * 8) return size;
        }
        return 8;
    }

    Code bitfieldLoad(String addr, CType t, int off, int width) {
        var size = unitSize(off, width);
        var unit = switch (size) {
            case 1 -> "M8[" + addr + "] % 256";
            case 2 -> "M16[" + addr + "] % 65536";
            case 4 -> "U32[" + addr + "]";
            default -> "U64[" + addr + "]";
        };
        String v;
        if (size == 8) {
            v = "L.bits64(" + "U64[" + addr + "], " + off + ", " + width + ")";
        } else {
            var shifted = off == 0 ? "(" + unit + ")" : "((" + unit + ") - (" + unit + ") % " + pow2(off) + ") / " + pow2(off);
            v = "(" + shifted + " % " + pow2(width) + ")";
        }
        if (t.k == CType.K.BOOL) return new Code(v + " ~= 0", P_CMP, true, false);
        if (t.arith().isSigned() && width < 64) {
            var sv = "(" + v + " + " + pow2(width - 1) + ") % " + pow2(width) + " - " + pow2(width - 1);
            return num(sv, P_ADD).bits(width);
        }
        return num(v, P_ATOM).bits(width);
    }

    String bitfieldStore(String addr, CType t, int off, int width, Code v) {
        var size = unitSize(off, width);
        var value = v.bool ? "(" + v.s + " and 1 or 0)" : "(" + v.s + ")";
        if (size == 8) return "U64[" + addr + "] = L.setbits64(U64[" + addr + "], " + off + ", " + width + ", " + value + ")";
        var t2 = switch (size) {
            case 1 -> "M8";
            case 2 -> "M16";
            default -> "U32";
        };
        var read = switch (size) {
            case 1 -> "M8[" + addr + "] % 256";
            case 2 -> "M16[" + addr + "] % 65536";
            default -> "U32[" + addr + "]";
        };
        var oldField = "((" + read + ") - (" + read + ") % " + pow2(off) + ") / " + pow2(off) + " % " + pow2(width);
        var expr = "(" + read + ") + (" + value + " % " + pow2(width) + " - " + oldField + ") * " + pow2(off);
        var full = switch (size) {
            case 1 -> "(" + expr + " + 128) % 256 - 128";
            case 2 -> "(" + expr + " + 32768) % 65536 - 32768";
            default -> expr;
        };
        return "local a_ = " + addr + " " + t2 + "[a_] = " + full.replace(addr, "a_");
    }

    static String pow2(int n) {
        if (n < 53) return Long.toString(1L << n);
        return "2^" + n;
    }

    String copyRecord(CType t, String dst, String src) {
        var r = Objects.requireNonNull(t.rec);
        if (r.size == 0) return "";
        if (cxxGen != null && !r.trivialCopy) return cxxGen.copyRecord(t, dst, src);
        var fnName = copyFuncs.get(r);
        if (fnName == null) {
            fnName = "CP_" + r.id;
            copyFuncs.put(r, fnName);
            helperOut.add("local function " + fnName + "(d, s) " + recordCopyBody(r, "d", "s") + " end", null);
            helperOut.pieces.set(helperOut.pieces.size() - 1, new LuaOut.Piece(fnName + " = function(d, s) " + recordCopyBody(r, "d", "s") + " end", -1, 0));
            forward.add(fnName);
        }
        return fnName + "(" + dst + ", " + src + ")";
    }

    String recordCopyBody(Record r, String d, String s) {
        if (r.isUnion || r.size > 256) return "L.memcpy(" + d + ", " + s + ", " + r.size + ")";
        var sb = new StringBuilder();
        copyFields(r, d, s, 0, sb);
        return sb.toString();
    }

    void copyFields(Record r, String d, String s, long base, StringBuilder sb) {
        if (r.isUnion) {
            sb.append("L.memcpy(").append(d).append(" + ").append(base).append(", ").append(s).append(" + ").append(base)
                .append(", ").append(r.size).append(") ");
            return;
        }
        var doneBits = new HashSet<Long>();
        for (var f : r.fields) {
            var off = base + f.offset;
            if (f.bitWidth >= 0) {
                var unit = unitSize(f.bitOffset, f.bitWidth);
                if (!doneBits.add(off)) continue;
                for (var k = 0; k < unit; k++) {
                    sb.append("M8[").append(d).append(" + ").append(off + k).append("] = M8[").append(s).append(" + ").append(off + k).append("] ");
                }
                continue;
            }
            copyValue(f.type, d, s, off, sb);
        }
        if (cpp && r.polymorphic) {
            sb.append("U64[").append(d).append(" + ").append(base).append("] = U64[").append(s).append(" + ").append(base).append("] ");
        }
    }

    void copyValue(CType t, String d, String s, long off, StringBuilder sb) {
        if (t.isRecord()) {
            copyFields(Objects.requireNonNull(t.rec), d, s, off, sb);
            return;
        }
        if (t.isArray()) {
            if (t.len <= 0) return;
            var es = t.elem().size();
            if (t.len > 16 || t.elem().isRecord()) {
                sb.append("L.memcpy(").append(d).append(" + ").append(off).append(", ").append(s).append(" + ").append(off)
                    .append(", ").append(t.size()).append(") ");
                return;
            }
            for (long i = 0; i < t.len; i++) copyValue(t.elem(), d, s, off + i * es, sb);
            return;
        }
        var table = tableOf(t);
        sb.append(table).append('[').append(d).append(" + ").append(off).append("] = ").append(table).append('[')
            .append(s).append(" + ").append(off).append("] ");
    }

    static String tableOf(CType t) {
        var a = t.arith();
        return switch (a.k) {
            case BOOL, CHAR, SCHAR, UCHAR, CHAR8 -> "M8";
            case SHORT, USHORT, CHAR16 -> "M16";
            case INT, WCHAR -> "I32";
            case UINT, CHAR32 -> "U32";
            case LONG, LLONG -> "I64";
            case FLOAT -> "F32";
            case DOUBLE, LDOUBLE -> "F64";
            default -> "U64";
        };
    }

    Code castCode(E e) {
        var from = Objects.requireNonNull(e.a).type;
        var to = e.type;
        if (to.isVoid()) {
            var eff = exprEffect(e.a);
            if (eff != null) emit(eff, e.tok);
            return atom("");
        }
        var c = expr(e.a);
        return convertCode(c, from, to, e.tok);
    }

    Code convertCode(Code c, CType from, CType to, Token tok) {
        var f = from.arith();
        var t = to.arith();
        if (to.isRecord() || to.isArray()) return c;
        if (t.k == CType.K.BOOL) {
            if (c.bool) return c;
            return new Code(paren(canon(c, f), P_CMP + 1) + " ~= 0", P_CMP, true, false);
        }
        if (c.bool) c = numeric(c);
        if (f.k == CType.K.BOOL) return c;
        if (t.isFloat()) {
            if (f.isFloat()) {
                if (t.k == CType.K.FLOAT && f.k != CType.K.FLOAT) return new Code(rt("fround") + "(" + c.s + ")", P_ATOM, false, false);
                return c;
            }
            if (f.isInteger()) {
                if (f.bits() >= 64) {
                    var r = new Code(rt("tonum64") + "(" + c.s + ")", P_ATOM, false, false);
                    if (t.k == CType.K.FLOAT) return new Code(rt("fround") + "(" + r.s + ")", P_ATOM, false, false);
                    return r;
                }
                var v = canon(c, f);
                if (t.k == CType.K.FLOAT && !(v.lo >= -16777216 && v.hi <= 16777216)) {
                    return new Code(rt("fround") + "(" + v.s + ")", P_ATOM, false, false);
                }
                return new Code(v.s, v.prec, false, v.simple);
            }
            return c;
        }
        if (t.isInteger() || t.isPointer() || t.k == CType.K.NULLPTR || t.k == CType.K.MEMPTR) {
            var tb = t.isPointer() || t.k == CType.K.NULLPTR || t.k == CType.K.MEMPTR ? 64 : t.bits();
            var tu = t.isPointer() || t.isUnsigned();
            if (f.isFloat()) {
                var fnName = switch (tb) {
                    case 8 -> tu ? "d2u8" : "d2i8";
                    case 16 -> tu ? "d2u16" : "d2i16";
                    case 32 -> tu ? "d2u32" : "d2i32";
                    default -> tu ? "d2u64" : "d2i64";
                };
                var r = new Code(rt(fnName) + "(" + c.s + ")", P_ATOM, false, false);
                if (tb < 64) typed(r, t);
                return r;
            }
            if (f.isPointer() || f.k == CType.K.NULLPTR || f.k == CType.K.MEMPTR) {
                if (tb >= 64) {
                    var r = new Code(c.s, c.prec, false, c.simple);
                    r.range(0, TWO53D);
                    r.plain = true;
                    return r;
                }
                return wrapInt(new Code(c.s, c.prec, false, c.simple).range(0, TWO53D), tb, tu, 53, tok);
            }
            if (!f.isInteger()) return c;
            var fb = f.bits();
            var fu = f.isUnsigned();
            if (tb >= 64 || t.isPointer()) {
                if (fb >= 64) {
                    if (fu == tu || t.isPointer() && fu) return c;
                    if (tu && c.lo >= 0 || !tu && c.hi < TWO53D && c.lo >= 0) return c;
                    return new Code(rt(tu ? "tou64" : "tos64") + "(" + c.s + ")", P_ATOM, false, false);
                }
                var v = canon(c, f);
                if (tu && v.lo < 0) {
                    return new Code(rt("tou64") + "(" + v.s + ")", P_ATOM, false, false);
                }
                var r = new Code(v.s, v.prec, false, v.simple).rangeOf(v);
                r.plain = true;
                return r;
            }
            if (fb >= 64 && !(exact(c) && c.plain)) {
                return wrapInt(new Code(c.s, c.prec, false, c.simple), tb, tu, 64, tok);
            }
            return wrapInt(c, tb, tu, fb, tok);
        }
        return c;
    }

    static Code keepBits(Code c, int bits) {
        var r = new Code(c.s, c.prec, c.bool, c.simple);
        r.bits(Math.min(c.bits(), bits));
        r.plain = c.plain;
        return r;
    }

    Code wrapInt(Code c, int bits, boolean unsigned, int fromBits, @Nullable Token tok) {
        var target = intType(bits, unsigned);
        if (fits(c, target)) return c;
        if (c.s.matches("-?\\d+") && c.s.length() < 17) {
            var v = Long.parseLong(c.s);
            return intConst(Fold.normalize(v, target), target);
        }
        var mod = pow2(bits);
        Code r;
        if (unsigned) {
            r = num(paren(c, P_MUL + 1) + " % " + mod, P_MUL);
        } else {
            var half = pow2(bits - 1);
            r = num("(" + paren(c, P_ADD) + " + " + half + ") % " + mod + " - " + half, P_ADD);
        }
        return typed(r, target);
    }

    static boolean mayBeNegative(Code c) {
        return c.lo < 0;
    }

    static CType intType(int bits, boolean unsigned) {
        return switch (bits) {
            case 8 -> unsigned ? CType.UCHAR : CType.SCHAR;
            case 16 -> unsigned ? CType.USHORT : CType.SHORT;
            case 32 -> unsigned ? CType.UINT : CType.INT;
            default -> unsigned ? CType.ULONG : CType.LONG;
        };
    }

    Code unaryCode(E e) {
        var t = e.type.arith();
        var a = numeric(expr(Objects.requireNonNull(e.a)));
        if (t.isFloat()) {
            if (e.op == Op.NEG) return num("-" + paren(a, P_UNARY), P_UNARY);
            return a;
        }
        var bits = t.bits();
        var uns = t.isUnsigned();
        if (bits >= 64) {
            if (e.op == Op.NEG && a.plain && exact(a) && !uns) {
                var r = num("-" + paren(a, P_UNARY), P_UNARY).range(-a.hi, -a.lo);
                r.plain = true;
                return r;
            }
            return call64(e.op == Op.NEG ? uns ? "neg64u" : "neg64s" : uns ? "not64u" : "not64s", a);
        }
        a = canon(a, t);
        if (e.op == Op.NEG) {
            return num("-" + paren(a, P_UNARY), P_UNARY).range(-a.hi, -a.lo);
        }
        if (uns) return num(pow2(bits) + " - 1 - " + paren(a, P_ADD + 1), P_ADD).range(tmax(t) - a.hi, tmax(t) - a.lo);
        return num("-1 - " + paren(a, P_ADD + 1), P_ADD).range(-1 - a.hi, -1 - a.lo);
    }

    Code call64(String name, Code... args) {
        var sb = new StringBuilder(rt(name)).append('(');
        for (var i = 0; i < args.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(args[i].s);
        }
        var c = new Code(sb.append(')').toString(), P_ATOM, false, false);
        c.isCall = true;
        return c;
    }

    Code wrapIfNeeded(Code c, int bits, boolean unsigned, Token tok) {
        if (unsigned) {
            if (c.bits() <= bits && !mayBeNegative(c)) return c;
            return wrapInt(c, bits, true, 64, tok);
        }
        if (c.bits() <= bits - 1) return c;
        return wrapInt(c, bits, false, 64, tok);
    }

    Code arithCode(E e) {
        var t = e.type.arith();
        var ea = Objects.requireNonNull(e.a);
        var eb = Objects.requireNonNull(e.b);
        var a = numeric(expr(ea));
        var mark = fn().out.mark();
        var b = numeric(expr(eb));
        if (fn().out.mark() != mark && !a.simple) {
            var tname = newTemp();
            fn().out.insert(mark, "local " + tname + " = " + a.s, e.tok);
            var na = new Code(tname, P_ATOM, false, true);
            na.bits(a.bits());
            na.plain = a.plain;
            a = na;
        }
        if (t.isFloat()) return floatArith(e.op, a, b, t);
        return intArith(e.op, a, b, t, ea, eb, e.tok);
    }

    Code floatArith(Op op, Code a, Code b, CType t) {
        String s;
        int prec;
        switch (op) {
            case ADD -> {
                s = paren(a, P_ADD) + " + " + paren(b, P_ADD + 1);
                prec = P_ADD;
            }
            case SUB -> {
                s = paren(a, P_ADD) + " - " + paren(b, P_ADD + 1);
                prec = P_ADD;
            }
            case MUL -> {
                s = paren(a, P_MUL) + " * " + paren(b, P_MUL + 1);
                prec = P_MUL;
            }
            case DIV -> {
                s = paren(a, P_MUL) + " / " + paren(b, P_MUL + 1);
                prec = P_MUL;
            }
            default -> {
                s = "0";
                prec = P_ATOM;
            }
        }
        if (t.k == CType.K.FLOAT) return new Code(rt("fround") + "(" + s + ")", P_ATOM, false, false);
        return num(s, prec);
    }

    Code intArith(Op op, Code a, Code b, CType t, E ea, E eb, Token tok) {
        var bits = t.bits();
        var uns = t.isUnsigned();
        if (bits >= 64) return arith64(op, a, b, t, ea, eb, tok);
        switch (op) {
            case ADD, SUB -> {
                var lo = op == Op.ADD ? a.lo + b.lo : a.lo - b.hi;
                var hi = op == Op.ADD ? a.hi + b.hi : a.hi - b.lo;
                if (!(lo > -TWO53D / 4 && hi < TWO53D / 4)) {
                    a = canon(a, t);
                    b = canon(b, t);
                    lo = op == Op.ADD ? a.lo + b.lo : a.lo - b.hi;
                    hi = op == Op.ADD ? a.hi + b.hi : a.hi - b.lo;
                }
                var sym = op == Op.ADD ? " + " : " - ";
                return num(paren(a, P_ADD) + sym + paren(b, P_ADD + 1), P_ADD).range(lo, hi);
            }
            case MUL -> {
                if (!productExact(a, b)) {
                    a = canon(a, t);
                    b = canon(b, t);
                }
                if (productExact(a, b)) {
                    var r = num(paren(a, P_MUL) + " * " + paren(b, P_MUL + 1), P_MUL);
                    var p1 = a.lo * b.lo;
                    var p2 = a.lo * b.hi;
                    var p3 = a.hi * b.lo;
                    var p4 = a.hi * b.hi;
                    return r.range(Math.min(Math.min(p1, p2), Math.min(p3, p4)), Math.max(Math.max(p1, p2), Math.max(p3, p4)));
                }
                var aa = simple(a, tok);
                var bb = simple(b, tok);
                var tname = temp(paren(aa, P_MUL) + " * " + paren(bb, P_MUL + 1), tok);
                emit("if " + tname + " >= 9007199254740992 or " + tname + " <= -9007199254740992 then " + tname + " = "
                    + rt(uns ? "umul32" : "imul32") + "(" + aa.s + ", " + bb.s + ") end", tok);
                return new Code(tname, P_ATOM, false, true).range(-TWO53D + 1, TWO53D - 1);
            }
            case DIV, MOD -> {
                return divMod32(op, canon(a, t), canon(b, t), uns, bits, eb, tok);
            }
            case SHL -> {
                var bc = stripCast(eb);
                a = canon(a, t);
                if (bc.op == Op.ICONST) {
                    var n = (int) (bc.i & 31);
                    var f = Math.pow(2, n);
                    return num(paren(a, P_MUL) + " * " + pow2(n), P_MUL).range(a.lo * f, a.hi * f);
                }
                return typed(new Code(rt(uns ? "shl32u" : "shl32") + "(" + a.s + ", " + canon(b, eb.type).s + ")", P_ATOM, false, false), t);
            }
            case SHR -> {
                var bc = stripCast(eb);
                a = canon(a, t);
                if (bc.op == Op.ICONST) {
                    var n = (int) (bc.i & 31);
                    if (n == 0) return a;
                    var aa = simple(a, tok);
                    var f = Math.pow(2, n);
                    return num("(" + aa.s + " - " + aa.s + " % " + pow2(n) + ") / " + pow2(n), P_MUL)
                        .range(Math.floor(aa.lo / f), Math.floor(aa.hi / f));
                }
                return typed(new Code(rt(uns ? "shr32u" : "shr32") + "(" + a.s + ", " + canon(b, eb.type).s + ")", P_ATOM, false, false), t);
            }
            case AND -> {
                var mask = maskConst(eb);
                if (mask > 0) return num(paren(a, P_MUL) + " % " + (mask + 1), P_MUL).range(0, mask);
                mask = maskConst(ea);
                if (mask > 0) return num(paren(b, P_MUL) + " % " + (mask + 1), P_MUL).range(0, mask);
                var r = new Code("band(" + canon(a, t).s + ", " + canon(b, t).s + ")", P_ATOM, false, false);
                return bitResult(r, uns, bits, t);
            }
            case OR, XOR -> {
                var r = new Code((op == Op.OR ? "bor(" : "bxor(") + canon(a, t).s + ", " + canon(b, t).s + ")", P_ATOM, false, false);
                return bitResult(r, uns, bits, t);
            }
            default -> {
                return atom("0");
            }
        }
    }

    static boolean productExact(Code a, Code b) {
        var m = Math.max(Math.abs(a.lo), Math.abs(a.hi)) * Math.max(Math.abs(b.lo), Math.abs(b.hi));
        return m < TWO53D;
    }

    long maskConst(E e) {
        var c = stripCast(e);
        if (c.op != Op.ICONST) return -1;
        var v = c.i;
        if (v > 0 && (v & (v + 1)) == 0 && v < (1L << 31)) return v;
        return -1;
    }

    Code bitResult(Code r, boolean uns, int bits, CType t) {
        useBit32();
        r.range(0, 4294967295.0);
        if (uns && bits == 32) return r;
        return canon(r, t);
    }

    private boolean bit32Used;

    void useBit32() {
        bit32Used = true;
    }

    Code divMod32(Op op, Code a, Code b, boolean uns, int bits, E eb, Token tok) {
        var bcv = constOf(eb);
        var t = intType(bits, uns);
        if (bcv != null && bcv != 0 && !(bcv == -1 && !uns)) {
            var d = Math.abs(bcv);
            var neg = bcv < 0;
            var aa = simple(a, tok);
            if (uns || !mayBeNegative(aa)) {
                if (op == Op.MOD) return num(paren(aa, P_MUL) + " % " + d, P_MUL).range(0, Math.min(aa.hi, d - 1));
                var q = num("(" + aa.s + " - " + aa.s + " % " + d + ") / " + d, P_MUL).range(Math.floor(aa.lo / d), Math.floor(aa.hi / d));
                if (neg) return num("-" + paren(q, P_UNARY), P_UNARY).range(-q.hi, -q.lo);
                return q;
            }
            var m = "(" + aa.s + " < 0 and " + (-d) + " or " + d + ")";
            if (op == Op.MOD) return num(aa.s + " % " + m, P_MUL).range(-(d - 1), d - 1);
            var q = num("(" + aa.s + " - " + aa.s + " % " + m + ") / " + d, P_MUL).range(-Math.ceil(Math.abs(aa.lo) / d) - 1, Math.ceil(Math.abs(aa.hi) / d) + 1);
            if (neg) return num("-" + paren(q, P_UNARY), P_UNARY).range(-q.hi, -q.lo);
            return q;
        }
        var name = (op == Op.DIV ? "div" : "mod") + "32" + (uns ? "u" : "");
        var r = new Code(rt(name) + "(" + a.s + ", " + b.s + ")", P_ATOM, false, false);
        if (op == Op.DIV && !uns) return r.range(-2147483648.0, 2147483648.0);
        return typed(r, t);
    }

    Code arith64(Op op, Code a, Code b, CType t, E ea, E eb, Token tok) {
        var uns = t.isUnsigned();
        var su = uns ? "u" : "s";
        switch (op) {
            case ADD, SUB -> {
                var rb = Math.max(a.bits(), b.bits()) + 1;
                var sym = op == Op.ADD ? " + " : " - ";
                if (rb <= 52 && (!uns || op == Op.ADD)) {
                    var r = num(paren(a, P_ADD) + sym + paren(b, P_ADD + 1), P_ADD);
                    r.bits(rb);
                    r.plain = true;
                    return r;
                }
                var aa = simple(a, tok);
                var bb = simple(b, tok);
                var tname = temp(paren(aa, P_ADD) + sym + paren(bb, P_ADD + 1), tok);
                var check = uns ? tname + " >= 9007199254740992 or " + tname + " < 0" : tname + " >= 9007199254740992 or " + tname + " <= -9007199254740992";
                emit("if " + check + " then " + tname + " = " + rt((op == Op.ADD ? "add64" : "sub64") + su) + "(" + aa.s + ", " + bb.s + ") end", tok);
                return new Code(tname, P_ATOM, false, true);
            }
            case MUL -> {
                var rb = a.bits() + b.bits();
                if (rb <= 52) {
                    var r = num(paren(a, P_MUL) + " * " + paren(b, P_MUL + 1), P_MUL);
                    r.bits(rb);
                    r.plain = true;
                    return r;
                }
                var aa = simple(a, tok);
                var bb = simple(b, tok);
                var tname = temp(paren(aa, P_MUL) + " * " + paren(bb, P_MUL + 1), tok);
                var check = uns ? tname + " >= 9007199254740992 or " + tname + " < 0" : tname + " >= 9007199254740992 or " + tname + " <= -9007199254740992";
                emit("if " + check + " then " + tname + " = " + rt("mul64" + su) + "(" + aa.s + ", " + bb.s + ") end", tok);
                return new Code(tname, P_ATOM, false, true);
            }
            case DIV, MOD -> {
                var bcv = constOf(eb);
                var bc = new E(Op.ICONST, t, tok);
                bc.i = bcv == null ? 0 : bcv;
                if (bcv == null) bc = stripCast(eb);
                if (op == Op.MOD && bc.op == Op.ICONST && bc.i > 0 && bc.i < (1L << 53)) {
                    var inner = stripCast(ea);
                    var aa = simple(a, tok);
                    if (aa.plain && aa.bits() <= 53) {
                        if (uns) return num(paren(aa, P_MUL) + " % " + bc.i, P_MUL).bits(64 - Long.numberOfLeadingZeros(bc.i));
                        return num(aa.s + " % (" + aa.s + " < 0 and " + (-bc.i) + " or " + bc.i + ")", P_MUL).bits(64 - Long.numberOfLeadingZeros(bc.i));
                    }
                    var tname = temp(aa.s + " % " + bc.i, tok);
                    if (!uns) emit("if " + tname + " ~= 0 and " + aa.s + " < 0 then " + tname + " = " + tname + " - " + bc.i + " end", tok);
                    var r = new Code(tname, P_ATOM, false, true);
                    r.bits(64 - Long.numberOfLeadingZeros(bc.i));
                    r.plain = true;
                    if (inner.op == Op.MUL) {
                        return r;
                    }
                    return r;
                }
                if (op == Op.DIV && bc.op == Op.ICONST && bc.i > 0 && bc.i < (1L << 53) && a.plain && a.bits() <= 53) {
                    var aa = simple(a, tok);
                    var d = bc.i;
                    if (uns) return num("(" + aa.s + " - " + aa.s + " % " + d + ") / " + d, P_MUL).bits(aa.bits());
                    return num("(" + aa.s + " - " + aa.s + " % (" + aa.s + " < 0 and " + (-d) + " or " + d + ")) / " + d, P_MUL).bits(aa.bits());
                }
                var r = call64((op == Op.DIV ? "div64" : "mod64") + su, a, b);
                r.bits(64);
                return r;
            }
            case SHL -> {
                var bc = stripCast(eb);
                if (bc.op == Op.ICONST) {
                    var n = (int) (bc.i & 63);
                    if (a.bits() + n <= 52 && !uns) {
                        var r = num(paren(a, P_MUL) + " * " + pow2(n), P_MUL);
                        r.bits(a.bits() + n);
                        r.plain = true;
                        return r;
                    }
                    if (a.bits() + n <= 52 && uns && !mayBeNegative(a)) {
                        var r = num(paren(a, P_MUL) + " * " + pow2(n), P_MUL);
                        r.bits(a.bits() + n);
                        r.plain = true;
                        return r;
                    }
                }
                return call64("shl64" + su, a, b);
            }
            case SHR -> {
                var bc = stripCast(eb);
                if (bc.op == Op.ICONST && a.plain && a.bits() <= 53) {
                    var n = (int) (bc.i & 63);
                    if (n == 0) return a;
                    var aa = simple(a, tok);
                    var r = num("(" + aa.s + " - " + aa.s + " % " + pow2(n) + ") / " + pow2(n), P_MUL);
                    r.bits(Math.max(1, aa.bits() - n));
                    r.plain = true;
                    return r;
                }
                return call64("shr64" + su, a, b);
            }
            case AND -> {
                var mask = maskConst(eb);
                if (mask > 0) {
                    var r = num(paren(a, P_MUL) + " % " + (mask + 1), P_MUL);
                    r.bits(Long.numberOfTrailingZeros(mask + 1));
                    r.plain = true;
                    return r;
                }
                return call64("band64" + su, a, b);
            }
            case OR -> {
                return call64("bor64" + su, a, b);
            }
            case XOR -> {
                return call64("bxor64" + su, a, b);
            }
            default -> {
                return atom("0");
            }
        }
    }

    Code compareCode(E e) {
        var ea = Objects.requireNonNull(e.a);
        var eb = Objects.requireNonNull(e.b);
        var a = canon(numeric(expr(ea)), ea.type);
        var mark = fn().out.mark();
        var b = canon(numeric(expr(eb)), eb.type);
        if (fn().out.mark() != mark && !a.simple) {
            var tname = newTemp();
            fn().out.insert(mark, "local " + tname + " = " + a.s, e.tok);
            a = new Code(tname, P_ATOM, false, true);
        }
        var sym = switch (e.op) {
            case EQ -> " == ";
            case NE -> " ~= ";
            case LT -> " < ";
            case LE -> " <= ";
            case GT -> " > ";
            default -> " >= ";
        };
        if (ea.type.k == CType.K.BOOL && eb.type.k == CType.K.BOOL) {
            var la = expr(ea);
            var lb = expr(eb);
            if (la.bool && lb.bool && (e.op == Op.EQ || e.op == Op.NE)) {
                return new Code(paren(la, P_CMP + 1) + sym + paren(lb, P_CMP + 1), P_CMP, true, false);
            }
        }
        return new Code(paren(a, P_CMP + 1) + sym + paren(b, P_CMP + 1), P_CMP, true, false);
    }

    Code logicalCode(E e) {
        var ea = Objects.requireNonNull(e.a);
        var eb = Objects.requireNonNull(e.b);
        var as = condC(ea);
        var a = as.s;
        var f = fn();
        var mark = f.out.mark();
        var temps = f.tempCounter;
        var bs = condC(eb);
        var b = bs.s;
        if (f.out.mark() == mark) {
            var op = e.op == Op.LAND ? " and " : " or ";
            var prec = e.op == Op.LAND ? P_AND : P_OR;
            return new Code(paren(as, prec) + op + paren(bs, prec + 1), prec, true, false);
        }
        var moved = new ArrayList<LuaOut.Piece>(f.out.pieces.subList(mark, f.out.pieces.size()));
        while (f.out.pieces.size() > mark) f.out.pieces.remove(f.out.pieces.size() - 1);
        var tname = newTemp();
        emit("local " + tname + " = " + a, e.tok);
        emit(e.op == Op.LAND ? "if " + tname + " then" : "if not " + tname + " then", e.tok);
        f.out.pieces.addAll(moved);
        emit(tname + " = " + b, e.tok);
        emit("end", e.tok);
        if (temps < 0) f.tempCounter = temps;
        return new Code(tname, P_ATOM, true, true);
    }

    Code condValue(E e) {
        var f = fn();
        var condC = condC(Objects.requireNonNull(e.a));
        var cond = condC.prec >= P_CMP ? condC.s : "(" + condC.s + ")";
        var t = e.type;
        var record = t.isRecord();
        var mark = f.out.mark();
        var eb = Objects.requireNonNull(e.b);
        var ec = Objects.requireNonNull(e.c);
        var aThrows = eb.op == Op.THROW;
        var bThrows = ec.op == Op.THROW;
        var a = aThrows ? expr(eb) : record ? address(eb) : value(eb, t);
        var mid = f.out.mark();
        var b = bThrows ? expr(ec) : record ? address(ec) : value(ec, t);
        var end = f.out.mark();
        if (aThrows || bThrows) {
            var aStmts = new ArrayList<LuaOut.Piece>(f.out.pieces.subList(mark, mid));
            var bStmts = new ArrayList<LuaOut.Piece>(f.out.pieces.subList(mid, end));
            while (f.out.pieces.size() > mark) f.out.pieces.remove(f.out.pieces.size() - 1);
            var tname = newTemp();
            emit("local " + tname, e.tok);
            emit("if " + cond + " then", e.tok);
            f.out.pieces.addAll(aStmts);
            if (!aThrows) emit(tname + " = " + a.s, e.tok);
            emit("else", e.tok);
            f.out.pieces.addAll(bStmts);
            if (!bThrows) emit(tname + " = " + b.s, e.tok);
            emit("end", e.tok);
            var kept = aThrows ? b : a;
            var r = new Code(tname, P_ATOM, kept.bool, true);
            r.range(kept.lo, kept.hi);
            return r;
        }
        if (mark == end && !a.bool && !(t.k == CType.K.BOOL)) {
            var r = new Code(paren(new Code(cond, P_CMP, true, false), P_AND + 1) + " and " + paren(a, P_AND + 1) + " or " + paren(b, P_OR + 1), P_OR, false, false);
            r.range(Math.min(a.lo, b.lo), Math.max(a.hi, b.hi));
            r.plain = a.plain && b.plain;
            return r;
        }
        var aStmts = new ArrayList<LuaOut.Piece>(f.out.pieces.subList(mark, mid));
        var bStmts = new ArrayList<LuaOut.Piece>(f.out.pieces.subList(mid, end));
        while (f.out.pieces.size() > mark) f.out.pieces.remove(f.out.pieces.size() - 1);
        var tname = newTemp();
        emit("local " + tname, e.tok);
        emit("if " + cond + " then", e.tok);
        f.out.pieces.addAll(aStmts);
        emit(tname + " = " + a.s, e.tok);
        emit("else", e.tok);
        f.out.pieces.addAll(bStmts);
        emit(tname + " = " + b.s, e.tok);
        emit("end", e.tok);
        var r = new Code(tname, P_ATOM, a.bool && b.bool, true);
        r.range(Math.min(a.lo, b.lo), Math.max(a.hi, b.hi));
        return r;
    }

    Code pointerArith(E e) {
        var ptr = expr(Objects.requireNonNull(e.a));
        var mark = fn().out.mark();
        var idx = numeric(expr(Objects.requireNonNull(e.b)));
        if (fn().out.mark() != mark && !ptr.simple) {
            var tname = newTemp();
            fn().out.insert(mark, "local " + tname + " = " + ptr.s, e.tok);
            ptr = new Code(tname, P_ATOM, false, true);
        }
        var elem = e.a.type.elem();
        var size = elem.isVoid() || elem.isFunc() ? 1 : elem.size();
        String scaled;
        var sizeCode = elem.isArray() && (elem.len == -2 || elem.base != null && elem.base.len == -2) ? sizeExpr(elem) : null;
        if (sizeCode != null) {
            scaled = paren(idx, P_MUL) + " * " + sizeCode;
        } else if (idx.s.matches("-?\\d+")) {
            var n = Long.parseLong(idx.s) * size;
            if (n == 0) return ptr;
            if (e.op == Op.PADD) {
                if (ptr.s.matches("\\d+")) return atom(Long.toString(Long.parseLong(ptr.s) + n)).bits(53);
                if (n < 0) return num(paren(ptr, P_ADD) + " - " + (-n), P_ADD).bits(53);
                return num(paren(ptr, P_ADD) + " + " + n, P_ADD).bits(53);
            }
            if (ptr.s.matches("\\d+")) return atom(Long.toString(Long.parseLong(ptr.s) - n)).bits(53);
            return num(paren(ptr, P_ADD) + " - " + n, P_ADD).bits(53);
        } else {
            scaled = size == 1 ? paren(idx, P_ADD + 1) : paren(idx, P_MUL) + " * " + size;
        }
        var sym = e.op == Op.PADD ? " + " : " - ";
        var r = num(paren(ptr, P_ADD) + sym + (e.op == Op.PSUB ? "(" + scaled + ")" : scaled), P_ADD);
        r.bits(53);
        r.plain = true;
        return r;
    }

    String assignStmt(E e) {
        var l = Objects.requireNonNull(e.a);
        var r = Objects.requireNonNull(e.b);
        if (e.type.isRecord()) {
            var dst = address(l);
            var d = dst.simple ? dst.s : temp(dst.s, e.tok);
            var src = expr(r);
            return copyRecord(e.type, d, src.s);
        }
        var lv = lvalue(l);
        var v = value(r, l.type);
        return lv.set(v.s);
    }

    Code assignValue(E e) {
        var l = Objects.requireNonNull(e.a);
        var r = Objects.requireNonNull(e.b);
        if (e.type.isRecord()) {
            var dst = address(l);
            var d = dst.simple ? dst.s : temp(dst.s, e.tok);
            var src = expr(r);
            emit(copyRecord(e.type, d, src.s), e.tok);
            return atom(d);
        }
        var lv = lvalue(l);
        var v = value(r, l.type);
        var sv = simple(v, e.tok);
        emit(lv.set(sv.s), e.tok);
        return sv;
    }

    String compoundAssignStmt(E e, boolean wantValue) {
        var l = Objects.requireNonNull(e.a);
        var lv = lvalue(l);
        var cur = lv.get();
        var nv = compoundNew(e, cur);
        if (wantValue) {
            var sv = simple(nv, e.tok);
            emit(lv.set(sv.s), e.tok);
            lastCompound = sv;
            return "";
        }
        return lv.set(nv.s);
    }

    private @Nullable Code lastCompound;

    Code compoundAssignValue(E e) {
        compoundAssignStmt(e, true);
        return Objects.requireNonNull(lastCompound);
    }

    Code compoundNew(E e, Code cur) {
        var l = Objects.requireNonNull(e.a);
        var lt = l.type;
        var ct = Objects.requireNonNull(e.t2);
        var op = Objects.requireNonNull(Sema.binOp(Objects.requireNonNull(e.s)));
        if (lt.isPointer()) {
            var idx = numeric(expr(Objects.requireNonNull(e.b)));
            var size = lt.elem().isVoid() ? 1 : lt.elem().size();
            var scaled = size == 1 ? paren(idx, P_ADD + 1) : paren(idx, P_MUL) + " * " + size;
            var s = paren(cur, P_ADD) + (op == Op.ADD ? " + " : " - ") + (op == Op.SUB ? "(" + scaled + ")" : scaled);
            return num(s, P_ADD).bits(53);
        }
        var curC = convertCode(cur, lt, ct, e.tok);
        var b = numeric(expr(Objects.requireNonNull(e.b)));
        Code r;
        var fake = new E(op, ct, e.tok);
        fake.a = l;
        fake.b = e.b;
        if (ct.isFloat()) {
            r = floatArith(op, curC, b, ct);
        } else {
            r = intArith(op, curC, b, ct, l, Objects.requireNonNull(e.b), e.tok);
        }
        return convertCode(r, ct, lt, e.tok);
    }

    String incDecStmt(E e) {
        var l = Objects.requireNonNull(e.a);
        var lv = lvalue(l);
        var cur = lv.get();
        var nv = incDecNew(e, cur);
        return lv.set(nv.s);
    }

    Code incDecNew(E e, Code cur) {
        var t = e.type;
        var inc = e.op == Op.PREINC || e.op == Op.POSTINC;
        if (t.k == CType.K.BOOL) {
            return inc ? atomBool("true") : new Code("not " + paren(cur, P_UNARY), P_UNARY, true, false);
        }
        if (t.isPointer()) {
            var size = t.elem().isVoid() ? 1 : t.elem().size();
            var r = num(paren(cur, P_ADD) + (inc ? " + " : " - ") + size, P_ADD);
            r.bits(53);
            return r;
        }
        if (t.isFloat()) {
            var s = paren(cur, P_ADD) + (inc ? " + 1" : " - 1");
            if (t.k == CType.K.FLOAT) return new Code(rt("fround") + "(" + s + ")", P_ATOM, false, false);
            return num(s, P_ADD);
        }
        var a = t.arith();
        var bits = a.bits();
        var uns = a.isUnsigned();
        if (bits >= 64) {
            var one = atom("1").bits(1);
            var c = simple(cur, e.tok);
            var tname = temp(paren(c, P_ADD) + (inc ? " + 1" : " - 1"), e.tok);
            var check = uns ? tname + " >= 9007199254740992 or " + tname + " < 0" : tname + " >= 9007199254740992 or " + tname + " <= -9007199254740992";
            emit("if " + check + " then " + tname + " = " + rt((inc ? "add64" : "sub64") + (uns ? "u" : "s")) + "(" + c.s + ", " + one.s + ") end", e.tok);
            return new Code(tname, P_ATOM, false, true);
        }
        var s = paren(cur, P_ADD) + (inc ? " + 1" : " - 1");
        var r = num(s, P_ADD);
        r.bits(cur.bits() + 1);
        if (uns) return wrapInt(r, bits, true, 64, e.tok);
        if (bits == 32) {
            return num("(" + s + (inc ? " + 2147483648) % 4294967296 - 2147483648" : " + 2147483648) % 4294967296 - 2147483648"), P_ADD).bits(32);
        }
        return wrapIfNeeded(r, bits, false, e.tok);
    }

    static Code atomBool(String s) {
        return new Code(s, P_ATOM, true, true);
    }

    Code incDecValue(E e) {
        var l = Objects.requireNonNull(e.a);
        var lv = lvalue(l);
        var post = e.op == Op.POSTINC || e.op == Op.POSTDEC;
        var got = lv.get();
        var cur = post ? snapshot(got, e.tok) : simple(got, e.tok);
        var nv = incDecNew(e, cur);
        if (post) {
            emit(lv.set(nv.s), e.tok);
            return cur;
        }
        var sv = simple(nv, e.tok);
        emit(lv.set(sv.s), e.tok);
        return sv;
    }

    List<String> args(E[] args, @Nullable CType[] types, Token tok) {
        var out = new ArrayList<String>();
        var codes = new ArrayList<Code>();
        var marks = new ArrayList<Integer>();
        var f = fn();
        for (var i = 0; i < args.length; i++) {
            var a = args[i];
            var mark = f.out.mark();
            Code c;
            var t = i < types.length && types[i] != null ? types[i] : a.type;
            if (a.type.isRecord()) {
                c = address(a);
            } else if (cxxGen != null && t.isRef()) {
                c = atom(cxxGen.refValue(a));
            } else {
                c = value(a, t);
            }
            if (f.out.mark() != mark) {
                for (var j = 0; j < codes.size(); j++) {
                    var prev = codes.get(j);
                    if (!prev.simple) {
                        var tname = newTemp();
                        f.out.insert(mark, "local " + tname + " = " + prev.s, tok);
                        mark++;
                        var nc = new Code(tname, P_ATOM, prev.bool, true);
                        codes.set(j, nc);
                    }
                }
            }
            codes.add(c);
            marks.add(mark);
        }
        for (var c : codes) out.add(c.s);
        return out;
    }

    Code callCode(E e) {
        return callCode(e, null);
    }

    Code callCode(E e, @Nullable String dstOverride) {
        var direct = (Ir.Func) e.ref;
        var ft = direct != null ? direct.type : Objects.requireNonNull(e.a).type.elem();
        var method = direct != null && direct.owner != null && !direct.isStaticMember;
        var params = ft.params == null ? new CType[0] : ft.params;
        if (direct != null && direct.runtime != null && !direct.defined) {
            var special = Intrinsics.call(this, direct, e);
            if (special != null) return special;
        }
        String target;
        if (e.op == Op.VCALL) {
            target = "";
        } else if (direct != null) {
            if (direct.runtime != null && !direct.defined) {
                target = rt(direct.runtime);
            } else {
                target = direct.lua;
                if (target.isEmpty()) {
                    diags.error(e.tok, "undefined reference to `" + direct.name + "'");
                    target = "nil";
                }
            }
        } else {
            var p = expr(Objects.requireNonNull(e.a));
            target = "FN[" + p.s + "]";
        }
        @Nullable CType[] types = new CType[e.args.length];
        var shift = method ? 1 : 0;
        for (var i = 0; i < types.length; i++) {
            var pi = i - shift;
            types[i] = pi >= 0 && pi < params.length ? params[pi] : null;
        }
        var argCodes = args(e.args, types, e.tok);
        if (e.op == Op.VCALL) {
            var self = argCodes.get(0);
            if (!isSimpleAddr(self)) {
                self = temp(self, e.tok);
                argCodes.set(0, self);
            }
            target = "VT[U64[" + self + "]][" + e.i + "]";
        }
        var ret = e.type;
        if (ret.isRecord()) {
            var tv = (Ir.Var) e.s2;
            String dst;
            if (dstOverride != null) {
                dst = dstOverride;
            } else if (tv != null) {
                dst = varAddr(tv);
            } else {
                dst = "L.alloc(" + ret.size() + ")";
            }
            argCodes.add(0, dst);
            emit(target + "(" + String.join(", ", argCodes) + ")", e.tok);
            if (e.c != null && cxxGen != null) cxxGen.setFlag(e.c);
            return atom(dst);
        }
        var c = new Code(target + "(" + String.join(", ", argCodes) + ")", P_ATOM, ret.k == CType.K.BOOL, false);
        c.isCall = true;
        typed(c, ret);
        c.plain = !ret.isInteger() || ret.bits() < 64;
        return c;
    }

    Code builtinCode(E e) {
        var name = Objects.requireNonNull(e.s);
        var r = Intrinsics.builtin(this, name, e);
        if (r != null) return r;
        var argCodes = args(e.args, new CType[e.args.length], e.tok);
        var c = new Code(rt(name) + "(" + String.join(", ", argCodes) + ")", P_ATOM, e.type.k == CType.K.BOOL, false);
        c.isCall = true;
        typed(c, e.type);
        return c;
    }

    Code codeFor(String s, CType t) {
        var c = new Code(s, P_ATOM, t.k == CType.K.BOOL, false);
        typed(c, t);
        return c;
    }

    void emitStmt(String s, @Nullable Token tok) {
        emit(s, tok);
    }

    String tempFor(String value, Token tok) {
        return temp(value, tok);
    }
}
