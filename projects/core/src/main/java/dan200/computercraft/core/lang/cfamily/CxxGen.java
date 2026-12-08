// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.cfamily.Ir.E;
import dan200.computercraft.core.lang.cfamily.Ir.Op;
import dan200.computercraft.core.lang.cfamily.Ir.S;
import dan200.computercraft.core.lang.cfamily.Ir.SOp;
import dan200.computercraft.core.lang.cfamily.LuaGen.Code;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

final class CxxGen {
    private final LuaGen g;
    private final Cxx cx;
    private int ids;
    private final ArrayList<String> handlers = new ArrayList<>();

    CxxGen(LuaGen g) {
        this.g = g;
        this.cx = Objects.requireNonNull(g.sema.cxx);
    }

    static final class TryCtx {
        int loopBase;
        boolean usedReturn;
        boolean usedBreak;
        boolean usedContinue;
    }

    private static Code atom(String s) {
        return new Code(s, LuaGen.P_ATOM, false, true);
    }

    private void emit(String code, @Nullable Token tok) {
        g.emitStmt(code, tok);
    }

    private String temp(String value, Token tok) {
        return g.tempFor(value, tok);
    }

    private String simple(String code, Token tok) {
        if (LuaGen.isSimpleAddr(code)) return code;
        return temp(code, tok);
    }

    String headerLocals() {
        return "local VT, TI, CS = L.VT, L.TI, L.CS ";
    }

    void preInit() {
        var out = g.initOut;
        var whatSlot = -1;
        var exc = cx.tm.stdRecord("exception");
        if (exc != null) {
            var ws = exc.methods.get("what");
            if (ws != null && !ws.isEmpty()) whatSlot = ws.get(0).vslot;
        }
        for (var r : cx.cls.polymorphic) {
            if (r.vtableUsed) cx.typeInfo(CType.record(r));
        }
        var tis = new ArrayList<>(cx.typeInfos.values());
        for (var ti : tis) {
            var sb = new StringBuilder("TI[").append(ti.id).append("] = {name = ").append(LuaGen.luaString(ti.name))
                .append(", disp = ").append(LuaGen.luaString(ti.display));
            var t = ti.type;
            if (exc != null && t.isRecord() && t.rec != null) {
                var path = Cxx.basePath(t.rec, exc);
                if (path != null && whatSlot >= 0) sb.append(", exc = ").append(Cxx.pathOffset(path)).append(", what = ").append(whatSlot);
            }
            if (ti.object != null && ti.object.placed) sb.append(", tio = ").append(ti.object.addr);
            if (t.isPointer()) sb.append(", isptr = true");
            sb.append('}');
            out.add(sb.toString(), null);
        }
        for (var ti : tis) {
            var t = ti.type;
            if (t.isRecord() && t.rec != null && !t.rec.bases.isEmpty()) {
                var sb = new StringBuilder("TI[").append(ti.id).append("].bases = {");
                for (var b : t.rec.bases) {
                    var bti = cx.typeInfo(CType.record(b.rec));
                    sb.append("{TI[").append(bti.id).append("], ").append(b.offset).append(", ").append(b.access <= Cxx.PUBLIC).append("}, ");
                }
                out.add(sb.append('}').toString(), null);
            }
            if (t.isPointer()) {
                var pti = cx.typeInfo(t.elem().unqual());
                out.add("TI[" + ti.id + "].ptr = TI[" + pti.id + "]", null);
            }
        }
        if (cx.typeInfos.size() > tis.size()) {
            for (var ti : cx.typeInfos.values()) {
                if (tis.contains(ti)) continue;
                out.add("TI[" + ti.id + "] = {name = " + LuaGen.luaString(ti.name) + ", disp = " + LuaGen.luaString(ti.display) + "}", null);
            }
        }
        for (var r : cx.cls.polymorphic) {
            if (!r.vtableUsed) continue;
            var cti = cx.typeInfo(CType.record(r));
            for (var o : r.vtables) {
                var vt = (CxxSyms.Vtable) o;
                var sb = new StringBuilder("VT[").append(vt.id).append("] = {top = ").append(vt.offset).append(", ti = TI[").append(cti.id).append(']');
                if (cti.object != null && cti.object.placed) sb.append(", tio = ").append(cti.object.addr);
                for (var i = 0; i < vt.entries.size(); i++) {
                    var f = vt.entries.get(i);
                    sb.append(", [").append(i).append("] = ");
                    if (f == null || f.lua.isEmpty()) {
                        sb.append("L.cxx_pure");
                    } else if (vt.adjust.get(i) != 0) {
                        var adj = vt.adjust.get(i);
                        if (f.ret().isRecord()) {
                            sb.append("function(sret, this, ...) return ").append(f.lua).append("(sret, this - ").append(adj).append(", ...) end");
                        } else {
                            sb.append("function(this, ...) return ").append(f.lua).append("(this - ").append(adj).append(", ...) end");
                        }
                    } else {
                        sb.append(f.lua);
                    }
                }
                out.add(sb.append('}').toString(), null);
            }
        }
    }

    void staticInit() {
        for (var o : cx.cls.staticTempDtors) {
            var d = (Ir.Func) o[0];
            var v = (Ir.Var) o[1];
            if (d.lua.isEmpty()) continue;
            g.initOut.add("L.atexit_list[#L.atexit_list + 1] = function() " + d.lua + "(" + g.varAddr(v) + ") end", null);
        }
    }

    void exitDtor(Ir.Var v) {
        var d = Objects.requireNonNull(v.dtor);
        if (d.lua.isEmpty()) return;
        var addr = g.varAddr(v);
        if (v.type.isArray()) {
            var et = Cxx.baseElem(v.type);
            var n = Cxx.elemCount(v.type);
            g.initOut.add("L.atexit_list[#L.atexit_list + 1] = function() for k = " + (n - 1) + ", 0, -1 do " + d.lua + "(" + addr + " + k * " + et.size() + ") end end", null);
        } else {
            g.initOut.add("L.atexit_list[#L.atexit_list + 1] = function() " + d.lua + "(" + addr + ") end", null);
        }
    }

    void stmt(S s) {
        if (s.op == SOp.TRY) {
            genTry(s);
            return;
        }
        g.diags.error(s.tok, "unsupported statement");
    }

    private void genTry(S s) {
        var f = g.fn();
        var id = ++ids;
        var tok = s.tok;
        var ctx = new TryCtx();
        ctx.loopBase = f.loops.size();
        var cs = "cs" + id;
        var ok = "ok" + id;
        var r = "r" + id;
        var v = "v" + id;
        var exv = "ex" + id;
        emit("do", tok);
        if (g.anyRecursive) {
            emit("local " + cs + ", d" + id + ", su" + id + " = CS.n, D, SU", tok);
        } else {
            emit("local " + cs + " = CS.n", tok);
        }
        emit("local " + ok + ", " + r + ", " + v + " = pcall(function()", tok);
        f.tries.add(ctx);
        try {
            g.genStmt(s.s1, false);
        } finally {
            f.tries.remove(f.tries.size() - 1);
        }
        emit("end)", tok);
        emit("if not " + ok + " then", tok);
        emit("local " + exv + " = L.cxx_catch(" + r + ")", tok);
        var first = true;
        for (var h : s.handlers) {
            String cond;
            String ti = "nil";
            if (h.type == null) {
                cond = "true";
            } else {
                var info = cx.typeInfo(h.type);
                ti = "TI[" + info.id + "]";
                cond = "L.cxx_match(" + exv + ", " + ti + ")";
            }
            emit((first ? "if " : "elseif ") + cond + " then", h.tok);
            first = false;
            var excName = "exc" + id;
            emit("L.cxx_unwind(" + cs + ")" + (g.anyRecursive ? " D, SU = d" + id + ", su" + id : "")
                + " local " + excName + " = L.cxx_adjust(" + exv + ", " + ti + ") L.cxx_begin(" + exv + ")", h.tok);
            handlers.add(excName);
            try {
                g.genStmt(h.body, false);
            } finally {
                handlers.remove(handlers.size() - 1);
            }
        }
        if (first) {
            emit("error(" + r + ", 0)", tok);
        } else {
            emit("else error(" + r + ", 0) end", tok);
        }
        emit("end", tok);
        if (ctx.usedReturn) {
            emit("if " + ok + " and " + r + " == 1 then", tok);
            returnFromHere(v, tok);
            emit("end", tok);
        }
        if (ctx.usedBreak) {
            emit("if " + ok + " and " + r + " == 2 then", tok);
            if (!jumpOutOfTry(false)) g.genBreak(new S(SOp.BREAK, tok));
            emit("end", tok);
        }
        if (ctx.usedContinue) {
            emit("if " + ok + " and " + r + " == 3 then", tok);
            if (!jumpOutOfTry(true)) g.genContinue(new S(SOp.CONTINUE, tok));
            emit("end", tok);
        }
        emit("end", tok);
    }

    private void returnFromHere(String v, Token tok) {
        var f = g.fn();
        var ret = f.f.ret();
        if (!f.tries.isEmpty()) {
            f.tries.get(f.tries.size() - 1).usedReturn = true;
            emit("do return 1, " + v + " end", tok);
            return;
        }
        g.emitReturnEpilogue(tok);
        if (ret.isVoid()) {
            emit(f.f.name.equals("main") && f.f.owner == null ? "do return 0 end" : "do return end", tok);
        } else {
            emit("do return " + v + " end", tok);
        }
    }

    boolean jumpOutOfTry(boolean isContinue) {
        var f = g.fn();
        if (f.tries.isEmpty()) return false;
        var ctx = f.tries.get(f.tries.size() - 1);
        var target = -1;
        for (var i = f.loops.size() - 1; i >= 0; i--) {
            if (isContinue && f.loops.get(i).isSwitch) continue;
            target = i;
            break;
        }
        if (target >= ctx.loopBase || target < 0) return false;
        if (isContinue) {
            ctx.usedContinue = true;
            emit("do return 3 end", null);
        } else {
            ctx.usedBreak = true;
            emit("do return 2 end", null);
        }
        return true;
    }

    void genReturn(S s) {
        var f = g.fn();
        var e = s.e;
        var ret = f.f.ret();
        var tok = s.tok;
        emit("do", tok);
        String v = null;
        if (e == null || ret.isVoid()) {
            if (e != null) {
                var eff = g.exprEffect(e);
                if (eff != null) emit(eff, tok);
            }
        } else if (ret.isRecord()) {
            if (isNrvoReturn(e)) {
                if (e.op == Op.CLEANUP) runCleanupsOnly(e);
            } else if (constructsInPlace(e)) {
                initFrom(e, ret, "sret", tok);
            } else {
                var src = g.expr(e);
                emit(g.copyRecord(ret, "sret", src.s), tok);
            }
            v = "sret";
        } else if (ret.isRef()) {
            v = refValue(e);
            if (!LuaGen.isSimpleAddr(v) || s.cleanups != null || !f.tries.isEmpty()) v = temp(v, tok);
        } else {
            var c = g.value(e, ret);
            v = c.simple ? c.s : temp(c.s, tok);
        }
        if (s.cleanups != null) g.emitCleanups(s.cleanups);
        if (!f.tries.isEmpty()) {
            f.tries.get(f.tries.size() - 1).usedReturn = true;
            emit("return 1" + (v == null ? "" : ", " + v), tok);
            emit("end", tok);
            return;
        }
        g.emitReturnEpilogue(tok);
        if (v == null) {
            emit(f.f.name.equals("main") && f.f.owner == null ? "return 0" : "return", tok);
        } else {
            emit("return " + v, tok);
        }
        emit("end", tok);
    }

    private static boolean isNrvoReturn(E e) {
        var x = e.op == Op.CLEANUP && e.a != null ? e.a : e;
        return x.op == Op.SEQ && x.ref instanceof Ir.Var v && v.nrvo;
    }

    private void runCleanupsOnly(E e) {
        for (var c : e.args) {
            var eff = g.exprEffect(c);
            if (eff != null) emit(eff, e.tok);
        }
    }

    Code expr(E e) {
        var tok = e.tok;
        switch (e.op) {
            case THIS -> {
                return atom("this");
            }
            case CTOR -> {
                var addr = tempAddress(e);
                constructAt(e, addr, tok);
                return atom(addr).bits(53);
            }
            case TEMP -> {
                var addr = g.varAddr(Objects.requireNonNull((Ir.Var) e.s2));
                var a = Objects.requireNonNull(e.a);
                if (e.type.isRecord()) {
                    initFrom(a, e.type, addr, tok);
                    if (e.c != null) setFlag(e.c);
                    return atom(addr).bits(53);
                }
                var val = g.value(a, e.type.unqual());
                emit(g.store(e.type.unqual(), addr, val), tok);
                if (e.c != null) setFlag(e.c);
                return g.load(e.type.unqual(), addr);
            }
            case CLEANUP -> {
                resetFlags(e);
                var a = Objects.requireNonNull(e.a);
                if (a.type.isVoid()) {
                    var eff = g.exprEffect(a);
                    if (eff != null) emit(eff, tok);
                    runCleanupsOnly(e);
                    return atom("");
                }
                var c = a.type.isRecord() || e.lvalue ? g.address(a) : g.expr(a);
                if (e.args.length == 0) return c;
                var t = temp(c.s, tok);
                runCleanupsOnly(e);
                var r = new Code(t, LuaGen.P_ATOM, c.bool, true);
                if (!a.type.isRecord() && !e.lvalue) LuaGen.typed(r, a.type);
                if (e.lvalue && !a.type.isRecord()) return g.load(a.type, t);
                return r;
            }
            case SEQ -> {
                return g.expr(Objects.requireNonNull(e.a));
            }
            case DTOR -> {
                genDtor(e);
                return atom("");
            }
            case INITAT -> {
                var addr = simple(g.expr(Objects.requireNonNull(e.a)).s, tok);
                g.genInit((Ir.Init) Objects.requireNonNull(e.ref), Objects.requireNonNull(e.t2), addr, tok, true);
                return atom("");
            }
            case UPCAST, DOWNCAST -> {
                var p = g.expr(Objects.requireNonNull(e.a));
                var ps = p.simple ? p.s : temp(p.s, tok);
                var c = new Code("(" + ps + " ~= 0 and " + ps + (e.op == Op.UPCAST ? " + " : " - ") + e.i + " or 0)", LuaGen.P_ATOM, false, false);
                return c.bits(53);
            }
            case NEW -> {
                return genNew(e);
            }
            case DELETE -> {
                genDelete(e);
                return atom("");
            }
            case THROW -> {
                genThrow(e);
                return atom("");
            }
            case DYNCAST -> {
                var p = g.expr(Objects.requireNonNull(e.a));
                if ("void".equals(e.s)) {
                    return new Code("L.cxx_dyncast(" + p.s + ", nil)", LuaGen.P_ATOM, false, false).bits(53);
                }
                var ti = (CxxSyms.TypeInfo) Objects.requireNonNull(e.ref);
                var call = "L.cxx_dyncast(" + p.s + ", TI[" + ti.id + "])";
                if (e.i == 1) {
                    var t = temp(call, tok);
                    var bc = badCast();
                    emit("if " + t + " == 0 then " + bc + " end", tok);
                    return atom(t).bits(53);
                }
                return new Code(call, LuaGen.P_ATOM, false, false).bits(53);
            }
            case TYPEID -> {
                var p = g.expr(Objects.requireNonNull(e.a));
                return new Code("L.cxx_typeid(" + p.s + ")", LuaGen.P_ATOM, false, false).bits(53);
            }
            case LUA -> {
                return genLua(e);
            }
            case COND -> {
                if (e.type.isRecord()) {
                    var addr = g.tempFor("L.alloc(" + Math.max(1, e.type.size()) + ")", tok);
                    initFrom(e, e.type, addr, tok);
                    return atom(addr);
                }
                break;
            }
            default -> {
            }
        }
        g.diags.error(tok, "unsupported expression");
        return atom("0");
    }

    private String tempAddress(E e) {
        if (e.s2 instanceof Ir.Var v) return g.varAddr(v);
        return g.tempFor("L.alloc(" + Math.max(1, e.type.size()) + ")", e.tok);
    }

    private void resetFlags(E e) {
        if (e.s2 instanceof List<?> flags) {
            for (var o : flags) {
                if (o instanceof Ir.Var fv) {
                    var lv = g.lvalue(varE(fv, e.tok));
                    emit(lv.set("false"), e.tok);
                }
            }
        }
    }

    private static E varE(Ir.Var v, Token tok) {
        var x = new E(Op.VAR, v.type, tok);
        x.ref = v;
        x.lvalue = true;
        return x;
    }

    void setFlag(E flag) {
        var lv = g.lvalue(flag);
        emit(lv.set("true"), flag.tok);
    }

    private Code genLua(E e) {
        var code = Objects.requireNonNull(e.s);
        var tok = e.tok;
        switch (code) {
            case "@exc" -> {
                var name = handlers.isEmpty() ? "0" : handlers.get(handlers.size() - 1);
                if (e.type.isRecord() || e.type.isArray()) return atom(name);
                return g.load(e.type, name);
            }
            case "@endcatch" -> {
                emit("L.cxx_end()", tok);
                return atom("");
            }
            case "@vptr" -> {
                var self = g.expr(e.args[0]).s;
                emit("U64[" + self + " + " + e.args[1].i + "] = " + e.args[2].i, tok);
                return atom("");
            }
            case "@memcpy" -> {
                var d = g.expr(e.args[0]).s;
                var s = g.expr(e.args[1]).s;
                emit("L.memcpy(" + d + ", " + s + ", " + e.args[2].i + ")", tok);
                return atom("");
            }
            case "@cspop" -> {
                if (cx.usesTry) emit("CS.n = CS.n - 1", tok);
                return atom("");
            }
            case "@cspush", "@atexit" -> {
                var push = code.equals("@cspush");
                if (push && !cx.usesTry) return atom("");
                var d = (Ir.Func) Objects.requireNonNull(e.args[0].ref);
                if (d.lua.isEmpty()) return atom("");
                var addr = simple(g.expr(e.args[1]).s, tok);
                var n = e.args[2].i;
                String fnCode;
                if (n > 0) {
                    var et = Cxx.baseElem(Objects.requireNonNull(d.owner) == null ? CType.VOID : CType.record(d.owner));
                    fnCode = "function(a) for k = " + (n - 1) + ", 0, -1 do " + d.lua + "(a + k * " + et.size() + ") end end";
                } else {
                    fnCode = d.lua;
                }
                if (push) {
                    emit("CS.n = CS.n + 1 CS.f[CS.n] = " + fnCode + " CS.a[CS.n] = " + addr, tok);
                } else if (n > 0) {
                    emit("L.atexit_list[#L.atexit_list + 1] = function() (" + fnCode + ")(" + addr + ") end", tok);
                } else {
                    emit("L.atexit_list[#L.atexit_list + 1] = function() " + d.lua + "(" + addr + ") end", tok);
                }
                return atom("");
            }
            default -> {
                var out = code;
                for (var i = e.args.length; i >= 1; i--) out = out.replace("$" + i, g.expr(e.args[i - 1]).s);
                if (e.type.isVoid()) {
                    emit(out, tok);
                    return atom("");
                }
                return new Code(out, LuaGen.P_ATOM, false, false);
            }
        }
    }

    private String badCast() {
        var o = cx.tm.stdRecord("bad_cast");
        var std = g.sema.global.names.get("std");
        if (std instanceof CxxSyms.Namespace ns && ns.scope.names.get("__throw_bad_cast") instanceof CxxSyms.Overload ov
            && !ov.fns.isEmpty() && ov.fns.get(0) instanceof Ir.Func f && !f.lua.isEmpty()) {
            return f.lua + "()";
        }
        return "L.cxx_bad_cast()";
    }

    LuaGen.LV lvalue(E e) {
        if ((e.op == Op.ASSIGN || e.op == Op.CASSIGN || e.op == Op.PREINC || e.op == Op.PREDEC) && !e.type.isRecord()) {
            var l = Objects.requireNonNull(e.a);
            var lv = g.lvalue(l);
            switch (e.op) {
                case ASSIGN -> emit(lv.set(g.value(Objects.requireNonNull(e.b), l.type).s), e.tok);
                case CASSIGN -> emit(lv.set(g.compoundNew(e, lv.get()).s), e.tok);
                default -> emit(lv.set(g.incDecNew(e, lv.get()).s), e.tok);
            }
            return lv;
        }
        if (e.op == Op.LUA && "@exc".equals(e.s)) {
            var name = handlers.isEmpty() ? "0" : handlers.get(handlers.size() - 1);
            return g.new MemLV(name, e.type);
        }
        if (e.op == Op.TEMP && !e.type.isRecord()) {
            var addr = g.varAddr(Objects.requireNonNull((Ir.Var) e.s2));
            var val = g.value(Objects.requireNonNull(e.a), e.type.unqual());
            emit(g.store(e.type.unqual(), addr, val), e.tok);
            if (e.c != null) setFlag(e.c);
            return g.new MemLV(addr, e.type);
        }
        if (e.op == Op.CLEANUP) {
            resetFlags(e);
            var a = Objects.requireNonNull(e.a);
            var addr = address(a).s;
            var t = temp(addr, e.tok);
            runCleanupsOnly(e);
            return g.new MemLV(t, e.type);
        }
        var c = address(e);
        var a = c.simple ? c.s : temp(c.s, e.tok);
        return g.new MemLV(a, e.type);
    }

    Code address(E e) {
        switch (e.op) {
            case TEMP -> {
                if (e.type.isRecord()) return expr(e);
                var addr = g.varAddr(Objects.requireNonNull((Ir.Var) e.s2));
                var val = g.value(Objects.requireNonNull(e.a), e.type.unqual());
                emit(g.store(e.type.unqual(), addr, val), e.tok);
                if (e.c != null) setFlag(e.c);
                return atom(addr).bits(53);
            }
            case CTOR, SEQ, VCALL -> {
                return expr(e);
            }
            case CLEANUP -> {
                resetFlags(e);
                var a = Objects.requireNonNull(e.a);
                var c = g.address(a);
                if (e.args.length == 0) return c;
                var t = temp(c.s, e.tok);
                runCleanupsOnly(e);
                return atom(t).bits(53);
            }
            case LUA -> {
                if ("@exc".equals(e.s)) return atom(handlers.isEmpty() ? "0" : handlers.get(handlers.size() - 1)).bits(53);
                return expr(e);
            }
            case COND -> {
                return expr(e);
            }
            default -> {
                if (e.type.isRecord()) return g.expr(e);
                var lv = g.lvalue(e);
                var a = lv.addr();
                if (a == null) {
                    g.diags.error(e.tok, "cannot take the address of this expression");
                    return atom("0");
                }
                return atom(a);
            }
        }
    }

    String refValue(E e) {
        if (e.op == Op.FUNC) return g.expr(e).s;
        if (!e.lvalue && !e.type.isRecord() && e.op != Op.CLEANUP) {
            var t = g.tempFor("L.alloc(" + Math.max(1, e.type.size()) + ")", e.tok);
            emit(g.store(e.type.unqual(), t, g.value(e, e.type.unqual())), e.tok);
            return t;
        }
        return g.address(e).s;
    }

    Code refVar(E e, Ir.Var v) {
        if (v.runtime != null) return new Code("U64[L.addr_" + v.runtime + "]", LuaGen.P_ATOM, false, false).bits(53);
        if (v.memResident || v.isStatic() && !v.luaLocal) return new Code("U64[" + g.varAddr(v) + "]", LuaGen.P_ATOM, false, false).bits(53);
        var name = v.isStatic() ? v.lua : g.localName(v);
        return new Code(name, LuaGen.P_ATOM, false, true).bits(53);
    }

    LuaGen.LV refLvalue(E e, Ir.Var v) {
        var addr = v.memResident ? g.varAddr(v) : null;
        if (addr != null) return g.new MemLV(addr, v.type);
        return g.new LocalLV(g.localName(v), v.type);
    }

    Code refAddress(E e, Ir.Var v) {
        return atom(g.varAddr(v)).bits(53);
    }

    boolean constructsInPlace(E e) {
        switch (e.op) {
            case CTOR, TEMP -> {
                return true;
            }
            case CALL, VCALL -> {
                return e.type.isRecord();
            }
            case CLEANUP, SEQ -> {
                return e.type.isRecord();
            }
            case COND -> {
                return e.type.isRecord();
            }
            case COMMA -> {
                return e.type.isRecord() && e.b != null && constructsInPlace(e.b);
            }
            default -> {
                return false;
            }
        }
    }

    void ctorInit(E ctor, String addr, Token tok) {
        initFrom(ctor, ctor.type, addr, tok);
    }

    void defaultInit(Ir.Var v, String addr, Token tok) {
    }

    void initFrom(E e, CType t, String addr, Token tok) {
        switch (e.op) {
            case CTOR -> constructAt(e, addr, tok);
            case CALL, VCALL -> {
                g.callCode(e, addr);
            }
            case TEMP -> {
                initFrom(Objects.requireNonNull(e.a), t, addr, tok);
                if (e.c != null) setFlag(e.c);
            }
            case CLEANUP -> {
                resetFlags(e);
                initFrom(Objects.requireNonNull(e.a), t, addr, tok);
                runCleanupsOnly(e);
            }
            case SEQ -> {
                var v = (Ir.Var) e.ref;
                if (v != null && v.nrvo && addr.equals("sret")) return;
                initFrom(Objects.requireNonNull(e.a), t, addr, tok);
            }
            case COND -> {
                var c = g.condCode(Objects.requireNonNull(e.a));
                var a = simple(addr, tok);
                emit("if " + c + " then", tok);
                initFrom(Objects.requireNonNull(e.b), t, a, tok);
                emit("else", tok);
                initFrom(Objects.requireNonNull(e.c), t, a, tok);
                emit("end", tok);
            }
            case COMMA -> {
                var eff = g.exprEffect(Objects.requireNonNull(e.a));
                if (eff != null) emit(eff, tok);
                initFrom(Objects.requireNonNull(e.b), t, addr, tok);
            }
            case THROW -> {
                g.expr(e);
            }
            default -> {
                var src = g.expr(e);
                emit(g.copyRecord(t, addr, src.s), tok);
            }
        }
    }

    private void constructAt(E e, String addr, Token tok) {
        var t = e.type;
        var n = e.i;
        var size = Math.max(1, t.size());
        if ("zero".equals(e.s)) emit("L.zero(" + addr + ", " + (n > 0 ? n * size : t.size()) + ")", tok);
        if (e.ref instanceof Ir.Init plan) {
            g.genInit(plan, t, addr, tok, true);
        } else if (e.ref instanceof Ir.Func f) {
            var ps = f.type.params == null ? new CType[0] : f.type.params;
            @Nullable CType[] types = new CType[e.args.length];
            for (var i = 0; i < types.length; i++) types[i] = i < ps.length ? ps[i] : null;
            var argCodes = g.args(e.args, types, tok);
            if (f.lua.isEmpty()) {
                g.diags.error(tok, "undefined reference to `" + f.display + "'");
                return;
            }
            if (n > 0) {
                var a = simple(addr, tok);
                emit("for k = 0, " + (n - 1) + " do " + f.lua + "(" + a + " + k * " + size + (argCodes.isEmpty() ? "" : ", " + String.join(", ", argCodes)) + ") end", tok);
            } else {
                emit(f.lua + "(" + addr + (argCodes.isEmpty() ? "" : ", " + String.join(", ", argCodes)) + ")", tok);
            }
        } else if (e.args.length == 1) {
            var src = g.address(e.args[0]);
            emit(g.copyRecord(t, addr, src.s), tok);
        }
        if (e.c != null) setFlag(e.c);
    }

    private void genDtor(E e) {
        var v = e.s2 instanceof Ir.Var var ? var : null;
        if (v != null && v.nrvo) return;
        var d = (Ir.Func) Objects.requireNonNull(e.ref);
        var tok = e.tok;
        String flag = null;
        if (e.c != null) {
            flag = g.expr(e.c).s;
            emit("if " + flag + " then", tok);
        }
        if (v != null && cx.usesTry && v.kind == Ir.Var.LOCAL) emit("CS.n = CS.n - 1", tok);
        var addr = g.expr(Objects.requireNonNull(e.a)).s;
        if (d.lua.isEmpty()) {
            g.diags.error(tok, "undefined reference to `" + d.display + "'");
        } else if (e.i > 0) {
            var a = simple(addr, tok);
            var size = Objects.requireNonNull(d.owner).size;
            emit("for k = " + (e.i - 1) + ", 0, -1 do " + d.lua + "(" + a + " + k * " + size + ") end", tok);
        } else {
            emit(d.lua + "(" + addr + ")", tok);
        }
        if (flag != null) emit("end", tok);
    }

    private Code genNew(E e) {
        var tok = e.tok;
        var t = Objects.requireNonNull(e.t2);
        var size = Math.max(1, t.size());
        if (e.c != null) {
            var p = temp(g.expr(e.c).s, tok);
            if (e.ref instanceof Ir.Init plan) g.genInit(plan, t, p, tok, true);
            return atom(p).bits(53);
        }
        if (e.i == 1) {
            var n = temp(g.value(Objects.requireNonNull(e.a), CType.ULONG).s, tok);
            var cookie = e.s2 instanceof Ir.Func;
            var p = temp("L.cxx_new(" + n + " * " + size + (cookie ? " + 8" : "") + ")", tok);
            if (cookie) emit("U64[" + p + "] = " + n + " " + p + " = " + p + " + 8", tok);
            if ("zero".equals(e.s)) emit("L.zero(" + p + ", " + n + " * " + size + ")", tok);
            if ("list".equals(e.s) && e.ref instanceof Ir.Init plan) {
                emit("L.zero(" + p + ", " + n + " * " + size + ")", tok);
                g.genInit(plan, CType.array(t, plan.elems.size()), p, tok, false);
            } else if (e.b != null) {
                var c = e.b;
                if (c.ref instanceof Ir.Func f) {
                    if ("zero".equals(c.s)) emit("L.zero(" + p + ", " + n + " * " + size + ")", tok);
                    emit("for k = 0, " + n + " - 1 do " + f.lua + "(" + p + " + k * " + size + ") end", tok);
                } else if ("zero".equals(c.s)) {
                    emit("L.zero(" + p + ", " + n + " * " + size + ")", tok);
                }
            }
            return atom(p).bits(53);
        }
        var p = temp("L.cxx_new(" + size + ")", tok);
        if (e.ref instanceof Ir.Init plan) g.genInit(plan, t, p, tok, true);
        return atom(p).bits(53);
    }

    private void genDelete(E e) {
        var tok = e.tok;
        var p = temp(g.expr(Objects.requireNonNull(e.a)).s, tok);
        var d = e.ref instanceof Ir.Func f ? f : null;
        var pt = Objects.requireNonNull(e.a).type.elem();
        emit("if " + p + " ~= 0 then", tok);
        if (e.i == 1) {
            if (d != null && !d.lua.isEmpty()) {
                var size = Math.max(1, Cxx.baseElem(pt).size());
                emit("local n = U64[" + p + " - 8] for k = n - 1, 0, -1 do " + d.lua + "(" + p + " + k * " + size + ") end L.cxx_delete(" + p + " - 8)", tok);
            } else {
                emit("L.cxx_delete(" + p + ")", tok);
            }
        } else if (d != null && "virtual".equals(e.s) && d.vslot >= 0) {
            emit("local top = " + p + " - VT[U64[" + p + "]].top VT[U64[" + p + "]][" + d.vslot + "](" + p + ") L.cxx_delete(top)", tok);
        } else if (d != null && !d.lua.isEmpty()) {
            emit(d.lua + "(" + p + ") L.cxx_delete(" + p + ")", tok);
        } else {
            emit("L.cxx_delete(" + p + ")", tok);
        }
        emit("end", tok);
    }

    private void genThrow(E e) {
        var tok = e.tok;
        if (e.a == null) {
            emit("L.cxx_rethrow()", tok);
            return;
        }
        var t = Objects.requireNonNull(e.t2);
        var x = temp("L.cxx_alloc(" + Math.max(1, t.size()) + ")", tok);
        if (t.isRecord()) {
            initFrom(e.a, t, x, tok);
        } else {
            emit(g.store(t, x, g.value(e.a, t)), tok);
        }
        var ti = (CxxSyms.TypeInfo) Objects.requireNonNull(e.ref);
        var d = e.s2 instanceof Ir.Func f && !f.lua.isEmpty() ? f.lua : "nil";
        emit("L.cxx_throw(" + x + ", TI[" + ti.id + "], " + d + ")", tok);
    }

    String copyRecord(CType t, String dst, String src) {
        return "L.memcpy(" + dst + ", " + src + ", " + t.size() + ")";
    }
}
