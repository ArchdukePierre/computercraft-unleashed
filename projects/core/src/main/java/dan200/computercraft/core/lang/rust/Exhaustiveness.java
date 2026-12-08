// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.rust.Ast.*;
import dan200.computercraft.core.lang.rust.Checker.Body;
import dan200.computercraft.core.lang.rust.Checker.ParamEnv;
import dan200.computercraft.core.lang.rust.Types.*;
import org.jspecify.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

final class Exhaustiveness {
    private sealed interface P permits Wild, Ctor, Range, Or {
    }

    private record Wild() implements P {
    }

    private record Ctor(Object ctor, List<P> args) implements P {
    }

    private record Range(long lo, long hi) implements P {
    }

    private record Or(List<P> alts) implements P {
    }

    private record SliceShape(int prefix, int suffix, boolean varLen) {
    }

    private static final int MAX_ARRAY = 256;

    private static final Wild WILD = new Wild();
    private static final int LIMIT = 20000;

    private final Checker ck;
    private final Infer infer;
    private final Diagnostics diag;
    private int steps;

    Exhaustiveness(Checker ck, Infer infer, Solver solver, ParamEnv env, Diagnostics diag) {
        this.ck = ck;
        this.infer = infer;
        this.diag = diag;
    }

    void checkMatch(MatchExpr me, Ty scrutTy, Body body) {
        var type = infer.resolve(scrutTy);
        if (hasErrorTy(type)) return;
        var rows = new ArrayList<List<P>>();
        for (var arm : me.arms()) {
            var p = lower(arm.pat(), body);
            if (p == null) return;
            var row = List.of(p);
            if (steps < LIMIT && !useful(rows, row, List.of(type)) && !diag.hasErrors()) {
                diag.warning(arm.pat().start(), arm.pat().end(), "unreachable pattern");
            }
            if (arm.guard() == null) rows.add(row);
        }
        if (steps >= LIMIT) return;
        var witnesses = new ArrayList<String>();
        missing(rows, type, witnesses);
        if (steps >= LIMIT || witnesses.isEmpty()) return;
        String list;
        if (witnesses.size() == 1) {
            list = "`" + witnesses.get(0) + "`";
        } else if (witnesses.size() <= 3) {
            list = "`" + String.join("`, `", witnesses.subList(0, witnesses.size() - 1)) + "` and `" + witnesses.get(witnesses.size() - 1) + "`";
        } else {
            list = "`" + String.join("`, `", witnesses.subList(0, 3)) + "` and " + (witnesses.size() - 3) + " more";
        }
        diag.error(me.scrutinee().start(), me.scrutinee().end(), "non-exhaustive patterns: " + list + " not covered");
    }

    private boolean hasErrorTy(Ty t) {
        if (t instanceof ErrorTy || t instanceof InferTy) return true;
        for (var child : Infer.children(t)) {
            if (hasErrorTy(child)) return true;
        }
        return false;
    }

    private @Nullable P lower(Pat p, Body body) {
        if (p instanceof WildPat || p instanceof RestPat) return WILD;
        if (p instanceof BindPat bp) {
            var target = body.res.get(bp);
            P named = null;
            if (target instanceof VariantDef v) named = new Ctor(v, List.of());
            if (target instanceof ConstDef c) named = constPattern(c);
            if (named != null) {
                if (body.extra.get(bp) instanceof BodyChecker.PatDerefs derefs) {
                    for (var i = 0; i < derefs.count(); i++) named = new Ctor("ref", List.of(named));
                }
                return named;
            }
            var sub = bp.sub();
            return sub == null ? WILD : lower(sub, body);
        }
        if (p instanceof OrPat op) {
            var alts = new ArrayList<P>();
            for (var alt : op.alts()) {
                var l = lower(alt, body);
                if (l == null) return null;
                alts.add(l);
            }
            return new Or(alts);
        }
        if (p instanceof RefPat rp) {
            var inner = lower(rp.inner(), body);
            return inner == null ? null : new Ctor("ref", List.of(inner));
        }
        var type = infer.resolve(body.patTypes.getOrDefault(p, Types.ERROR));
        P result = lowerInner(p, body, type);
        if (result == null) return null;
        if (body.extra.get(p) instanceof BodyChecker.PatDerefs derefs) {
            for (var i = 0; i < derefs.count(); i++) result = new Ctor("ref", List.of(result));
        }
        return result;
    }

    private @Nullable P constPattern(ConstDef c) {
        var value = c.value;
        if (value == null) return WILD;
        var lit = literalValue(value);
        return lit == null ? new Ctor("opaque", List.of()) : lit;
    }

    private @Nullable P lowerInner(Pat p, Body body, Ty type) {
        if (p instanceof LitPat lp) {
            var lit = literalValue(lp.lit());
            return lit == null ? new Ctor("opaque", List.of()) : lit;
        }
        if (p instanceof RangePat rp) {
            var lo = rp.lo();
            var hi = rp.hi();
            var kind = type instanceof Prim prim ? prim.kind() : null;
            long min = kind == null ? Long.MIN_VALUE : (long) Math.max(kind.min(), Long.MIN_VALUE);
            long max = kind == null ? Long.MAX_VALUE : (long) Math.min(kind.max(), Long.MAX_VALUE);
            if (kind == PrimKind.CHAR) {
                min = 0;
                max = 0x10FFFF;
            }
            var l = lo == null ? (Long) min : longValue(lo, body);
            var h = hi == null ? (Long) max : longValue(hi, body);
            if (l == null || h == null) return new Ctor("opaque", List.of());
            return new Range(l, rp.inclusive() || hi == null ? h : h - 1);
        }
        if (p instanceof TuplePat tp) {
            var tt = type instanceof TupleTy t ? t : null;
            var n = tt == null ? tp.elems().size() : tt.elems().size();
            var args = expandRest(tp.elems(), n, body);
            return args == null ? null : new Ctor("tuple", args);
        }
        if (p instanceof PathPat pp) {
            var target = body.res.get(pp);
            if (target instanceof BodyChecker.TypedRes tr && tr.def() instanceof VariantDef v) return new Ctor(v, List.of());
            if (target instanceof ConstDef c) return constPattern(c);
            return new Ctor("opaque", List.of());
        }
        if (p instanceof TupleStructPat tp) {
            var target = body.res.get(tp);
            if (!(target instanceof BodyChecker.TypedRes tr) || !(tr.def() instanceof VariantDef v)) return null;
            var args = expandRest(tp.elems(), v.fields.size(), body);
            return args == null ? null : new Ctor(v, args);
        }
        if (p instanceof StructPat sp) {
            var target = body.res.get(sp);
            if (!(target instanceof BodyChecker.TypedRes tr) || !(tr.def() instanceof VariantDef v)) return null;
            var args = new ArrayList<P>();
            for (var field : v.fields) {
                P sub = WILD;
                for (var fp : sp.fields()) {
                    if (fp.name().equals(field.name)) {
                        sub = lower(fp.pat(), body);
                        if (sub == null) return null;
                    }
                }
                args.add(sub);
            }
            return new Ctor(v, args);
        }
        if (p instanceof SlicePat sp) return lowerSlice(sp, body, type);
        return WILD;
    }

    private static boolean isRest(Pat p) {
        return p instanceof RestPat || (p instanceof BindPat bp && bp.sub() instanceof RestPat);
    }

    private @Nullable P lowerSlice(SlicePat sp, Body body, Ty type) {
        var elems = sp.elems();
        var restIndex = -1;
        for (var i = 0; i < elems.size(); i++) {
            if (isRest(elems.get(i))) restIndex = i;
        }
        if (type instanceof ArrayTy at) {
            if (at.len() < 0 || at.len() > MAX_ARRAY) return null;
            var n = (int) at.len();
            var args = new ArrayList<P>();
            for (var i = 0; i < elems.size(); i++) {
                if (i == restIndex) {
                    for (var j = 0; j < n - (elems.size() - 1); j++) args.add(WILD);
                    continue;
                }
                var l = lower(elems.get(i), body);
                if (l == null) return null;
                args.add(l);
            }
            if (args.size() != n) return null;
            return new Ctor("array", args);
        }
        if (!(type instanceof SliceTy)) return null;
        var args = new ArrayList<P>();
        for (var i = 0; i < elems.size(); i++) {
            if (i == restIndex) continue;
            var l = lower(elems.get(i), body);
            if (l == null) return null;
            args.add(l);
        }
        if (restIndex < 0) return new Ctor(new SliceShape(elems.size(), 0, false), args);
        return new Ctor(new SliceShape(restIndex, elems.size() - restIndex - 1, true), args);
    }

    private List<P> sliceCtors(List<List<P>> rows, @Nullable P extra) {
        var maxFixed = -1;
        var maxVar = 0;
        var heads = new ArrayList<P>();
        for (var row : rows) {
            if (!row.isEmpty()) heads.add(row.get(0));
        }
        if (extra != null) heads.add(extra);
        for (var h : heads) {
            if (h instanceof Ctor c && c.ctor() instanceof SliceShape s) {
                if (s.varLen()) {
                    maxVar = Math.max(maxVar, s.prefix() + s.suffix());
                } else {
                    maxFixed = Math.max(maxFixed, s.prefix());
                }
            }
        }
        var maxLen = Math.min(Math.max(maxFixed + 1, maxVar), MAX_ARRAY);
        var out = new ArrayList<P>();
        for (var k = 0; k <= maxLen; k++) {
            var args = new ArrayList<P>();
            for (var i = 0; i < k; i++) args.add(WILD);
            out.add(new Ctor(new SliceShape(k, 0, k == maxLen), args));
        }
        return out;
    }

    private static boolean sliceCovers(SliceShape pattern, SliceShape length) {
        if (!pattern.varLen()) return !length.varLen() && pattern.prefix() == length.prefix();
        return pattern.prefix() + pattern.suffix() <= length.prefix();
    }

    private @Nullable List<P> expandRest(List<Pat> elems, int n, Body body) {
        var out = new ArrayList<P>();
        var restIndex = -1;
        for (var i = 0; i < elems.size(); i++) {
            if (elems.get(i) instanceof RestPat) restIndex = i;
        }
        for (var i = 0; i < elems.size(); i++) {
            if (i == restIndex) {
                for (var j = 0; j < n - (elems.size() - 1); j++) out.add(WILD);
                continue;
            }
            var l = lower(elems.get(i), body);
            if (l == null) return null;
            out.add(l);
        }
        while (out.size() < n) out.add(WILD);
        return out.size() > n ? out.subList(0, n) : out;
    }

    private @Nullable P literalValue(Expr e) {
        if (e instanceof LitExpr lit) {
            return switch (lit.kind()) {
                case BOOL -> new Ctor(lit.boolVal(), List.of());
                case INT, CHAR, BYTE -> {
                    var v = lit.intVal();
                    yield v.bitLength() < 63 ? new Range(v.longValue(), v.longValue()) : new Ctor(v, List.of());
                }
                case STR -> new Ctor("str:" + lit.strVal(), List.of());
                default -> new Ctor("opaque", List.of());
            };
        }
        if (e instanceof UnaryExpr u && u.op() == UnOp.NEG && u.expr() instanceof LitExpr lit && lit.kind() == LitKind.INT) {
            var v = lit.intVal().negate();
            return v.bitLength() < 63 ? new Range(v.longValue(), v.longValue()) : new Ctor(v, List.of());
        }
        return null;
    }

    private @Nullable Long longValue(Expr e, Body body) {
        if (e instanceof LitExpr lit && (lit.kind() == LitKind.INT || lit.kind() == LitKind.CHAR || lit.kind() == LitKind.BYTE)) {
            return lit.intVal().bitLength() < 63 ? lit.intVal().longValue() : null;
        }
        if (e instanceof UnaryExpr u && u.op() == UnOp.NEG) {
            var inner = longValue(u.expr(), body);
            return inner == null ? null : -inner;
        }
        if (e instanceof PathExpr pe) {
            var target = body.res.get(pe);
            if (target instanceof Solver.AssocConst ac && ac.def().value != null) {
                var v = Checker.constInt(ac.def().value);
                if (v != null && v.bitLength() < 63) return v.longValue();
            }
            if (target instanceof ConstDef c && c.value != null) {
                var v = Checker.constInt(c.value);
                if (v != null && v.bitLength() < 63) return v.longValue();
            }
            var name = pe.path().last();
            var type = pe.path().segs().size() == 2 ? PrimKind.byName(pe.path().segs().get(0).name()) : null;
            if (type != null && name.equals("MIN")) return (long) Math.max(type.min(), Long.MIN_VALUE);
            if (type != null && name.equals("MAX")) return (long) Math.min(type.max(), Long.MAX_VALUE);
        }
        return null;
    }

    private boolean useful(List<List<P>> rows, List<P> q, List<Ty> types) {
        if (++steps > LIMIT) return true;
        if (q.isEmpty()) return rows.isEmpty();
        var head = q.get(0);
        if (head instanceof Or or) {
            for (var alt : or.alts()) {
                var nq = new ArrayList<P>();
                nq.add(alt);
                nq.addAll(q.subList(1, q.size()));
                if (useful(rows, nq, types)) return true;
            }
            return false;
        }
        var expandedRows = expandOrs(rows);
        var type = types.get(0);
        if (head instanceof Wild) {
            var ctors = allCtors(type, expandedRows);
            if (ctors != null) {
                for (var c : ctors) {
                    if (useful(specialize(expandedRows, c, type), specializeRow(q, c, type), specializeTypes(types, c, type))) return true;
                }
                return false;
            }
            return useful(defaultMatrix(expandedRows), q.subList(1, q.size()), types.subList(1, types.size()));
        }
        if (head instanceof Ctor hc && hc.ctor() instanceof SliceShape shape) {
            for (var c : sliceCtors(expandedRows, head)) {
                if (!sliceCovers(shape, (SliceShape) ((Ctor) c).ctor())) continue;
                if (useful(specialize(expandedRows, c, type), specializeRow(q, c, type), specializeTypes(types, c, type))) return true;
            }
            return false;
        }
        if (head instanceof Range range && isIntegral(type)) {
            for (var piece : splitRange(range, expandedRows)) {
                if (useful(specialize(expandedRows, piece, type), specializeRow(q, piece, type), specializeTypes(types, piece, type))) return true;
            }
            return false;
        }
        return useful(specialize(expandedRows, head, type), specializeRow(q, head, type), specializeTypes(types, head, type));
    }

    private List<List<P>> expandOrs(List<List<P>> rows) {
        var out = new ArrayList<List<P>>();
        for (var row : rows) expandRow(row, out);
        return out;
    }

    private void expandRow(List<P> row, List<List<P>> out) {
        if (!row.isEmpty() && row.get(0) instanceof Or or) {
            for (var alt : or.alts()) {
                var nr = new ArrayList<P>();
                nr.add(alt);
                nr.addAll(row.subList(1, row.size()));
                expandRow(nr, out);
            }
        } else {
            out.add(row);
        }
    }

    private boolean isIntegral(Ty t) {
        return t instanceof Prim p && (p.kind().integer || p.kind() == PrimKind.CHAR);
    }

    private @Nullable List<P> allCtors(Ty type, List<List<P>> rows) {
        var t = type;
        if (t instanceof Prim p && p.kind() == PrimKind.BOOL) {
            var all = List.<P>of(new Ctor(true, List.of()), new Ctor(false, List.of()));
            return covers(all, rows) ? all : null;
        }
        if (t instanceof Prim && isIntegral(t)) {
            var kind = ((Prim) t).kind();
            long min = kind == PrimKind.CHAR ? 0 : (long) Math.max(kind.min(), Long.MIN_VALUE);
            long max = kind == PrimKind.CHAR ? 0x10FFFF : (long) Math.min(kind.max(), Long.MAX_VALUE);
            var pieces = splitRange(new Range(min, max), rows);
            for (var piece : pieces) {
                if (!headCovered(piece, rows)) return null;
            }
            return pieces;
        }
        if (t instanceof TupleTy tt) {
            var args = new ArrayList<P>();
            for (var e : tt.elems()) args.add(WILD);
            return List.of(new Ctor("tuple", args));
        }
        if (t instanceof RefTy) return List.of(new Ctor("ref", List.of(WILD)));
        if (t instanceof ArrayTy at && at.len() >= 0 && at.len() <= MAX_ARRAY) return List.of(arrayCtor(at));
        if (t instanceof SliceTy) return sliceCtors(rows, null);
        if (t instanceof AdtTy at) {
            var def = at.def();
            if (def.repr != Repr.PLAIN && def.repr != Repr.OPTION) return null;
            var out = new ArrayList<P>();
            for (var v : def.variants) {
                var args = new ArrayList<P>();
                for (var f : v.fields) args.add(WILD);
                out.add(new Ctor(v, args));
            }
            if (!def.isEnum()) return out;
            if (def.variants.isEmpty()) return List.of();
            return covers(out, rows) ? out : null;
        }
        return null;
    }

    private boolean covers(List<P> ctors, List<List<P>> rows) {
        for (var c : ctors) {
            if (!headCovered(c, rows)) return false;
        }
        return true;
    }

    private boolean headCovered(P c, List<List<P>> rows) {
        for (var row : rows) {
            if (row.isEmpty()) continue;
            var h = row.get(0);
            if (h instanceof Ctor hc && c instanceof Ctor cc && sameCtor(hc.ctor(), cc.ctor())) return true;
            if (h instanceof Range hr && c instanceof Range cr && hr.lo() <= cr.lo() && cr.hi() <= hr.hi()) return true;
        }
        return false;
    }

    private static boolean sameCtor(Object a, Object b) {
        return a == b || a.equals(b);
    }

    private List<P> splitRange(Range range, List<List<P>> rows) {
        var bounds = new TreeSet<Long>();
        bounds.add(range.lo());
        if (range.hi() < Long.MAX_VALUE) bounds.add(range.hi() + 1);
        for (var row : rows) {
            if (!row.isEmpty() && row.get(0) instanceof Range r) {
                if (r.lo() > range.lo() && r.lo() <= range.hi()) bounds.add(r.lo());
                if (r.hi() < Long.MAX_VALUE && r.hi() + 1 > range.lo() && r.hi() + 1 <= range.hi()) bounds.add(r.hi() + 1);
            }
        }
        var out = new ArrayList<P>();
        var list = new ArrayList<>(bounds);
        for (var i = 0; i < list.size(); i++) {
            var lo = list.get(i);
            var hi = i + 1 < list.size() ? list.get(i + 1) - 1 : range.hi();
            if (lo <= hi && lo >= range.lo() && hi <= range.hi()) out.add(new Range(lo, hi));
            if (out.size() > 64) break;
        }
        return out;
    }

    private int arity(P c, Ty type) {
        if (c instanceof Ctor ctor) {
            if (ctor.ctor() instanceof VariantDef v) return v.fields.size();
            if (ctor.ctor().equals("tuple")) return type instanceof TupleTy tt ? tt.elems().size() : ctor.args().size();
            if (ctor.ctor().equals("ref")) return 1;
            if (ctor.ctor().equals("array")) return type instanceof ArrayTy at && at.len() >= 0 ? (int) at.len() : ctor.args().size();
            if (ctor.ctor() instanceof SliceShape shape) return shape.prefix() + (shape.varLen() ? 0 : shape.suffix());
            return 0;
        }
        return 0;
    }

    private List<Ty> specializeTypes(List<Ty> types, P c, Ty type) {
        var out = new ArrayList<Ty>();
        if (c instanceof Ctor ctor) {
            if (ctor.ctor() instanceof VariantDef v && type instanceof AdtTy at) {
                var map = Infer.mapOf(at.def().generics, at.args());
                for (var f : v.fields) out.add(Infer.subst(f.type, map));
            } else if (ctor.ctor().equals("tuple") && type instanceof TupleTy tt) {
                out.addAll(tt.elems());
            } else if (ctor.ctor().equals("ref") && type instanceof RefTy rt) {
                out.add(rt.inner());
            } else if (ctor.ctor().equals("array") && type instanceof ArrayTy at) {
                for (var i = 0; i < arity(c, type); i++) out.add(at.elem());
            } else if (ctor.ctor() instanceof SliceShape && type instanceof SliceTy st) {
                for (var i = 0; i < arity(c, type); i++) out.add(st.elem());
            } else {
                for (var i = 0; i < arity(c, type); i++) out.add(Types.ERROR);
            }
        }
        out.addAll(types.subList(1, types.size()));
        return out;
    }

    private List<List<P>> specialize(List<List<P>> rows, P c, Ty type) {
        var out = new ArrayList<List<P>>();
        for (var row : rows) {
            var r = specializeRowOrNull(row, c, type);
            if (r != null) out.add(r);
        }
        return out;
    }

    private List<P> specializeRow(List<P> q, P c, Ty type) {
        var r = specializeRowOrNull(q, c, type);
        return r == null ? List.of() : r;
    }

    private @Nullable List<P> specializeRowOrNull(List<P> row, P c, Ty type) {
        var head = row.get(0);
        var n = arity(c, type);
        var out = new ArrayList<P>();
        if (head instanceof Wild) {
            for (var i = 0; i < n; i++) out.add(WILD);
        } else if (head instanceof Ctor hc && c instanceof Ctor cc && cc.ctor() instanceof SliceShape length) {
            if (!(hc.ctor() instanceof SliceShape shape) || !sliceCovers(shape, length)) return null;
            var args = hc.args();
            if (!shape.varLen()) {
                out.addAll(args);
            } else {
                out.addAll(args.subList(0, shape.prefix()));
                for (var i = 0; i < length.prefix() - shape.prefix() - shape.suffix(); i++) out.add(WILD);
                out.addAll(args.subList(shape.prefix(), args.size()));
            }
        } else if (head instanceof Ctor hc && c instanceof Ctor cc) {
            if (!sameCtor(hc.ctor(), cc.ctor())) return null;
            out.addAll(hc.args());
            while (out.size() < n) out.add(WILD);
        } else if (head instanceof Range hr && c instanceof Range cr) {
            if (!(hr.lo() <= cr.lo() && cr.hi() <= hr.hi())) return null;
        } else {
            return null;
        }
        out.addAll(row.subList(1, row.size()));
        return out;
    }

    private List<List<P>> defaultMatrix(List<List<P>> rows) {
        var out = new ArrayList<List<P>>();
        for (var row : rows) {
            if (row.get(0) instanceof Wild) out.add(row.subList(1, row.size()));
        }
        return out;
    }

    private void missing(List<List<P>> rows, Ty type, List<String> witnesses) {
        var expanded = expandOrs(rows);
        if (!useful(expanded, List.of(WILD), List.of(type))) return;
        var ctors = type instanceof SliceTy ? sliceCtors(expanded, null) : allCtorsOf(type);
        if (ctors == null) {
            if (type instanceof Prim p && (p.kind().integer || p.kind() == PrimKind.CHAR)) {
                var kind = p.kind();
                long min = kind == PrimKind.CHAR ? 0 : (long) Math.max(kind.min(), Long.MIN_VALUE);
                long max = kind == PrimKind.CHAR ? 0x10FFFF : (long) Math.min(kind.max(), Long.MAX_VALUE);
                Range open = null;
                for (var piece : splitRange(new Range(min, max), expanded)) {
                    if (!(piece instanceof Range r)) continue;
                    if (!headCovered(piece, expanded)) {
                        open = open != null && open.hi() + 1 == r.lo() ? new Range(open.lo(), r.hi()) : flush(open, kind, witnesses, r);
                    } else if (open != null) {
                        witnesses.add(rangeText(open, kind));
                        open = null;
                    }
                }
                if (open != null) witnesses.add(rangeText(open, kind));
                if (!witnesses.isEmpty()) return;
            }
            witnesses.add(describeWildcardFor(type, expanded));
            return;
        }
        for (var c : ctors) {
            if (witnesses.size() > 6) break;
            var spec = specialize(expanded, c, type);
            var q = specializeRow(List.of(WILD), c, type);
            var types = specializeTypes(List.of(type), c, type);
            if (useful(spec, q, types)) witnesses.add(witnessText(c, type, spec, types));
        }
    }

    private @Nullable List<P> allCtorsOf(Ty type) {
        if (type instanceof Prim p && p.kind() == PrimKind.BOOL) return List.of(new Ctor(true, List.of()), new Ctor(false, List.of()));
        if (type instanceof RefTy) return List.of(new Ctor("ref", List.of(WILD)));
        if (type instanceof TupleTy tt) {
            var args = new ArrayList<P>();
            for (var e : tt.elems()) args.add(WILD);
            return List.of(new Ctor("tuple", args));
        }
        if (type instanceof ArrayTy at && at.len() >= 0 && at.len() <= MAX_ARRAY) return List.of(arrayCtor(at));
        if (type instanceof AdtTy at && (at.def().repr == Repr.PLAIN || at.def().repr == Repr.OPTION)) {
            var out = new ArrayList<P>();
            for (var v : at.def().variants) {
                var args = new ArrayList<P>();
                for (var f : v.fields) args.add(WILD);
                out.add(new Ctor(v, args));
            }
            return out;
        }
        return null;
    }

    private static Ctor arrayCtor(ArrayTy at) {
        var args = new ArrayList<P>();
        for (var i = 0; i < at.len(); i++) args.add(WILD);
        return new Ctor("array", args);
    }

    private static Range flush(@Nullable Range open, PrimKind kind, List<String> witnesses, Range next) {
        if (open != null) witnesses.add(rangeText(open, kind));
        return next;
    }

    private String describeWildcardFor(Ty type, List<List<P>> rows) {
        if (type instanceof Prim p && (p.kind().integer || p.kind() == PrimKind.CHAR)) {
            var kind = p.kind();
            long min = kind == PrimKind.CHAR ? 0 : (long) Math.max(kind.min(), Long.MIN_VALUE);
            long max = kind == PrimKind.CHAR ? 0x10FFFF : (long) Math.min(kind.max(), Long.MAX_VALUE);
            for (var piece : splitRange(new Range(min, max), rows)) {
                if (!headCovered(piece, rows) && piece instanceof Range r) {
                    return rangeText(r, kind);
                }
            }
        }
        return "_";
    }

    private static String rangeText(Range r, PrimKind kind) {
        var name = kind.name;
        var lo = r.lo() == (long) Math.max(kind.min(), Long.MIN_VALUE) && kind != PrimKind.CHAR ? name + "::MIN" : valueText(r.lo(), kind);
        var hi = r.hi() == (long) Math.min(kind.max(), Long.MAX_VALUE) && kind != PrimKind.CHAR ? name + "::MAX" : valueText(r.hi(), kind);
        if (r.lo() == r.hi()) return lo;
        return lo + "..=" + hi;
    }

    private static String valueText(long v, PrimKind kind) {
        if (kind == PrimKind.CHAR) return "'" + new String(Character.toChars((int) v)) + "'";
        return v + "_" + kind.name;
    }

    private String witnessText(P c, Ty type, List<List<P>> spec, List<Ty> types) {
        if (c instanceof Ctor ctor) {
            if (ctor.ctor() instanceof Boolean b) return b.toString();
            if (ctor.ctor() instanceof VariantDef v) {
                var adt = v.owner;
                var name = adt.isEnum() ? (isPreludeVariant(adt) ? v.name : adt.name + "::" + v.name) : adt.name;
                var sub = subWitnesses(spec, types, v.fields.size());
                return switch (v.kind) {
                    case UNIT -> name;
                    case TUPLE -> name + "(" + String.join(", ", sub) + ")";
                    case NAMED -> name + " { .. }";
                };
            }
            if (ctor.ctor().equals("tuple")) return "(" + String.join(", ", subWitnesses(spec, types, ((Ctor) c).args().size())) + ")";
            if (ctor.ctor().equals("ref")) return "&" + String.join("", subWitnesses(spec, types, 1));
            if (ctor.ctor().equals("array")) return "[" + String.join(", ", subWitnesses(spec, types, arity(c, type))) + "]";
            if (ctor.ctor() instanceof SliceShape shape) {
                var parts = new ArrayList<>(subWitnesses(spec, types, shape.prefix()));
                if (shape.varLen()) parts.add("..");
                return "[" + String.join(", ", parts) + "]";
            }
        }
        return "_";
    }

    private boolean isPreludeVariant(AdtDef adt) {
        return adt == ck.lang.get("option") || adt == ck.lang.get("result");
    }

    private List<String> subWitnesses(List<List<P>> spec, List<Ty> types, int n) {
        var out = new ArrayList<String>();
        for (var i = 0; i < n; i++) out.add("_");
        for (var i = 0; i < n && i < types.size(); i++) {
            var colType = types.get(i);
            List<P> ctors;
            if (colType instanceof SliceTy) {
                var heads = new ArrayList<List<P>>();
                for (var row : spec) {
                    if (i < row.size()) heads.add(List.of(row.get(i)));
                }
                ctors = sliceCtors(heads, null);
            } else {
                ctors = allCtorsOf(colType);
            }
            if (ctors == null || ctors.size() <= 1 && !(colType instanceof AdtTy) && !(colType instanceof SliceTy)) continue;
            var column = new ArrayList<List<P>>();
            for (var row : spec) {
                var others = true;
                for (var j = 0; j < row.size(); j++) {
                    if (j != i && !(row.get(j) instanceof Wild)) others = false;
                }
                if (others && i < row.size()) column.add(List.of(row.get(i)));
            }
            var missing = new ArrayList<String>();
            if (useful(column, List.of(WILD), List.of(colType))) {
                for (var c : ctors) {
                    var s = specialize(column, c, colType);
                    if (useful(s, specializeRow(List.of(WILD), c, colType), specializeTypes(List.of(colType), c, colType))) {
                        missing.add(witnessText(c, colType, s, specializeTypes(List.of(colType), c, colType)));
                        break;
                    }
                }
            }
            if (!missing.isEmpty()) {
                out.set(i, missing.get(0));
                break;
            }
        }
        return out;
    }

    @SuppressWarnings("unused")
    private static BigInteger unused() {
        return BigInteger.ZERO;
    }
}
