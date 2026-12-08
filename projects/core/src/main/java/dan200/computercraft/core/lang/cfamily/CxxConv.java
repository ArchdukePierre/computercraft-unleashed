// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.cfamily.CxxSyms.Template;
import dan200.computercraft.core.lang.cfamily.Ir.E;
import dan200.computercraft.core.lang.cfamily.Ir.Op;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

final class CxxConv {
    static final int EXACT = 0;
    static final int PROMOTION = 1;
    static final int CONVERSION = 2;
    static final int USER = 3;
    static final int ELLIPSIS = 4;
    static final int BAD = 9;

    private final Cxx cx;
    private final Sema sema;
    private final Diags diags;
    private int noUser;

    <T extends @Nullable Object> T fresh(java.util.function.Supplier<T> body) {
        var saved = noUser;
        noUser = 0;
        try {
            return body.get();
        } finally {
            noUser = saved;
        }
    }

    CxxConv(Cxx cx) {
        this.cx = cx;
        this.sema = cx.sema;
        this.diags = cx.diags;
    }

    static final class Ics {
        int rank;
        boolean refBinding;
        boolean rvalueRef;
        boolean funcBind;
        boolean bindsToRvalue;
        int cvTarget;
        boolean qualAdj;
        boolean ptrToBool;
        int derivedDist;
        Ir.@Nullable Func userFn;
        @Nullable Ics second;

        Ics(int rank) {
            this.rank = rank;
        }

        boolean bad() {
            return rank == BAD;
        }
    }

    static Ics bad() {
        return new Ics(BAD);
    }

    Ics ics(E from, CType to) {
        if (CxxExpr.isBraced(from)) return bracedIcs(CxxExpr.bracedList(from), to);
        if (from.type.isError() || to.isError()) return new Ics(EXACT);
        if (to.isRef()) return refIcs(from, to);
        var ft = from.type;
        if (to.isRecord()) {
            var tr = Objects.requireNonNull(to.rec);
            if (ft.isRecord() && ft.rec == tr) return new Ics(EXACT);
            if (ft.isRecord() && ft.rec != null) {
                var path = Cxx.basePath(ft.rec, tr);
                if (path != null) {
                    var i = new Ics(CONVERSION);
                    i.derivedDist = path.size();
                    return i;
                }
            }
            if (noUser > 0) return bad();
            return userIcs(from, to);
        }
        if (ft.isRecord()) {
            if (noUser > 0) return bad();
            return userFromClass(from, to, false);
        }
        if (from.op == Op.FUNC && from.ref instanceof CxxSyms.Overload ov) {
            return cx.ex.pickOverloadForType(ov, to) != null ? new Ics(EXACT) : bad();
        }
        return standard(from, to);
    }

    private Ics bracedIcs(Ast.InitList il, CType to) {
        if (to.isError()) return new Ics(EXACT);
        if (to.isRef()) {
            var target = to.elem();
            if (to.k == CType.K.REF && !(target.cnst && !target.vol)) return bad();
            var r = bracedIcs(il, target.unqual());
            if (r.bad()) return r;
            r.refBinding = true;
            r.bindsToRvalue = true;
            r.rvalueRef = to.k == CType.K.RREF;
            r.cvTarget = cvCount(target);
            return r;
        }
        var elems = new ArrayList<E>();
        sema.unevaluated++;
        diags.muted++;
        var savedTemps = cx.temps;
        cx.temps = new ArrayList<>();
        try {
            for (var item : il.items) {
                if (item.value instanceof Ast.InitList inner) {
                    elems.add(cx.ex.bracedArg(inner));
                } else if (item.value instanceof Ast.PackExpansion pe) {
                    elems.addAll(cx.ex.expandPack(pe));
                } else {
                    elems.add(sema.expr(item.value));
                }
            }
        } finally {
            cx.temps = savedTemps;
            diags.muted--;
            sema.unevaluated--;
        }
        if (!to.isRecord() || to.rec == null) {
            if (to.isArray()) return new Ics(EXACT);
            if (elems.isEmpty()) return new Ics(EXACT);
            if (elems.size() > 1) return bad();
            return ics(elems.get(0), to);
        }
        var r = to.rec;
        if (!r.complete && r.template != null) cx.tm.complete(r);
        if (CxxExpr.isInitializerList(r)) {
            var et = CxxExpr.initListElem(r);
            for (var e : elems) {
                if (ics(e, et).bad()) return bad();
            }
            return new Ics(EXACT);
        }
        for (var c : cx.ex.ctorsOf(r)) {
            if (c.params.isEmpty() || !requiredArgsAtMost(c, 1)) continue;
            var pt = c.params.get(0).type;
            var bt = pt.isRef() ? pt.elem() : pt;
            if (bt.rec != null && CxxExpr.isInitializerList(bt.rec) && !elems.isEmpty()) {
                var et = CxxExpr.initListElem(bt.rec);
                var ok = true;
                for (var e : elems) {
                    if (ics(e, et).bad()) ok = false;
                }
                if (ok) {
                    var u = new Ics(USER);
                    u.userFn = c;
                    u.second = new Ics(EXACT);
                    return u;
                }
            }
        }
        if (cx.cls.isAggregate(to)) {
            var fields = new ArrayList<Record.Field>();
            for (var f : r.fields) {
                if (!f.name.startsWith("$") && !(f.bitWidth >= 0 && f.name.isEmpty())) fields.add(f);
            }
            if (elems.size() > fields.size() && !r.isUnion) return bad();
            for (var i = 0; i < elems.size() && i < fields.size(); i++) {
                if (ics(elems.get(i), fields.get(i).type).bad()) return bad();
            }
            var u = new Ics(USER);
            u.second = new Ics(EXACT);
            return u;
        }
        diags.muted++;
        Ir.Func f;
        try {
            var cands = new ArrayList<Object>(cx.ex.ctorsOf(r));
            cands.addAll(cx.ex.ctorTemplatesOf(r));
            f = resolve(cands, null, elems, null);
        } finally {
            diags.muted--;
        }
        if (f == null) return bad();
        var u = new Ics(USER);
        u.userFn = f;
        u.second = new Ics(EXACT);
        return u;
    }

    private static int cvCount(CType t) {
        return (t.cnst ? 1 : 0) + (t.vol ? 1 : 0);
    }

    private static boolean cvCovers(CType to, CType from) {
        return (to.cnst || !from.cnst) && (to.vol || !from.vol);
    }

    boolean refCompatible(CType target, CType from) {
        if (!cvCovers(target, from)) return false;
        var tu = target.unqual();
        var fu = from.unqual();
        if (tu.equals(fu)) return true;
        if (tu.isRecord() && fu.isRecord() && tu.rec != null && fu.rec != null) return Cxx.basePath(fu.rec, tu.rec) != null;
        return false;
    }

    private Ics refIcs(E from, CType ref) {
        var target = ref.elem();
        var lvalueRef = ref.k == CType.K.REF;
        var isLvalue = from.lvalue && !from.xvalue;
        var ft = from.type;
        if (refCompatible(target, ft)) {
            Ics i;
            if (lvalueRef) {
                if (isLvalue) {
                    i = new Ics(EXACT);
                } else if (target.cnst && !target.vol) {
                    i = new Ics(EXACT);
                    i.bindsToRvalue = true;
                } else {
                    return bad();
                }
            } else {
                if (isLvalue && !ft.isFunc()) return bad();
                i = new Ics(EXACT);
                i.bindsToRvalue = true;
                i.rvalueRef = true;
            }
            i.refBinding = true;
            i.cvTarget = cvCount(target);
            i.funcBind = ft.isFunc();
            if (target.isRecord() && ft.isRecord() && target.rec != ft.rec && ft.rec != null && target.rec != null) {
                var path = Cxx.basePath(ft.rec, target.rec);
                i.rank = CONVERSION;
                i.derivedDist = path == null ? 0 : path.size();
            }
            return i;
        }
        if (lvalueRef && !(target.cnst && !target.vol)) {
            return bad();
        }
        if (refCompatibleIgnoringCv(target, ft)) return bad();
        var inner = ics(from, target.unqual());
        if (inner.bad()) return inner;
        inner.refBinding = true;
        inner.bindsToRvalue = true;
        inner.rvalueRef = !lvalueRef;
        inner.cvTarget = cvCount(target);
        return inner;
    }

    private boolean refCompatibleIgnoringCv(CType target, CType from) {
        var tu = target.unqual();
        var fu = from.unqual();
        if (tu.equals(fu)) return true;
        return tu.isRecord() && fu.isRecord() && tu.rec != null && fu.rec != null && Cxx.basePath(fu.rec, tu.rec) != null;
    }

    static CType decayed(E e) {
        var t = e.type;
        if (t.isArray()) return CType.ptr(t.elem());
        if (t.isFunc()) return CType.ptr(t);
        return t;
    }

    boolean isNullConstant(E e) {
        var x = e;
        while (x.op == Op.CAST && x.a != null && x.implicit) x = x.a;
        if (x.op == Op.ICONST && x.type.isInteger() && x.i == 0 && x.type.k != CType.K.BOOL) return true;
        return x.type.k == CType.K.NULLPTR;
    }

    static boolean isPromotion(CType f, CType t) {
        if (t.k == CType.K.DOUBLE && f.k == CType.K.FLOAT) return true;
        if (f.k == CType.K.ENUM && f.en != null) {
            if (f.en.scoped) return false;
            var u = f.en.underlying.arith();
            if (t.k == CType.K.INT && (u.bits() < 32 || u.k == CType.K.INT)) return true;
            if (t.k == CType.K.UINT && u.k == CType.K.UINT) return true;
            return f.en.fixed && t.equals(u);
        }
        if (t.k == CType.K.INT) {
            return switch (f.k) {
                case BOOL, CHAR, SCHAR, UCHAR, SHORT, USHORT, CHAR8, CHAR16, WCHAR -> true;
                default -> false;
            };
        }
        if (t.k == CType.K.UINT) return f.k == CType.K.CHAR32;
        return false;
    }

    Ics standard(E from, CType to) {
        var f = decayed(from).unqual();
        var t = to.unqual();
        if (f.equals(t)) return new Ics(EXACT);
        if (f.k == CType.K.ENUM && f.en != null && f.en.scoped) return bad();
        if (t.k == CType.K.ENUM) return bad();
        if (f.isArith() && t.isArith()) {
            if (isPromotion(f, t)) return new Ics(PROMOTION);
            return new Ics(CONVERSION);
        }
        if (t.isPointer()) {
            if (f.k == CType.K.NULLPTR || isNullConstant(from) && f.isInteger()) return new Ics(CONVERSION);
            if (!f.isPointer()) return bad();
            var fe = f.elem();
            var te = t.elem();
            if (fe.unqual().equals(te.unqual())) {
                if (!cvCovers(te, fe)) return bad();
                var i = new Ics(EXACT);
                i.qualAdj = cvCount(te) != cvCount(fe);
                return i;
            }
            if (te.unqual().isVoid() && !fe.isFunc()) {
                if (!cvCovers(te, fe)) return bad();
                var i = new Ics(CONVERSION);
                i.derivedDist = 100;
                return i;
            }
            if (fe.isRecord() && te.isRecord() && fe.rec != null && te.rec != null) {
                var path = Cxx.basePath(fe.rec, te.rec);
                if (path != null && cvCovers(te, fe)) {
                    var i = new Ics(CONVERSION);
                    i.derivedDist = path.size();
                    return i;
                }
            }
            if (fe.isPointer() && te.isPointer() && fe.elem().unqual().equals(te.elem().unqual()) && te.cnst && cvCovers(te.elem(), fe.elem())) {
                var i = new Ics(EXACT);
                i.qualAdj = true;
                return i;
            }
            return bad();
        }
        if (t.k == CType.K.BOOL) {
            if (f.isPointer() || f.k == CType.K.MEMPTR) {
                var i = new Ics(CONVERSION);
                i.ptrToBool = true;
                return i;
            }
            return bad();
        }
        if (t.k == CType.K.NULLPTR) {
            if (isNullConstant(from)) return new Ics(CONVERSION);
            return bad();
        }
        if (t.k == CType.K.MEMPTR) {
            if (f.k == CType.K.NULLPTR || isNullConstant(from)) return new Ics(CONVERSION);
            if (f.k == CType.K.MEMPTR && f.equals(t)) return new Ics(EXACT);
            return bad();
        }
        return bad();
    }

    private Ics userIcs(E from, CType to) {
        var tr = Objects.requireNonNull(to.rec);
        if (!tr.complete && tr.template != null) cx.tm.complete(tr);
        Ics best = null;
        Ir.Func bestFn = null;
        var ambiguous = false;
        noUser++;
        try {
            for (var c : cx.ex.ctorsOf(tr)) {
                if (c.isExplicit) continue;
                if (c.params.isEmpty()) continue;
                if (!requiredArgsAtMost(c, 1)) continue;
                if (c.params.size() >= 1) {
                    var pt = c.params.get(0).type;
                    if (pt.isRef() && pt.elem().rec == tr && !(from.type.isRecord() && from.type.rec != null && Cxx.basePath(from.type.rec, tr) != null)) continue;
                    var i = ics(from, pt);
                    if (i.bad()) continue;
                    var cmp = best == null ? -1 : compare(i, best);
                    if (cmp < 0) {
                        best = i;
                        bestFn = c;
                        ambiguous = false;
                    } else if (cmp == 0) {
                        ambiguous = true;
                    }
                }
            }
            for (var tmpl : cx.ex.ctorTemplatesOf(tr)) {
                var f = cx.tm.deduceCall(tmpl, null, List.of(from), null);
                if (f == null || f.isExplicit || f.params.isEmpty() || !requiredArgsAtMost(f, 1)) continue;
                var i = ics(from, f.params.get(0).type);
                if (i.bad()) continue;
                if (best == null || compare(i, best) < 0) {
                    best = i;
                    bestFn = f;
                    ambiguous = false;
                }
            }
        } finally {
            noUser--;
        }
        if (from.type.isRecord() && from.type.rec != null) {
            for (var cf : conversionFunctions(from.type.rec)) {
                if (cf.isExplicit) continue;
                var rt = cf.ret().isRef() ? cf.ret().elem() : cf.ret();
                if (!rt.isRecord() || rt.rec == null || rt.rec != tr && Cxx.basePath(rt.rec, tr) == null) continue;
                var i = new Ics(EXACT);
                if (best == null) {
                    best = i;
                    bestFn = cf;
                } else if (bestFn != cf) {
                    ambiguous = true;
                }
            }
        }
        if (best == null || ambiguous) return bad();
        var u = new Ics(USER);
        u.userFn = bestFn;
        u.second = new Ics(EXACT);
        return u;
    }

    static boolean requiredArgsAtMost(Ir.Func f, int n) {
        for (var i = n; i < f.params.size(); i++) {
            if (i >= f.defaults.size() || f.defaults.get(i) == null) return false;
        }
        return true;
    }

    List<Ir.Func> conversionFunctions(Record r) {
        if (!r.complete && r.template != null) cx.tm.complete(r);
        var out = new ArrayList<Ir.Func>(r.conversions);
        for (var t : cx.tm.conversionTemplates(r)) out.add(t);
        for (var b : r.bases) {
            for (var f : conversionFunctions(b.rec)) {
                var hidden = false;
                for (var g : out) {
                    if (g.ret().equals(f.ret())) hidden = true;
                }
                if (!hidden) out.add(f);
            }
        }
        return out;
    }

    private Ics userFromClass(E from, CType to, boolean contextual) {
        var r = Objects.requireNonNull(from.type.rec);
        Ics best = null;
        Ir.Func bestFn = null;
        var ambiguous = false;
        for (var cf : conversionFunctions(r)) {
            if (cf.isExplicit && !contextual) continue;
            if (from.type.cnst && !cf.isConst) continue;
            var rt = cf.ret();
            var probe = new E(Op.ICONST, rt.isRef() ? rt.elem() : rt, from.tok);
            probe.lvalue = rt.k == CType.K.REF;
            var second = to.isRef() ? refIcs(probe, to) : standard(probe, to);
            if (second.bad()) continue;
            var cmp = best == null ? -1 : compare(second, Objects.requireNonNull(best.second));
            if (cmp < 0) {
                best = new Ics(USER);
                best.second = second;
                bestFn = cf;
                ambiguous = false;
            } else if (cmp == 0 && bestFn != cf) {
                ambiguous = true;
            }
        }
        if (best == null || ambiguous) return bad();
        best.userFn = bestFn;
        return best;
    }

    static int compare(Ics a, Ics b) {
        if (a.rank != b.rank) return a.rank < b.rank ? -1 : 1;
        if (a.rank == USER) {
            if (a.userFn != b.userFn || a.second == null || b.second == null) return 0;
            var c = compare(a.second, b.second);
            if (c != 0) return c;
            if (a.refBinding && b.refBinding && a.bindsToRvalue && b.bindsToRvalue && a.rvalueRef != b.rvalueRef) return a.rvalueRef ? -1 : 1;
            return 0;
        }
        if (a.ptrToBool != b.ptrToBool) return a.ptrToBool ? 1 : -1;
        if (a.derivedDist != b.derivedDist && a.derivedDist > 0 && b.derivedDist > 0) return a.derivedDist < b.derivedDist ? -1 : 1;
        if (a.refBinding && b.refBinding) {
            if (a.funcBind && b.funcBind && a.rvalueRef != b.rvalueRef) return a.rvalueRef ? 1 : -1;
            if (a.bindsToRvalue && b.bindsToRvalue && a.rvalueRef != b.rvalueRef) return a.rvalueRef ? -1 : 1;
            if (a.cvTarget != b.cvTarget) return a.cvTarget < b.cvTarget ? -1 : 1;
        }
        if (a.qualAdj != b.qualAdj) return a.qualAdj ? 1 : -1;
        return 0;
    }

    static final class Cand {
        final Ir.Func f;
        final Ics[] ics;
        @Nullable Ics object;
        boolean viable = true;
        final boolean fromTemplate;
        @Nullable Template tmpl;

        Cand(Ir.Func f, int n, boolean fromTemplate) {
            this.f = f;
            this.ics = new Ics[n];
            this.fromTemplate = fromTemplate;
        }
    }

    static final int OK = 0;
    static final int NONE = 1;
    static final int AMBIGUOUS = 2;
    int lastFailure;
    int failedArg;

    Ir.@Nullable Func resolve(List<Object> fns, @Nullable E obj, List<E> args, @Nullable List<Object> targs) {
        var cands = new ArrayList<Cand>();
        failedArg = -2;
        for (var o : fns) {
            if (o instanceof Template t) {
                var f = cx.tm.deduceCall(t, targs, args, obj);
                if (f == null) continue;
                var c = rank(f, obj, args, true);
                if (c != null) {
                    c.tmpl = t;
                    cands.add(c);
                }
            } else if (o instanceof Ir.Func f) {
                if (targs != null && !targs.isEmpty()) continue;
                var c = rank(f, obj, args, false);
                if (c != null) cands.add(c);
            }
        }
        if (cands.isEmpty()) {
            lastFailure = NONE;
            return null;
        }
        Cand best = cands.get(0);
        for (var i = 1; i < cands.size(); i++) {
            if (better(cands.get(i), best) < 0) best = cands.get(i);
        }
        for (var c : cands) {
            if (c != best && better(best, c) >= 0) {
                lastFailure = AMBIGUOUS;
                return null;
            }
        }
        lastFailure = OK;
        return best.f;
    }

    private @Nullable Cand rank(Ir.Func f, @Nullable E obj, List<E> args, boolean fromTemplate) {
        var ps = f.type.params == null ? new CType[0] : f.type.params;
        var n = args.size();
        if (n > ps.length && !f.type.variadic) {
            if (failedArg == -2) failedArg = -1;
            return null;
        }
        if (n < ps.length && !requiredArgsAtMost(f, n)) {
            if (failedArg == -2) failedArg = -1;
            return null;
        }
        var c = new Cand(f, n, fromTemplate);
        if (f.owner != null && !f.isStaticMember && !f.isCtor && obj != null) {
            var ot = obj.type;
            if (ot.cnst && !f.isConst) {
                if (failedArg == -2) failedArg = -3;
                return null;
            }
            if (f.type.fref == 1 && !obj.lvalue && !f.isConst) return null;
            if (f.type.fref == 2 && obj.lvalue && !obj.xvalue) return null;
            var oi = new Ics(EXACT);
            oi.refBinding = true;
            oi.cvTarget = f.isConst ? 1 : 0;
            if (ot.rec != null && ot.rec != f.owner && Cxx.basePath(ot.rec, f.owner) == null) oi.rank = CONVERSION;
            c.object = oi;
        }
        var selfParam = f.isCtor && n == 1 && ps.length >= 1 && f.owner != null
            && (ps[0].isRef() ? ps[0].elem() : ps[0]).rec == f.owner;
        for (var i = 0; i < n; i++) {
            if (i < ps.length) {
                if (selfParam) noUser++;
                Ics ic;
                try {
                    ic = ics(args.get(i), ps[i]);
                } finally {
                    if (selfParam) noUser--;
                }
                if (ic.bad()) {
                    if (failedArg == -2) failedArg = i;
                    return null;
                }
                c.ics[i] = ic;
            } else {
                c.ics[i] = new Ics(ELLIPSIS);
            }
        }
        return c;
    }

    private int better(Cand a, Cand b) {
        var aBetter = false;
        var bBetter = false;
        if (a.object != null && b.object != null) {
            var c = compare(a.object, b.object);
            if (c < 0) aBetter = true;
            if (c > 0) bBetter = true;
        }
        for (var i = 0; i < a.ics.length && i < b.ics.length; i++) {
            var c = compare(a.ics[i], b.ics[i]);
            if (c < 0) aBetter = true;
            if (c > 0) bBetter = true;
        }
        if (aBetter && !bBetter) return -1;
        if (bBetter && !aBetter) return 1;
        if (aBetter) return 0;
        if (!a.fromTemplate && b.fromTemplate) return -1;
        if (a.fromTemplate && !b.fromTemplate) return 1;
        if (a.tmpl != null && b.tmpl != null && a.tmpl != b.tmpl) {
            var m = cx.tm.moreSpecialized(a.tmpl, b.tmpl);
            if (m != 0) return m;
        }
        var av = a.f.type.variadic;
        var bv = b.f.type.variadic;
        if (av != bv) return av ? 1 : -1;
        return 0;
    }

    private String context(@Nullable String context) {
        return context == null ? "initializing" : context;
    }

    void conversionError(E e, CType to, @Nullable String context, Token tok) {
        var src = sema.hintSource != null ? sema.hintSource : e;
        var cat = src.lvalue && !src.xvalue ? "an lvalue" : src.xvalue ? "an xvalue" : "an rvalue";
        var ft = src.type;
        var msg = switch (context(context)) {
            case "assigning" -> "assigning to " + cx.typeStr(to) + " from incompatible type " + cx.typeStr(ft);
            case "returning" -> "cannot initialize return object of type " + cx.typeStr(to) + " with " + cat + " of type " + cx.typeStr(ft);
            case "passing" -> "cannot initialize a parameter of type " + cx.typeStr(to) + " with " + cat + " of type " + cx.typeStr(ft);
            default -> "cannot initialize a variable of type " + cx.typeStr(to) + " with " + cat + " of type " + cx.typeStr(ft);
        };
        diags.error(tok, msg);
    }

    E convert(E e, CType to, @Nullable String context, Token tok) {
        if (to.isRef()) return bindRef(e, to, tok, false);
        if (e.type.isError() || to.isError()) return e.type.isError() ? e : sema.error(tok);
        if (to.isRecord()) return cx.ex.copyInit(to.unqual(), e, tok);
        if (e.type.isRecord()) {
            var c = userConvert(e, to, false, tok);
            if (c != null) return c;
            if ("returning".equals(context)) {
                diags.error(tok, "no viable conversion from returned value of type " + cx.typeStr(e.type.unqual()) + " to function return type " + cx.typeStr(to));
            } else {
                diags.error(tok, "no viable conversion from " + cx.typeStr(e.type.unqual()) + " to " + cx.typeStr(to));
            }
            return sema.error(tok);
        }
        if (e.op == Op.FUNC && e.ref instanceof CxxSyms.Overload ov) {
            var f = cx.ex.pickOverloadForType(ov, to);
            if (f == null) {
                diags.error(tok, "address of overloaded function '" + ov.name + "' does not match required type " + cx.typeStr(to.isPointer() ? to.elem() : to));
                return sema.error(tok);
            }
            e = sema.rv(cx.ex.funcRefExpr(f, tok));
        }
        var v = sema.rv(e);
        var ft = v.type;
        var tu = to.unqual();
        if (ft.equals(tu) || ft.unqual().equals(tu)) return v.type.equals(tu) ? v : sema.castTo(v, tu);
        if (ft.k == CType.K.ENUM && ft.en != null && ft.en.scoped && !tu.equals(ft.unqual()) || tu.k == CType.K.ENUM && !ft.unqual().equals(tu)) {
            if (!(tu.k == CType.K.ENUM && ft.k == CType.K.ENUM && tu.en == ft.en)) {
                conversionError(e, to, context, tok);
                return sema.error(tok);
            }
        }
        var std = standard(v, to);
        if (std.bad()) {
            if (tu.k == CType.K.BOOL && ft.k == CType.K.NULLPTR) {
                conversionError(e, to, context, tok);
                return sema.error(tok);
            }
            if (tu.isPointer() && ft.isPointer() && ft.elem().unqual().equals(tu.elem().unqual()) && !cvCovers(tu.elem(), ft.elem())) {
                conversionError(e, to, context, tok);
                return sema.error(tok);
            }
            if (tu.isPointer() && v.op == Op.ADDR && v.a != null && v.a.op == Op.STR && tu.elem().unqual().k == CType.K.CHAR && !tu.elem().cnst) {
                diags.warning(tok, "ISO C++11 does not allow conversion from string literal to " + cx.typeStr(to));
                return sema.castTo(v, tu);
            }
            conversionError(e, to, context, tok);
            return sema.error(tok);
        }
        if (tu.isPointer() && ft.isPointer()) {
            var fe = ft.elem();
            var te = tu.elem();
            if (fe.isRecord() && te.isRecord() && fe.rec != te.rec && fe.rec != null && te.rec != null) {
                var path = Cxx.basePath(fe.rec, te.rec);
                if (path != null) return cx.ex.upcast(v, path, tu, tok);
            }
        }
        if (tu.k == CType.K.BOOL && ft.isPointer()) {
            var ne = new E(Op.NE, CType.BOOL, tok);
            ne.a = v;
            ne.b = sema.iconst(0, ft, tok);
            return ne;
        }
        if (ft.k == CType.K.NULLPTR || isNullConstant(v) && (tu.isPointer() || tu.k == CType.K.MEMPTR)) return sema.iconst(0, tu, tok);
        sema.hintSource = null;
        return sema.castTo(v, tu);
    }

    @Nullable E userConvert(E e, CType to, boolean contextual, Token tok) {
        var r = Objects.requireNonNull(e.type.rec);
        var i = userFromClass(e, to, contextual);
        if (i.bad() || i.userFn == null) return null;
        var call = cx.ex.callMethod(i.userFn, e, List.of(), tok, true);
        if (to.isRef()) return bindRef(call, to, tok, false);
        if (call.type.isRecord()) return cx.ex.copyInit(to, call, tok);
        return convert(sema.rv(call), to, null, tok);
    }

    E contextualBool(E e, Token tok) {
        if (!e.type.isRecord() || e.type.rec == null) return e;
        var c = userConvert(e, CType.BOOL, true, tok);
        if (c != null) return c;
        diags.error(tok, "value of type " + cx.typeStr(e.type.unqual()) + " is not contextually convertible to 'bool'");
        return sema.iconst(0, CType.BOOL, tok);
    }

    E toIntegral(E e, Token tok) {
        var r = Objects.requireNonNull(e.type.rec);
        for (var cf : conversionFunctions(r)) {
            var rt = cf.ret().isRef() ? cf.ret().elem() : cf.ret();
            if (rt.isInteger()) return sema.rv(cx.ex.callMethod(cf, e, List.of(), tok, true));
        }
        return e;
    }

    E bindRef(E e, CType ref, Token tok, boolean extend) {
        var r = bindRefInner(cx.ex.lvalueOf(e), ref, tok, extend);
        var x = r;
        while (x.op == Op.CAST && x.a != null && x.a.lvalue) x = x.a;
        if (x.op == Op.VAR && x.ref instanceof Ir.Var v) sema.markAddressTaken(v);
        if (x.op == Op.FUNC && x.ref instanceof Ir.Func f && sema.unevaluated == 0) f.addrTaken = true;
        return r;
    }

    private E bindRefInner(E e, CType ref, Token tok, boolean extend) {
        var target = ref.elem();
        var lvalueRef = ref.k == CType.K.REF;
        if (e.type.isError() || target.isError()) return e;
        if (e.op == Op.FUNC && e.ref instanceof CxxSyms.Overload ov && target.isFunc()) {
            var f = cx.ex.pickOverloadForType(ov, CType.ptr(target));
            if (f != null) return cx.ex.funcRefExpr(f, tok);
        }
        var ft = e.type;
        var isLvalue = e.lvalue && !e.xvalue;
        if (refCompatible(target, ft)) {
            if (lvalueRef && !isLvalue && !(target.cnst && !target.vol)) {
                diags.error(tok, "non-const lvalue reference to type " + cx.typeStr(target.unqual().withQuals(target.cnst, target.vol)) + " cannot bind to a temporary of type " + cx.typeStr(ft.unqual()));
                return sema.error(tok);
            }
            if (!lvalueRef && isLvalue && !ft.isFunc()) {
                diags.error(tok, "rvalue reference to type " + cx.typeStr(target) + " cannot bind to lvalue of type " + cx.typeStr(ft));
                return sema.error(tok);
            }
            var g = e.lvalue ? e : cx.ex.materialize(e, extend, tok);
            return toBaseLvalue(g, target, tok);
        }
        if (lvalueRef && !(target.cnst && !target.vol)) {
            if (ft.isRecord() && ft.rec != null) {
                var c = userConvertToRef(e, ref, tok);
                if (c != null) return c;
            }
            if (refCompatibleIgnoringCv(target, ft)) {
                diags.error(tok, "binding reference of type " + cx.typeStr(target) + " to value of type " + cx.typeStr(ft) + " drops '" + (ft.cnst ? "const" : "volatile") + "' qualifier");
            } else if (isLvalue) {
                diags.error(tok, "non-const lvalue reference to type " + cx.typeStr(target) + " cannot bind to a value of unrelated type " + cx.typeStr(ft));
            } else {
                diags.error(tok, "non-const lvalue reference to type " + cx.typeStr(target) + " cannot bind to a temporary of type " + cx.typeStr(ft.unqual()));
            }
            return sema.error(tok);
        }
        if (!lvalueRef && isLvalue && refCompatibleIgnoringCv(target, ft)) {
            diags.error(tok, "rvalue reference to type " + cx.typeStr(target) + " cannot bind to lvalue of type " + cx.typeStr(ft));
            return sema.error(tok);
        }
        if (refCompatibleIgnoringCv(target, ft)) {
            diags.error(tok, "binding reference of type " + cx.typeStr(target) + " to value of type " + cx.typeStr(ft) + " drops '" + (ft.cnst ? "const" : "volatile") + "' qualifier");
            return sema.error(tok);
        }
        E tmp;
        if (target.isRecord()) {
            tmp = cx.ex.copyInit(target.unqual(), e, tok);
        } else {
            tmp = convert(e, target.unqual(), "initializing", tok);
        }
        if (tmp.type.isError()) return tmp;
        var m = cx.ex.materialize(tmp, extend, tok);
        m.type = target.withQuals(target.cnst, target.vol);
        return m;
    }

    private @Nullable E userConvertToRef(E e, CType ref, Token tok) {
        var r = Objects.requireNonNull(e.type.rec);
        for (var cf : conversionFunctions(r)) {
            if (cf.ret().k == CType.K.REF && refCompatible(ref.elem(), cf.ret().elem())) {
                return cx.ex.callMethod(cf, e, List.of(), tok, true);
            }
        }
        return null;
    }

    E toBaseLvalue(E g, CType target, Token tok) {
        var ft = g.type;
        if (target.isRecord() && ft.isRecord() && target.rec != ft.rec && ft.rec != null && target.rec != null) {
            var path = Cxx.basePath(ft.rec, target.rec);
            if (path != null) {
                var b = cx.ex.toBase(g, path);
                b.xvalue = g.xvalue;
                return b;
            }
        }
        return g;
    }
}
