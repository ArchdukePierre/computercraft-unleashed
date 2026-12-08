// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.cfamily.CxxSyms.Capture;
import dan200.computercraft.core.lang.cfamily.CxxSyms.ConstVal;
import dan200.computercraft.core.lang.cfamily.CxxSyms.LambdaInfo;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Namespace;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Overload;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Pack;
import dan200.computercraft.core.lang.cfamily.CxxSyms.ParamPack;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Template;
import dan200.computercraft.core.lang.cfamily.Ir.E;
import dan200.computercraft.core.lang.cfamily.Ir.Op;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

final class CxxExpr {
    private final Cxx cx;
    private final Sema sema;
    private final Diags diags;
    private int allowOverload;
    private int lambdaIds;

    CxxExpr(Cxx cx) {
        this.cx = cx;
        this.sema = cx.sema;
        this.diags = cx.diags;
    }

    static E mk(Op op, CType t, Token tok) {
        return new E(op, t, tok);
    }

    E error(Token tok) {
        return sema.error(tok);
    }

    @Nullable E expr(Ast.Expr x) {
        if (x instanceof Ast.Ident id) return ident(id);
        if (x instanceof Ast.This t) return thisExpr(t.tok);
        if (x instanceof Ast.Call c) return call(c);
        if (x instanceof Ast.Construct c) return constructExpr(c);
        if (x instanceof Ast.New n) return newExpr(n);
        if (x instanceof Ast.Delete d) return deleteExpr(d);
        if (x instanceof Ast.Throw t) return throwExpr(t);
        if (x instanceof Ast.Lambda l) return lambda(l);
        if (x instanceof Ast.Typeid t) return typeid(t);
        if (x instanceof Ast.Noexcept n) {
            sema.unevaluated++;
            try {
                sema.expr(n.e);
            } finally {
                sema.unevaluated--;
            }
            return sema.iconst(0, CType.BOOL, n.tok);
        }
        if (x instanceof Ast.SizeofPack sp) return sizeofPack(sp);
        if (x instanceof Ast.Fold f) return fold(f);
        if (x instanceof Ast.PackExpansion pe) {
            diags.error(pe.tok, "pack expansion is not allowed here");
            return error(pe.tok);
        }
        if (x instanceof Ast.Unary u) return unary(u);
        if (x instanceof Ast.Binary b) return binary(b);
        if (x instanceof Ast.Cond c) return condExpr(c);
        if (x instanceof Ast.InitList il) return bracedArg(il);
        if (x instanceof Ast.Requires r) return sema.iconst(cx.tm.requiresExpr(r) ? 1 : 0, CType.BOOL, r.tok);
        return null;
    }

    private E ident(Ast.Ident id) {
        var n = id.name;
        var lastPart = Cxx.last(n);
        cx.currentTok = lastPart.tok;
        var o = cx.resolveParts(n, n.parts.size(), false);
        if (o == null) {
            if (n.parts.size() == 1 && !n.global && n.decltypeQual == null) return sema.ident(id);
            cx.resolveParts(n, n.parts.size(), true);
            return error(lastPart.tok);
        }
        return entity(o, lastPart.tok, lastPart.id, n.parts.size() > 1 || n.global);
    }

    E entity(Object o, Token tok, String name, boolean qualified) {
        if (o instanceof Ir.Var v) {
            if (v.bindingExpr != null) return v.bindingExpr;
            var owner = cx.cls.staticOwner.get(v);
            if (owner != null) checkAccess(owner, cx.cls.staticAccess.getOrDefault(v, Cxx.PUBLIC), tok, name, false);
            return cx.varRef(v, tok);
        }
        if (o instanceof Capture cap) return captureRef(cap, tok);
        if (o instanceof Record.Field f) {
            var obj = implicitObject(f.owner, tok);
            if (obj == null) {
                if (sema.unevaluated > 0) {
                    var e = mk(Op.MEMBER, f.type.isRef() ? f.type.elem() : f.type, tok);
                    var d = mk(Op.DEREF, CType.record(f.owner), tok);
                    d.a = sema.iconst(0, CType.ptr(CType.record(f.owner)), tok);
                    d.lvalue = true;
                    e.a = d;
                    e.ref = f;
                    e.lvalue = true;
                    return e;
                }
                diags.error(tok, "invalid use of non-static data member '" + name + "'");
                return error(tok);
            }
            checkAccess(f.owner, f.access, tok, name, false);
            return fieldOf(obj, f, tok);
        }
        if (o instanceof CxxClass.AnonMember am) {
            var obj = implicitObject(am.anon.owner, tok);
            if (obj == null) {
                diags.error(tok, "invalid use of non-static data member '" + name + "'");
                return error(tok);
            }
            return cx.cls.anonAccess(obj, am, tok);
        }
        if (o instanceof EnumInfo.Const k) return sema.iconst(k.value, k.type, tok);
        if (o instanceof ConstVal cv) return sema.iconst(cv.value, cv.type, tok);
        if (o instanceof Ir.Func f) return funcRefExpr(f, tok);
        if (o instanceof Overload ov) {
            var single = singleFunction(ov);
            if (single != null && (single.owner == null || single.isStaticMember)) return funcRefExpr(single, tok);
            if (allowOverload > 0 || single == null) {
                var e = mk(Op.FUNC, CType.ERROR, tok);
                e.ref = ov;
                if (allowOverload == 0 && single == null) {
                    diags.error(tok, "reference to overloaded function could not be resolved; did you mean to call it?");
                }
                return e;
            }
            if (single.owner != null && !single.isStaticMember) {
                diags.error(tok, "reference to non-static member function must be called");
                return error(tok);
            }
            return funcRefExpr(single, tok);
        }
        if (o instanceof Template t && t.isFunc()) {
            var ov = new Overload(t.name, t.owner);
            ov.fns.add(t);
            var e = mk(Op.FUNC, CType.ERROR, tok);
            e.ref = ov;
            if (allowOverload == 0) diags.error(tok, "reference to overloaded function could not be resolved; did you mean to call it?");
            return e;
        }
        if (o instanceof Template t && t.kind == 'v') {
            diags.error(tok, "use of variable template '" + name + "' requires template arguments");
            return error(tok);
        }
        if (o instanceof ParamPack) {
            diags.error(tok, "expression contains unexpanded parameter pack '" + name + "'");
            return error(tok);
        }
        if (o instanceof Namespace) {
            diags.error(tok, "unexpected namespace name '" + name + "': expected expression");
            return error(tok);
        }
        if (o instanceof Record || o instanceof Scope.Typedef || o instanceof EnumInfo || o instanceof CType || o instanceof Template) {
            diags.error(tok, "'" + name + "' does not refer to a value");
            return error(tok);
        }
        diags.error(tok, "use of undeclared identifier '" + name + "'");
        return error(tok);
    }

    private static Ir.@Nullable Func singleFunction(Overload ov) {
        if (ov.fns.size() != 1 || ov.targs != null) return null;
        return ov.fns.get(0) instanceof Ir.Func f ? f : null;
    }

    E funcRefExpr(Ir.Func f, Token tok) {
        cx.use(f, tok);
        var e = mk(Op.FUNC, f.type, tok);
        e.ref = f;
        e.lvalue = true;
        return e;
    }

    E fieldOf(E obj, Record.Field f, Token tok) {
        var o = obj;
        var r = o.type.rec;
        if (r != null && r != f.owner) {
            var path = Cxx.basePath(r, f.owner);
            if (path != null) o = toBase(o, path);
        }
        if (!o.lvalue) o = materialize(o, false, tok);
        var e = sema.fieldAccess(o, f, tok);
        if (e.type.isRef()) return cx.deref(e);
        e.xvalue = o.xvalue;
        return e;
    }

    private E captureRef(Capture cap, Token tok) {
        var f = sema.fn;
        if (f == null || f.owner != cap.closure) {
            diags.error(tok, "variable cannot be captured here");
            return error(tok);
        }
        var obj = closureObject(cap.closure, tok);
        var m = sema.fieldAccess(obj, cap.field, tok);
        if (cap.byRef) {
            var d = mk(Op.DEREF, cap.type, tok);
            d.a = sema.rv(m);
            d.lvalue = true;
            return d;
        }
        return m;
    }

    private E closureObject(Record closure, Token tok) {
        var f = Objects.requireNonNull(sema.fn);
        var pt = CType.ptr(CType.record(closure).withQuals(f.isConst, false));
        var t = mk(Op.THIS, pt, tok);
        var d = mk(Op.DEREF, pt.elem(), tok);
        d.a = t;
        d.lvalue = true;
        return d;
    }

    @Nullable E implicitObject(Record owner, Token tok) {
        if (cx.thisOverride != null) {
            var o = cx.thisOverride;
            if (o.type.rec == owner || o.type.rec != null && Cxx.basePath(o.type.rec, owner) != null) return o;
        }
        var ptr = thisPointer(tok, false);
        if (ptr == null) return null;
        var cls = ptr.type.elem().rec;
        if (cls == null) return null;
        if (cls != owner && Cxx.basePath(cls, owner) == null) {
            return null;
        }
        var d = mk(Op.DEREF, ptr.type.elem(), tok);
        d.a = ptr;
        d.lvalue = true;
        return d;
    }

    @Nullable E thisPointer(Token tok, boolean report) {
        var f = sema.fn;
        if (f == null) return null;
        if (f.isLambdaCall && f.owner != null && f.owner.lambdaInfo instanceof LambdaInfo info) {
            if (info.thisField == null) {
                if (report) diags.error(tok, "'this' cannot be implicitly captured in this context");
                return null;
            }
            var obj = closureObject(f.owner, tok);
            var m = sema.fieldAccess(obj, info.thisField, tok);
            if (info.thisByCopy) return cx.addressOf(m, tok);
            var v = sema.rv(m);
            v.type = info.thisField.type;
            return v;
        }
        if (f.owner == null || f.isStaticMember) return null;
        return mk(Op.THIS, CType.ptr(CType.record(f.owner).withQuals(f.isConst, false)), tok);
    }

    private E thisExpr(Token tok) {
        var p = thisPointer(tok, true);
        if (p == null) {
            if (sema.fn == null || !sema.fn.isLambdaCall) diags.error(tok, "invalid use of 'this' outside of a non-static member function");
            return error(tok);
        }
        return p;
    }

    void checkAccess(Record owner, int access, Token tok, String name, boolean ctor) {
        if (access <= Cxx.PUBLIC) return;
        var f = sema.fn;
        if (f != null && f.isLambdaCall && f.owner != null && f.owner.lambdaInfo instanceof LambdaInfo info) f = info.encloser;
        if (f == null && sema.isSystem(tok)) return;
        if (f != null && (f.system || sema.isSystem(f.tok))) return;
        if (sema.isSystem(tok)) return;
        var ctx = f == null ? null : f.owner;
        if (ctx != null) {
            for (var c = ctx; c != null; c = c.outer) {
                if (c == owner) return;
                if (access == Cxx.PROTECTED && Cxx.basePath(c, owner) != null) return;
            }
        }
        if (cx.thisOverride != null && cx.thisOverride.type.rec == owner) return;
        for (var s = sema.scope; s != null; s = s.parent) {
            if (s.kind == Scope.CLASS && s.owner instanceof Record sr) {
                for (var c = sr; c != null; c = c.outer) {
                    if (c == owner) return;
                    if (access == Cxx.PROTECTED && Cxx.basePath(c, owner) != null) return;
                }
            }
        }
        for (var fr : owner.friends) {
            if (fr == f || fr == ctx) return;
            if (f != null && fr instanceof Ir.Func ff && ff.templateInfo != null && f.templateInfo == ff.templateInfo) return;
            if (ctx != null && fr instanceof Record fr2 && (ctx == fr2 || ctx.template != null && ctx.template == fr2.template)) return;
        }
        if (f != null && f.templateInfo instanceof Template t) {
            for (var fr : owner.friends) {
                if (fr == t) return;
            }
        }
        var level = access == Cxx.PRIVATE ? "private" : "protected";
        if (ctor) {
            diags.error(tok, "calling a " + level + " constructor of class '" + owner.qualName + "'");
        } else {
            diags.error(tok, "'" + name + "' is a " + level + " member of '" + owner.qualName + "'");
        }
    }

    E materialize(E e, boolean extend, Token tok) {
        if (e.lvalue) return e;
        if (isObjectView(e)) return objectOf(e);
        var t = e.type;
        if (t.isError()) return e;
        Ir.Var tmp;
        E m;
        if (t.isRecord() && (e.op == Op.CTOR || e.op == Op.CALL || e.op == Op.VCALL)) {
            if (e.s2 instanceof Ir.Var existing) {
                tmp = existing;
            } else {
                tmp = cx.newTemp(t.unqual(), tok);
                e.s2 = tmp;
            }
            m = e;
        } else {
            tmp = cx.newTemp(t.unqual(), tok);
            m = mk(Op.TEMP, t, tok);
            m.s2 = tmp;
            m.a = e;
        }
        m.lvalue = true;
        m.xvalue = true;
        if (t.isRecord() && t.rec != null) {
            var d = cx.cls.dtorOf(t.rec);
            if (d != null) {
                cx.use(d, tok);
                var call = dtorCall(d, tempAddress(tmp, tok), 0, tok);
                if (extend && sema.fn != null && !cx.cleanups.isEmpty()) {
                    cx.addCleanup(call);
                } else if (extend) {
                    cx.cls.staticTempDtors.add(new Object[]{ d, tmp });
                } else {
                    var flag = cx.addTemp(call, tok);
                    if (flag != null) {
                        var fe = mk(Op.VAR, CType.BOOL, tok);
                        fe.ref = flag;
                        m.c = fe;
                    }
                }
            }
        }
        return m;
    }

    private E tempAddress(Ir.Var tmp, Token tok) {
        var v = mk(Op.VAR, tmp.type, tok);
        v.ref = tmp;
        v.lvalue = true;
        tmp.addrTaken = true;
        var a = mk(Op.ADDR, CType.ptr(tmp.type), tok);
        a.a = v;
        return a;
    }

    E asXvalue(E e) {
        if (!e.lvalue || e.xvalue) return e;
        var x = mk(e.op, e.type, e.tok);
        Sema.copyInto(e, x);
        x.lvalue = true;
        x.xvalue = true;
        x.implicit = e.implicit;
        return x;
    }

    E toBase(E obj, List<Record.Base> path) {
        var o = obj;
        for (var b : path) {
            var f = Objects.requireNonNull(b.field);
            var m = mk(Op.MEMBER, CType.record(b.rec).withQuals(o.type.cnst, o.type.vol), o.tok);
            m.a = o;
            m.ref = f;
            m.lvalue = o.lvalue || o.op == Op.DEREF;
            m.xvalue = o.xvalue;
            o = m;
        }
        return o;
    }

    E upcast(E ptr, List<Record.Base> path, CType to, Token tok) {
        var off = Cxx.pathOffset(path);
        if (off == 0) {
            var c = mk(Op.CAST, to, tok);
            c.a = ptr;
            c.implicit = true;
            return c;
        }
        var u = mk(Op.UPCAST, to, tok);
        u.a = ptr;
        u.i = off;
        return u;
    }

    E dtorCall(Ir.Func d, E addr, long count, Token tok) {
        var e = mk(Op.DTOR, CType.VOID, tok);
        e.ref = d;
        e.a = addr;
        e.i = count;
        return e;
    }

    List<Ir.Func> ctorsOf(Record r) {
        if (!r.complete && r.template != null) cx.tm.complete(r);
        if (r.inheritsCtors != null) cx.cls.inheritCtors(r);
        return r.ctors;
    }

    List<Template> ctorTemplatesOf(Record r) {
        return cx.tm.ctorTemplates(r);
    }

    private List<Object> ctorCandidates(Record r, boolean copyInit) {
        var out = new ArrayList<Object>();
        for (var c : ctorsOf(r)) {
            if (copyInit && c.isExplicit) continue;
            out.add(c);
        }
        for (var t : ctorTemplatesOf(r)) out.add(t);
        return out;
    }

    E ctorExpr(Ir.Func f, CType t, List<E> args, Token tok) {
        var r = Objects.requireNonNull(t.rec);
        if (cx.cls.isTrivial(f)) {
            var e = mk(Op.CTOR, t.unqual(), tok);
            if (!args.isEmpty()) {
                var src = args.get(0);
                if (!src.lvalue) src = materialize(src, false, tok);
                e.args = new E[]{ src };
            }
            return e;
        }
        cx.use(f, tok);
        var e = mk(Op.CTOR, t.unqual(), tok);
        e.ref = f;
        e.args = convertArgs(f, args, tok).toArray(new E[0]);
        if (r.polymorphic) r.vtableUsed = true;
        return e;
    }

    E construct(CType t, List<E> args, Token tok, boolean direct, Token argTok) {
        if (t.isError()) return error(tok);
        for (var a : args) {
            if (a.type.isError() && !isBraced(a)) return error(tok);
        }
        if (!t.isRecord() || t.rec == null) {
            if (args.isEmpty()) return zeroOf(t, tok);
            if (args.size() > 1) {
                diags.error(args.get(1).tok, "excess elements in scalar initializer");
                return error(tok);
            }
            var a = args.get(0);
            if (isBraced(a)) return listInit(t, bracedList(a), true, tok);
            if (t.isRef()) return cx.conv.bindRef(a, t, tok, false);
            return direct ? cStyleCast(t, a, tok) : cx.conv.convert(a, t, "initializing", argTok);
        }
        var r = t.rec;
        if (!r.complete && r.template != null) cx.tm.complete(r);
        if (!r.complete) {
            diags.error(tok, "variable has incomplete type " + sema.typeStr(t));
            return error(tok);
        }
        if (r.isAbstract && !constructingSubobject) {
            diags.error(tok, "variable type " + sema.typeStr(t) + " is an abstract class");
            return error(tok);
        }
        var cands = ctorCandidates(r, !direct);
        var f = cx.conv.resolve(cands, null, args, null);
        return constructWith(f, t, r, args, tok, direct, argTok);
    }

    private E constructWith(Ir.@Nullable Func f, CType t, Record r, List<E> args, Token tok, boolean direct, Token argTok) {
        if (f == null) {
            if (cx.conv.lastFailure == CxxConv.AMBIGUOUS) {
                diags.error(tok, "call to constructor of " + sema.typeStr(t.unqual()) + " is ambiguous");
            } else if (!direct && args.size() == 1 && !isBraced(args.get(0))) {
                var a = args.get(0);
                if (a.type.isRecord() && a.type.rec != null) {
                    var c = cx.conv.userConvert(a, t, false, tok);
                    if (c != null) return c;
                }
                diags.error(argTok, "no viable conversion from " + sema.typeStr(a.type.unqual()) + " to " + sema.typeStr(t.unqual()));
            } else {
                diags.error(tok, "no matching constructor for initialization of " + sema.typeStr(t.unqual()));
            }
            return error(tok);
        }
        if (f.isDeleted) {
            var implicit = cx.cls.implicitKind.containsKey(f) && !f.isDefaulted || cx.cls.implicitKind.containsKey(f) && f.syntax == null && f.isDeleted;
            var what = CxxClass.copyKind(r, f) == 1 ? "copy constructor" : CxxClass.copyKind(r, f) == 2 ? "move constructor" : f.params.isEmpty() ? "default constructor" : "constructor";
            diags.error(tok, "call to " + (implicit ? "implicitly-deleted " : "deleted ") + (implicit ? what : "constructor") + " of " + sema.typeStr(t.unqual()));
            return error(tok);
        }
        checkAccess(r, f.access, tok, r.name, true);
        return ctorExpr(f, t, args, tok);
    }

    private E zeroOf(CType t, Token tok) {
        if (t.isRef()) {
            diags.error(tok, "reference to type " + sema.typeStr(t.elem()) + " requires an initializer");
            return error(tok);
        }
        if (t.isVoid()) return lvoid(tok);
        if (t.isFloat()) return sema.fconst(0, t, tok);
        return sema.iconst(0, t.unqual(), tok);
    }

    private E lvoid(Token tok) {
        var c = mk(Op.CAST, CType.VOID, tok);
        c.a = sema.iconst(0, CType.INT, tok);
        return c;
    }

    static boolean isObjectView(E e) {
        return !e.lvalue && e.type.isRecord() && (e.op == Op.VAR || e.op == Op.DEREF || e.op == Op.MEMBER);
    }

    static E objectOf(E e) {
        var l = new E(e.op, e.type, e.tok);
        Sema.copyInto(e, l);
        l.lvalue = true;
        return l;
    }

    E copyInit(CType t, E e, Token tok) {
        if (e.type.isError()) return e;
        if (isObjectView(e)) e = objectOf(e);
        if (isBraced(e)) return listInit(t, bracedList(e), false, tok);
        if (!t.isRecord() || t.rec == null) return cx.conv.convert(e, t, "initializing", tok);
        var et = e.type;
        if (et.isRecord() && et.rec == t.rec) {
            if (!e.lvalue) return e;
            return construct(t, List.of(e), tok, false, tok);
        }
        if (et.isRecord() && et.rec != null && Cxx.basePath(et.rec, t.rec) != null) {
            return construct(t, List.of(e), tok, false, tok);
        }
        if (et.isRecord() && et.rec != null) {
            var c = cx.conv.userConvert(e, t, false, tok);
            if (c != null) return c;
        }
        return construct(t, List.of(e), tok, false, tok);
    }

    @Nullable E defaultInit(CType t, Token tok) {
        if (!t.isRecord() || t.rec == null) return null;
        var r = t.rec;
        if (!r.complete && r.template != null) cx.tm.complete(r);
        if (!r.complete) return null;
        if (cx.cls.trivialDefault(r)) return null;
        var f = cx.conv.resolve(ctorCandidates(r, false), null, List.of(), null);
        if (f == null) {
            if (cx.conv.lastFailure == CxxConv.AMBIGUOUS) {
                diags.error(tok, "call to constructor of " + sema.typeStr(t.unqual()) + " is ambiguous");
            } else {
                diags.error(tok, "no matching constructor for initialization of " + sema.typeStr(t.unqual()));
            }
            return null;
        }
        if (f.isDeleted) {
            diags.error(tok, "call to implicitly-deleted default constructor of " + sema.typeStr(t.unqual()));
            return null;
        }
        checkAccess(r, f.access, tok, r.name, true);
        if (cx.cls.isTrivial(f)) return null;
        return ctorExpr(f, t, List.of(), tok);
    }

    E valueInit(CType t, Token tok) {
        if (!t.isRecord() || t.rec == null) return zeroOf(t, tok);
        var r = t.rec;
        if (!r.complete && r.template != null) cx.tm.complete(r);
        var f = cx.conv.resolve(ctorCandidates(r, false), null, List.of(), null);
        if (f == null) {
            diags.error(tok, cx.conv.lastFailure == CxxConv.AMBIGUOUS ? "call to constructor of " + sema.typeStr(t.unqual()) + " is ambiguous"
                : "no matching constructor for initialization of " + sema.typeStr(t.unqual()));
            return error(tok);
        }
        if (f.isDeleted) {
            diags.error(tok, "call to implicitly-deleted default constructor of " + sema.typeStr(t.unqual()));
            return error(tok);
        }
        var userProvided = !cx.cls.implicitKind.containsKey(f) && !f.isDefaulted;
        var e = cx.cls.isTrivial(f) ? mk(Op.CTOR, t.unqual(), tok) : ctorExpr(f, t, List.of(), tok);
        if (!userProvided) e.s = "zero";
        return e;
    }

    private boolean constructingSubobject;

    @Nullable E constructAt(E addr, CType t, List<E> args, boolean braces, Token tok) {
        E c;
        var old = constructingSubobject;
        constructingSubobject = true;
        try {
            if (braces) {
                c = listInitFromArgs(t, args, tok);
            } else {
                c = construct(t, args, tok, true, tok);
            }
        } finally {
            constructingSubobject = old;
        }
        if (c.type.isError()) return null;
        var plan = new Ir.Init();
        Cxx.setPlan(plan, c);
        return Cxx.initAt(addr, plan, t, tok);
    }

    private E listInitFromArgs(CType t, List<E> args, Token tok) {
        if (args.isEmpty()) return valueInit(t, tok);
        if (t.isRecord() && t.rec != null && !cx.cls.isAggregate(t)) return construct(t, args, tok, true, tok);
        if (args.size() == 1 && args.get(0).type.isRecord() && args.get(0).type.rec == t.rec) return copyInit(t, args.get(0), tok);
        return construct(t, args, tok, true, tok);
    }

    E bracedArg(Ast.InitList il) {
        var e = mk(Op.COMPLIT, CType.VOID, il.tok);
        e.ref = il;
        e.s = "braced";
        return e;
    }

    static boolean isBraced(E e) {
        return e.op == Op.COMPLIT && "braced".equals(e.s);
    }

    static Ast.InitList bracedList(E e) {
        return (Ast.InitList) Objects.requireNonNull(e.ref);
    }

    E listInit(CType t, Ast.InitList il, boolean direct, Token tok) {
        if (t.isError()) return error(tok);
        if (!t.isRecord() || t.rec == null) {
            if (t.isArray()) {
                var plan = cInit(t, il, tok);
                var e = mk(Op.CTOR, t, tok);
                e.ref = plan;
                return e;
            }
            if (il.items.isEmpty()) return zeroOf(t, tok);
            if (il.items.size() > 1) {
                diags.error(il.items.get(1).value.tok, "excess elements in scalar initializer");
                return error(tok);
            }
            var x = il.items.get(0).value;
            if (x instanceof Ast.InitList inner) return listInit(t, inner, direct, tok);
            var v = sema.expr(x);
            if (t.isRef()) return cx.conv.bindRef(v, t, tok, false);
            return cx.conv.convert(v, t, "initializing", x.tok);
        }
        var r = t.rec;
        if (!r.complete && r.template != null) cx.tm.complete(r);
        if (!r.complete) {
            diags.error(tok, "variable has incomplete type " + sema.typeStr(t));
            return error(tok);
        }
        if (isInitializerList(r)) return initListFromBraces(il, initListElem(r), tok);
        if (il.items.isEmpty() && (!cx.cls.isAggregate(t) || hasUserDefault(r))) return valueInit(t, tok);
        var ilCtor = initListCtor(r, il, tok);
        if (ilCtor != null) return ilCtor;
        if (cx.cls.isAggregate(t)) {
            if (il.items.size() == 1 && !(il.items.get(0).value instanceof Ast.InitList) && il.items.get(0).designators.isEmpty()) {
                var v = sema.expr(il.items.get(0).value);
                if (v.type.isRecord() && v.type.rec == r) return copyInit(t, v, tok);
                var plan = cInitFrom(t, il, v, tok);
                var e = mk(Op.CTOR, t.unqual(), tok);
                e.ref = plan;
                return e;
            }
            var plan = cInit(t, il, tok);
            var e = mk(Op.CTOR, t.unqual(), tok);
            e.ref = plan;
            return e;
        }
        var args = new ArrayList<E>();
        for (var item : il.items) {
            if (item.pack && item.value instanceof Ast.PackExpansion pe) {
                args.addAll(expandPack(pe));
            } else if (item.value instanceof Ast.PackExpansion pe) {
                args.addAll(expandPack(pe));
            } else if (item.value instanceof Ast.InitList inner) {
                args.add(bracedArg(inner));
            } else {
                args.add(sema.expr(item.value));
            }
        }
        var cands = ctorCandidates(r, !direct);
        var f = cx.conv.resolve(cands, null, args, null);
        if (f == null) {
            if (cx.conv.lastFailure == CxxConv.AMBIGUOUS) {
                diags.error(tok, "call to constructor of " + sema.typeStr(t.unqual()) + " is ambiguous");
            } else if (!direct && args.size() == 1) {
                diags.error(tok, "no viable conversion from " + sema.typeStr(args.get(0).type.unqual()) + " to " + sema.typeStr(t.unqual()));
            } else {
                diags.error(tok, "no matching constructor for initialization of " + sema.typeStr(t.unqual()));
            }
            return error(tok);
        }
        if (f.isDeleted) {
            diags.error(tok, "call to deleted constructor of " + sema.typeStr(t.unqual()));
            return error(tok);
        }
        if (!direct && f.isExplicit) {
            diags.error(tok, "chosen constructor is explicit in copy-initialization");
            return error(tok);
        }
        checkAccess(r, f.access, tok, r.name, true);
        return ctorExpr(f, t, args, tok);
    }

    private boolean hasUserDefault(Record r) {
        for (var c : r.ctors) {
            if (c.params.isEmpty() && !cx.cls.implicitKind.containsKey(c)) return true;
        }
        return false;
    }

    Ir.Init cInit(CType t, Ast.InitList il, Token tok) {
        Ir.Init plan;
        cx.inCInit++;
        try {
            plan = sema.initializer(t, il, false, tok);
        } finally {
            cx.inCInit--;
        }
        cx.cls.completeAggregate(plan, t, 0, tok);
        return plan;
    }

    private Ir.Init cInitFrom(CType t, Ast.InitList il, E first, Token tok) {
        return cInit(t, il, tok);
    }

    static boolean isInitializerList(Record r) {
        return r.template instanceof Template t && t.name.equals("initializer_list") && r.qualName.startsWith("std::");
    }

    static CType initListElem(Record r) {
        var targs = Objects.requireNonNull(r.targs);
        return (CType) targs.get(0);
    }

    private @Nullable E initListCtor(Record r, Ast.InitList il, Token tok) {
        if (il.items.isEmpty()) return null;
        Ir.Func best = null;
        CType elem = null;
        for (var c : ctorsOf(r)) {
            if (c.params.isEmpty() || !CxxConv.requiredArgsAtMost(c, 1)) continue;
            var pt = c.params.get(0).type;
            var bt = pt.isRef() ? pt.elem() : pt;
            if (bt.rec != null && isInitializerList(bt.rec)) {
                best = c;
                elem = initListElem(bt.rec);
                break;
            }
        }
        if (best == null || elem == null) return null;
        diags.muted++;
        var before = diags.mutedErrors;
        var ok = true;
        try {
            sema.unevaluated++;
            try {
                for (var item : il.items) {
                    if (item.value instanceof Ast.InitList inner) {
                        if (elem.isRecord()) {
                            listInit(elem, inner, false, tok);
                        } else if (inner.items.size() > 1) {
                            ok = false;
                        }
                        continue;
                    }
                    if (item.value instanceof Ast.PackExpansion) continue;
                    var v = sema.expr(item.value);
                    if (cx.conv.ics(v, elem).bad()) ok = false;
                }
            } finally {
                sema.unevaluated--;
            }
        } finally {
            diags.muted--;
        }
        cx.temps.clear();
        if (!ok) return null;
        var list = initListFromBraces(il, elem, tok);
        return ctorExpr(best, CType.record(r), List.of(list), tok);
    }

    E initListFromBraces(Ast.InitList il, @Nullable CType elem, Token tok) {
        var items = new ArrayList<E>();
        var syntax = new ArrayList<Ast.Expr>();
        for (var item : il.items) {
            if (item.value instanceof Ast.PackExpansion pe) {
                for (var e : expandPack(pe)) {
                    items.add(e);
                    syntax.add(item.value);
                }
            } else if (item.value instanceof Ast.InitList inner) {
                items.add(bracedArg(inner));
                syntax.add(inner);
            } else {
                items.add(sema.expr(item.value));
                syntax.add(item.value);
            }
        }
        var et = elem;
        if (et == null) {
            if (items.isEmpty() || isBraced(items.get(0))) {
                diags.error(tok, "cannot deduce actual type for variable with type 'auto' from initializer list");
                return error(tok);
            }
            et = CxxConv.decayed(items.get(0)).unqual();
            for (var e : items) {
                var t = CxxConv.decayed(e).unqual();
                if (!t.equals(et) && !e.type.isError()) {
                    diags.error(tok, "deduced conflicting types ('" + et.str(false, true) + "' vs '" + t.str(false, true) + "') for initializer list element type");
                    return error(tok);
                }
            }
        }
        var ilr = cx.tm.instantiateStd("initializer_list", List.of(et), tok);
        if (ilr == null) {
            diags.error(tok, "cannot use initializer list without including <initializer_list>");
            return error(tok);
        }
        var n = items.size();
        var arrT = CType.array(et.withConst(), Math.max(n, 1));
        var arr = cx.newTemp(arrT, tok);
        var plan = new Ir.Init();
        var es = et.size();
        for (var i = 0; i < n; i++) {
            var e = items.get(i);
            E v;
            if (isBraced(e)) {
                v = listInit(et, bracedList(e), false, e.tok);
            } else if (et.isRecord()) {
                v = copyInit(et, e, e.tok);
            } else {
                v = cx.conv.convert(e, et, "initializing", e.tok);
            }
            plan.elems.add(new Ir.Elem(i * es, et, v, null));
        }
        var et2 = Cxx.baseElem(et);
        if (et2.isRecord() && et2.rec != null && n > 0) {
            var d = cx.cls.dtorOf(et2.rec);
            if (d != null) {
                cx.use(d, tok);
                var addr = mk(Op.ADDR, CType.ptr(et), tok);
                var av = mk(Op.VAR, arrT, tok);
                av.ref = arr;
                av.lvalue = true;
                addr.a = av;
                addr.implicit = true;
                cx.addTemp(dtorCall(d, addr, n, tok), tok);
            }
        }
        var arrRef = mk(Op.VAR, arrT, tok);
        arrRef.ref = arr;
        arrRef.lvalue = true;
        arr.addrTaken = true;
        var arrAddr = mk(Op.ADDR, CType.ptr(arrT), tok);
        arrAddr.a = arrRef;
        var init = Cxx.initAt(arrAddr, plan, arrT, tok);
        var lt = CType.record(ilr);
        var listPlan = new Ir.Init();
        Record.Field pf = null;
        Record.Field lf = null;
        for (var f : ilr.fields) {
            if (f.type.isPointer() && pf == null) {
                pf = f;
            } else if (f.type.isInteger() && lf == null) {
                lf = f;
            }
        }
        if (pf == null || lf == null) {
            diags.error(tok, "unexpected std::initializer_list layout");
            return error(tok);
        }
        var first = mk(Op.ADDR, CType.ptr(et.withConst()), tok);
        var av2 = mk(Op.VAR, arrT, tok);
        av2.ref = arr;
        av2.lvalue = true;
        first.a = av2;
        first.implicit = true;
        listPlan.elems.add(new Ir.Elem(pf.offset, pf.type, sema.castTo(first, pf.type), null));
        listPlan.elems.add(new Ir.Elem(lf.offset, lf.type, sema.iconst(n, lf.type, tok), null));
        var obj = mk(Op.CTOR, lt, tok);
        obj.ref = listPlan;
        var comma = mk(Op.COMMA, lt, tok);
        comma.a = init;
        comma.b = obj;
        return comma;
    }

    List<E> args(List<Ast.Expr> xs) {
        var out = new ArrayList<E>();
        allowOverload++;
        try {
            for (var a : xs) {
                if (a instanceof Ast.PackExpansion pe) {
                    out.addAll(expandPack(pe));
                } else if (a instanceof Ast.InitList il) {
                    out.add(bracedArg(il));
                } else {
                    out.add(sema.expr(a));
                }
            }
        } finally {
            allowOverload--;
        }
        return out;
    }

    List<E> convertArgs(Ir.Func f, List<E> args, Token tok) {
        var ps = f.type.params == null ? new CType[0] : f.type.params;
        var out = new ArrayList<E>();
        for (var i = 0; i < ps.length; i++) {
            E a;
            if (i < args.size()) {
                a = args.get(i);
            } else {
                a = defaultArg(f, i, tok);
            }
            out.add(convertArg(a, ps[i], tok));
        }
        for (var i = ps.length; i < args.size(); i++) out.add(variadicArg(args.get(i), tok));
        return out;
    }

    private E defaultArg(Ir.Func f, int i, Token tok) {
        var d = i < f.defaults.size() ? f.defaults.get(i) : null;
        if (!(d instanceof Ast.Expr x)) {
            diags.error(tok, "too few arguments to function call, expected " + f.params.size());
            return error(tok);
        }
        var scope = cx.funcScope.getOrDefault(f, sema.scope);
        var old = sema.scope;
        sema.scope = new Scope(scope, Scope.BLOCK);
        try {
            if (x instanceof Ast.InitList il) return bracedArg(il);
            return sema.expr(x);
        } finally {
            sema.scope = old;
        }
    }

    E convertArg(E a, CType pt, Token tok) {
        if (a.type.isError() && !isBraced(a)) return a;
        if (pt.isRef()) {
            if (isBraced(a)) {
                var t = pt.elem().unqual();
                return cx.conv.bindRef(listInit(t, bracedList(a), false, a.tok), pt, a.tok, false);
            }
            return cx.conv.bindRef(a, pt, a.tok, false);
        }
        if (pt.isRecord()) {
            var c = isBraced(a) ? listInit(pt.unqual(), bracedList(a), false, a.tok) : copyInit(pt.unqual(), a, a.tok);
            if (c.type.isError()) return c;
            return materialize(c, false, a.tok);
        }
        if (isBraced(a)) return listInit(pt, bracedList(a), false, a.tok);
        sema.hintSource = a;
        try {
            return cx.conv.convert(a, pt, "passing", a.tok);
        } finally {
            sema.hintSource = null;
        }
    }

    private E variadicArg(E a, Token tok) {
        if (isBraced(a)) {
            diags.error(a.tok, "cannot pass initializer list to variadic function");
            return error(a.tok);
        }
        var v = a;
        if (v.type.isRecord()) {
            if (v.type.rec != null && (!v.type.rec.trivialCopy || !v.type.rec.trivialDtor)) {
                diags.error(a.tok, "cannot pass object of non-trivial type " + sema.typeStr(v.type.unqual()) + " through variadic function; call will abort at runtime");
                return error(a.tok);
            }
            return v.lvalue ? v : materialize(v, false, tok);
        }
        if (v.op == Op.FUNC && v.ref instanceof Overload) {
            diags.error(a.tok, "reference to overloaded function could not be resolved; did you mean to call it?");
            return error(a.tok);
        }
        return sema.defaultPromote(sema.rv(v));
    }

    E call(Ast.Call c) {
        var fnx = c.fn;
        cx.currentTok = c.tok;
        if (fnx instanceof Ast.Ident id) {
            var n = id.name;
            var lastPart = Cxx.last(n);
            var name = lastPart.id;
            if (n.parts.size() == 1 && !n.global && lastPart.targs == null && n.decltypeQual == null) {
                var o0 = cx.lookup(name);
                if (o0 == null && (Builtins.has(name) || name.equals("__builtin_va_start") || name.equals("__builtin_va_end")
                    || name.equals("__builtin_va_copy") || name.equals("__builtin_va_arg"))) {
                    return sema.builtinCall(name, c);
                }
            }
            var o = cx.resolveParts(n, n.parts.size(), false);
            var qualified = n.parts.size() > 1 || n.global;
            if (o == null) {
                if (!qualified) {
                    var args = args(c.args);
                    var adl = adl(name, args);
                    if (!adl.isEmpty()) {
                        var ov = new Overload(name, null);
                        ov.fns.addAll(adl);
                        if (lastPart.targs != null) ov.targs = cx.tm.evalTargs(lastPart.targs, lastPart.tok);
                        return callOverload(ov, null, args, c, lastPart.tok, name, false);
                    }
                    if (!diags.lenient) diags.error(lastPart.tok, "use of undeclared identifier '" + name + "'");
                    return error(c.tok);
                }
                cx.resolveParts(n, n.parts.size(), true);
                for (var a : c.args) {
                    if (!(a instanceof Ast.PackExpansion)) sema.expr(a);
                }
                return error(c.tok);
            }
            if (o instanceof Template t && t.isFunc()) {
                var ov = new Overload(t.name, t.owner);
                ov.fns.add(t);
                ov.qualified = qualified;
                o = ov;
            }
            if (o instanceof Ir.Func f) {
                var ov = new Overload(f.name, f.owner);
                ov.fns.add(f);
                ov.qualified = qualified;
                o = ov;
            }
            if (o instanceof Overload ov && name.startsWith("__cxx_") && ov.targs != null) {
                var t = trait(name, ov.targs, c.tok);
                if (t != null) return t;
            }
            if (o instanceof Overload ov) {
                var args = args(c.args);
                var fns = new ArrayList<Object>(ov.fns);
                var isMember = ov.owner != null;
                if (!qualified && !isMember) {
                    for (var f : adl(name, args)) {
                        if (!fns.contains(f)) fns.add(f);
                    }
                }
                var all = new Overload(ov.name, ov.owner);
                all.fns.addAll(fns);
                all.targs = ov.targs;
                all.qualified = ov.qualified || qualified;
                E obj = null;
                if (isMember && ov.owner != null) obj = implicitObject(ov.owner, lastPart.tok);
                return callOverload(all, obj, args, c, lastPart.tok, name, all.qualified);
            }
            if (o instanceof Record || o instanceof Scope.Typedef || o instanceof EnumInfo || o instanceof CType
                || o instanceof Template t2 && t2.isClass()) {
                var t = cx.typeOf(o, lastPart.tok);
                if (t.rec != null && t.rec.dependentId && t.rec.template instanceof Template tpl) {
                    var args = args(c.args);
                    var r = cx.tm.ctadFromArgs(tpl, args, c.tok);
                    if (r == null) return error(c.tok);
                    return construct(CType.record(r), args, c.tok, true, c.tok);
                }
                var args = args(c.args);
                if (args.isEmpty()) return valueInit(t, c.tok);
                return construct(t, args, c.tok, true, c.args.isEmpty() ? c.tok : c.args.get(0).tok);
            }
            var callee = entity(o, lastPart.tok, name, qualified);
            return callValue(callee, args(c.args), c);
        }
        if (fnx instanceof Ast.Member m) {
            var base = sema.expr(m.base);
            return memberCall(m, base, c);
        }
        var callee = sema.expr(fnx);
        return callValue(callee, args(c.args), c);
    }

    private @Nullable E trait(String name, List<Object> targs, Token tok) {
        diags.muted++;
        var noise = diags.mutedErrors;
        try {
            return cx.conv.fresh(() -> traitValue(name, targs, tok));
        } finally {
            diags.muted--;
            diags.mutedErrors = noise;
        }
    }

    private @Nullable E traitValue(String name, List<Object> targs, Token tok) {
        var a = !targs.isEmpty() && targs.get(0) instanceof CType t ? t : CType.ERROR;
        var b = targs.size() > 1 && targs.get(1) instanceof CType t ? t : CType.ERROR;
        var ar = a.isRecord() && !a.isRef() ? a.rec : null;
        if (ar != null && !ar.complete && ar.template != null) cx.tm.complete(ar);
        boolean v;
        switch (name) {
            case "__cxx_is_class" -> v = ar != null && !ar.isUnion;
            case "__cxx_is_union" -> v = ar != null && ar.isUnion;
            case "__cxx_is_enum" -> v = a.k == CType.K.ENUM;
            case "__cxx_is_empty" -> v = ar != null && ar.empty;
            case "__cxx_is_polymorphic" -> v = ar != null && ar.polymorphic;
            case "__cxx_is_abstract" -> v = ar != null && ar.isAbstract;
            case "__cxx_is_final" -> v = ar != null && ar.isFinal;
            case "__cxx_is_aggregate" -> v = cx.cls.isAggregate(a);
            case "__cxx_has_virtual_destructor" -> v = ar != null && ar.dtor != null && ar.dtor.isVirtual;
            case "__cxx_is_base_of" -> v = ar != null && b.rec != null && (ar == b.rec || Cxx.basePath(b.rec, ar) != null);
            case "__cxx_is_trivially_copyable" -> v = ar == null ? !a.isRef() && !a.isVoid() : ar.trivialCopy && ar.trivialDtor;
            case "__cxx_is_trivially_destructible" -> v = ar == null || ar.trivialDtor;
            case "__cxx_is_trivial" -> v = ar == null ? a.isScalar() || a.isArray() : ar.trivialCopy && ar.trivialDtor && ar.trivialDefault;
            case "__cxx_is_nothrow_move_constructible" -> v = nothrowMove(a, 0);
            case "__cxx_is_member_pointer" -> v = a.k == CType.K.MEMPTR;
            case "__cxx_is_member_function_pointer" -> v = a.k == CType.K.MEMPTR && a.elem().isFunc();
            case "__cxx_is_member_object_pointer" -> v = a.k == CType.K.MEMPTR && !a.elem().isFunc();
            case "__cxx_is_convertible" -> {
                var probe = mk(Op.ICONST, a.isRef() ? a.elem() : a, tok);
                probe.lvalue = a.k == CType.K.REF;
                probe.xvalue = false;
                v = !a.isError() && !b.isError() && (b.isVoid() || !cx.conv.ics(probe, b).bad());
            }
            case "__cxx_is_constructible" -> {
                var args = new ArrayList<E>();
                for (var i = 1; i < targs.size(); i++) {
                    if (!(targs.get(i) instanceof CType t)) continue;
                    var probe = mk(Op.ICONST, t.isRef() ? t.elem() : t, tok);
                    probe.lvalue = t.k == CType.K.REF;
                    args.add(probe);
                }
                if (ar != null) {
                    diags.muted++;
                    try {
                        v = !ar.isAbstract && cx.conv.resolve(ctorCandidates(ar, false), null, args, null) != null;
                    } finally {
                        diags.muted--;
                    }
                } else {
                    v = args.size() <= 1 && (args.isEmpty() || !cx.conv.ics(args.get(0), a).bad());
                }
            }
            default -> {
                return null;
            }
        }
        return sema.iconst(v ? 1 : 0, CType.BOOL, tok);
    }

    private boolean nothrowMove(CType t, int depth) {
        if (!t.isRecord() || t.rec == null) return true;
        var r = t.rec;
        if (depth > 8) return true;
        var ptok = r.tok != null ? r.tok : cx.currentTok;
        var probe = mk(Op.ICONST, CType.record(r), ptok != null ? ptok : new Token(Token.Kind.IDENT, r.name, 1, 1, 0, 1));
        probe.lvalue = true;
        probe.xvalue = true;
        Ir.Func f;
        diags.muted++;
        try {
            f = cx.conv.resolve(ctorCandidates(r, false), null, List.of(probe), null);
        } finally {
            diags.muted--;
        }
        if (f == null) return false;
        if (cx.cls.isTrivial(f) || f.noexcept) return true;
        if (!cx.cls.implicitKind.containsKey(f)) return false;
        for (var b : r.bases) {
            if (!nothrowMove(CType.record(b.rec), depth + 1)) return false;
        }
        for (var fld : r.fields) {
            if (fld.name.startsWith("$")) continue;
            if (!nothrowMove(Cxx.baseElem(fld.type), depth + 1)) return false;
        }
        return true;
    }

    E callValue(E callee, List<E> args, Ast.Call c) {
        if (callee.type.isError()) return error(c.tok);
        if (callee.type.isRecord() && callee.type.rec != null) {
            var r = callee.type.rec;
            var found = cx.findMember(r, "operator()");
            if (found == null || !(found.entity instanceof Overload ov)) {
                diags.error(c.tok, "type " + sema.typeStr(callee.type.unqual()) + " does not provide a call operator");
                return error(c.tok);
            }
            return callOverload(ov, callee, args, c, c.tok, "operator()", false);
        }
        if (callee.op == Op.FUNC && callee.ref instanceof Ir.Func f) {
            var ov = new Overload(f.name, f.owner);
            ov.fns.add(f);
            return callOverload(ov, null, args, c, callee.tok, f.name, true);
        }
        if (callee.type.isFunc() && callee.lvalue) callee = cx.addressOf(callee, c.tok);
        var cv = sema.rv(callee);
        if (!(cv.type.isPointer() && cv.type.elem().isFunc())) {
            diags.error(c.tok, "called object type " + sema.typeStr(cv.type) + " is not a function or function pointer");
            return error(c.tok);
        }
        var ft = cv.type.elem();
        var ps = ft.params == null ? new CType[0] : ft.params;
        if (args.size() < ps.length) {
            diags.error(c.close, "too few arguments to function call, expected " + ps.length + ", have " + args.size());
            return error(c.tok);
        }
        if (args.size() > ps.length && !ft.variadic) {
            diags.error(args.get(ps.length).tok, "too many arguments to function call, expected " + ps.length + ", have " + args.size());
            return error(c.tok);
        }
        var conv = new ArrayList<E>();
        for (var i = 0; i < ps.length; i++) conv.add(convertArg(args.get(i), ps[i], c.tok));
        for (var i = ps.length; i < args.size(); i++) conv.add(variadicArg(args.get(i), c.tok));
        var ret = ft.elem();
        var e = mk(Op.CALL, ret.isRef() ? ret : ret.unqual(), c.tok);
        e.a = cv;
        e.args = conv.toArray(new E[0]);
        if (sema.fn != null) sema.fn.hasIndirectCall = true;
        return result(e, ret);
    }

    private E result(E call, CType ret) {
        if (ret.isRef()) return cx.deref(call);
        return call;
    }

    E callOverload(Overload ov, @Nullable E obj, List<E> args, Ast.Call c, Token nameTok, String name, boolean qualified) {
        for (var a : args) {
            if (a.type.isError() && !isBraced(a) && !(a.op == Op.FUNC && a.ref instanceof Overload)) return error(c.tok);
        }
        if (obj != null && obj.type.isError()) return error(c.tok);
        var f = cx.conv.resolve(ov.fns, obj, args, ov.targs);
        if (f == null) {
            var member = ov.owner != null && obj != null;
            if (cx.conv.lastFailure == CxxConv.AMBIGUOUS) {
                diags.error(nameTok, "call to " + (member ? "member function " : "") + "'" + name + "' is ambiguous");
            } else if (ov.owner != null && obj == null && hasNonStatic(ov)) {
                diags.error(nameTok, "call to non-static member function without an object argument");
            } else if (member && obj != null && ov.fns.size() == 1 && obj.type.cnst && ov.fns.get(0) instanceof Ir.Func only
                && !only.isConst && !only.isStaticMember && cx.conv.resolve(ov.fns, null, args, ov.targs) != null) {
                var at = c.fn instanceof Ast.Member m ? m.base.start() : nameTok;
                diags.error(at, "'this' argument to member function '" + name + "' has type " + sema.typeStr(obj.type) + ", but function is not marked const");
            } else {
                diags.error(nameTok, "no matching " + (member ? "member function" : "function") + " for call to '" + name + "'");
            }
            return error(c.tok);
        }
        if (f.isDeleted) {
            diags.error(nameTok, "call to deleted " + (f.owner != null && !f.isStaticMember ? "member function" : "function") + " '" + name + "'");
            return error(c.tok);
        }
        if (f.owner != null) checkAccess(f.owner, f.access, nameTok, name, false);
        if (f.owner != null && !f.isStaticMember && !f.isCtor && obj == null) {
            diags.error(nameTok, "call to non-static member function without an object argument");
            return error(c.tok);
        }
        return callFunc(f, f.isStaticMember ? null : obj, args, c.tok, !qualified);
    }

    private static boolean hasNonStatic(Overload ov) {
        for (var o : ov.fns) {
            if (o instanceof Ir.Func f && !f.isStaticMember) return true;
        }
        return false;
    }

    E callMethod(Ir.Func f, E obj, List<E> args, Token tok, boolean virtualOk) {
        return callFunc(f, f.isStaticMember ? null : obj, args, tok, virtualOk);
    }

    E callFunc(Ir.Func f, @Nullable E obj, List<E> args, Token tok, boolean virtualOk) {
        cx.use(f, tok);
        cx.ensureReturnType(f, tok);
        var conv = new ArrayList<E>();
        var member = f.owner != null && !f.isStaticMember;
        if (member) {
            if (obj == null) return error(tok);
            conv.add(objectPointer(obj, Objects.requireNonNull(f.owner), tok));
        }
        conv.addAll(convertArgs(f, args, tok));
        var ret = f.ret();
        var virtual = member && virtualOk && f.isVirtual && obj != null && !knownComplete(obj);
        var e = mk(virtual ? Op.VCALL : Op.CALL, ret.isRef() ? ret : ret.unqual(), tok);
        e.ref = f;
        e.args = conv.toArray(new E[0]);
        if (virtual) {
            if (sema.fn != null) sema.fn.hasIndirectCall = true;
            e.i = f.vslot;
            if (f.owner != null) f.owner.vtableUsed |= false;
        }
        return result(e, ret);
    }

    private static boolean knownComplete(E obj) {
        if (obj.op == Op.VAR && obj.ref instanceof Ir.Var v && !v.type.isRef() && v.bindingExpr == null) return true;
        if (!obj.lvalue || obj.op == Op.CTOR || obj.op == Op.TEMP) return true;
        return false;
    }

    E objectPointer(E obj, Record owner, Token tok) {
        var o = obj.lvalue ? obj : materialize(obj, false, tok);
        var r = o.type.rec;
        var a = mk(Op.ADDR, CType.ptr(o.type), tok);
        a.a = o;
        if (o.op == Op.VAR && o.ref instanceof Ir.Var v) sema.markAddressTaken(v);
        if (r != null && r != owner) {
            var path = Cxx.basePath(r, owner);
            if (path != null) return upcast(a, path, CType.ptr(CType.record(owner).withQuals(o.type.cnst, o.type.vol)), tok);
        }
        return a;
    }

    private E memberCall(Ast.Member m, E base, Ast.Call c) {
        if (Cxx.last(m.member).id.startsWith("~")) {
            var bt = m.arrow ? sema.rv(base).type : base.type;
            var ot = m.arrow && bt.isPointer() ? bt.elem() : bt;
            if (!ot.isRecord() && !ot.isError()) {
                var v = mk(Op.CAST, CType.VOID, c.tok);
                v.a = sema.rv(base);
                return v;
            }
        }
        var obj = memberObject(m, base);
        if (obj == null) {
            for (var a : c.args) {
                if (!(a instanceof Ast.PackExpansion)) sema.expr(a);
            }
            return error(c.tok);
        }
        var lastPart = Cxx.last(m.member);
        var name = lastPart.id;
        if (!obj.type.isRecord() || obj.type.rec == null) {
            if (name.startsWith("~")) return lvoid(c.tok);
            diags.error(m.tok, "member reference base type " + sema.typeStr(obj.type) + " is not a structure or union");
            return error(c.tok);
        }
        var r = obj.type.rec;
        if (!r.complete && r.template != null) cx.tm.complete(r);
        if (!r.complete) {
            diags.error(m.tok, "member access into incomplete type " + sema.typeStr(obj.type));
            return error(c.tok);
        }
        if (name.startsWith("~")) {
            var d = cx.cls.dtorOf(r);
            if (d == null) return lvoid(c.tok);
            return callFunc(d, obj, List.of(), c.tok, m.member.parts.size() == 1);
        }
        var lookupIn = r;
        var qualified = m.member.parts.size() > 1;
        if (qualified) {
            var q = cx.resolveParts(m.member, m.member.parts.size() - 1, true);
            var qt = cx.typeOf(q, m.member.tok);
            if (qt.rec == null) return error(c.tok);
            lookupIn = qt.rec;
        }
        var found = cx.findMember(lookupIn, name);
        if (found == null) {
            diags.error(lastPart.tok, "no member named '" + name + "' in " + sema.typeStr(CType.record(r)));
            for (var a : c.args) {
                if (!(a instanceof Ast.PackExpansion)) sema.expr(a);
            }
            return error(c.tok);
        }
        if (found.entity instanceof Overload ov) {
            var args = args(c.args);
            var call = new Overload(ov.name, ov.owner);
            call.fns.addAll(ov.fns);
            if (lastPart.targs != null) call.targs = cx.tm.evalTargs(lastPart.targs, lastPart.tok);
            return callOverload(call, obj, args, c, lastPart.tok, name, qualified);
        }
        if (found.entity instanceof Template t && t.isFunc()) {
            var args = args(c.args);
            var call = new Overload(t.name, t.owner);
            call.fns.add(t);
            if (lastPart.targs != null) call.targs = cx.tm.evalTargs(lastPart.targs, lastPart.tok);
            return callOverload(call, obj, args, c, lastPart.tok, name, qualified);
        }
        var callee = memberValue(obj, found, lastPart.tok, name);
        return callValue(callee, args(c.args), c);
    }

    private @Nullable E memberObject(Ast.Member m, E base) {
        if (base.type.isError()) return null;
        if (!m.arrow) {
            if (base.type.isPointer() && base.type.elem().isRecord()) {
                diags.error(m.tok, "member reference type " + sema.typeStr(base.type) + " is a pointer; did you mean to use '->'?");
                return null;
            }
            return base;
        }
        var p = base;
        for (var depth = 0; depth < 16 && p.type.isRecord() && p.type.rec != null; depth++) {
            var found = cx.findMember(p.type.rec, "operator->");
            if (found == null || !(found.entity instanceof Overload ov)) {
                diags.error(m.tok, "member reference type " + sema.typeStr(p.type) + " is not a pointer; did you mean to use '.'?");
                return null;
            }
            var f = cx.conv.resolve(ov.fns, p, List.of(), null);
            if (f == null) {
                diags.error(m.tok, "no viable overloaded 'operator->'");
                return null;
            }
            p = callFunc(f, p, List.of(), m.tok, true);
        }
        var pv = sema.rv(p);
        if (!pv.type.isPointer()) {
            diags.error(m.tok, "member reference type " + sema.typeStr(pv.type) + " is not a pointer");
            return null;
        }
        if (!pv.type.elem().isRecord()) {
            diags.error(m.tok, "member reference base type " + sema.typeStr(pv.type.elem()) + " is not a structure or union");
            return null;
        }
        return sema.deref(pv, m.tok);
    }

    E member(Ast.Member m, E base) {
        var obj = memberObject(m, base);
        if (obj == null) return error(m.tok);
        var lastPart = Cxx.last(m.member);
        var name = lastPart.id;
        if (!obj.type.isRecord() || obj.type.rec == null) {
            diags.error(m.tok, "member reference base type " + sema.typeStr(obj.type) + " is not a structure or union");
            return error(m.tok);
        }
        var r = obj.type.rec;
        if (!r.complete && r.template != null) cx.tm.complete(r);
        if (!r.complete) {
            diags.error(m.tok, "incomplete definition of type " + sema.typeStr(obj.type));
            return error(m.tok);
        }
        var lookupIn = r;
        if (m.member.parts.size() > 1) {
            var q = cx.resolveParts(m.member, m.member.parts.size() - 1, true);
            var qt = cx.typeOf(q, m.member.tok);
            if (qt.rec == null) return error(m.tok);
            lookupIn = qt.rec;
        }
        var found = cx.findMember(lookupIn, name);
        if (found == null) {
            diags.error(lastPart.tok, "no member named '" + name + "' in " + sema.typeStr(CType.record(r)));
            return error(m.tok);
        }
        return memberValue(obj, found, lastPart.tok, name);
    }

    private E memberValue(E obj, CxxSyms.Found found, Token tok, String name) {
        var o = found.entity;
        if (o instanceof Record.Field f) {
            checkAccess(f.owner, f.access, tok, name, false);
            return fieldOf(obj, f, tok);
        }
        if (o instanceof CxxClass.AnonMember am) {
            var b = obj.lvalue ? obj : materialize(obj, false, tok);
            var path = obj.type.rec == null ? null : Cxx.basePath(obj.type.rec, am.anon.owner);
            if (path != null) b = toBase(b, path);
            return cx.cls.anonAccess(b, am, tok);
        }
        if (o instanceof Ir.Var v) return entity(v, tok, name, true);
        if (o instanceof EnumInfo.Const k) return sema.iconst(k.value, k.type, tok);
        if (o instanceof Overload) {
            diags.error(tok, "reference to non-static member function must be called");
            return error(tok);
        }
        diags.error(tok, "cannot refer to type member '" + name + "' in " + sema.typeStr(obj.type) + " with '.'");
        return error(tok);
    }

    List<Object> adl(String name, List<E> args) {
        var scopes = new LinkedHashSet<Scope>();
        for (var a : args) associated(a.type, scopes, 0);
        var out = new ArrayList<Object>();
        for (var s : scopes) {
            var o = cx.lookupHere(s, name);
            if (o instanceof Overload ov) {
                for (var f : ov.fns) {
                    if (f instanceof Ir.Func ff && ff.owner != null && !ff.isStaticMember) continue;
                    if (!out.contains(f)) out.add(f);
                }
            } else if (o instanceof Template t && t.isFunc() && !out.contains(t)) {
                out.add(t);
            }
        }
        return out;
    }

    private void associated(CType t, Set<Scope> out, int depth) {
        if (depth > 6) return;
        var x = t;
        while (x.isRef() || x.isPointer() || x.isArray()) x = x.elem();
        if (x.isRecord() && x.rec != null) {
            var r = x.rec;
            while (r.outer != null) r = r.outer;
            if (r.namespace instanceof Namespace ns) out.add(ns.scope);
            else out.add(sema.global);
            for (var b : x.rec.bases) associated(CType.record(b.rec), out, depth + 1);
            if (x.rec.targs != null) {
                for (var a : x.rec.targs) {
                    if (a instanceof CType ct) associated(ct, out, depth + 1);
                }
            }
        } else if (x.k == CType.K.ENUM && x.en != null) {
            var q = x.en.qualName;
            var i = q.lastIndexOf("::");
            if (i > 0) {
                var o = cx.lookupFrom(sema.global, q.substring(0, q.indexOf("::")));
                if (o instanceof Namespace ns) out.add(ns.scope);
            } else {
                out.add(sema.global);
            }
        } else if (x.isFunc()) {
            associated(x.elem(), out, depth + 1);
            if (x.params != null) {
                for (var p : x.params) associated(p, out, depth + 1);
            }
        }
    }

    Ir.@Nullable Func pickOverloadForType(Overload ov, CType to) {
        var ft = to.isPointer() || to.isRef() ? to.elem() : to;
        if (!ft.isFunc()) {
            if (ov.fns.size() == 1 && ov.fns.get(0) instanceof Ir.Func f) return f;
            if (ov.fns.size() == 1 && ov.fns.get(0) instanceof Template t && ov.targs != null) return cx.tm.instantiateFunc(t, ov.targs, t.decl.tok);
            return null;
        }
        for (var o : ov.fns) {
            if (o instanceof Ir.Func f && Cxx.sameParams(f.type.withMethodQuals(false, 0), ft.withMethodQuals(false, 0)) && f.ret().equals(ft.elem())) return f;
        }
        for (var o : ov.fns) {
            if (o instanceof Template t) {
                var f = cx.tm.deduceFromType(t, ov.targs, ft);
                if (f != null) return f;
            }
        }
        return null;
    }

    private static boolean overloadable(CType t) {
        return t.isRecord() || t.k == CType.K.ENUM;
    }

    private E unary(Ast.Unary u) {
        var tok = u.tok;
        switch (u.op) {
            case "&" -> {
                E e;
                allowOverload++;
                try {
                    e = sema.expr(u.e);
                } finally {
                    allowOverload--;
                }
                if (e.op == Op.FUNC && e.ref instanceof Overload ov) {
                    var single = singleFunction(ov);
                    if (single != null) return sema.addressOf(funcRefExpr(single, tok), tok, u.e);
                    return e;
                }
                if (e.op == Op.FUNC && e.ref instanceof Ir.Func f && f.owner != null && !f.isStaticMember) {
                    return memberPointer(f, tok);
                }
                if (e.type.isRecord() && e.type.rec != null) {
                    var r = overloadedUnary("&", e, tok, false);
                    if (r != null) return r;
                }
                if (e.lvalue && e.type.isRecord() || e.lvalue) return sema.addressOf(e, tok, u.e);
                if (e.type.isError()) return e;
                diags.error(tok, "cannot take the address of an rvalue of type " + sema.typeStr(e.type));
                return error(tok);
            }
            case "*" -> {
                return derefOp(sema.expr(u.e), tok);
            }
            case "++", "--" -> {
                return incDec(sema.expr(u.e), u.op.equals("++"), u.postfix, tok);
            }
            case "!" -> {
                var e = sema.expr(u.e);
                if (overloadable(e.type)) {
                    var r = overloadedUnary("!", e, tok, false);
                    if (r != null) return r;
                }
                var b = e.type.isRecord() ? cx.conv.contextualBool(e, tok) : sema.rv(e);
                if (!b.type.isScalar() && !b.type.isError()) {
                    diags.error(tok, "invalid argument type " + sema.typeStr(b.type) + " to unary expression");
                    return error(tok);
                }
                if (b.op == Op.ICONST) return sema.iconst(b.i == 0 ? 1 : 0, CType.BOOL, tok);
                var r = mk(Op.NOT, CType.BOOL, tok);
                r.a = b;
                return r;
            }
            case "+", "-", "~" -> {
                var e = sema.expr(u.e);
                if (overloadable(e.type)) {
                    var r = overloadedUnary(u.op, e, tok, false);
                    if (r != null) return r;
                    if (e.type.isRecord()) {
                        var conv = toArithmetic(e, tok);
                        if (conv != null) e = conv;
                    }
                }
                var v = sema.rv(e);
                if (v.type.k == CType.K.ENUM && v.type.en != null && v.type.en.scoped) {
                    diags.error(tok, "invalid argument type " + sema.typeStr(v.type) + " to unary expression");
                    return error(tok);
                }
                if (u.op.equals("~") ? !v.type.isInteger() : !v.type.isArith() && !(u.op.equals("+") && v.type.isPointer())) {
                    if (!v.type.isError()) diags.error(tok, "invalid argument type " + sema.typeStr(v.type) + " to unary expression");
                    return error(tok);
                }
                if (v.type.isPointer()) return v;
                v = sema.promote(v);
                if (u.op.equals("+")) return v;
                return sema.arith(u.op.equals("-") ? Op.NEG : Op.BNOT, v, null, v.type, tok);
            }
            default -> {
                return sema.unary(u);
            }
        }
    }

    private E memberPointer(Ir.Func f, Token tok) {
        diags.error(tok, "pointers to member functions are not supported");
        return error(tok);
    }

    private @Nullable E toArithmetic(E e, Token tok) {
        var r = Objects.requireNonNull(e.type.rec);
        for (var cf : cx.conv.conversionFunctions(r)) {
            if (cf.isExplicit) continue;
            var rt = cf.ret().isRef() ? cf.ret().elem() : cf.ret();
            if (rt.isArith() || rt.isPointer()) return sema.rv(callFunc(cf, e, List.of(), tok, true));
        }
        return null;
    }

    private @Nullable E overloadedUnary(String op, E e, Token tok, boolean postfix) {
        var name = "operator" + op;
        var members = new ArrayList<Object>();
        if (e.type.isRecord() && e.type.rec != null) {
            var r = e.type.rec;
            if (!r.complete && r.template != null) cx.tm.complete(r);
            var found = cx.findMember(r, name);
            if (found != null && found.entity instanceof Overload ov) members.addAll(ov.fns);
        }
        var free = freeOperators(name, List.of(e));
        var args = postfix ? List.of(sema.iconst(0, CType.INT, tok)) : List.<E>of();
        Ir.Func best = null;
        var useMember = false;
        if (!members.isEmpty()) {
            best = cx.conv.resolve(members, e, args, null);
            useMember = best != null;
        }
        if (!free.isEmpty()) {
            var fargs = new ArrayList<E>();
            fargs.add(e);
            fargs.addAll(args);
            var g = cx.conv.resolve(free, null, fargs, null);
            if (g != null && (best == null || preferFree(best, g, e, args))) {
                best = g;
                useMember = false;
            }
        }
        if (best == null) return null;
        if (best.isDeleted) {
            diags.error(tok, "overload resolution selected deleted operator '" + op + "'");
            return error(tok);
        }
        if (useMember) return callFunc(best, e, args, tok, true);
        var fargs = new ArrayList<E>();
        fargs.add(e);
        fargs.addAll(args);
        return callFunc(best, null, fargs, tok, true);
    }

    private List<Object> freeOperators(String name, List<E> args) {
        var out = new ArrayList<Object>();
        var o = cx.lookup(name);
        if (o instanceof Overload ov) {
            for (var f : ov.fns) {
                if (f instanceof Ir.Func ff && ff.owner != null && !ff.isStaticMember) continue;
                if (f instanceof Template t && t.owner != null) continue;
                out.add(f);
            }
        } else if (o instanceof Template t && t.isFunc() && t.owner == null) {
            out.add(t);
        }
        for (var f : adl(name, args)) {
            if (!out.contains(f)) out.add(f);
        }
        return out;
    }

    private boolean preferFree(Ir.Func member, Ir.Func free, E l, List<E> rest) {
        var all = new ArrayList<E>();
        all.add(l);
        all.addAll(rest);
        var mi = new ArrayList<CxxConv.Ics>();
        var objIcs = new CxxConv.Ics(CxxConv.EXACT);
        objIcs.refBinding = true;
        objIcs.cvTarget = member.isConst ? 1 : 0;
        if (l.type.rec != null && member.owner != null && l.type.rec != member.owner) {
            objIcs.rank = CxxConv.CONVERSION;
            var path = Cxx.basePath(l.type.rec, member.owner);
            objIcs.derivedDist = path == null ? 1 : path.size();
        }
        mi.add(objIcs);
        var mps = member.type.params == null ? new CType[0] : member.type.params;
        for (var i = 0; i < rest.size() && i < mps.length; i++) mi.add(cx.conv.ics(rest.get(i), mps[i]));
        var fps = free.type.params == null ? new CType[0] : free.type.params;
        var fi = new ArrayList<CxxConv.Ics>();
        for (var i = 0; i < all.size() && i < fps.length; i++) fi.add(cx.conv.ics(all.get(i), fps[i]));
        var freeBetter = false;
        var memberBetter = false;
        for (var i = 0; i < Math.min(mi.size(), fi.size()); i++) {
            var c = CxxConv.compare(fi.get(i), mi.get(i));
            if (c < 0) freeBetter = true;
            if (c > 0) memberBetter = true;
        }
        if (freeBetter && !memberBetter) return true;
        if (memberBetter && !freeBetter) return false;
        return member.templateInfo != null && free.templateInfo == null;
    }

    E derefOp(E e, Token tok) {
        if (e.type.isError()) return e;
        if (e.type.isRecord()) {
            var r = overloadedUnary("*", e, tok, false);
            if (r != null) return r;
            diags.error(tok, "indirection requires pointer operand (" + sema.typeStr(e.type.unqual()) + " invalid)");
            return error(tok);
        }
        var v = sema.rv(e);
        if (v.type.isPointer() && v.type.elem().isFunc()) return funcFromPointer(v);
        return sema.deref(v, tok);
    }

    private E funcFromPointer(E p) {
        return p;
    }

    E incDec(E e, boolean inc, boolean post, Token tok) {
        if (e.type.isError()) return e;
        if (overloadable(e.type)) {
            var r = overloadedUnary(inc ? "++" : "--", e, tok, post);
            if (r != null) return r;
            if (e.type.isRecord()) {
                diags.error(tok, "cannot " + (inc ? "increment" : "decrement") + " value of type " + sema.typeStr(e.type.unqual()));
                return error(tok);
            }
        }
        if (e.type.k == CType.K.ENUM) {
            diags.error(tok, "cannot " + (inc ? "increment" : "decrement") + " expression of enum type " + sema.typeStr(e.type));
            return error(tok);
        }
        return sema.incDec(e, inc, post, tok);
    }

    private E binary(Ast.Binary b) {
        var tok = b.tok;
        switch (b.op) {
            case "&&", "||" -> {
                var l = sema.expr(b.l);
                cx.condDepth++;
                E r;
                try {
                    r = sema.expr(b.r);
                } finally {
                    cx.condDepth--;
                }
                if (overloadable(l.type) || overloadable(r.type)) {
                    var o = overloadedBinary(b.op, l, r, tok, false);
                    if (o != null) return o;
                }
                var lb = cx.conv.contextualBool(l, tok);
                var rb = cx.conv.contextualBool(r, tok);
                return sema.binaryOp(b.op, lb.type.isRecord() ? lb : lb, rb, tok);
            }
            case "," -> {
                var l = sema.expr(b.l);
                var r = sema.expr(b.r);
                if (l.type.isRecord() || r.type.isRecord()) {
                    var o = overloadedBinary(",", l, r, tok, false);
                    if (o != null) return o;
                }
                var e = mk(Op.COMMA, r.type, tok);
                e.a = l.type.isRecord() ? discardRecord(l) : sema.rvForEffect(l);
                e.b = r;
                e.lvalue = r.lvalue;
                e.xvalue = r.xvalue;
                return e;
            }
            case "=" -> {
                var l = sema.expr(b.l);
                if (l.type.isRecord()) return assign(l, b.r, tok);
                E r;
                if (b.r instanceof Ast.InitList il) {
                    r = listInit(l.type.unqual(), il, false, b.r.tok);
                } else {
                    allowOverload++;
                    try {
                        r = sema.expr(b.r);
                    } finally {
                        allowOverload--;
                    }
                }
                if (r.type.isRecord() && !l.type.isRecord()) {
                    var c = cx.conv.userConvert(r, l.type.unqual(), false, tok);
                    if (c != null) return sema.assign(l, c, tok);
                }
                if (r.op == Op.FUNC && r.ref instanceof Overload) {
                    var c = cx.conv.convert(r, l.type.unqual(), "assigning", tok);
                    return sema.assign(l, c, tok);
                }
                if (l.type.k == CType.K.ENUM && !(r.type.k == CType.K.ENUM && r.type.en == l.type.en) && !r.type.isError() && !l.type.isError()) {
                    diags.error(tok, "assigning to " + sema.typeStr(l.type) + " from incompatible type " + sema.typeStr(r.type));
                    return error(tok);
                }
                var oldHint = sema.hintSource;
                sema.hintSource = r;
                try {
                    return sema.assign(l, sema.rv(r), tok);
                } finally {
                    sema.hintSource = oldHint;
                }
            }
            case "+=", "-=", "*=", "/=", "%=", "<<=", ">>=", "&=", "|=", "^=" -> {
                var l = sema.expr(b.l);
                var r = b.r instanceof Ast.InitList il ? bracedArg(il) : sema.expr(b.r);
                if (overloadable(l.type) || r.type.isRecord() || isBraced(r)) {
                    var o = overloadedBinary(b.op, l, r, tok, false);
                    if (o != null) return o;
                    if (l.type.isRecord() || isBraced(r)) {
                        diags.error(tok, "no viable overloaded '" + b.op + "'");
                        return error(tok);
                    }
                    if (r.type.isRecord()) {
                        var c = toArithmetic(r, tok);
                        if (c != null) r = c;
                    }
                }
                return sema.compoundAssign(b.op.substring(0, b.op.length() - 1), l, sema.rv(r), tok);
            }
            default -> {
                var l = sema.expr(b.l);
                var r = sema.expr(b.r);
                return binaryOp(b.op, l, r, tok);
            }
        }
    }

    E discardRecord(E e) {
        if (!e.lvalue && e.type.isRecord() && (e.op == Op.CTOR || e.op == Op.CALL || e.op == Op.VCALL)) return materialize(e, false, e.tok);
        return e;
    }

    E binaryOp(String op, E l, E r, Token tok) {
        if (l.type.isError() || r.type.isError()) return error(tok);
        if (overloadable(l.type) || overloadable(r.type)) {
            var o = overloadedBinary(op, l, r, tok, true);
            if (o != null) return o;
            if (l.type.isRecord() || r.type.isRecord()) {
                var lc = l.type.isRecord() ? toArithmetic(l, tok) : l;
                var rc = r.type.isRecord() ? toArithmetic(r, tok) : r;
                if (lc == null || rc == null) {
                    diags.error(tok, "invalid operands to binary expression (" + sema.typeStr(l.type.unqual()) + " and " + sema.typeStr(r.type.unqual()) + ")");
                    return error(tok);
                }
                l = lc;
                r = rc;
            }
        }
        if (op.equals("=")) return sema.assign(l, sema.rv(r), tok);
        if (op.endsWith("=") && !op.equals("==") && !op.equals("!=") && !op.equals("<=") && !op.equals(">=")) {
            return sema.compoundAssign(op.substring(0, op.length() - 1), l, sema.rv(r), tok);
        }
        if (op.equals("<=>")) return threeWay(l, r, tok);
        if ((isScoped(l.type) || isScoped(r.type)) && !(isCompare(op) && l.type.unqual().equals(r.type.unqual()))) {
            diags.error(tok, "invalid operands to binary expression (" + sema.typeStr(l.type) + " and " + sema.typeStr(r.type) + ")");
            return error(tok);
        }
        var o = Sema.binOp(op);
        if (o == null) {
            diags.error(tok, "unsupported operator '" + op + "'");
            return error(tok);
        }
        return sema.arithBinary(o, op, sema.rv(l), sema.rv(r), tok);
    }

    private static boolean isScoped(CType t) {
        return t.k == CType.K.ENUM && t.en != null && t.en.scoped;
    }

    private static boolean isCompare(String op) {
        return switch (op) {
            case "==", "!=", "<", ">", "<=", ">=" -> true;
            default -> false;
        };
    }

    private E threeWay(E l, E r, Token tok) {
        var partial = sema.rv(l).type.isFloat() || sema.rv(r).type.isFloat();
        var ord = cx.tm.instantiateStdClass(partial ? "partial_ordering" : "strong_ordering", tok);
        if (ord == null) {
            diags.error(tok, "cannot deduce return type of 'operator<=>' because type '" + (partial ? "partial_ordering" : "strong_ordering") + "' was not found; include <compare>");
            return error(tok);
        }
        var pre = new ArrayList<E>();
        var lv = onceOperand(sema.rv(l), pre, tok);
        var rv = onceOperand(sema.rv(r), pre, tok);
        var lt = sema.arithBinary(Op.LT, "<", sema.rv(lv), sema.rv(rv), tok);
        var gt = sema.arithBinary(Op.GT, ">", sema.rv(lv), sema.rv(rv), tok);
        var v = mk(Op.COND, CType.INT, tok);
        v.a = lt;
        v.b = sema.iconst(-1, CType.INT, tok);
        var v2 = mk(Op.COND, CType.INT, tok);
        v2.a = gt;
        v2.b = sema.iconst(1, CType.INT, tok);
        if (partial) {
            var v3 = mk(Op.COND, CType.INT, tok);
            v3.a = sema.arithBinary(Op.EQ, "==", sema.rv(lv), sema.rv(rv), tok);
            v3.b = sema.iconst(0, CType.INT, tok);
            v3.c = sema.iconst(2, CType.INT, tok);
            v2.c = v3;
        } else {
            v2.c = sema.iconst(0, CType.INT, tok);
        }
        v.c = v2;
        E value = v;
        for (var i = pre.size() - 1; i >= 0; i--) {
            var c = mk(Op.COMMA, CType.INT, tok);
            c.a = pre.get(i);
            c.b = value;
            value = c;
        }
        return construct(CType.record(ord), List.of(value), tok, true, tok);
    }

    private E onceOperand(E e, List<E> pre, Token tok) {
        var x = e;
        while (x.op == Op.CAST && x.a != null) x = x.a;
        if (x.op == Op.ICONST || x.op == Op.FCONST || x.op == Op.VAR && !x.type.vol || sema.fn == null) return e;
        var t = cx.hiddenLocal("cmp", e.type.unqual(), tok);
        pre.add(sema.assign(cx.varRef(t, tok), e, tok));
        return sema.rv(cx.varRef(t, tok));
    }

    @Nullable E maybeOverloaded(String op, E l, E r, Token tok) {
        if (!overloadable(l.type) && !overloadable(r.type)) return null;
        var o = overloadedBinary(op, l, r, tok, true);
        if (o != null) return o;
        if (l.type.isRecord() || r.type.isRecord()) return binaryOp(op, l, r, tok);
        return null;
    }

    private @Nullable E overloadedBinary(String op, E l, E r, Token tok, boolean rewrite) {
        var name = "operator" + op;
        var members = new ArrayList<Object>();
        if (l.type.isRecord() && l.type.rec != null) {
            var rec = l.type.rec;
            if (!rec.complete && rec.template != null) cx.tm.complete(rec);
            var found = cx.findMember(rec, name);
            if (found != null && found.entity instanceof Overload ov) members.addAll(ov.fns);
        }
        var free = op.equals("=") ? List.<Object>of() : freeOperators(name, List.of(l, r));
        Ir.Func best = null;
        var useMember = false;
        if (!members.isEmpty()) {
            best = cx.conv.resolve(members, l, List.of(r), null);
            useMember = best != null;
        }
        if (!free.isEmpty()) {
            var g = cx.conv.resolve(free, null, List.of(l, r), null);
            if (g != null && (best == null || preferFree(best, g, l, List.of(r)))) {
                best = g;
                useMember = false;
            }
        }
        if (best == null && rewrite) {
            if (op.equals("!=")) {
                var eq = overloadedBinary("==", l, r, tok, true);
                if (eq != null) {
                    var n = mk(Op.NOT, CType.BOOL, tok);
                    n.a = cx.conv.contextualBool(sema.rv(eq), tok);
                    return n;
                }
            } else if (op.equals("==") && !(l.type.isRecord() && r.type.isRecord() && l.type.rec == r.type.rec)) {
                var rev = overloadedBinary("==", r, l, tok, false);
                if (rev != null) return rev;
            } else if (op.equals("<") || op.equals(">") || op.equals("<=") || op.equals(">=")) {
                var cmp = overloadedBinary("<=>", l, r, tok, false);
                if (cmp != null) return binaryOp(op, cmp, sema.iconst(0, CType.INT, tok), tok);
                var rev = overloadedBinary("<=>", r, l, tok, false);
                if (rev != null) return binaryOp(op, sema.iconst(0, CType.INT, tok), rev, tok);
            }
        }
        if (best == null) return null;
        if (best.isDeleted) {
            diags.error(tok, "overload resolution selected deleted operator '" + op + "'");
            return error(tok);
        }
        if (useMember) return callFunc(best, l, List.of(r), tok, true);
        return callFunc(best, null, List.of(l, r), tok, true);
    }

    E assign(E l, Ast.Expr rx, Token tok) {
        E r;
        if (rx instanceof Ast.InitList il) {
            r = bracedArg(il);
        } else {
            r = sema.expr(rx);
        }
        return assignValue(l, r, tok);
    }

    E assignValue(E l, E r, Token tok) {
        if (l.type.isError() || r.type.isError() && !isBraced(r)) return error(tok);
        if (!l.lvalue) {
            if (!l.type.isRecord() || l.type.rec == null) {
                diags.error(tok, "expression is not assignable");
                return error(tok);
            }
            l = materialize(l, false, tok);
        }
        var rec = Objects.requireNonNull(l.type.rec);
        var found = cx.findMember(rec, "operator=");
        if (found == null || !(found.entity instanceof Overload ov)) {
            diags.error(tok, "no viable overloaded '='");
            return error(tok);
        }
        var f = cx.conv.resolve(ov.fns, l, List.of(r), null);
        if (f == null) {
            diags.error(tok, cx.conv.lastFailure == CxxConv.AMBIGUOUS ? "use of overloaded operator '=' is ambiguous" : "no viable overloaded '='");
            return error(tok);
        }
        if (f.isDeleted) {
            var implicit = cx.cls.implicitKind.containsKey(f) && f.syntax == null;
            diags.error(tok, implicit ? "object of type " + sema.typeStr(l.type.unqual()) + " cannot be assigned because its copy assignment operator is implicitly deleted"
                : "overload resolution selected deleted operator '='");
            return error(tok);
        }
        if (cx.cls.isTrivial(f)) {
            var src = r;
            if (isBraced(src)) src = listInit(l.type.unqual(), bracedList(src), false, tok);
            if (src.type.rec != rec) src = copyInit(l.type.unqual(), src, tok);
            if (!src.lvalue) src = materialize(src, false, tok);
            var a = mk(Op.ASSIGN, l.type.unqual(), tok);
            a.a = l;
            a.b = src;
            a.lvalue = true;
            return a;
        }
        return callFunc(f, l, List.of(r), tok, true);
    }

    @Nullable E index(E a, E i, Token tok, Ast.Expr syntax) {
        if (!a.type.isRecord() || a.type.rec == null) {
            if (i.type.isRecord() && !a.type.isRecord()) {
                var c = toArithmetic(i, tok);
                if (c != null) return sema.deref(sema.binaryOp("+", sema.rv(a), c, tok), tok);
            }
            return null;
        }
        var rec = a.type.rec;
        if (!rec.complete && rec.template != null) cx.tm.complete(rec);
        var found = cx.findMember(rec, "operator[]");
        if (found == null || !(found.entity instanceof Overload ov)) {
            diags.error(tok, "type " + sema.typeStr(a.type.unqual()) + " does not provide a subscript operator");
            return error(tok);
        }
        var idx = syntax instanceof Ast.InitList il ? bracedArg(il) : i;
        var f = cx.conv.resolve(ov.fns, a, List.of(idx), null);
        if (f == null) {
            diags.error(tok, cx.conv.lastFailure == CxxConv.AMBIGUOUS ? "use of overloaded operator '[]' is ambiguous"
                : "no viable overloaded operator[] for type " + sema.typeStr(a.type.unqual()));
            return error(tok);
        }
        return callFunc(f, a, List.of(idx), tok, true);
    }

    private E condExpr(Ast.Cond c) {
        var cond = sema.expr(c.c);
        cx.condDepth++;
        E a;
        E b;
        try {
            a = c.a == null ? cond : sema.expr(c.a);
            b = sema.expr(c.b);
        } finally {
            cx.condDepth--;
        }
        var cb = cx.conv.contextualBool(cond, c.tok);
        return conditional(sema.toCondition(sema.rv(cb), c.tok), a, b, c.tok);
    }

    E conditional(E cond, E a, E b, Token tok) {
        if (a.type.isError() || b.type.isError()) return error(tok);
        if (a.type.isVoid() || b.type.isVoid() || a.op == Op.THROW || b.op == Op.THROW) {
            var t = a.op == Op.THROW ? b.type : a.type;
            if (a.op == Op.THROW && !b.type.isVoid() || b.op == Op.THROW && !a.type.isVoid()) {
                var e = mk(Op.COND, t.unqual(), tok);
                e.a = cond;
                e.b = a.op == Op.THROW ? a : sema.rv(a);
                e.c = b.op == Op.THROW ? b : sema.rv(b);
                return e;
            }
            var e = mk(Op.COND, CType.VOID, tok);
            e.a = cond;
            e.b = a;
            e.c = b;
            return e;
        }
        if (a.lvalue && b.lvalue && !a.xvalue && !b.xvalue && a.type.unqual().equals(b.type.unqual()) && a.type.cnst == b.type.cnst) {
            if (a.type.isScalar() && !a.type.isRecord()) {
                var e = mk(Op.COND, a.type, tok);
                e.a = cond;
                e.b = a;
                e.c = b;
                e.lvalue = true;
                return e;
            }
            if (a.type.isRecord()) {
                var pa = mk(Op.ADDR, CType.ptr(a.type), tok);
                pa.a = a;
                var pb = mk(Op.ADDR, CType.ptr(b.type), tok);
                pb.a = b;
                markAddr(a);
                markAddr(b);
                var e = mk(Op.COND, CType.ptr(a.type), tok);
                e.a = cond;
                e.b = pa;
                e.c = pb;
                var d = mk(Op.DEREF, a.type, tok);
                d.a = e;
                d.lvalue = true;
                return d;
            }
        }
        if (a.type.isRecord() || b.type.isRecord()) {
            CType t;
            if (a.type.isRecord() && b.type.isRecord() && a.type.rec == b.type.rec) {
                t = a.type.unqual();
            } else if (a.type.isRecord() && !cx.conv.ics(b, a.type.unqual()).bad()) {
                t = a.type.unqual();
            } else if (b.type.isRecord() && !cx.conv.ics(a, b.type.unqual()).bad()) {
                t = b.type.unqual();
            } else {
                diags.error(tok, "incompatible operand types (" + sema.typeStr(a.type) + " and " + sema.typeStr(b.type) + ")");
                return error(tok);
            }
            var ea = copyInit(t, a, tok);
            var eb = copyInit(t, b, tok);
            var e = mk(Op.COND, t, tok);
            e.a = cond;
            e.b = ea;
            e.c = eb;
            return e;
        }
        if (a.type.k == CType.K.ENUM && b.type.k == CType.K.ENUM && a.type.en == b.type.en) {
            var e = mk(Op.COND, a.type.unqual(), tok);
            e.a = cond;
            e.b = sema.rv(a);
            e.c = sema.rv(b);
            return e;
        }
        if (a.type.k == CType.K.NULLPTR && b.type.isPointer() || b.type.k == CType.K.NULLPTR && a.type.isPointer()) {
            var t = a.type.isPointer() ? a.type : b.type;
            var e = mk(Op.COND, t, tok);
            e.a = cond;
            e.b = cx.conv.convert(a, t, null, tok);
            e.c = cx.conv.convert(b, t, null, tok);
            return e;
        }
        var ra = sema.rv(a);
        var rb = sema.rv(b);
        if (ra.type.isPointer() && rb.type.isPointer() && !ra.type.equals(rb.type)) {
            var ea = ra.type.elem();
            var eb = rb.type.elem();
            if (ea.isRecord() && eb.isRecord() && ea.rec != null && eb.rec != null) {
                var pab = Cxx.basePath(ea.rec, eb.rec);
                var pba = Cxx.basePath(eb.rec, ea.rec);
                if (pab != null) {
                    ra = upcast(ra, pab, rb.type, tok);
                } else if (pba != null) {
                    rb = upcast(rb, pba, ra.type, tok);
                }
            }
        }
        return sema.condResult(cond, ra, rb, tok);
    }

    private void markAddr(E e) {
        if (e.op == Op.VAR && e.ref instanceof Ir.Var v) sema.markAddressTaken(v);
    }

    E lvalueOf(E e) {
        if (e.op != Op.COND || !e.lvalue || e.type.isRecord() || e.b == null || e.c == null) return e;
        var a = lvalueOf(e.b);
        var b = lvalueOf(e.c);
        var pa = mk(Op.ADDR, CType.ptr(a.type), e.tok);
        pa.a = a;
        var pb = mk(Op.ADDR, CType.ptr(b.type), e.tok);
        pb.a = b;
        markAddr(a);
        markAddr(b);
        var c = mk(Op.COND, CType.ptr(a.type), e.tok);
        c.a = e.a;
        c.b = pa;
        c.c = pb;
        var d = mk(Op.DEREF, a.type, e.tok);
        d.a = c;
        d.lvalue = true;
        return d;
    }

    private E constructExpr(Ast.Construct c) {
        var t = sema.typeName(c.type);
        if (t.isError()) {
            args(c.args);
            return error(c.tok);
        }
        if (t.rec != null && t.rec.dependentId && t.rec.template instanceof Template tpl) {
            var args = args(c.args);
            var r = c.braces ? cx.tm.ctadFromList(tpl, c.args, c.tok) : cx.tm.ctadFromArgs(tpl, args, c.tok);
            if (r == null) return error(c.tok);
            t = CType.record(r);
            if (!c.braces) return args.isEmpty() ? valueInit(t, c.tok) : construct(t, args, c.tok, true, c.tok);
        }
        if (c.braces) {
            var il = new Ast.InitList(c.tok);
            for (var a : c.args) il.items.add(new Ast.InitItem(a));
            return listInit(t, il, true, c.tok);
        }
        var args = args(c.args);
        if (args.isEmpty()) return valueInit(t, c.tok);
        if (!t.isRecord() && args.size() == 1) return cStyleCast(t, args.get(0), c.tok);
        return construct(t, args, c.tok, true, c.args.get(0).tok);
    }

    private static Ast.InitList newBraces(Ast.New n, Token tok) {
        var init = Objects.requireNonNull(n.init);
        if (init.size() == 1 && init.get(0) instanceof Ast.InitList il) return il;
        var il = new Ast.InitList(tok);
        for (var x : init) il.items.add(new Ast.InitItem(x));
        return il;
    }

    private E newExpr(Ast.New n) {
        var tok = n.tok;
        var tn = Objects.requireNonNull(n.type);
        E count = null;
        CType t;
        var parts = tn.decl.parts;
        if (!parts.isEmpty() && parts.get(0).kind == Ast.PartKind.ARRAY && parts.get(0).size != null) {
            var arrPart = parts.get(0);
            var inner = new Ast.Declarator(tn.decl.tok);
            inner.parts.addAll(parts.subList(1, parts.size()));
            t = sema.typeName(new Ast.TypeName(tn.spec, inner));
            var ce = sema.rv(sema.expr(Objects.requireNonNull(arrPart.size)));
            if (ce.type.isRecord()) {
                var c = toArithmetic(ce, tok);
                if (c != null) ce = c;
            }
            if (!ce.type.isInteger() && !ce.type.isError()) {
                diags.error(arrPart.size.tok, "array size expression must have integral or unscoped enumeration type, not " + sema.typeStr(ce.type));
                return error(tok);
            }
            count = sema.castTo(ce, CType.ULONG);
        } else {
            t = sema.typeName(tn);
            if (t.isArray() && t.len >= 0) {
                count = sema.iconst(t.len, CType.ULONG, tok);
                t = t.elem();
            }
        }
        if (t.isError()) return error(tok);
        if (Cxx.containsAuto(t)) {
            if (n.init == null || n.init.size() != 1) {
                diags.error(tok, "new expression for type 'auto' requires a constructor argument");
                return error(tok);
            }
            var e = sema.expr(n.init.get(0));
            t = cx.deduceAuto(t, e, tok);
        }
        if (t.isRecord() && t.rec != null) {
            if (!t.rec.complete && t.rec.template != null) cx.tm.complete(t.rec);
            if (!t.rec.complete) {
                diags.error(tok, "allocation of incomplete type " + sema.typeStr(t));
                return error(tok);
            }
            if (t.rec.isAbstract) {
                var at = tn.spec.typeTok != null ? tn.spec.typeTok : tok;
                diags.error(at, "allocating an object of abstract class type " + sema.typeStr(t));
                return error(tok);
            }
        }
        if (t.isVoid() || t.isRef() || t.isFunc()) {
            diags.error(tok, "cannot allocate " + (t.isRef() ? "reference" : t.isFunc() ? "function" : "incomplete") + " type " + sema.typeStr(t) + " with new");
            return error(tok);
        }
        var e = mk(Op.NEW, CType.ptr(t), tok);
        e.t2 = t;
        var plan = new Ir.Init();
        if (count != null) {
            e.a = count;
            e.i = 1;
            if (n.init != null && n.braces) {
                var il = newBraces(n, tok);
                var arrT = CType.array(t, count.op == Op.ICONST ? Math.max(count.i, il.items.size()) : il.items.size());
                var p = cInit(arrT, il, tok);
                e.ref = p;
                e.s = "list";
            } else if (t.isRecord() && t.rec != null) {
                var c = n.init != null ? valueInit(t, tok) : defaultInit(t, tok);
                if (c != null && !c.type.isError()) e.b = c;
                if (n.init != null && !n.init.isEmpty()) diags.error(tok, "array 'new' cannot have initialization arguments");
            } else if (n.init != null) {
                e.s = "zero";
            }
            var et = Cxx.baseElem(t);
            if (et.isRecord() && et.rec != null) {
                var d = cx.cls.dtorOf(et.rec);
                if (d != null) {
                    e.s2 = d;
                    cx.use(d, tok);
                }
            }
        } else {
            if (n.init == null) {
                var c = defaultInit(t, tok);
                if (c != null) Cxx.setPlan(plan, c);
            } else if (n.braces) {
                Cxx.setPlan(plan, listInit(t, newBraces(n, tok), true, tok));
            } else {
                var args = args(n.init);
                if (args.isEmpty()) {
                    Cxx.setPlan(plan, valueInit(t, tok));
                } else if (t.isRecord()) {
                    Cxx.setPlan(plan, construct(t, args, tok, true, n.init.get(0).tok));
                } else {
                    if (args.size() > 1) diags.error(args.get(1).tok, "excess elements in scalar initializer");
                    plan.expr = cx.conv.convert(args.get(0), t, "initializing", n.init.get(0).tok);
                }
            }
            e.ref = plan;
        }
        if (!n.placement.isEmpty()) {
            var pargs = args(n.placement);
            if (pargs.size() == 1 && sema.rv(pargs.get(0)).type.isPointer()) {
                e.c = sema.castTo(sema.rv(pargs.get(0)), CType.ptr(CType.VOID));
                e.s = e.s == null ? "placement" : e.s;
            } else if (!(pargs.size() == 1 && isNothrow(pargs.get(0)))) {
                diags.error(tok, "no matching function for call to 'operator new'");
                return error(tok);
            }
        }
        if (t.isRecord() && t.rec != null && t.rec.polymorphic) t.rec.vtableUsed = true;
        return e;
    }

    private static boolean isNothrow(E e) {
        return e.type.isRecord() && e.type.rec != null && e.type.rec.name.equals("nothrow_t");
    }

    private E deleteExpr(Ast.Delete d) {
        var tok = d.tok;
        var p = sema.rv(sema.expr(d.e));
        if (p.type.isError()) return p;
        if (p.type.isRecord() && p.type.rec != null) {
            for (var cf : cx.conv.conversionFunctions(p.type.rec)) {
                if (cf.ret().isPointer()) {
                    p = sema.rv(callFunc(cf, p, List.of(), tok, true));
                    break;
                }
            }
        }
        if (!p.type.isPointer()) {
            diags.error(tok, "cannot delete expression of type " + sema.typeStr(p.type));
            return error(tok);
        }
        var pt = p.type.elem();
        var e = mk(Op.DELETE, CType.VOID, tok);
        e.a = p;
        e.i = d.array ? 1 : 0;
        if (pt.isVoid()) {
            diags.warning(tok, "cannot delete expression with pointer-to-'void' type " + sema.typeStr(p.type));
        }
        var et = Cxx.baseElem(pt);
        if (et.isRecord() && et.rec != null && et.rec.polymorphic && sema.fn != null) sema.fn.hasIndirectCall = true;
        if (et.isRecord() && et.rec != null) {
            if (!et.rec.complete) {
                diags.warning(tok, "deleting pointer to incomplete type " + sema.typeStr(pt) + " may cause undefined behavior");
            } else {
                var dt = cx.cls.dtorOf(et.rec);
                if (dt != null) {
                    cx.use(dt, tok);
                    e.ref = dt;
                    if (dt.isVirtual && !d.array) e.s = "virtual";
                }
            }
        }
        return e;
    }

    private E throwExpr(Ast.Throw t) {
        var tok = t.tok;
        var e = mk(Op.THROW, CType.VOID, tok);
        if (t.e == null) return e;
        var v = sema.expr(t.e);
        if (v.type.isError()) return v;
        var vt = CxxConv.decayed(v).unqual();
        if (vt.isRecord() && vt.rec != null) {
            if (!vt.rec.complete && vt.rec.template != null) cx.tm.complete(vt.rec);
            if (!vt.rec.complete) {
                diags.error(tok, "cannot throw object of incomplete type " + sema.typeStr(vt));
                return error(tok);
            }
            if (vt.rec.isAbstract) {
                diags.error(tok, "cannot throw an object of abstract type " + sema.typeStr(vt));
                return error(tok);
            }
        }
        var ti = cx.typeInfo(vt);
        E init;
        if (vt.isRecord()) {
            var src = v;
            if (v.op == Op.VAR && v.ref instanceof Ir.Var var && var.owner == sema.fn && !var.type.isRef()) src = asXvalue(v);
            init = copyInit(vt, src, tok);
            var d = cx.cls.dtorOf(Objects.requireNonNull(vt.rec));
            if (d != null) {
                cx.use(d, tok);
                e.s2 = d;
            }
            if (vt.rec.polymorphic) vt.rec.vtableUsed = true;
        } else {
            init = cx.conv.convert(v, vt, null, tok);
        }
        e.a = init;
        e.t2 = vt;
        e.ref = ti;
        return e;
    }

    private E typeid(Ast.Typeid t) {
        var tok = t.tok;
        var tiRec = cx.tm.stdRecord("type_info");
        if (tiRec == null) {
            diags.error(tok, "you need to include <typeinfo> before using the 'typeid' operator");
            return error(tok);
        }
        CType type;
        E dyn = null;
        if (t.type != null) {
            type = sema.typeName(t.type);
        } else {
            var e = Objects.requireNonNull(t.e);
            var probe = cx.exprType(e, false);
            if (probe.isRecord() && probe.rec != null && probe.rec.polymorphic) {
                var v = sema.expr(e);
                if (v.lvalue) {
                    dyn = objectPointer(v, Objects.requireNonNull(v.type.rec), tok);
                    var c = mk(Op.CAST, CType.ptr(CType.VOID), tok);
                    c.a = dyn;
                    dyn = c;
                }
                type = v.type;
            } else {
                type = probe;
            }
        }
        if (type.isRef()) type = type.elem();
        type = type.unqual();
        var ti = cx.typeInfo(type);
        var obj = typeInfoObject(ti, tiRec, tok);
        if (dyn == null) return cx.varRef(obj, tok);
        var e = mk(Op.TYPEID, CType.record(tiRec).withConst(), tok);
        e.a = dyn;
        e.lvalue = true;
        cx.cls.typeidUsed = true;
        return e;
    }

    Ir.Var typeInfoObject(CxxSyms.TypeInfo ti, Record tiRec, Token tok) {
        if (ti.object != null) return ti.object;
        var v = new Ir.Var("__typeinfo_" + ti.id, CType.record(tiRec).withConst(), tok, Ir.Var.GLOBAL);
        v.defined = true;
        v.internal = true;
        v.addrTaken = true;
        var plan = new Ir.Init();
        plan.zero = true;
        Record.Field nameField = null;
        for (var f : tiRec.fields) {
            if (f.type.isPointer()) nameField = f;
        }
        if (nameField != null) {
            var units = new long[ti.name.length()];
            for (var i = 0; i < units.length; i++) units[i] = ti.name.charAt(i);
            var lit = sema.stringLiteral(units, 1);
            var s = mk(Op.STR, CType.array(CType.CHAR.withConst(), units.length + 1L), tok);
            s.ref = lit;
            s.lvalue = true;
            var a = mk(Op.ADDR, CType.ptr(CType.CHAR.withConst()), tok);
            a.a = s;
            a.implicit = true;
            plan.elems.add(new Ir.Elem(nameField.offset, nameField.type, sema.castTo(a, nameField.type), null));
        }
        v.init = plan;
        sema.globals.add(v);
        ti.object = v;
        return v;
    }

    E namedCast(Ast.Cast c) {
        var t = sema.typeName(c.type);
        var e = sema.expr(c.e);
        var tok = c.tok;
        if (t.isError() || e.type.isError()) return error(tok);
        switch (c.kind) {
            case "static" -> {
                return staticCast(t, e, tok, true);
            }
            case "dynamic" -> {
                return dynamicCast(t, e, tok);
            }
            case "const" -> {
                if (t.isRef()) {
                    var x = mk(e.op, t.elem(), e.tok);
                    Sema.copyInto(e, x);
                    x.lvalue = true;
                    x.xvalue = t.k == CType.K.RREF;
                    return x;
                }
                var v = sema.rv(e);
                var r = mk(Op.CAST, t, tok);
                r.a = v;
                return r;
            }
            case "reinterpret" -> {
                if (t.isRef()) {
                    var p = mk(Op.ADDR, CType.ptr(e.type), tok);
                    p.a = e.lvalue ? e : materialize(e, false, tok);
                    markAddr(e);
                    var c2 = mk(Op.CAST, CType.ptr(t.elem()), tok);
                    c2.a = p;
                    var d = mk(Op.DEREF, t.elem(), tok);
                    d.a = c2;
                    d.lvalue = true;
                    d.xvalue = t.k == CType.K.RREF;
                    return d;
                }
                var v = sema.rv(e);
                if (v.type.isRecord() || t.isRecord()) {
                    diags.error(tok, "reinterpret_cast from " + sema.typeStr(v.type) + " to " + sema.typeStr(t) + " is not allowed");
                    return error(tok);
                }
                return sema.explicitCast(t, v, tok);
            }
            default -> {
                return cStyleCast(t, e, tok);
            }
        }
    }

    private E staticCast(CType t, E e, Token tok, boolean named) {
        if (t.isVoid()) {
            var v = e.type.isRecord() ? discardRecord(e) : sema.rv(e);
            var r = mk(Op.CAST, CType.VOID, tok);
            r.a = v;
            return r;
        }
        if (t.isRef()) {
            var target = t.elem();
            if (target.isRecord() && e.type.isRecord() && target.rec != e.type.rec && target.rec != null && e.type.rec != null) {
                var path = Cxx.basePath(target.rec, e.type.rec);
                if (path != null) {
                    var p = objectPointer(e, e.type.rec, tok);
                    var dc = mk(Op.DOWNCAST, CType.ptr(target), tok);
                    dc.a = p;
                    dc.i = Cxx.pathOffset(path);
                    var d = mk(Op.DEREF, target, tok);
                    d.a = dc;
                    d.lvalue = true;
                    d.xvalue = t.k == CType.K.RREF;
                    return d;
                }
            }
            if (t.k == CType.K.RREF && cx.conv.refCompatible(target, e.type)) {
                var g = e.lvalue ? e : materialize(e, false, tok);
                var x = mk(g.op, target, g.tok);
                Sema.copyInto(g, x);
                x.lvalue = true;
                x.xvalue = true;
                return cx.conv.toBaseLvalue(x, target, tok);
            }
            return cx.conv.bindRef(e, t, tok, false);
        }
        if (t.isRecord()) {
            if (e.type.isRecord() && e.type.rec == t.rec && !e.lvalue) return e;
            return construct(t, List.of(e), tok, true, tok);
        }
        var v = sema.rv(e);
        if (v.type.isRecord()) {
            var c = cx.conv.userConvert(e, t, true, tok);
            if (c != null) return c;
            diags.error(tok, "cannot convert " + sema.typeStr(v.type) + " to " + sema.typeStr(t) + " without a conversion operator");
            return error(tok);
        }
        if (t.isPointer() && v.type.isPointer()) {
            var te = t.elem();
            var fe = v.type.elem();
            if (te.isRecord() && fe.isRecord() && te.rec != fe.rec && te.rec != null && fe.rec != null) {
                var up = Cxx.basePath(fe.rec, te.rec);
                if (up != null) return upcast(v, up, t, tok);
                var down = Cxx.basePath(te.rec, fe.rec);
                if (down != null) {
                    var dc = mk(Op.DOWNCAST, t, tok);
                    dc.a = v;
                    dc.i = Cxx.pathOffset(down);
                    return dc;
                }
                if (named) {
                    diags.error(tok, "static_cast from " + sema.typeStr(v.type) + " to " + sema.typeStr(t) + ", which are not related by inheritance, is not allowed");
                    return error(tok);
                }
            } else if (named && !te.unqual().isVoid() && !fe.unqual().isVoid() && !te.unqual().equals(fe.unqual())
                && !(te.isRecord() && fe.isRecord()) && !(te.isPointer() && fe.isPointer())) {
                diags.error(tok, "static_cast from " + sema.typeStr(v.type) + " to " + sema.typeStr(t) + " is not allowed");
                return error(tok);
            }
        }
        if (v.op == Op.FUNC && v.ref instanceof Overload ov) {
            var f = pickOverloadForType(ov, t);
            if (f != null) return sema.rv(funcRefExpr(f, tok));
        }
        return sema.explicitCast(t, v, tok);
    }

    private E dynamicCast(CType t, E e, Token tok) {
        var isRef = t.isRef();
        var target = isRef ? t.elem() : t.isPointer() ? t.elem() : null;
        if (target == null || !(target.isRecord() || target.unqual().isVoid() && !isRef)) {
            diags.error(tok, "invalid target type " + sema.typeStr(t) + " for dynamic_cast; target type must be a reference or pointer type to a defined class");
            return error(tok);
        }
        E ptr;
        CType src;
        if (isRef) {
            if (!e.type.isRecord()) {
                diags.error(tok, "invalid source type for dynamic_cast");
                return error(tok);
            }
            src = e.type;
            ptr = objectPointer(e, Objects.requireNonNull(e.type.rec), tok);
        } else {
            var v = sema.rv(e);
            if (!v.type.isPointer() || !v.type.elem().isRecord()) {
                diags.error(tok, "cannot use dynamic_cast to convert from " + sema.typeStr(v.type) + " to " + sema.typeStr(t));
                return error(tok);
            }
            src = v.type.elem();
            ptr = v;
        }
        var sr = Objects.requireNonNull(src.rec);
        if (target.isRecord() && target.rec != null) {
            var up = Cxx.basePath(sr, target.rec);
            if (up != null) {
                if (isRef) return cx.conv.toBaseLvalue(e, target, tok);
                return upcast(ptr, up, t, tok);
            }
        }
        if (!sr.polymorphic) {
            diags.error(tok, sema.typeStr(src.unqual()) + " is not polymorphic");
            return error(tok);
        }
        var r = mk(Op.DYNCAST, isRef ? CType.ptr(target) : t, tok);
        r.a = ptr;
        r.i = isRef ? 1 : 0;
        if (target.isRecord()) {
            r.t2 = target.unqual();
            r.ref = cx.typeInfo(target.unqual());
        } else {
            r.s = "void";
        }
        cx.cls.dyncastUsed = true;
        if (isRef) {
            cx.tm.stdRecord("bad_cast");
            if (sema.global.names.get("std") instanceof CxxSyms.Namespace ns && ns.scope.names.get("__throw_bad_cast") instanceof Overload ov
                && !ov.fns.isEmpty() && ov.fns.get(0) instanceof Ir.Func thrower) {
                cx.use(thrower, tok);
            }
            var d = mk(Op.DEREF, target, tok);
            d.a = r;
            d.lvalue = true;
            return d;
        }
        return r;
    }

    E cStyleCast(CType t, E e, Token tok) {
        if (t.isError() || e.type.isError()) return error(tok);
        if (t.isRef() && e.lvalue && !cx.conv.refCompatible(t.elem(), e.type) && !e.type.isRecord() && !t.elem().isRecord()) {
            var p = mk(Op.ADDR, CType.ptr(e.type), tok);
            p.a = e;
            markAddr(e);
            var c2 = mk(Op.CAST, CType.ptr(t.elem()), tok);
            c2.a = p;
            var d = mk(Op.DEREF, t.elem(), tok);
            d.a = c2;
            d.lvalue = true;
            return d;
        }
        if (t.isRecord() || t.isRef() || t.isVoid()) return staticCast(t, e, tok, false);
        var v = sema.rv(e);
        if (v.type.isRecord()) return staticCast(t, e, tok, false);
        if (t.isPointer() && v.type.isPointer()) {
            var te = t.elem();
            var fe = v.type.elem();
            if (te.isRecord() && fe.isRecord() && te.rec != fe.rec && te.rec != null && fe.rec != null
                && (Cxx.basePath(fe.rec, te.rec) != null || Cxx.basePath(te.rec, fe.rec) != null)) {
                return staticCast(t, e, tok, false);
            }
        }
        if (v.op == Op.FUNC && v.ref instanceof Overload) return staticCast(t, e, tok, false);
        return sema.explicitCast(t, v, tok);
    }

    private E sizeofPack(Ast.SizeofPack sp) {
        var o = cx.lookup(sp.name.id());
        if (o instanceof Pack p) return sema.iconst(p.items.size(), CType.ULONG, sp.tok);
        if (o instanceof ParamPack pp) return sema.iconst(pp.vars.size(), CType.ULONG, sp.tok);
        diags.error(sp.name.tok, "'" + sp.name.id() + "' does not refer to the name of a parameter pack");
        return error(sp.tok);
    }

    List<E> expandPack(Ast.PackExpansion pe) {
        var names = new LinkedHashSet<String>();
        CxxScan.idents(pe.e, names, new boolean[]{ false, true });
        var packs = new LinkedHashMap<String, Object>();
        var n = -1;
        for (var name : names) {
            var o = cx.lookup(name);
            int size;
            if (o instanceof ParamPack pp) {
                size = pp.vars.size();
            } else if (o instanceof Pack p) {
                size = p.items.size();
            } else if (o instanceof Capture cap && cap.type.k == CType.K.VOID) {
                continue;
            } else {
                continue;
            }
            packs.put(name, o);
            if (n < 0) n = size;
            else if (n != size) {
                diags.error(pe.tok, "pack expansion contains parameter packs '" + packs.keySet().iterator().next() + "' and '" + name + "' that have different lengths (" + n + " vs. " + size + ")");
                return List.of();
            }
        }
        if (packs.isEmpty()) {
            diags.error(pe.tok, "pattern of pack expansion does not contain any unexpanded parameter packs");
            return List.of();
        }
        var out = new ArrayList<E>();
        for (var i = 0; i < n; i++) {
            var bind = new Scope(sema.scope, Scope.TEMPLATE);
            for (var en : packs.entrySet()) {
                var o = en.getValue();
                if (o instanceof ParamPack pp) {
                    bind.names.put(en.getKey(), pp.vars.get(i));
                } else if (o instanceof Pack p) {
                    bind.names.put(en.getKey(), cx.tm.bindingFor(en.getKey(), p.items.get(i)));
                }
            }
            final var idx = i;
            out.add(cx.inScope(bind, () -> sema.expr(pe.e)));
        }
        return out;
    }

    private E fold(Ast.Fold f) {
        var tok = f.tok;
        Ast.Expr packSide;
        Ast.Expr init;
        boolean right;
        if (f.lhs != null && f.rhs != null) {
            var ln = new LinkedHashSet<String>();
            CxxScan.idents(f.lhs, ln, new boolean[]{ false, true });
            var hasPackL = false;
            for (var n : ln) {
                if (cx.lookup(n) instanceof ParamPack || cx.lookup(n) instanceof Pack) hasPackL = true;
            }
            packSide = hasPackL ? f.lhs : f.rhs;
            init = hasPackL ? f.rhs : f.lhs;
            right = hasPackL;
        } else {
            packSide = f.lhs != null ? f.lhs : Objects.requireNonNull(f.rhs);
            init = null;
            right = f.right;
        }
        var pe = new Ast.PackExpansion(packSide.tok, packSide);
        var items = expandPack(pe);
        if (items.isEmpty() && init == null) {
            return switch (f.op) {
                case "&&" -> sema.iconst(1, CType.BOOL, tok);
                case "||" -> sema.iconst(0, CType.BOOL, tok);
                case "," -> lvoid(tok);
                default -> {
                    diags.error(tok, "unary fold expression has empty expansion for operator '" + f.op + "' with no fallback value");
                    yield error(tok);
                }
            };
        }
        var list = new ArrayList<E>(items);
        if (init != null) {
            var iv = sema.expr(init);
            if (right) list.add(iv);
            else list.add(0, iv);
        }
        if (right) {
            var acc = list.get(list.size() - 1);
            for (var i = list.size() - 2; i >= 0; i--) acc = foldOp(f.op, list.get(i), acc, tok);
            return acc;
        }
        var acc = list.get(0);
        for (var i = 1; i < list.size(); i++) acc = foldOp(f.op, acc, list.get(i), tok);
        return acc;
    }

    private E foldOp(String op, E l, E r, Token tok) {
        switch (op) {
            case "," -> {
                var e = mk(Op.COMMA, r.type, tok);
                e.a = l.type.isRecord() ? discardRecord(l) : sema.rvForEffect(l);
                e.b = r;
                e.lvalue = r.lvalue;
                return e;
            }
            case "&&", "||" -> {
                return sema.binaryOp(op, cx.conv.contextualBool(l, tok), cx.conv.contextualBool(r, tok), tok);
            }
            case "=" -> {
                if (l.type.isRecord()) return assignValue(l, r, tok);
                return sema.assign(l, sema.rv(r), tok);
            }
            default -> {
                if (op.endsWith("=") && !op.equals("==") && !op.equals("!=") && !op.equals("<=") && !op.equals(">=")) {
                    if (overloadable(l.type) || r.type.isRecord()) {
                        var o = overloadedBinary(op, l, r, tok, false);
                        if (o != null) return o;
                    }
                    return sema.compoundAssign(op.substring(0, op.length() - 1), l, sema.rv(r), tok);
                }
                return binaryOp(op, l, r, tok);
            }
        }
    }

    @Nullable E rangeCall(E range, String name, Token tok, Ast.Expr syntax) {
        var r = Objects.requireNonNull(range.type.rec);
        if (!r.complete && r.template != null) cx.tm.complete(r);
        var found = cx.findMember(r, name);
        if (found != null && found.entity instanceof Overload ov) {
            var f = cx.conv.resolve(ov.fns, range, List.of(), null);
            if (f != null) return callFunc(f, range, List.of(), tok, true);
        }
        var fns = adl(name, List.of(range));
        if (!fns.isEmpty()) {
            var f = cx.conv.resolve(fns, null, List.of(range), null);
            if (f != null) return callFunc(f, null, List.of(range), tok, true);
        }
        diags.error(syntax.tok, "invalid range expression of type " + sema.typeStr(range.type.unqual()) + "; no viable '" + name + "' function available");
        return null;
    }

    E tupleGet(E obj, int i, Token tok) {
        var r = Objects.requireNonNull(obj.type.rec);
        var targs = List.<Object>of(new ConstVal(CType.ULONG, i));
        var found = cx.findMember(r, "get");
        if (found != null && found.entity instanceof Overload ov) {
            var f = cx.conv.resolve(ov.fns, obj, List.of(), targs);
            if (f != null) return callFunc(f, obj, List.of(), tok, true);
        }
        var fns = adl("get", List.of(obj));
        var f = cx.conv.resolve(fns, null, List.of(obj), targs);
        if (f == null) {
            diags.error(tok, "no matching function for call to 'get'");
            return error(tok);
        }
        return callFunc(f, null, List.of(obj), tok, true);
    }

    E stringUdl(E e, Ast.StrLit sl) {
        var suffix = Objects.requireNonNull(sl.udSuffix);
        var name = "operator\"\"" + suffix;
        var o = cx.lookup(name);
        if (!(o instanceof Overload ov)) {
            diags.error(sl.tok, "no matching literal operator for call to '" + name + "' with arguments of types 'const char *' and 'unsigned long', and no matching literal operator template");
            return error(sl.tok);
        }
        var len = sema.iconst(((Ir.StrLit) Objects.requireNonNull(e.ref)).units.length, CType.ULONG, sl.tok);
        var f = cx.conv.resolve(ov.fns, null, List.of(e, len), null);
        if (f == null) {
            diags.error(sl.tok, "no matching literal operator for call to '" + name + "'");
            return error(sl.tok);
        }
        return callFunc(f, null, List.of(e, len), sl.tok, false);
    }

    private E lambda(Ast.Lambda l) {
        var tok = l.tok;
        var encl = sema.fn;
        var r = sema.newRecord("class", "", tok);
        r.lambda = true;
        r.qualName = "(lambda at " + sema.fileNames.get(Math.max(0, tok.file)) + ":" + tok.lline + ":" + tok.col + ")";
        r.name = "__lambda" + ++lambdaIds;
        var info = new LambdaInfo(r);
        info.encloser = encl;
        r.lambdaInfo = info;
        var cs = new Scope(sema.scope, Scope.CLASS);
        cs.owner = r;
        r.scope = cs;
        var defCopy = false;
        var defRef = false;
        var thisCap = false;
        var thisCopy = false;
        var explicit = new ArrayList<Ast.Capture>();
        for (var c : l.captures) {
            switch (c.name) {
                case "=" -> defCopy = true;
                case "&" -> defRef = true;
                case "this" -> thisCap = true;
                case "*this" -> {
                    thisCap = true;
                    thisCopy = true;
                }
                default -> explicit.add(c);
            }
        }
        var fields = new ArrayList<Record.Field>();
        var inits = new ArrayList<E>();
        var byRefs = new ArrayList<Boolean>();
        var seen = new LinkedHashSet<String>();
        for (var c : explicit) {
            if (!seen.add(c.name)) {
                diags.error(c.tok, "'" + c.name + "' can appear only once in a capture list");
                continue;
            }
            if (c.pack) {
                var o = cx.lookup(c.name);
                if (o instanceof ParamPack pp) {
                    diags.error(c.tok, "capturing parameter packs is not supported");
                }
                continue;
            }
            E src;
            CType vt;
            if (c.init != null) {
                var ie = sema.expr(c.init);
                if (c.byRef) {
                    src = ie;
                    vt = ie.type;
                } else {
                    vt = CxxConv.decayed(ie).unqual();
                    src = ie;
                }
            } else {
                var o = cx.lookup(c.name);
                if (o == null) {
                    diags.error(c.tok, "use of undeclared identifier '" + c.name + "'");
                    continue;
                }
                if (!Cxx.isCapturable(o)) {
                    if (o instanceof Ir.Var gv && gv.isStatic()) {
                        diags.error(c.tok, "'" + c.name + "' cannot be captured because it does not have automatic storage duration");
                    } else {
                        diags.error(c.tok, "'" + c.name + "' in capture list does not name a variable");
                    }
                    continue;
                }
                src = entity(o, c.tok, c.name, false);
                vt = src.type;
            }
            addCapture(r, info, c.name, vt, src, c.byRef, c.tok, fields, inits, byRefs, c.init != null && !c.byRef);
        }
        var usesThis = new boolean[]{ false };
        if (defCopy || defRef) {
            var names = new LinkedHashSet<String>();
            var locals = new java.util.HashSet<String>();
            if (l.body != null) CxxScan.idents(l.body, names, usesThis);
            for (var p : l.params) {
                if (p.decl.name != null) locals.add(p.decl.name.id());
            }
            if (l.body != null) CxxScan.declared(l.body, locals);
            for (var name : names) {
                if (seen.contains(name) || locals.contains(name)) continue;
                var o = cx.lookup(name);
                if (o == null) continue;
                if (o instanceof Record.Field || o instanceof CxxClass.AnonMember
                    || o instanceof Overload ov && ov.owner != null && hasNonStatic(ov)) {
                    usesThis[0] = true;
                    continue;
                }
                if (!Cxx.isCapturable(o) || o instanceof ParamPack) continue;
                if (o instanceof Ir.Var v && v.type.cnst && v.constValue != null && !v.type.isRef() && defCopy) {
                    continue;
                }
                seen.add(name);
                var src = entity(o, tok, name, false);
                addCapture(r, info, name, src.type, src, defRef, tok, fields, inits, byRefs, false);
            }
        }
        if (thisCap || usesThis[0] && (defCopy || defRef)) {
            var tp = thisPointer(tok, false);
            if (tp != null && thisCopy) {
                var cls = tp.type.elem().unqual();
                var f = new Record.Field("__self", cls, tok, r);
                f.access = Cxx.PRIVATE;
                fields.add(f);
                var self = mk(Op.DEREF, tp.type.elem(), tok);
                self.a = tp;
                self.lvalue = true;
                inits.add(self);
                byRefs.add(false);
                info.thisField = f;
                info.thisByCopy = true;
                info.thisClass = cls.rec;
            } else if (tp != null) {
                var f = new Record.Field("__this", tp.type.unqual(), tok, r);
                f.access = Cxx.PRIVATE;
                fields.add(f);
                inits.add(tp);
                byRefs.add(false);
                info.thisField = f;
                info.thisClass = tp.type.elem().rec;
            } else if (thisCap) {
                diags.error(tok, "invalid use of 'this' outside of a non-static member function");
            }
        }
        var cache = lambdaCache.computeIfAbsent(l, k -> new HashMap<>());
        var cacheKey = encl != null ? (Object) encl : (Object) lambdaCache;
        var prev = cache.get(cacheKey);
        if (prev != null) {
            var prevFields = new ArrayList<Record.Field>();
            for (var f : prev.fields) {
                if (!f.name.startsWith("$")) prevFields.add(f);
            }
            if (prevFields.size() == fields.size()) return closureObject(prev, prevFields, inits, byRefs, tok);
        }
        cache.put(cacheKey, r);
        r.fields.addAll(fields);
        sema.layout(r, 0);
        r.complete = true;
        var fd = lambdaFuncDef(l);
        var generic = l.generic || l.tparams != null || hasAutoParam(l);
        if (generic) {
            var t = cx.tm.declareLambdaTemplate(r, fd, l, cs);
            info.call = t;
        } else {
            var old = sema.scope;
            sema.scope = cs;
            Ir.Func f;
            try {
                var base = l.ret != null ? sema.typeName(l.ret) : CType.AUTO;
                var type = sema.applyDeclarator(base, fd.decl, false);
                if (l.ret != null) type = type.withReturn(base);
                f = new Ir.Func("operator()", type, tok);
            } finally {
                sema.scope = old;
            }
            f.owner = r;
            f.isConst = !l.mutable;
            f.type = f.type.withMethodQuals(!l.mutable, 0);
            f.isLambdaCall = true;
            f.inline = true;
            f.access = Cxx.PUBLIC;
            f.display = r.qualName + "::operator()";
            f.system = sema.isSystem(tok);
            cx.setParams(f, Objects.requireNonNull(fd.decl.funcPart()), f.type);
            f.defined = true;
            f.syntax = fd;
            sema.funcs.add(f);
            cx.funcScope.put(f, cs);
            var ov = new Overload("operator()", r);
            ov.fns.add(f);
            cs.names.put("operator()", ov);
            r.methods.computeIfAbsent("operator()", k -> new ArrayList<>()).add(f);
            info.call = f;
            cx.analyzeFunc(f);
        }
        cx.cls.finishLambda(r);
        return closureObject(r, fields, inits, byRefs, tok);
    }

    private final Map<Ast.Lambda, Map<Object, Record>> lambdaCache = new IdentityHashMap<>();

    private E closureObject(Record r, List<Record.Field> fields, List<E> inits, List<Boolean> byRefs, Token tok) {
        var plan = new Ir.Init();
        for (var i = 0; i < fields.size(); i++) {
            var f = fields.get(i);
            var src = inits.get(i);
            E v;
            if (byRefs.get(i)) {
                var g = src.lvalue ? src : materialize(src, false, tok);
                v = mk(Op.ADDR, f.type, tok);
                v.a = g;
                markAddr(g);
            } else if (f.type.isRecord()) {
                v = copyInit(f.type, src, tok);
            } else if (f.type.isArray()) {
                v = src;
            } else {
                v = cx.conv.convert(src, f.type, "initializing", tok);
            }
            plan.elems.add(new Ir.Elem(f.offset, f.type, v, null));
        }
        var e = mk(Op.CTOR, CType.record(r), tok);
        e.ref = plan;
        return e;
    }

    private static boolean hasAutoParam(Ast.Lambda l) {
        for (var p : l.params) {
            if (p.spec.autoType) return true;
        }
        return false;
    }

    private void addCapture(Record r, LambdaInfo info, String name, CType vt, E src, boolean byRef, Token tok,
                            List<Record.Field> fields, List<E> inits, List<Boolean> byRefs, boolean initCapture) {
        var t = vt.isRef() ? vt.elem() : vt;
        var ft = byRef ? CType.ptr(t) : t.unqual().withQuals(false, t.vol);
        if (initCapture) ft = t.unqual();
        var f = new Record.Field(name, ft, tok, r);
        f.access = Cxx.PRIVATE;
        fields.add(f);
        inits.add(src);
        byRefs.add(byRef);
        info.byName.put(name, new Capture(f, byRef, byRef ? t : ft, r));
    }

    Ast.FuncDef lambdaFuncDef(Ast.Lambda l) {
        var tok = l.tok;
        var spec = new Ast.DeclSpec(tok);
        spec.autoType = l.ret == null;
        var d = new Ast.Declarator(tok);
        d.name = Ast.Name.of(tok, "operator()");
        var part = new Ast.DeclPart(Ast.PartKind.FUNC, tok);
        part.params.addAll(l.params);
        part.variadic = l.variadic;
        part.isConst = !l.mutable;
        if (l.ret != null) part.trailing = l.ret;
        d.parts.add(part);
        var fd = new Ast.FuncDef(tok, spec, d);
        fd.body = l.body;
        return fd;
    }

    private int constDepth;

    @Nullable Long constEval(E e) {
        switch (e.op) {
            case NOT -> {
                var v = sema.constInt(Objects.requireNonNull(e.a));
                return v == null ? null : (v == 0 ? 1L : 0L);
            }
            case LAND, LOR -> {
                var a = sema.constInt(Objects.requireNonNull(e.a));
                if (a == null) return null;
                if (e.op == Op.LAND && a == 0) return 0L;
                if (e.op == Op.LOR && a != 0) return 1L;
                var b = sema.constInt(Objects.requireNonNull(e.b));
                return b == null ? null : (b != 0 ? 1L : 0L);
            }
            case COND -> {
                var c = sema.constInt(Objects.requireNonNull(e.a));
                if (c == null) return null;
                return sema.constInt(Objects.requireNonNull(c != 0 ? e.b : e.c));
            }
            case EQ, NE, LT, LE, GT, GE -> {
                var a = sema.constInt(Objects.requireNonNull(e.a));
                var b = sema.constInt(Objects.requireNonNull(e.b));
                if (a == null || b == null) return null;
                var uns = e.a.type.isUnsigned() && e.a.type.bits() >= 64 || e.b.type.isUnsigned() && e.b.type.bits() >= 64;
                var cmp = uns ? Long.compareUnsigned(a, b) : Long.compare(a, b);
                return Sema.cmpResult(e.op, cmp) ? 1L : 0L;
            }
            case ADD, SUB, MUL, DIV, MOD, SHL, SHR, AND, OR, XOR -> {
                var a = sema.constInt(Objects.requireNonNull(e.a));
                var b = sema.constInt(Objects.requireNonNull(e.b));
                if (a == null || b == null || !e.type.isInteger()) return null;
                if ((e.op == Op.DIV || e.op == Op.MOD) && b == 0) return null;
                return Fold.binary(e.op, a, b, e.type);
            }
            case NEG -> {
                var a = sema.constInt(Objects.requireNonNull(e.a));
                return a == null ? null : Fold.normalize(-a, e.type);
            }
            case BNOT -> {
                var a = sema.constInt(Objects.requireNonNull(e.a));
                return a == null ? null : Fold.normalize(~a, e.type);
            }
            case CLEANUP, SEQ -> {
                return e.a == null ? null : sema.constInt(e.a);
            }
            default -> {
            }
        }
        if (e.op == Op.CALL && e.ref instanceof Ir.Func f && constDepth < 64) {
            var fd = f.syntax;
            if (fd == null || fd.body == null || fd.body.stmts.size() != 1 || !(fd.body.stmts.get(0) instanceof Ast.Return ret) || ret.e == null) return null;
            var vals = new ArrayList<Long>();
            for (var a : e.args) {
                var v = sema.constInt(a);
                if (v == null) return null;
                vals.add(v);
            }
            var bind = new Scope(cx.funcScope.getOrDefault(f, sema.global), Scope.TEMPLATE);
            for (var i = 0; i < f.params.size() && i < vals.size(); i++) {
                var p = f.params.get(i);
                if (!p.type.isInteger()) return null;
                bind.names.put(p.name, new ConstVal(p.type, vals.get(i)));
            }
            constDepth++;
            diags.muted++;
            try {
                var retExpr = Objects.requireNonNull(ret.e);
                var x = cx.inScope(bind, () -> sema.rv(sema.expr(retExpr)));
                if (x.type.isError()) return null;
                var v = sema.constInt(cx.conv.convert(x, f.ret(), null, e.tok));
                return v;
            } finally {
                diags.muted--;
                constDepth--;
            }
        }
        if (e.op == Op.DEREF && e.a != null && e.a.op == Op.VAR && e.a.ref instanceof Ir.Var v && v.type.isRef()) return null;
        return null;
    }
}
