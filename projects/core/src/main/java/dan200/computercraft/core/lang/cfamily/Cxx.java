// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.cfamily.CxxSyms.Capture;
import dan200.computercraft.core.lang.cfamily.CxxSyms.CleanupScope;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Found;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Namespace;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Overload;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Pack;
import dan200.computercraft.core.lang.cfamily.CxxSyms.ParamPack;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Template;
import dan200.computercraft.core.lang.cfamily.Ir.E;
import dan200.computercraft.core.lang.cfamily.Ir.Op;
import dan200.computercraft.core.lang.cfamily.Ir.S;
import dan200.computercraft.core.lang.cfamily.Ir.SOp;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

final class Cxx {
    static final int PUBLIC = 1;
    static final int PROTECTED = 2;
    static final int PRIVATE = 3;

    final Sema sema;
    final Diags diags;
    final CxxClass cls;
    final CxxExpr ex;
    final CxxConv conv;
    final CxxTmpl tm;
    final Namespace globalNs;
    final Map<Ir.Func, Scope> funcScope = new IdentityHashMap<>();
    final Map<Ir.Func, List<Object[]>> funcPacks = new IdentityHashMap<>();
    final ArrayDeque<Ir.Func> pending = new ArrayDeque<>();
    private final Set<Ir.Func> queued = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Ir.Func, Integer> instDepth = new IdentityHashMap<>();
    boolean usesTry;
    List<E> temps = new ArrayList<>();
    List<Ir.Var> tempFlags = new ArrayList<>();
    int condDepth;
    ArrayList<CleanupScope> cleanups = new ArrayList<>();
    private final Map<Ir.Func, Object> nrvo = new IdentityHashMap<>();
    private static final Object NO_NRVO = new Object();
    @Nullable E thisOverride;
    final Map<String, CxxSyms.TypeInfo> typeInfos = new LinkedHashMap<>();
    private int hiddenIds;

    Cxx(Sema sema) {
        this.sema = sema;
        this.diags = sema.diags;
        globalNs = new Namespace("", "", sema.global, null);
        cls = new CxxClass(this);
        conv = new CxxConv(this);
        tm = new CxxTmpl(this);
        ex = new CxxExpr(this);
    }

    static E mk(Op op, CType t, Token tok) {
        return new E(op, t, tok);
    }

    static S exprStmt(E e) {
        var s = new S(SOp.EXPR, e.tok);
        s.e = e;
        return s;
    }

    static E lua(String code, CType t, Token tok, E... args) {
        var e = new E(Op.LUA, t, tok);
        e.s = code;
        e.args = args;
        return e;
    }

    <T extends @Nullable Object> T inScope(Scope s, Supplier<T> fn) {
        var old = sema.scope;
        sema.scope = s;
        try {
            return fn.get();
        } finally {
            sema.scope = old;
        }
    }

    void inScope(Scope s, Runnable fn) {
        var old = sema.scope;
        sema.scope = s;
        try {
            fn.run();
        } finally {
            sema.scope = old;
        }
    }

    String typeStr(CType t) {
        return sema.typeStr(t);
    }

    static Ast.NamePart last(Ast.Name n) {
        return n.parts.get(n.parts.size() - 1);
    }

    Ir.Var newTemp(CType t, Token tok) {
        var v = sema.recordTemp(t, tok);
        if (v != null) return v;
        var g = new Ir.Var("(temporary " + ++hiddenIds + ")", t, tok, Ir.Var.GLOBAL);
        g.defined = true;
        g.addrTaken = true;
        g.internal = true;
        sema.globals.add(g);
        return g;
    }

    Ir.Var hiddenLocal(String what, CType t, Token tok) {
        var f = Objects.requireNonNull(sema.fn);
        var v = new Ir.Var("__" + what + ++hiddenIds, t, tok, Ir.Var.LOCAL);
        v.owner = f;
        f.locals.add(v);
        return v;
    }

    E varRef(Ir.Var v, Token tok) {
        v.uses++;
        v.used = true;
        var e = mk(Op.VAR, v.type, tok);
        e.ref = v;
        e.lvalue = true;
        if (v.type.isRef()) {
            var d = deref(e);
            d.xvalue = false;
            return d;
        }
        return e;
    }

    E deref(E e) {
        var d = mk(Op.DEREF, e.type.elem(), e.tok);
        d.a = e;
        d.lvalue = true;
        d.xvalue = e.type.k == CType.K.RREF;
        return d;
    }

    E addressOf(E lv, Token tok) {
        var a = mk(Op.ADDR, CType.ptr(lv.type), tok);
        a.a = lv;
        if (lv.op == Op.VAR && lv.ref instanceof Ir.Var v) sema.markAddressTaken(v);
        return a;
    }

    void finish() {
        do {
            drainPending();
            if (cls.typeidUsed) {
                var tiRec = tm.stdRecord("type_info");
                if (tiRec != null) {
                    for (var r : cls.polymorphic) {
                        if (r.vtableUsed) ex.typeInfoObject(typeInfo(CType.record(r)), tiRec, r.tok == null ? Objects.requireNonNull(currentTok) : r.tok);
                    }
                }
            }
        } while (cls.finish());
    }

    void drainPending() {
        while (!pending.isEmpty()) {
            var f = pending.removeFirst();
            try {
                analyzeFunc(f);
            } catch (Parser.SyntaxError ignored) {
            }
        }
    }

    void decl(Ast.Decl d) {
        if (d instanceof Ast.Namespace nd) {
            namespaceDecl(nd);
        } else if (d instanceof Ast.UsingDirective ud) {
            usingDirective(ud);
        } else if (d instanceof Ast.UsingDecl ud) {
            usingDecl(ud, sema.scope);
        } else if (d instanceof Ast.Alias a) {
            sema.declareTypedef(a.name, sema.typeName(a.type), a.tok);
        } else if (d instanceof Ast.NamespaceAlias na) {
            var target = resolveParts(na.target, na.target.parts.size(), true);
            if (target instanceof Namespace ns) {
                sema.scope.names.put(na.name, ns);
            } else if (target != null) {
                diags.error(na.target.tok, "expected namespace name");
            }
        } else if (d instanceof Ast.TemplateDecl td) {
            tm.declare(td);
        } else if (d instanceof Ast.Concept c) {
            tm.concept(c);
        } else if (d instanceof Ast.SimpleDecl sd) {
            simpleDecl(sd, null);
        } else if (d instanceof Ast.FuncDef fd) {
            if (sema.fn != null && !atNamespaceScope()) {
                diags.error(fd.tok, "function definition is not allowed here");
                return;
            }
            funcDef(fd);
        } else if (d instanceof Ast.StaticAssert sa) {
            sema.staticAssert(sa);
        } else if (d instanceof Ast.Group g) {
            for (var x : g.decls) topLevel(x);
        } else if (d instanceof Ast.PragmaPack pp) {
            sema.pragmaPack(pp);
        } else if (d instanceof Ast.AccessSpec as) {
            diags.error(as.tok, "expected unqualified-id");
        } else if (!(d instanceof Ast.Empty)) {
            diags.error(d.tok, "unsupported declaration");
        }
    }

    void topLevel(Ast.Decl d) {
        try {
            if (d instanceof Ast.SimpleDecl sd) {
                simpleDecl(sd, null);
            } else if (d instanceof Ast.FuncDef fd) {
                funcDef(fd);
            } else {
                decl(d);
            }
        } catch (Parser.SyntaxError ignored) {
        }
    }

    private void namespaceDecl(Ast.Namespace nd) {
        var names = new ArrayList<String>();
        if (nd.name != null) names.add(nd.name);
        names.addAll(nd.nested);
        var old = sema.scope;
        try {
            if (names.isEmpty()) {
                var cur = sema.scope;
                var o = cur.names.get("(anonymous)");
                Namespace ns;
                if (o instanceof Namespace n) {
                    ns = n;
                } else {
                    ns = new Namespace("(anonymous namespace)", qualify(cur, "(anonymous namespace)"), new Scope(cur, Scope.NAMESPACE), ownerNamespace(cur));
                    cur.names.put("(anonymous)", ns);
                    cur.usings.add(ns.scope);
                }
                sema.scope = ns.scope;
            } else {
                for (var n : names) {
                    var cur = sema.scope;
                    var o = cur.names.get(n);
                    Namespace ns;
                    if (o instanceof Namespace e) {
                        ns = e;
                    } else {
                        if (o != null) diags.error(nd.tok, "redefinition of '" + n + "' as different kind of symbol");
                        ns = new Namespace(n, qualify(cur, n), new Scope(cur, Scope.NAMESPACE), ownerNamespace(cur));
                        cur.names.put(n, ns);
                        if (nd.inline) cur.usings.add(ns.scope);
                    }
                    sema.scope = ns.scope;
                }
            }
            for (var d : nd.decls) topLevel(d);
        } finally {
            sema.scope = old;
        }
    }

    private String qualify(Scope s, String n) {
        var owner = ownerNamespace(s);
        if (owner == null || owner.qualName.isEmpty()) return n;
        return owner.qualName + "::" + n;
    }

    @Nullable Namespace ownerNamespace(@Nullable Scope s) {
        for (var x = s; x != null; x = x.parent) {
            if (x.owner instanceof Namespace ns) return ns;
        }
        return null;
    }

    String prefixOf(@Nullable Scope s) {
        for (var x = s; x != null; x = x.parent) {
            if (x.owner instanceof Namespace ns) return ns.qualName.isEmpty() ? "" : ns.qualName + "::";
            if (x.owner instanceof Record r) return r.qualName + "::";
        }
        return "";
    }

    private void usingDirective(Ast.UsingDirective ud) {
        var target = resolveParts(ud.ns, ud.ns.parts.size(), false);
        if (target instanceof Namespace ns) {
            if (!sema.scope.usings.contains(ns.scope) && ns.scope != sema.scope) sema.scope.usings.add(ns.scope);
        } else if (!diags.lenient && !(ud.ns.parts.size() == 1 && ud.ns.parts.get(0).id.equals("std"))) {
            diags.error(ud.ns.parts.get(ud.ns.parts.size() - 1).tok, "expected namespace name");
        }
    }

    void usingDecl(Ast.UsingDecl ud, Scope into) {
        if (ud.isEnum) {
            var o = resolveParts(ud.name, ud.name.parts.size(), true);
            var t = o == null ? CType.ERROR : typeOf(o, ud.name.tok);
            if (t.k != CType.K.ENUM || t.en == null) {
                if (!t.isError()) diags.error(ud.name.tok, "'" + ud.name + "' is not an enumeration");
                return;
            }
            for (var c : t.en.items) into.names.put(c.name, c);
            return;
        }
        usingName(ud, ud.name, into);
        for (var m : ud.more) usingName(ud, m, into);
    }

    private void usingName(Ast.UsingDecl ud, Ast.Name n, Scope into) {
        if (ud.pack && n.parts.size() >= 2 && resolveParts(n, n.parts.size() - 1, true) instanceof Pack p) {
            var id = last(n).id;
            for (var item : p.items) {
                if (!(item instanceof CType ct) || ct.rec == null) continue;
                var found = findMember(ct.rec, id);
                if (found == null) continue;
                var existing = into.names.get(id);
                into.names.put(id, existing != null && existing != found.entity ? merge(existing, found.entity) : found.entity);
            }
            return;
        }
        if (n.parts.size() < 2 && !n.global) {
            diags.error(n.tok, "using declaration requires a qualified name");
            return;
        }
        var target = resolveParts(n, n.parts.size(), true);
        if (target == null) return;
        var id = last(n).id;
        var existing = into.names.get(id);
        if (existing != null && existing != target) {
            into.names.put(id, merge(existing, target));
        } else {
            into.names.put(id, target);
        }
        if (target instanceof Record r) into.tags.put(id, r);
    }

    static Object merge(Object a, Object b) {
        if (a == b) return a;
        if (a instanceof Overload oa && b instanceof Overload ob) {
            var m = new Overload(oa.name, oa.owner);
            m.fns.addAll(oa.fns);
            for (var f : ob.fns) {
                if (!m.fns.contains(f)) m.fns.add(f);
            }
            return m;
        }
        return a;
    }

    @Nullable Object lookup(String name) {
        return lookupFrom(sema.scope, name);
    }

    @Nullable Object lookupFrom(@Nullable Scope from, String name) {
        Record crossed = null;
        for (var s = from; s != null; s = s.parent) {
            if (s.kind == Scope.CLASS && s.owner instanceof Record r && r.lambda) {
                if (crossed == null && r.lambdaInfo instanceof CxxSyms.LambdaInfo li && li.byName.get(name) != null) return li.byName.get(name);
                if (crossed == null) crossed = r;
                continue;
            }
            var o = lookupHere(s, name);
            if (o == null) continue;
            if (crossed != null && isCapturable(o)) {
                var info = (CxxSyms.LambdaInfo) Objects.requireNonNull(crossed.lambdaInfo);
                var cap = info.byName.get(name);
                if (cap != null) return cap;
                if (sema.unevaluated == 0 && !(o instanceof Ir.Var v && v.type.cnst && v.constValue != null)) {
                    diags.error(sema.fn == null ? null : currentTok, "variable '" + name + "' cannot be implicitly captured in a lambda with no capture-default specified");
                }
            }
            return o;
        }
        return null;
    }

    @Nullable Token currentTok;

    static boolean isCapturable(Object o) {
        if (o instanceof Capture) return true;
        if (o instanceof ParamPack) return true;
        return o instanceof Ir.Var v && !v.isStatic() && v.owner != null && v.bindingExpr == null
            && (v.kind == Ir.Var.LOCAL || v.kind == Ir.Var.PARAM || v.kind == Ir.Var.TEMP);
    }

    @Nullable Object lookupHere(Scope s, String name) {
        var o = s.names.get(name);
        if (s.kind == Scope.CLASS && s.owner instanceof Record r) {
            if (o != null) return o;
            var f = findInBases(r, name);
            return f == null ? null : f.entity;
        }
        if (s.usings.isEmpty()) return o;
        var result = o;
        for (var u : usingClosure(s)) {
            var x = u.names.get(name);
            if (x != null) result = result == null ? x : merge(result, x);
        }
        return result;
    }

    static List<Scope> usingClosure(Scope s) {
        var out = new ArrayList<Scope>();
        var work = new ArrayDeque<Scope>(s.usings);
        while (!work.isEmpty()) {
            var u = work.removeFirst();
            if (u == s || out.contains(u)) continue;
            out.add(u);
            work.addAll(u.usings);
        }
        return out;
    }

    Scope scopeOf(Record r) {
        if (r.scope instanceof Scope sc) return sc;
        var sc = new Scope(sema.global, Scope.CLASS);
        sc.owner = r;
        r.scope = sc;
        return sc;
    }

    @Nullable Found findMember(Record r, String name) {
        var o = scopeOf(r).names.get(name);
        if (o != null) return new Found(o, List.of(), r);
        return findInBases(r, name);
    }

    @Nullable Found findInBases(Record r, String name) {
        for (var b : r.bases) {
            var f = findMember(b.rec, name);
            if (f != null) {
                var path = new ArrayList<Record.Base>();
                path.add(b);
                path.addAll(f.path);
                return new Found(f.entity, path, f.owner);
            }
        }
        return null;
    }

    static @Nullable List<Record.Base> basePath(Record from, Record to) {
        if (from == to) return List.of();
        for (var b : from.bases) {
            var p = basePath(b.rec, to);
            if (p != null) {
                var out = new ArrayList<Record.Base>();
                out.add(b);
                out.addAll(p);
                return out;
            }
        }
        return null;
    }

    static long pathOffset(List<Record.Base> path) {
        long off = 0;
        for (var b : path) off += b.offset;
        return off;
    }

    @Nullable Object resolveParts(Ast.Name n, int count, boolean report) {
        Object cur = null;
        var start = 0;
        if (n.decltypeQual != null) {
            var t = exprType(n.decltypeQual, true);
            cur = t.rec != null ? t.rec : t.en != null ? t.en : null;
            if (cur == null) {
                if (report && !t.isError()) diags.error(n.tok, typeStr(t) + " cannot be used prior to '::' because it has no members");
                return null;
            }
        } else if (n.global) {
            cur = globalNs;
        }
        for (var i = start; i < count; i++) {
            var part = n.parts.get(i);
            Object o;
            if (cur == null) {
                o = lookup(part.id);
                if (o == null && part.id.equals("std") && i + 1 < count) o = stdNamespace();
            } else {
                o = lookupQualified(cur, part.id);
            }
            if (o == null) {
                if (report && !diags.lenient) {
                    if (cur == null) {
                        diags.error(part.tok, "use of undeclared identifier '" + part.id + "'");
                    } else {
                        diags.error(part.tok, "no member named '" + part.id + "' in " + describeScope(cur));
                    }
                }
                return null;
            }
            if (part.targs != null) {
                o = tm.applyTargs(o, part, report);
                if (o == null) return null;
            }
            cur = o;
        }
        return cur;
    }

    Namespace stdNamespace() {
        var o = sema.global.names.get("std");
        if (o instanceof Namespace ns) return ns;
        var ns = new Namespace("std", "std", new Scope(sema.global, Scope.NAMESPACE), globalNs);
        sema.global.names.put("std", ns);
        return ns;
    }

    String describeScope(Object o) {
        if (o instanceof Namespace ns) return ns.qualName.isEmpty() ? "the global namespace" : "namespace '" + ns.qualName + "'";
        if (o instanceof Record r) return "'" + r.qualName + "'";
        if (o instanceof EnumInfo en) return "'" + en.displayName(true) + "'";
        if (o instanceof Scope.Typedef td) return typeStr(td.type);
        return "'?'";
    }

    @Nullable Object lookupQualified(Object scope, String id) {
        if (scope instanceof Namespace ns) return lookupHere(ns.scope, id);
        if (scope instanceof Scope.Typedef td) {
            if (td.type.rec != null) return lookupQualified(td.type.rec, id);
            if (td.type.en != null) return lookupQualified(td.type.en, id);
            return null;
        }
        if (scope instanceof CType t) {
            if (t.rec != null) return lookupQualified(t.rec, id);
            if (t.en != null) return lookupQualified(t.en, id);
            return null;
        }
        if (scope instanceof Record r) {
            if (!r.complete && r.template != null) tm.complete(r);
            var f = findMember(r, id);
            if (f == null) return null;
            if (f.entity instanceof Overload o && !o.qualified) {
                var q = new Overload(o.name, o.owner);
                q.fns.addAll(o.fns);
                q.qualified = true;
                return q;
            }
            return f.entity;
        }
        if (scope instanceof EnumInfo en) {
            for (var k : en.items) {
                if (k.name.equals(id)) return k;
            }
            return null;
        }
        if (scope instanceof Template t && t.isClass()) {
            return null;
        }
        return null;
    }

    CType namedType(Ast.Name name, Ast.DeclSpec s) {
        var o = resolveParts(name, name.parts.size(), !diags.lenient);
        return typeOf(o, name.tok);
    }

    CType typeOf(@Nullable Object o, Token tok) {
        if (o == null) return CType.ERROR;
        if (o instanceof Scope.Typedef td) return td.type;
        if (o instanceof Record r) return CType.record(r);
        if (o instanceof EnumInfo en) return CType.enumType(en);
        if (o instanceof CType t) return t;
        if (o instanceof Template t && t.isClass()) return tm.ctadPlaceholder(t, tok);
        if (o instanceof Pack) {
            diags.error(tok, "expression contains unexpanded parameter pack");
            return CType.ERROR;
        }
        diags.error(tok, "unknown type name '" + tok.text + "'");
        return CType.ERROR;
    }

    @Nullable Record classOfName(Ast.Name name) {
        var t = typeOf(resolveParts(name, name.parts.size(), true), name.tok);
        return t.rec;
    }

    CType recordType(Ast.RecordSpec rs, boolean standalone) {
        return cls.recordType(rs, standalone);
    }

    CType enumType(Ast.EnumSpec es, boolean standalone) {
        return cls.enumType(es, standalone);
    }

    CType decltype(Ast.Expr syntax, E e) {
        if (!syntax.parens) {
            if (syntax instanceof Ast.Ident && e.op == Op.VAR && e.ref instanceof Ir.Var v) return v.type;
            if (syntax instanceof Ast.Ident && e.op == Op.DEREF && e.a != null && e.a.op == Op.VAR && e.a.ref instanceof Ir.Var v) return v.type;
            if (syntax instanceof Ast.Member && e.op == Op.MEMBER && e.ref instanceof Record.Field f) return f.type;
            if (syntax instanceof Ast.Member && e.op == Op.DEREF && e.a != null && e.a.op == Op.MEMBER && e.a.ref instanceof Record.Field f) return f.type;
            if (syntax instanceof Ast.Ident && e.op == Op.ICONST && e.ref instanceof EnumInfo.Const k) return k.type;
        }
        if (e.type.isError()) return e.type;
        if (e.xvalue) return CType.ref(e.type, true);
        if (e.lvalue) return CType.ref(e.type, false);
        return e.type;
    }

    CType exprType(Ast.Expr x, boolean decltypeRules) {
        sema.unevaluated++;
        try {
            var e = sema.expr(x);
            return decltypeRules ? decltype(x, e) : e.type;
        } finally {
            sema.unevaluated--;
        }
    }

    CType funcType(CType ret, Ast.DeclPart part) {
        if (ret.isArray()) {
            diags.error(part.tok, "function cannot return array type " + typeStr(ret));
            ret = CType.ERROR;
        } else if (ret.isFunc()) {
            diags.error(part.tok, "function cannot return function type " + typeStr(ret));
            ret = CType.ERROR;
        }
        var params = new ArrayList<CType>();
        var old = sema.scope;
        sema.scope = new Scope(old, Scope.PROTO);
        try {
            for (var p : part.params) {
                if (p.decl.pack) {
                    for (var t : expandParam(p)) params.add(t);
                    continue;
                }
                var pt = sema.paramType(p);
                if (pt.isVoid()) {
                    diags.error(p.decl.tok, "'void' must be the first and only parameter if specified");
                    continue;
                }
                params.add(pt);
                if (p.decl.name != null) {
                    sema.scope.names.put(p.decl.name.id(), new Ir.Var(p.decl.name.id(), pt, p.decl.name.tok, Ir.Var.PARAM));
                }
            }
            if (part.trailing != null && containsAuto(ret)) ret = sema.typeName(part.trailing);
        } finally {
            sema.scope = old;
        }
        return CType.method(ret, params, part.variadic, part.isConst, part.refQual ? 1 : part.rrefQual ? 2 : 0, part.noexcept);
    }

    List<CType> expandParam(Ast.Param p) {
        var names = new ArrayList<String>();
        packNames(p.spec, p.decl, names);
        Pack pack = null;
        for (var n : names) {
            if (lookup(n) instanceof Pack pk) {
                pack = pk;
                break;
            }
        }
        var out = new ArrayList<CType>();
        if (pack == null) {
            var t = sema.paramType(p);
            if (!t.isError()) out.add(t);
            return out;
        }
        for (var i = 0; i < pack.items.size(); i++) {
            var bind = new Scope(sema.scope, Scope.TEMPLATE);
            for (var n : names) {
                if (lookup(n) instanceof Pack pk && i < pk.items.size()) bind.names.put(n, tm.bindingFor(n, pk.items.get(i)));
            }
            out.add(inScope(bind, () -> sema.paramType(p)));
        }
        return out;
    }

    static void packNames(Ast.DeclSpec spec, Ast.Declarator d, List<String> out) {
        if (spec.typeName != null) nameIds(spec.typeName, out);
        if (spec.typeofExpr instanceof Ast.Ident id) nameIds(id.name, out);
        for (var part : d.parts) {
            for (var p : part.params) packNames(p.spec, p.decl, out);
        }
    }

    static void nameIds(Ast.Name n, List<String> out) {
        for (var part : n.parts) {
            out.add(part.id);
            if (part.targs != null) {
                for (var a : part.targs) {
                    if (a.type != null) packNames(a.type.spec, a.type.decl, out);
                    if (a.expr instanceof Ast.Ident id) nameIds(id.name, out);
                }
            }
        }
    }

    static boolean containsAuto(CType t) {
        for (var x = t; x != null; x = x.base) {
            if (x.k == CType.K.AUTO) return true;
            if (x.k != CType.K.PTR && x.k != CType.K.REF && x.k != CType.K.RREF) return false;
        }
        return false;
    }

    static CType substAuto(CType declared, CType with) {
        switch (declared.k) {
            case AUTO -> {
                return with.withQuals(with.cnst || declared.cnst, with.vol || declared.vol);
            }
            case PTR -> {
                return CType.ptr(substAuto(declared.elem(), with)).withQuals(declared.cnst, declared.vol);
            }
            case REF, RREF -> {
                return CType.ref(substAuto(declared.elem(), with), declared.k == CType.K.RREF);
            }
            default -> {
                return declared;
            }
        }
    }

    CType deduceAuto(CType declared, E init, Token tok) {
        var it = init.type;
        if (it.isError()) return CType.ERROR;
        if (it.isVoid()) {
            diags.error(tok, "variable has incomplete type 'void'");
            return CType.ERROR;
        }
        if (declared.k == CType.K.RREF && declared.elem().k == CType.K.AUTO && !declared.elem().cnst) {
            if (init.lvalue && !init.xvalue) return CType.ref(it, false);
            return CType.ref(it.unqual().withQuals(it.cnst, it.vol), true);
        }
        if (declared.k == CType.K.REF || declared.k == CType.K.RREF) {
            return CType.ref(substAuto(declared.elem(), it), declared.k == CType.K.RREF);
        }
        CType d;
        if (it.isArray()) {
            d = CType.ptr(it.elem());
        } else if (it.isFunc()) {
            d = CType.ptr(it);
        } else {
            d = it.unqual();
        }
        if (declared.k == CType.K.PTR) {
            if (!d.isPointer()) {
                diags.error(tok, "variable '" + tok.text + "' with type " + typeStr(declared) + " has incompatible initializer of type " + typeStr(it));
                return CType.ERROR;
            }
            return substAuto(declared, d.elem()).withQuals(declared.cnst, declared.vol);
        }
        return substAuto(declared, d);
    }

    boolean atNamespaceScope() {
        for (var s = sema.scope; s != null; s = s.parent) {
            if (s.kind == Scope.TEMPLATE) continue;
            return s.kind == Scope.FILE || s.kind == Scope.NAMESPACE;
        }
        return true;
    }

    Scope namespaceScope() {
        for (var s = sema.scope; s != null; s = s.parent) {
            if (s.kind == Scope.FILE || s.kind == Scope.NAMESPACE) return s;
        }
        return sema.global;
    }

    void simpleDecl(Ast.SimpleDecl sd, @Nullable List<S> out) {
        var spec = sd.spec;
        if (spec.virtualTok != null) diags.error(spec.virtualTok, "'virtual' can only appear on non-static member functions");
        if (spec.friend && !sd.decls.isEmpty()) {
            diags.error(sd.tok, "'friend' used outside of class");
            return;
        }
        currentTok = sd.tok;
        if (!spec.hasTypeSpec() && sd.decls.size() == 1 && sd.decls.get(0).funcPart() != null && out == null
            && tm.guide(List.of(), spec, sd.decls.get(0), sd)) {
            return;
        }
        var base = sema.baseType(spec, sd.decls.isEmpty());
        var st = sema.storage(spec);
        if (sd.decls.isEmpty()) {
            if (spec.record == null && spec.enumSpec == null && !spec.friend && !base.isError()) {
                diags.warning(sd.tok, "declaration does not declare anything");
            }
            return;
        }
        for (var d : sd.decls) {
            try {
                declarator(spec, st, base, d, out);
            } catch (Parser.SyntaxError ignored) {
            }
        }
    }

    @Nullable S declStmt(Ast.SimpleDecl sd, Token tok) {
        var blk = new S(SOp.BLOCK, tok);
        simpleDecl(sd, blk.body);
        if (blk.body.isEmpty()) return null;
        if (blk.body.size() == 1) return blk.body.get(0);
        blk.lo = 1;
        return blk;
    }

    void declarator(Ast.DeclSpec spec, Sema.Storage st, CType base, Ast.Declarator d, @Nullable List<S> out) {
        if (d.bindings != null) {
            structuredBinding(spec, st, base, d, out);
            return;
        }
        if (d.name == null) {
            diags.error(d.tok, "declaration does not declare anything");
            return;
        }
        var name = d.name;
        var lastPart = last(name);
        currentTok = lastPart.tok;
        Object owner = null;
        if (name.parts.size() > 1 || name.global) {
            owner = name.parts.size() > 1 ? resolveParts(name, name.parts.size() - 1, true) : globalNs;
            if (owner == null) return;
            if (owner instanceof Scope.Typedef td && td.type.rec != null) owner = td.type.rec;
        }
        var declScope = owner instanceof Record r ? scopeOf(r) : owner instanceof Namespace ns ? ns.scope : sema.scope;
        var fileScope = atNamespaceScope();
        var type0 = inScope(declScope, () -> sema.applyDeclarator(base, d, fileScope));
        var type = (spec.constexpr || spec.consteval) && !type0.isFunc() && !type0.isRef() && !type0.isArray() ? type0.withQuals(true, type0.vol) : type0;
        if (st.typedef) {
            if (owner != null) {
                diags.error(lastPart.tok, "typedef declarator cannot be qualified");
                return;
            }
            sema.declareTypedef(lastPart.id, type, lastPart.tok);
            return;
        }
        if (type.isFunc()) {
            if (owner instanceof Record) {
                diags.error(lastPart.tok, "out-of-line declaration of a member must be a definition");
                return;
            }
            var target = owner instanceof Namespace ns ? ns.scope : namespaceScope();
            var f = declareFunction(lastPart.id, type, d, spec, st, target, lastPart.tok);
            if (f != null && sema.scope != target && !atNamespaceScope()) {
                var o = target.names.get(lastPart.id);
                if (o != null) sema.scope.names.put(lastPart.id, o);
            }
            if (d.init != null) diags.error(d.init.tok, "illegal initializer (only variables can be initialized)");
            return;
        }
        variable(spec, st, type, d, owner, out);
    }

    static boolean sameParams(CType a, CType b) {
        var pa = a.params == null ? new CType[0] : a.params;
        var pb = b.params == null ? new CType[0] : b.params;
        if (pa.length != pb.length || a.variadic != b.variadic) return false;
        for (var i = 0; i < pa.length; i++) {
            if (!pa[i].unqual().equals(pb[i].unqual())) return false;
        }
        return a.fconst == b.fconst && a.fref == b.fref;
    }

    Ir.@Nullable Func declareFunction(String name, CType type, Ast.Declarator d, Ast.DeclSpec spec, Sema.Storage st, Scope target, Token tok) {
        var existing = target.names.get(name);
        Overload o;
        if (existing instanceof Overload eo) {
            o = eo;
        } else if (existing == null || existing instanceof Record || existing instanceof EnumInfo) {
            o = new Overload(name, null);
            target.names.put(name, o);
        } else {
            diags.error(tok, "redefinition of '" + name + "' as different kind of symbol");
            return null;
        }
        for (var x : o.fns) {
            if (x instanceof Ir.Func f && f.templateInfo == null && sameParams(f.type, type)) {
                if (!f.ret().equals(type.elem()) && !containsAuto(f.ret()) && !containsAuto(type.elem()) && !f.ret().isError() && !type.elem().isError()) {
                    diags.error(tok, "functions that differ only in their return type cannot be overloaded");
                    return null;
                }
                var fp = d.funcPart();
                if (fp != null) mergeDefaults(f, fp);
                if (d.asmLabel != null && f.system) f.runtime = d.asmLabel;
                return f;
            }
        }
        var f = new Ir.Func(name, type, tok);
        f.internal = st.isStatic;
        f.inline = st.inline || spec.constexpr || spec.consteval;
        f.system = sema.isSystem(tok);
        if (f.system && d.asmLabel != null) f.runtime = d.asmLabel;
        f.noreturn = spec.noreturn || Sema.hasAttr(spec.attrs, "noreturn") || Sema.hasAttr(d.attrs, "noreturn");
        f.display = prefixOf(target) + name;
        var fp = d.funcPart();
        if (fp != null) {
            f.noexcept = fp.noexcept;
            setParams(f, fp, type);
        }
        o.fns.add(f);
        sema.funcs.add(f);
        funcScope.put(f, target);
        return f;
    }

    private void mergeDefaults(Ir.Func f, Ast.DeclPart fp) {
        var i = 0;
        for (var p : fp.params) {
            if (i < f.defaults.size() && f.defaults.get(i) == null && p.defaultArg != null) f.defaults.set(i, p.defaultArg);
            i++;
        }
    }

    void setParams(Ir.Func f, Ast.DeclPart fp, CType type) {
        f.params.clear();
        f.defaults.clear();
        funcPacks.remove(f);
        var types = type.params == null ? new CType[0] : type.params;
        var nonPack = 0;
        for (var p : fp.params) {
            if (!p.decl.pack) nonPack++;
        }
        var ti = 0;
        for (var param : fp.params) {
            var pn = param.decl.name;
            var ptok = pn == null ? param.decl.tok : pn.tok;
            if (param.decl.pack) {
                var count = Math.max(0, types.length - nonPack);
                var from = f.params.size();
                for (var k = 0; k < count && ti < types.length; k++) {
                    var v = new Ir.Var((pn == null ? "pack" : pn.id()) + "__" + k, types[ti++], ptok, Ir.Var.PARAM);
                    v.owner = f;
                    if (v.type.isRecord()) v.byAddr = true;
                    f.params.add(v);
                    f.defaults.add(null);
                }
                if (pn != null) {
                    funcPacks.computeIfAbsent(f, k -> new ArrayList<>()).add(new Object[]{ pn.id(), from, f.params.size() - from });
                }
                continue;
            }
            if (ti >= types.length) break;
            var v = new Ir.Var(pn == null ? "" : pn.id(), types[ti++], ptok, Ir.Var.PARAM);
            v.owner = f;
            if (v.type.isRecord()) v.byAddr = true;
            f.params.add(v);
            f.defaults.add(param.defaultArg);
        }
    }

    void funcDef(Ast.FuncDef fd) {
        var spec = fd.spec;
        var d = fd.decl;
        if (spec.virtualTok != null) {
            var inClass = d.name != null && d.name.parts.size() > 1;
            diags.error(spec.virtualTok, inClass ? "'virtual' can only be specified inside the class definition" : "'virtual' can only appear on non-static member functions");
        }
        if (d.name == null) {
            diags.error(d.tok, "expected identifier or '('");
            return;
        }
        var name = d.name;
        var lastPart = last(name);
        currentTok = lastPart.tok;
        Object owner = null;
        if (name.parts.size() > 1) {
            owner = resolveParts(name, name.parts.size() - 1, true);
            if (owner == null) return;
            if (owner instanceof Scope.Typedef td && td.type.rec != null) owner = td.type.rec;
        } else if (name.global) {
            owner = globalNs;
        }
        if (owner instanceof Record r) {
            cls.outOfClassMember(r, fd, null);
            return;
        }
        var target = owner instanceof Namespace ns ? ns.scope : namespaceScope();
        var base = inScope(target, () -> sema.baseType(spec, false));
        var st = sema.storage(spec);
        var type = inScope(target, () -> sema.applyDeclarator(base, d, true));
        if (!type.isFunc()) {
            diags.error(d.tok, "expected ';' after top level declarator");
            return;
        }
        if (tm.isAbbreviated(fd)) {
            tm.declareAbbreviated(fd, target);
            return;
        }
        var f = declareFunction(lastPart.id, type, d, spec, st, target, lastPart.tok);
        if (f == null) return;
        if (f.defined) {
            diags.error(lastPart.tok, "redefinition of '" + lastPart.id + "'");
            return;
        }
        if (lastPart.id.equals("main") && target == sema.global && !type.elem().isError() && type.elem().k != CType.K.INT) {
            diags.error(spec.typeTok != null ? spec.typeTok : spec.tok, "'main' must return 'int'");
        }
        defineFunction(f, fd, type, target);
    }

    void defineFunction(Ir.Func f, Ast.FuncDef fd, CType type, Scope scope) {
        f.type = type;
        var fp = Objects.requireNonNull(fd.decl.funcPart());
        setParams(f, fp, type);
        f.defined = true;
        f.syntax = fd;
        f.system = sema.isSystem(fd.tok);
        f.runtime = null;
        f.bodyAnalysed = false;
        funcScope.put(f, scope);
        if (fd.decl.isDefault || fd.decl.isDelete) {
            f.isDefaulted = fd.decl.isDefault;
            f.isDeleted = fd.decl.isDelete;
            f.bodyAnalysed = true;
            return;
        }
        if (isLazy(f) && !f.used && !containsAuto(f.ret())) return;
        if (isLazy(f) && !containsAuto(f.ret())) {
            if (queued.add(f)) pending.add(f);
            return;
        }
        analyzeFunc(f);
    }

    boolean isLazy(Ir.Func f) {
        return f.system || f.templateInfo != null || f.owner != null && f.owner.template != null || cls.friendOfTemplate.contains(f);
    }

    void use(Ir.Func f, Token tok) {
        if (f.isVirtual && (f.isPure || !f.defined)) {
            if (sema.unevaluated > 0) return;
            f.used = true;
            if (sema.fn != null && !sema.fn.calls.contains(f)) sema.fn.calls.add(f);
            return;
        }
        sema.useFunc(f, tok);
        if (sema.unevaluated > 0) return;
        if (f.isDeleted) return;
        if (!f.bodyAnalysed && f.syntax != null && !queued.contains(f)) {
            var from = sema.fn;
            var d = from == null ? 0 : instDepth.getOrDefault(from, 0);
            if (f.templateInfo != null || f.owner != null && f.owner.template != null) d++;
            if (d > 1024) {
                diags.error(tok, "recursive template instantiation exceeded maximum depth of 1024");
                return;
            }
            if (d > 0) instDepth.put(f, d);
            queued.add(f);
            pending.add(f);
        }
        if (f.isDefaulted && f.body == null && f.owner != null) cls.buildDefaulted(f);
        if (f.isDefaulted && f.body == null && f.owner == null) cls.buildDefaultedFriend(f);
    }

    void ensureReturnType(Ir.Func f, Token tok) {
        if (!containsAuto(f.ret())) return;
        if (f.isDefaulted && f.body == null) {
            if (f.owner != null) {
                cls.buildDefaulted(f);
            } else {
                cls.buildDefaultedFriend(f);
            }
            return;
        }
        if (!f.bodyAnalysed && f.syntax != null) analyzeFunc(f);
        if (containsAuto(f.ret()) && !f.bodyAnalysed) {
            diags.error(tok, "function '" + f.name + "' with deduced return type cannot be used before it is defined");
        }
    }

    private static final class Saved {
        final List<E> temps;
        final List<Ir.Var> flags;
        final int condDepth;
        final ArrayList<CleanupScope> cleanups;
        final @Nullable E thisOverride;
        final int unevaluated;
        final @Nullable E hint;

        Saved(Cxx c) {
            temps = c.temps;
            flags = c.tempFlags;
            condDepth = c.condDepth;
            cleanups = c.cleanups;
            thisOverride = c.thisOverride;
            unevaluated = c.sema.unevaluated;
            hint = c.sema.hintSource;
        }

        void restore(Cxx c) {
            c.temps = temps;
            c.tempFlags = flags;
            c.condDepth = condDepth;
            c.cleanups = cleanups;
            c.thisOverride = thisOverride;
            c.sema.unevaluated = unevaluated;
            c.sema.hintSource = hint;
        }
    }

    Object enterNested() {
        var s = new Saved(this);
        temps = new ArrayList<>();
        tempFlags = new ArrayList<>();
        condDepth = 0;
        cleanups = new ArrayList<>();
        thisOverride = null;
        sema.unevaluated = 0;
        sema.hintSource = null;
        return s;
    }

    void leaveNested(Object saved) {
        ((Saved) saved).restore(this);
    }

    void analyzeFunc(Ir.Func f) {
        if (f.bodyAnalysed) return;
        var fd = f.syntax;
        if (fd == null) return;
        f.bodyAnalysed = true;
        var scope = funcScope.getOrDefault(f, sema.global);
        var saved = enterNested();
        var oldScope = sema.scope;
        var oldTok = currentTok;
        sema.scope = scope;
        try {
            sema.analyzeBodyWith(f, fd.tok, () -> buildBody(f, fd));
        } finally {
            sema.scope = oldScope;
            currentTok = oldTok;
            leaveNested(saved);
        }
        finishNrvo(f);
        if (containsAuto(f.ret())) f.type = f.type.withReturn(CType.VOID);
    }

    private S buildBody(Ir.Func f, Ast.FuncDef fd) {
        var body = new S(SOp.BLOCK, fd.tok);
        var packs = funcPacks.get(f);
        if (packs != null) {
            for (var p : packs) {
                var name = (String) p[0];
                var from = (int) p[1];
                var count = (int) p[2];
                var vars = new ArrayList<Ir.Var>(f.params.subList(from, from + count));
                var types = new ArrayList<CType>();
                for (var v : vars) types.add(v.type);
                sema.scope.names.put(name, new ParamPack(vars, types));
            }
        }
        var cs = pushCleanup(CleanupScope.FUNC);
        try {
            if (f.isCtor && f.owner != null) cls.ctorPrologue(f, fd, body.body);
            if (f.isDtor && f.owner != null) cls.dtorPrologue(f, body.body);
            if (fd.body != null) {
                for (var st : fd.body.stmts) {
                    var s = sema.stmt(st);
                    if (s != null) body.body.add(s);
                }
            }
        } finally {
            popCleanup(cs, body);
        }
        return body;
    }

    void noteNrvo(Ir.Func f, Ir.@Nullable Var v) {
        var cur = nrvo.get(f);
        if (cur == NO_NRVO) return;
        if (v == null || cur != null && cur != v) {
            nrvo.put(f, NO_NRVO);
            return;
        }
        nrvo.put(f, v);
    }

    private void finishNrvo(Ir.Func f) {
        var cur = nrvo.remove(f);
        if (cur instanceof Ir.Var v && v.kind == Ir.Var.LOCAL && !v.type.vol && v.type.unqual().equals(f.ret().unqual())) {
            v.nrvo = true;
        }
    }

    static boolean hasInit(Ast.Declarator d) {
        return d.init != null || d.parenInit != null;
    }

    Ast.@Nullable Expr singleInit(Ast.Declarator d) {
        if (d.parenInit != null) return d.parenInit.isEmpty() ? null : d.parenInit.get(0);
        if (d.init instanceof Ast.InitList il) {
            if (il.items.size() == 1) return il.items.get(0).value;
            return null;
        }
        return d.init;
    }

    @Nullable S variable(Ast.DeclSpec spec, Sema.Storage st, CType type, Ast.Declarator d, @Nullable Object owner, @Nullable List<S> out) {
        var lastPart = last(Objects.requireNonNull(d.name));
        var name = lastPart.id;
        var tok = lastPart.tok;
        if (type.isVoid()) {
            diags.error(tok, "variable has incomplete type 'void'");
            return null;
        }
        if (owner instanceof Record r) {
            cls.staticMemberDef(r, name, type, d, tok);
            return null;
        }
        if (owner instanceof Namespace ns) {
            var o = ns.scope.names.get(name);
            if (!(o instanceof Ir.Var)) {
                diags.error(tok, "no member named '" + name + "' in " + describeScope(ns));
                return null;
            }
            inScope(ns.scope, () -> globalVar(name, type, tok, st, d, ns.scope));
            return null;
        }
        if (atNamespaceScope()) {
            globalVar(name, type, tok, st, d, namespaceScope());
            return null;
        }
        if (st.isExtern) {
            var g = sema.global.names.get(name);
            if (g instanceof Ir.Var gv) {
                sema.scope.names.put(name, gv);
                return null;
            }
            var v = new Ir.Var(name, type, tok, Ir.Var.GLOBAL);
            v.isExtern = true;
            sema.global.names.put(name, v);
            sema.globals.add(v);
            sema.scope.names.put(name, v);
            if (d.init != null) diags.error(tok, "declaration of block scope identifier with linkage cannot have an initializer");
            return null;
        }
        if (st.isStatic || st.threadLocal) return staticLocal(name, type, tok, st, d, out);
        return localVar(name, type, tok, d, out, null);
    }

    private @Nullable E deduceFromInit(CType[] type, Ast.Declarator d, Token tok) {
        var t = type[0];
        if (t.rec != null && t.rec.dependentId && t.rec.template instanceof Template tpl) {
            var r = tm.ctad(tpl, d, tok);
            type[0] = r == null ? CType.ERROR : CType.record(r).withQuals(t.cnst, t.vol);
            return null;
        }
        if (!containsAuto(t)) return null;
        if (!hasInit(d)) {
            diags.error(tok, "declaration of variable '" + tok.text + "' with deduced type " + typeStr(t) + " requires an initializer");
            type[0] = CType.ERROR;
            return null;
        }
        if (d.init instanceof Ast.InitList il && !d.braceInit && t.k == CType.K.AUTO) {
            var e = ex.initListFromBraces(il, null, tok);
            type[0] = e.type;
            return e;
        }
        var x = singleInit(d);
        if (x == null) {
            diags.error(tok, "initializer for variable '" + tok.text + "' with type " + typeStr(t) + " contains multiple expressions");
            type[0] = CType.ERROR;
            return null;
        }
        var e = sema.expr(x);
        type[0] = deduceAuto(t, e, tok);
        return e;
    }

    void globalVar(String name, CType declared, Token tok, Sema.Storage st, Ast.Declarator d, Scope target) {
        var types = new CType[]{ declared };
        var existing = target.names.get(name);
        Ir.Var v;
        if (existing instanceof Ir.Var old && old.isStatic()) {
            v = old;
            if (hasInit(d) && old.init != null) {
                diags.error(tok, "redefinition of '" + name + "'");
                return;
            }
            if (!containsAuto(declared) && !old.type.unqual().equals(declared.unqual())
                && !(old.type.isArray() && declared.isArray() && old.type.elem().equals(declared.elem()))) {
                diags.error(tok, "redefinition of '" + name + "' with a different type: " + typeStr(declared) + " vs " + typeStr(old.type));
                return;
            }
            if (old.type.isArray() && old.type.len < 0 && declared.len >= 0) old.type = declared;
        } else {
            if (existing != null && !(existing instanceof Record) && !(existing instanceof EnumInfo)) {
                diags.error(tok, "redefinition of '" + name + "' as different kind of symbol");
                return;
            }
            v = new Ir.Var(name, declared, tok, Ir.Var.GLOBAL);
            v.isExtern = st.isExtern;
            v.internal = st.isStatic;
            v.isThreadLocal = st.threadLocal;
            if (sema.isSystem(tok) && st.isExtern && !hasInit(d)) v.runtime = name;
            target.names.put(name, v);
            sema.globals.add(v);
        }
        var pre = deduceFromInit(types, d, tok);
        v.type = types[0];
        if (!hasInit(d) && !st.isExtern) uninitialisedConst(v.type, tok);
        if (hasInit(d) || !st.isExtern && needsConstruction(v.type)) {
            v.init = initPlan(v.type, d, true, tok, pre);
            sema.fixArrayLength(v);
            v.defined = true;
            v.isExtern = false;
            v.runtime = null;
        } else if (!st.isExtern) {
            v.isExtern = false;
        }
        v.isConst = v.type.cnst;
        recordConst(v);
        var et = baseElem(v.type);
        if (et.isRecord() && !v.isExtern) v.dtor = cls.dtorOf(Objects.requireNonNull(et.rec));
        if (v.dtor != null) use(v.dtor, tok);
    }

    static CType baseElem(CType t) {
        var x = t;
        while (x.isArray()) x = x.elem();
        return x;
    }

    static long elemCount(CType t) {
        long n = 1;
        var x = t;
        while (x.isArray()) {
            n *= Math.max(0, x.len);
            x = x.elem();
        }
        return n;
    }

    boolean needsConstruction(CType t) {
        var et = baseElem(t);
        return et.isRecord() && et.rec != null && !cls.trivialDefault(et.rec);
    }

    void recordConst(Ir.Var v) {
        if (v.init == null || v.init.expr == null || v.init.after != null) return;
        if (!v.type.cnst || !v.type.isScalar() || v.type.isRef()) return;
        var c = v.init.expr;
        if (c.op == Op.ICONST) {
            v.constValue = c.i;
        } else if (c.op == Op.FCONST) {
            v.constFloat = c.f;
        } else if (v.type.isInteger()) {
            var k = sema.constInt(c);
            if (k != null) v.constValue = k;
        }
    }

    @Nullable S localVar(String name, CType declared, Token tok, Ast.Declarator d, @Nullable List<S> out, @Nullable E preset) {
        var f = Objects.requireNonNull(sema.fn);
        var existing = sema.scope.names.get(name);
        if (existing != null && !(existing instanceof Overload) && !(existing instanceof Record) && !(existing instanceof EnumInfo)) {
            diags.error(tok, "redefinition of '" + name + "'");
            return null;
        }
        if (sema.scope.parent != null && sema.scope.parent.kind == Scope.FUNC && sema.scope.kind == Scope.BLOCK
            && sema.scope.parent.names.get(name) instanceof Ir.Var pv && pv.kind == Ir.Var.PARAM) {
            diags.error(tok, "redefinition of '" + name + "'");
            return null;
        }
        var types = new CType[]{ declared };
        var pre = preset != null ? preset : deduceFromInit(types, d, tok);
        var type = types[0];
        if (preset != null && containsAuto(type)) type = deduceAuto(type, preset, tok);
        if (!type.isComplete() && !(type.isArray() && type.len < 0 && hasInit(d)) && !(type.isArray() && type.len == -2)
            && !type.isError() && !type.isRef()) {
            diags.error(tok, "variable has incomplete type " + typeStr(type));
            return null;
        }
        var et = baseElem(type);
        if (et.isRecord() && et.rec != null && et.rec.isAbstract) {
            diags.error(tok, "variable type " + typeStr(et) + " is an abstract class");
            return null;
        }
        var v = new Ir.Var(name, type, tok, Ir.Var.LOCAL);
        v.owner = f;
        f.locals.add(v);
        sema.scope.names.put(name, v);
        var s = new S(SOp.DECL, tok);
        s.var = v;
        if (!hasInit(d) && preset == null) uninitialisedConst(type, tok);
        if (hasInit(d) || preset != null || needsConstruction(type) || type.isRef()) {
            if (type.isRef() && !hasInit(d) && preset == null) {
                diags.error(tok, "declaration of reference variable '" + name + "' requires an initializer");
            } else {
                var plan = initPlan(type, d, false, tok, pre);
                if (!plan.isEmpty() || plan.after != null) v.init = plan;
                sema.fixArrayLength(v);
            }
        }
        v.isConst = v.type.cnst;
        recordConst(v);
        if (type.isArray() && type.len == -2) f.hasVla = true;
        var target = out != null ? out : new ArrayList<S>();
        target.add(s);
        registerLocalDtor(v, target, tok);
        return s;
    }

    void registerLocalDtor(Ir.Var v, List<S> out, Token tok) {
        var et = baseElem(v.type);
        if (!et.isRecord() || et.rec == null) return;
        var d = cls.dtorOf(et.rec);
        if (d == null) return;
        use(d, tok);
        var count = v.type.isArray() ? elemCount(v.type) : 0;
        var call = ex.dtorCall(d, objectAddress(v, tok), count, tok);
        call.s2 = v;
        addCleanup(call);
        out.add(exprStmt(lua("@cspush", CType.VOID, tok, funcRef(d, tok), objectAddress(v, tok), sema.iconst(count, CType.LONG, tok))));
    }

    E funcRef(Ir.Func f, Token tok) {
        var e = mk(Op.FUNC, f.type, tok);
        e.ref = f;
        return e;
    }

    E objectAddress(Ir.Var v, Token tok) {
        var ref = mk(Op.VAR, v.type, tok);
        ref.ref = v;
        ref.lvalue = true;
        sema.markAddressTaken(v);
        var t = v.type;
        E e = ref;
        while (t.isArray()) {
            var a = mk(Op.ADDR, CType.ptr(t.elem()), tok);
            a.a = e;
            a.implicit = true;
            t = t.elem();
            if (t.isArray()) {
                var dd = mk(Op.DEREF, t, tok);
                dd.a = a;
                dd.lvalue = true;
                e = dd;
            } else {
                return a;
            }
        }
        return addressOf(ref, tok);
    }

    private @Nullable S staticLocal(String name, CType declared, Token tok, Sema.Storage st, Ast.Declarator d, @Nullable List<S> out) {
        var f = Objects.requireNonNull(sema.fn);
        if (sema.scope.names.get(name) instanceof Ir.Var) {
            diags.error(tok, "redefinition of '" + name + "'");
            return null;
        }
        var types = new CType[]{ declared };
        var v = new Ir.Var(name, declared, tok, Ir.Var.STATIC_LOCAL);
        v.owner = f;
        v.isThreadLocal = st.threadLocal;
        v.defined = true;
        sema.scope.names.put(name, v);
        sema.globals.add(v);
        var pre = deduceFromInit(types, d, tok);
        v.type = types[0];
        if (!hasInit(d) && !needsConstruction(v.type)) {
            v.isConst = v.type.cnst;
            return null;
        }
        var saved = temps;
        temps = new ArrayList<>();
        Ir.Init plan;
        try {
            plan = initPlan(v.type, d, true, tok, pre);
        } finally {
            temps = saved;
        }
        sema.fixArrayLength(v);
        if (isConstantPlan(plan) && !needsConstruction(v.type)) {
            v.init = plan;
            v.isConst = v.type.cnst;
            recordConst(v);
            return null;
        }
        var guard = new Ir.Var("(guard " + name + ")", CType.BOOL, tok, Ir.Var.STATIC_LOCAL);
        guard.owner = f;
        guard.defined = true;
        sema.globals.add(guard);
        var ifs = new S(SOp.IF, tok);
        var notG = mk(Op.NOT, CType.BOOL, tok);
        notG.a = sema.rv(varRef(guard, tok));
        ifs.e = notG;
        var blk = new S(SOp.BLOCK, tok);
        var set = mk(Op.ASSIGN, CType.BOOL, tok);
        set.a = varRef(guard, tok);
        set.b = sema.iconst(1, CType.BOOL, tok);
        blk.body.add(exprStmt(set));
        blk.body.add(exprStmt(initAt(objectAddressForInit(v, tok), plan, v.type, tok)));
        var et = baseElem(v.type);
        if (et.isRecord() && et.rec != null) {
            var dt = cls.dtorOf(et.rec);
            if (dt != null) {
                use(dt, tok);
                var count = v.type.isArray() ? elemCount(v.type) : 0;
                blk.body.add(exprStmt(lua("@atexit", CType.VOID, tok, funcRef(dt, tok), objectAddress(v, tok), sema.iconst(count, CType.LONG, tok))));
            }
        }
        ifs.s1 = blk;
        v.isConst = v.type.cnst;
        if (out != null) out.add(ifs);
        return ifs;
    }

    private E objectAddressForInit(Ir.Var v, Token tok) {
        var ref = mk(Op.VAR, v.type, tok);
        ref.ref = v;
        ref.lvalue = true;
        sema.markAddressTaken(v);
        var a = mk(Op.ADDR, CType.ptr(v.type), tok);
        a.a = ref;
        return a;
    }

    static E initAt(E addr, Ir.Init plan, CType t, Token tok) {
        var e = mk(Op.INITAT, CType.VOID, tok);
        e.a = addr;
        e.ref = plan;
        e.t2 = t;
        return e;
    }

    static boolean isConstant(E e) {
        if (e.op == Op.ICONST || e.op == Op.FCONST || e.op == Op.STR) return true;
        if (e.op == Op.CAST && e.a != null && !e.type.isRecord()) return isConstant(e.a);
        return Sema.addressConstant(e) != null;
    }

    static boolean isConstantPlan(Ir.Init plan) {
        if (plan.ctor != null || plan.after != null) return false;
        if (plan.expr != null && (plan.expr.type.isRecord() || !isConstant(plan.expr))) return false;
        for (var el : plan.elems) {
            if (el.value != null && (el.value.type.isRecord() || !isConstant(el.value))) return false;
        }
        return true;
    }

    private List<E> arrayCopy(Ir.Var dst, E src, CType t, Token tok) {
        var out = new ArrayList<E>();
        var et = baseElem(t);
        var dstRef = varRef(dst, tok);
        if (!et.isRecord() || et.rec == null || et.rec.trivialCopy) {
            out.add(lua("@memcpy", CType.VOID, tok, addressOf(dstRef, tok), addressOf(src, tok), sema.iconst(t.size(), CType.LONG, tok)));
            return out;
        }
        var n = t.size() / Math.max(1, et.size());
        var dp = sema.castTo(addressOf(dstRef, tok), CType.ptr(et));
        var sp = sema.castTo(addressOf(src, tok), CType.ptr(et));
        for (long i = 0; i < n; i++) {
            var from = sema.deref(sema.binaryOp("+", sp, sema.iconst(i, CType.LONG, tok), tok), tok);
            var to = sema.binaryOp("+", dp, sema.iconst(i, CType.LONG, tok), tok);
            var plan = new Ir.Init();
            setPlan(plan, ex.copyInit(et.unqual(), from, tok));
            out.add(fullExpr(initAt(to, plan, et, tok)));
        }
        return out;
    }

    private void structuredBinding(Ast.DeclSpec spec, Sema.Storage st, CType base, Ast.Declarator d, @Nullable List<S> out) {
        var bindings = Objects.requireNonNull(d.bindings);
        var tok = bindings.isEmpty() ? d.tok : bindings.get(0);
        var x = singleInit(d);
        if (x == null) {
            diags.error(d.tok, "decomposition declaration '[" + String.join(", ", names(bindings)) + "]' requires an initializer");
            return;
        }
        var declared = sema.applyDeclarator(base, d, atNamespaceScope());
        var init = sema.expr(x);
        var copyArray = init.type.isArray() && !declared.isRef() && init.type.len >= 0;
        var t = copyArray ? init.type.unqual() : deduceAuto(declared, init, tok);
        if (t.isError()) return;
        var hiddenName = "__binding" + ++hiddenIds;
        Ir.Var hidden;
        if (copyArray && !atNamespaceScope()) {
            var f = Objects.requireNonNull(sema.fn);
            var v = new Ir.Var(hiddenName, t, tok, Ir.Var.LOCAL);
            v.owner = f;
            f.locals.add(v);
            v.init = new Ir.Init();
            v.init.after = arrayCopy(v, init, t, tok);
            var s = new S(SOp.DECL, tok);
            s.var = v;
            var target = out != null ? out : new ArrayList<S>();
            target.add(s);
            registerLocalDtor(v, target, tok);
            hidden = v;
        } else if (atNamespaceScope()) {
            var g = new Ir.Var(hiddenName, t, tok, Ir.Var.GLOBAL);
            g.defined = true;
            g.internal = true;
            sema.globals.add(g);
            g.init = initPlan(t, d, true, tok, init);
            hidden = g;
        } else {
            var target = out != null ? out : new ArrayList<S>();
            var s = localVar(hiddenName, t, tok, d, target, init);
            if (s == null || s.var == null) return;
            hidden = s.var;
        }
        var obj = varRef(hidden, tok);
        var ot = obj.type;
        var n = bindings.size();
        if (ot.isArray()) {
            if (ot.len != n) {
                diags.error(tok, "type " + typeStr(ot) + " decomposes into " + ot.len + " element" + (ot.len == 1 ? "" : "s") + ", but " + (n == 1 ? "only one name was" : n + " names were") + " provided");
                return;
            }
            for (var i = 0; i < n; i++) {
                var idx = sema.binaryOp("+", sema.rv(obj), sema.iconst(i, CType.LONG, tok), tok);
                bindAlias(bindings.get(i), sema.deref(idx, tok));
            }
            return;
        }
        if (!ot.isRecord() || ot.rec == null) {
            diags.error(tok, "cannot decompose non-class, non-array type " + typeStr(ot));
            return;
        }
        var r = ot.rec;
        var size = tm.tupleSize(r, tok);
        if (size != null) {
            if (size != n) {
                diags.error(tok, "type " + typeStr(ot.unqual()) + " decomposes into " + size + " element" + (size == 1 ? "" : "s") + ", but " + (n == 1 ? "only one name was" : n + " names were") + " provided");
                return;
            }
            for (var i = 0; i < n; i++) {
                var bt = bindings.get(i);
                var get = ex.tupleGet(obj, i, bt);
                if (get.lvalue) {
                    bindAlias(bt, get);
                } else {
                    if (atNamespaceScope()) {
                        bindAlias(bt, get);
                    } else {
                        var target = out != null ? out : new ArrayList<S>();
                        var s = localVar("__elem" + ++hiddenIds, get.type, bt, d, target, get);
                        if (s != null && s.var != null) bindAlias(bt, varRef(s.var, bt));
                    }
                }
            }
            return;
        }
        var fields = cls.bindableFields(r);
        if (fields.size() != n) {
            diags.error(tok, "type " + typeStr(ot.unqual()) + " decomposes into " + fields.size() + " element" + (fields.size() == 1 ? "" : "s") + ", but " + (n == 1 ? "only one name was" : n + " names were") + " provided");
            return;
        }
        for (var i = 0; i < n; i++) {
            var path = basePath(r, fields.get(i).owner);
            var o = path == null ? obj : ex.toBase(obj, path);
            var m = sema.fieldAccess(o, fields.get(i), bindings.get(i));
            if (m.type.isRef()) m = deref(m);
            bindAlias(bindings.get(i), m);
        }
    }

    private static List<String> names(List<Token> toks) {
        var out = new ArrayList<String>();
        for (var t : toks) out.add(t.text);
        return out;
    }

    private void bindAlias(Token name, E e) {
        if (sema.scope.names.get(name.text) instanceof Ir.Var) {
            diags.error(name, "redefinition of '" + name.text + "'");
            return;
        }
        var v = new Ir.Var(name.text, e.type, name, Ir.Var.LOCAL);
        v.owner = sema.fn;
        v.bindingExpr = e;
        sema.scope.names.put(name.text, v);
    }

    private void uninitialisedConst(CType t, Token tok) {
        if (t.cnst && (t.isArith() || t.isPointer() || t.k == CType.K.ENUM)) {
            diags.error(tok, "default initialization of an object of const type " + typeStr(t));
        }
    }

    Ir.Init initPlan(CType t, Ast.Declarator d, boolean isStatic, Token tok, @Nullable E pre) {
        var plan = new Ir.Init();
        var init = d.init;
        var paren = d.parenInit;
        if (t.isError()) {
            if (pre == null) {
                if (init != null && !(init instanceof Ast.InitList)) sema.expr(init);
                if (paren != null) {
                    for (var a : paren) sema.expr(a);
                }
            }
            temps.clear();
            return plan;
        }
        if (t.isRef()) {
            E e = pre;
            if (e == null) {
                var x = singleInit(d);
                if (x == null) {
                    if (init instanceof Ast.InitList il && il.items.isEmpty() || paren != null && paren.isEmpty()) {
                        diags.error(tok, "reference to type " + typeStr(t.elem()) + " requires an initializer");
                    } else {
                        diags.error(tok, "excess elements in scalar initializer");
                    }
                    return plan;
                }
                if (x instanceof Ast.InitList il) {
                    e = ex.listInit(t.elem().unqual(), il, false, tok);
                } else {
                    e = sema.expr(x);
                }
            }
            plan.expr = conv.bindRef(e, t, tok, true);
            endFull(plan);
            return plan;
        }
        if (t.isRecord()) {
            var r = Objects.requireNonNull(t.rec);
            if (!r.complete && r.template != null) tm.complete(r);
            if (!r.complete) {
                diags.error(tok, "variable has incomplete type " + typeStr(t));
                return plan;
            }
            E ctor;
            if (pre != null) {
                ctor = ex.copyInit(t, pre, tok);
            } else if (paren != null) {
                var args = ex.args(paren);
                ctor = ex.construct(t, args, tok, true, paren.isEmpty() ? tok : paren.get(0).tok);
            } else if (init instanceof Ast.InitList il) {
                ctor = ex.listInit(t, il, d.braceInit, tok);
            } else if (init != null) {
                ctor = ex.copyInit(t, sema.expr(init), tok);
            } else {
                ctor = ex.defaultInit(t, tok);
            }
            if (ctor != null) setPlan(plan, ctor);
            endFull(plan);
            return plan;
        }
        if (t.isArray()) {
            if (init == null && paren == null) {
                var et = baseElem(t);
                if (et.isRecord() && et.rec != null && !cls.trivialDefault(et.rec)) {
                    var c = ex.defaultInit(et, tok);
                    if (c != null) {
                        c.i = elemCount(t);
                        plan.ctor = c;
                    }
                }
                return plan;
            }
            if (paren != null && !paren.isEmpty()) {
                diags.error(tok, "array initializer must be an initializer list");
                return plan;
            }
            if (paren != null) init = new Ast.InitList(tok);
            Ir.Init p;
            inCInit++;
            try {
                p = sema.initializer(t, Objects.requireNonNull(init), isStatic, tok);
            } finally {
                inCInit--;
            }
            cls.completeAggregate(p, t, 0, tok);
            endFull(p);
            return p;
        }
        if (t.isRecord()) return plan;
        E e;
        Token etok = tok;
        if (pre != null) {
            e = pre;
        } else if (paren != null) {
            if (paren.isEmpty()) {
                e = sema.iconst(0, CType.INT, tok);
            } else {
                var pargs = ex.args(paren);
                if (pargs.size() > 1) {
                    diags.error(paren.get(Math.min(1, paren.size() - 1)).tok, "excess elements in scalar initializer");
                }
                e = pargs.isEmpty() ? sema.iconst(0, CType.INT, tok) : pargs.get(0);
                etok = paren.get(0).tok;
            }
        } else if (init instanceof Ast.InitList il) {
            if (il.items.isEmpty()) {
                e = sema.iconst(0, CType.INT, il.tok);
            } else {
                if (il.items.size() > 1) {
                    diags.error(tok, "excess elements in scalar initializer");
                }
                var first = il.items.get(0).value;
                if (first instanceof Ast.InitList inner) {
                    var d2 = new Ast.Declarator(d.tok);
                    d2.init = inner;
                    return initPlan(t, d2, isStatic, tok, null);
                }
                e = sema.expr(first);
                etok = first.tok;
                checkNarrowing(e, t, first);
            }
        } else if (init != null) {
            e = sema.expr(init);
        } else {
            return plan;
        }
        sema.hintSource = e;
        try {
            plan.expr = conv.convert(sema.rv(e), t, "initializing", etok);
        } finally {
            sema.hintSource = null;
        }
        endFull(plan);
        return plan;
    }

    int inCInit;

    private void checkNarrowing(E e, CType t, Ast.Expr x) {
        var from = e.type;
        if (!from.isArith() || !t.isArith() || from.isError()) return;
        if (from.isFloat() && t.isInteger()) {
            if (e.op == Op.FCONST || e.isConst()) {
                diags.error(x.tok, "type " + typeStr(from) + " cannot be narrowed to " + typeStr(t) + " in initializer list");
            } else {
                diags.error(x.tok, "type " + typeStr(from) + " cannot be narrowed to " + typeStr(t) + " in initializer list");
            }
            return;
        }
        if (from.isInteger() && t.isInteger() && e.op != Op.ICONST && from.k != CType.K.BOOL) {
            var fb = from.arith().bits();
            var tb = t.arith().bits();
            if (t.k == CType.K.BOOL || fb > tb || fb == tb && from.isSigned() != t.isSigned()) {
                diags.error(x.tok, "non-constant-expression cannot be narrowed from type " + typeStr(from) + " to " + typeStr(t) + " in initializer list");
            }
        } else if (from.isInteger() && t.isInteger() && e.op == Op.ICONST && t.k != CType.K.BOOL) {
            var v = e.i;
            if (v != Fold.normalize(v, t.arith()) || t.isUnsigned() && v < 0 && !from.isUnsigned()) {
                diags.error(x.tok, "constant expression evaluates to " + Fold.text(v, from.arith()) + " which cannot be narrowed to type " + typeStr(t));
            }
        } else if (from.isFloat() && t.isFloat() && from.arith().bits() > t.arith().bits() && e.op != Op.FCONST) {
            diags.error(x.tok, "non-constant-expression cannot be narrowed from type " + typeStr(from) + " to " + typeStr(t) + " in initializer list");
        }
    }

    static void setPlan(Ir.Init plan, E ctor) {
        if (ctor.op == Op.CTOR && ctor.s2 == null) {
            plan.ctor = ctor;
        } else {
            plan.expr = ctor;
        }
    }

    void endFull(Ir.Init plan) {
        if (temps.isEmpty() && tempFlags.isEmpty()) return;
        if (plan.ctor != null) {
            plan.ctor = fullExpr(plan.ctor);
        } else if (plan.expr != null) {
            plan.expr = fullExpr(plan.expr);
        } else {
            var after = new ArrayList<E>();
            for (var i = temps.size() - 1; i >= 0; i--) after.add(temps.get(i));
            plan.after = after;
            temps = new ArrayList<>();
            tempFlags = new ArrayList<>();
        }
    }

    E fullExpr(E e) {
        if (temps.isEmpty() && tempFlags.isEmpty()) return e;
        var c = mk(Op.CLEANUP, e.type, e.tok);
        c.a = e;
        c.lvalue = e.lvalue;
        c.xvalue = e.xvalue;
        var list = new ArrayList<E>();
        for (var i = temps.size() - 1; i >= 0; i--) list.add(temps.get(i));
        c.args = list.toArray(new E[0]);
        c.s2 = new ArrayList<>(tempFlags);
        temps = new ArrayList<>();
        tempFlags = new ArrayList<>();
        return c;
    }

    Ir.@Nullable Var addTemp(E dtorCall, Token tok) {
        if (condDepth > 0 && sema.fn != null) {
            var flag = newTemp(CType.BOOL, tok);
            flag.addrTaken = false;
            var fe = mk(Op.VAR, CType.BOOL, tok);
            fe.ref = flag;
            dtorCall.c = fe;
            tempFlags.add(flag);
            temps.add(dtorCall);
            return flag;
        }
        temps.add(dtorCall);
        return null;
    }

    CleanupScope pushCleanup(int kind) {
        var cs = new CleanupScope(kind);
        cleanups.add(cs);
        return cs;
    }

    void popCleanup(CleanupScope cs, @Nullable S target) {
        var i = cleanups.lastIndexOf(cs);
        if (i >= 0) {
            while (cleanups.size() > i) cleanups.remove(cleanups.size() - 1);
        }
        if (target == null || cs.items.isEmpty()) return;
        var list = new ArrayList<S>();
        for (var j = cs.items.size() - 1; j >= 0; j--) list.add(exprStmt(cs.items.get(j)));
        target.cleanups = list;
    }

    void addCleanup(E dtorCall) {
        if (cleanups.isEmpty()) {
            return;
        }
        cleanups.get(cleanups.size() - 1).items.add(dtorCall);
    }

    @Nullable List<S> cleanupsUntil(int stop) {
        var out = new ArrayList<S>();
        for (var i = cleanups.size() - 1; i >= 0; i--) {
            var cs = cleanups.get(i);
            if (stop == CleanupScope.LOOP && cs.kind == CleanupScope.LOOP) break;
            if (stop == CleanupScope.SWITCH && (cs.kind == CleanupScope.LOOP || cs.kind == CleanupScope.SWITCH)) break;
            for (var j = cs.items.size() - 1; j >= 0; j--) out.add(exprStmt(cs.items.get(j)));
            if (cs.kind == CleanupScope.FUNC) break;
        }
        return out.isEmpty() ? null : out;
    }

    @Nullable S stmt(Ast.Stmt st) {
        currentTok = st.tok;
        if (st instanceof Ast.Compound c) return block(c);
        if (st instanceof Ast.If is) return ifStmt(is);
        if (st instanceof Ast.While ws) return whileStmt(ws);
        if (st instanceof Ast.DoWhile dw) return doStmt(dw);
        if (st instanceof Ast.For fs) return forStmt(fs);
        if (st instanceof Ast.RangeFor rf) return rangeFor(rf);
        if (st instanceof Ast.Switch sw) return switchStmt(sw);
        if (st instanceof Ast.Break b) return breakStmt(b);
        if (st instanceof Ast.Continue c) return continueStmt(c);
        if (st instanceof Ast.Return r) return returnStmt(r);
        if (st instanceof Ast.Try t) return tryStmt(t);
        return null;
    }

    S block(Ast.Compound c) {
        var s = new S(SOp.BLOCK, c.tok);
        var old = sema.scope;
        sema.scope = new Scope(old, Scope.BLOCK);
        var cs = pushCleanup(CleanupScope.BLOCK);
        try {
            for (var x : c.stmts) {
                var r = sema.stmt(x);
                if (r != null) s.body.add(r);
            }
        } finally {
            popCleanup(cs, s);
            sema.scope = old;
        }
        return s;
    }

    S sub(Ast.Stmt st) {
        if (st instanceof Ast.Compound c) return block(c);
        var old = sema.scope;
        sema.scope = new Scope(old, Scope.BLOCK);
        var cs = pushCleanup(CleanupScope.BLOCK);
        var wrap = new S(SOp.BLOCK, st.tok);
        try {
            var s = sema.stmt(st);
            if (s != null) wrap.body.add(s);
        } finally {
            popCleanup(cs, wrap);
            sema.scope = old;
        }
        if (wrap.cleanups == null) {
            if (wrap.body.isEmpty()) return new S(SOp.NOP, st.tok);
            if (wrap.body.size() == 1) return wrap.body.get(0);
        }
        return wrap;
    }

    private S loopBody(Ast.Stmt body) {
        var marker = pushCleanup(CleanupScope.LOOP);
        sema.loops++;
        try {
            return sub(body);
        } finally {
            sema.loops--;
            popCleanup(marker, null);
        }
    }

    private E condDecl(Ast.SimpleDecl sd, List<S> out, Token tok) {
        var before = out.size();
        simpleDecl(sd, out);
        Ir.Var v = null;
        for (var i = before; i < out.size(); i++) {
            var s = out.get(i);
            if (s.op == SOp.DECL && s.var != null) v = s.var;
        }
        if (v == null) return sema.iconst(0, CType.BOOL, tok);
        return fullExpr(sema.toCondition(sema.rv(varRef(v, tok)), tok));
    }

    private S ifStmt(Ast.If is) {
        var old = sema.scope;
        sema.scope = new Scope(old, Scope.BLOCK);
        var cs = pushCleanup(CleanupScope.BLOCK);
        var outer = new S(SOp.BLOCK, is.tok);
        try {
            if (is.init != null) {
                var i = sema.stmt(is.init);
                if (i != null) outer.body.add(i);
            }
            if (is.isConstexpr) {
                var c = constCondition(Objects.requireNonNull(is.cond), is.tok);
                S branch = null;
                if (c) {
                    branch = sub(is.then);
                } else if (is.otherwise != null) {
                    branch = sub(is.otherwise);
                }
                if (branch != null) outer.body.add(branch);
            } else {
                var s = new S(SOp.IF, is.tok);
                if (is.condDecl != null) {
                    s.e = condDecl(is.condDecl, outer.body, is.tok);
                } else {
                    s.e = sema.condition(Objects.requireNonNull(is.cond), is.tok);
                }
                if (is.negated) {
                    var n = mk(Op.NOT, CType.BOOL, is.tok);
                    n.a = s.e;
                    s.e = n;
                }
                s.s1 = sub(is.then);
                if (is.otherwise != null) s.s2 = sub(is.otherwise);
                outer.body.add(s);
            }
        } finally {
            popCleanup(cs, outer);
            sema.scope = old;
        }
        if (outer.cleanups == null) {
            if (outer.body.isEmpty()) return new S(SOp.NOP, is.tok);
            if (outer.body.size() == 1) return outer.body.get(0);
        }
        return outer;
    }

    boolean constCondition(Ast.Expr cond, Token tok) {
        var e = sema.toCondition(sema.rv(sema.expr(cond)), tok);
        temps.clear();
        var v = constEvalBool(e);
        if (v == null) {
            diags.error(cond.tok, "constexpr if condition is not a constant expression");
            return false;
        }
        return v;
    }

    @Nullable Boolean constEvalBool(E e) {
        var v = sema.constInt(e);
        if (v != null) return v != 0;
        if (e.op == Op.FCONST) return e.f != 0;
        return null;
    }

    private S whileStmt(Ast.While ws) {
        var old = sema.scope;
        sema.scope = new Scope(old, Scope.BLOCK);
        try {
            var s = new S(SOp.WHILE, ws.tok);
            if (ws.condDecl != null) {
                s.e = sema.iconst(1, CType.BOOL, ws.tok);
                var marker = pushCleanup(CleanupScope.LOOP);
                sema.loops++;
                var inner = new S(SOp.BLOCK, ws.tok);
                var cs = pushCleanup(CleanupScope.BLOCK);
                try {
                    var c = condDecl(ws.condDecl, inner.body, ws.tok);
                    var brk = new S(SOp.IF, ws.tok);
                    var n = mk(Op.NOT, CType.BOOL, ws.tok);
                    n.a = c;
                    brk.e = n;
                    var b = new S(SOp.BREAK, ws.tok);
                    b.cleanups = cleanupsUntil(CleanupScope.LOOP);
                    brk.s1 = b;
                    inner.body.add(brk);
                    inner.body.add(sub(ws.body));
                } finally {
                    popCleanup(cs, inner);
                    sema.loops--;
                    popCleanup(marker, null);
                }
                s.s1 = inner;
                return s;
            }
            s.e = sema.condition(Objects.requireNonNull(ws.cond), ws.tok);
            s.s1 = loopBody(ws.body);
            return s;
        } finally {
            sema.scope = old;
        }
    }

    private S doStmt(Ast.DoWhile dw) {
        var s = new S(SOp.DO, dw.tok);
        s.s1 = loopBody(dw.body);
        s.e = sema.condition(dw.cond, dw.tok);
        return s;
    }

    private S forStmt(Ast.For fs) {
        var old = sema.scope;
        sema.scope = new Scope(old, Scope.BLOCK);
        var cs = pushCleanup(CleanupScope.BLOCK);
        var outer = new S(SOp.BLOCK, fs.tok);
        S s = new S(SOp.FOR, fs.tok);
        try {
            if (fs.init != null) s.s1 = sema.stmt(fs.init);
            if (fs.condDecl != null) {
                var pre = new ArrayList<S>();
                s.e = condDecl(fs.condDecl, pre, fs.tok);
                if (!pre.isEmpty()) {
                    diags.error(fs.tok, "declarations in for conditions are not supported");
                }
            } else if (fs.cond != null) {
                s.e = sema.condition(fs.cond, fs.tok);
            }
            if (fs.step != null) s.e2 = fullExpr(sema.expr(fs.step));
            s.s2 = loopBody(fs.body);
            outer.body.add(s);
        } finally {
            popCleanup(cs, outer);
            sema.scope = old;
        }
        return outer.cleanups == null ? s : outer;
    }

    private S switchStmt(Ast.Switch sw) {
        var old = sema.scope;
        sema.scope = new Scope(old, Scope.BLOCK);
        var cs = pushCleanup(CleanupScope.BLOCK);
        var outer = new S(SOp.BLOCK, sw.tok);
        try {
            if (sw.init != null) {
                var i = sema.stmt(sw.init);
                if (i != null) outer.body.add(i);
            }
            var s = new S(SOp.SWITCH, sw.tok);
            E cond;
            if (sw.condDecl != null) {
                var before = outer.body.size();
                simpleDecl(sw.condDecl, outer.body);
                Ir.Var v = null;
                for (var i = before; i < outer.body.size(); i++) {
                    if (outer.body.get(i).var != null) v = outer.body.get(i).var;
                }
                cond = v == null ? sema.iconst(0, CType.INT, sw.tok) : sema.rv(varRef(v, sw.tok));
            } else {
                cond = sema.rv(sema.expr(Objects.requireNonNull(sw.cond)));
            }
            if (cond.type.isRecord()) cond = conv.toIntegral(cond, sw.tok);
            if (!cond.type.isInteger() && !cond.type.isError()) {
                diags.error(sw.cond != null ? sw.cond.tok : sw.tok, "statement requires expression of integer type (" + typeStr(cond.type) + " invalid)");
                cond = sema.iconst(0, CType.INT, sw.tok);
            }
            if (cond.type.k != CType.K.ENUM || cond.type.en == null || !cond.type.en.scoped) cond = sema.promote(cond);
            s.e = fullExpr(cond);
            var ctx = new Sema.SwitchCtx(cond.type);
            sema.switches.add(ctx);
            var marker = pushCleanup(CleanupScope.SWITCH);
            checkCaseCrossesInit(sw.body);
            try {
                s.s1 = sub(sw.body);
            } finally {
                sema.switches.remove(sema.switches.size() - 1);
                popCleanup(marker, null);
            }
            s.cases = ctx.cases;
            outer.body.add(s);
        } finally {
            popCleanup(cs, outer);
            sema.scope = old;
        }
        if (outer.cleanups == null && outer.body.size() == 1) return outer.body.get(0);
        return outer;
    }

    private void checkCaseCrossesInit(Ast.Stmt body) {
        if (!(body instanceof Ast.Compound c)) return;
        var initSeen = false;
        for (var st : c.stmts) {
            var x = st;
            while (true) {
                if (x instanceof Ast.Case cs) {
                    if (initSeen) {
                        diags.error(cs.tok, "cannot jump from switch statement to this case label");
                        return;
                    }
                    x = cs.body;
                } else if (x instanceof Ast.Default df) {
                    if (initSeen) {
                        diags.error(df.tok, "cannot jump from switch statement to this case label");
                        return;
                    }
                    x = df.body;
                } else if (x instanceof Ast.Label l) {
                    x = l.body;
                } else {
                    break;
                }
            }
            if (x instanceof Ast.DeclStmt ds && ds.decl instanceof Ast.SimpleDecl sd && !sd.spec.isStatic && !sd.spec.isExtern
                && !sd.spec.typedef && !sd.spec.threadLocal) {
                for (var d : sd.decls) {
                    if (hasInit(d) && d.funcPart() == null) initSeen = true;
                }
            }
        }
    }

    private @Nullable S breakStmt(Ast.Break b) {
        if (sema.loops == 0 && sema.switches.isEmpty()) {
            diags.error(b.tok, "'break' statement not in loop or switch statement");
            return null;
        }
        var s = new S(SOp.BREAK, b.tok);
        s.cleanups = cleanupsUntil(CleanupScope.SWITCH);
        return s;
    }

    private @Nullable S continueStmt(Ast.Continue c) {
        if (sema.loops == 0) {
            diags.error(c.tok, "'continue' statement not in loop statement");
            return null;
        }
        var s = new S(SOp.CONTINUE, c.tok);
        s.cleanups = cleanupsUntil(CleanupScope.LOOP);
        return s;
    }

    private S returnStmt(Ast.Return r) {
        var f = Objects.requireNonNull(sema.fn);
        var s = new S(SOp.RETURN, r.tok);
        if (r.e == null) {
            var ret = f.ret();
            if (containsAuto(ret)) {
                f.type = f.type.withReturn(CType.VOID);
            } else if (!ret.isVoid() && !ret.isError() && !f.isCtor && !f.isDtor) {
                diags.error(r.tok, "non-void " + (f.isLambdaCall ? "lambda" : "function '" + f.name + "'") + " should return a value");
            }
        } else {
            s.e = returnValue(f, r.e, r.tok);
        }
        s.cleanups = cleanupsUntil(CleanupScope.FUNC);
        return s;
    }

    E returnValue(Ir.Func f, Ast.Expr x, Token tok) {
        var ret = f.ret();
        E pre = null;
        if (containsAuto(ret)) {
            if (x instanceof Ast.InitList) {
                diags.error(x.tok, "cannot deduce return type from initializer list");
                return sema.error(tok);
            }
            pre = sema.expr(x);
            var deduced = ret == CType.DECLTYPE_AUTO ? (pre.type.isVoid() ? CType.VOID : decltype(x, pre)) : deduceAuto(ret, pre, x.tok);
            if (deduced.isRecord() || deduced.isVoid() || !deduced.isError()) f.type = f.type.withReturn(deduced);
            ret = f.ret();
        }
        if (ret.isVoid()) {
            var e = pre != null ? pre : sema.expr(x);
            if (!e.type.isVoid() && !e.type.isError()) {
                diags.error(tok, (f.isLambdaCall ? "void lambda" : "void function '" + f.name + "'") + " should not return a value");
            }
            return fullExpr(sema.rv(e));
        }
        if (ret.isRef()) {
            var e = pre != null ? pre : sema.expr(x);
            return fullExpr(conv.bindRef(e, ret, x.tok, false));
        }
        if (ret.isRecord()) {
            if (pre == null && x instanceof Ast.InitList il) return fullExpr(ex.listInit(ret.unqual(), il, false, x.tok));
            var e = pre != null ? pre : sema.expr(x);
            if (e.op == Op.VAR && e.ref instanceof Ir.Var v && v.kind == Ir.Var.LOCAL && v.owner == f && !v.type.isRef()
                && v.type.unqual().equals(ret.unqual())) {
                noteNrvo(f, v);
                var c = ex.copyInit(ret.unqual(), ex.asXvalue(e), x.tok);
                var w = mk(Op.SEQ, c.type, x.tok);
                w.a = c;
                w.ref = v;
                return fullExpr(w);
            }
            noteNrvo(f, null);
            if ((e.op == Op.VAR || e.op == Op.DEREF && e.a != null && e.a.op == Op.VAR) && implicitMoveCandidate(e, f)) {
                e = ex.asXvalue(e);
            }
            return fullExpr(ex.copyInit(ret.unqual(), e, x.tok));
        }
        var e = pre != null ? pre : sema.expr(x);
        sema.hintSource = e;
        try {
            return fullExpr(conv.convert(sema.rv(e), ret, "returning", x.tok));
        } finally {
            sema.hintSource = null;
        }
    }

    private static boolean implicitMoveCandidate(E e, Ir.Func f) {
        var v = e.op == Op.VAR ? e.ref : null;
        return v instanceof Ir.Var var && var.owner == f && !var.type.isRef() && (var.kind == Ir.Var.LOCAL || var.kind == Ir.Var.PARAM);
    }

    private S tryStmt(Ast.Try t) {
        usesTry = true;
        var s = new S(SOp.TRY, t.tok);
        s.s1 = block(t.body);
        for (var h : t.handlers) {
            var old = sema.scope;
            sema.scope = new Scope(old, Scope.BLOCK);
            var cs = pushCleanup(CleanupScope.BLOCK);
            var hb = new S(SOp.BLOCK, h.tok);
            CType match = null;
            Ir.Var var = null;
            try {
                addCleanup(lua("@endcatch", CType.VOID, h.tok));
                if (h.param != null) {
                    var ct = sema.typeName(new Ast.TypeName(h.param.spec, h.param.decl));
                    if (ct.isArray()) ct = CType.ptr(ct.elem());
                    match = ct.isRef() ? ct.elem().unqual() : ct.unqual();
                    if (match.isRecord() && match.rec != null && !match.rec.complete && match.rec.template != null) tm.complete(match.rec);
                    if (match.isRecord() && match.rec != null && !match.rec.complete) {
                        diags.error(h.param.decl.tok, "cannot catch incomplete type " + typeStr(match));
                    }
                    typeInfo(match);
                    var pn = h.param.decl.name;
                    if (pn != null) {
                        var exc = lua("@exc", ct.isRef() ? ct.elem() : ct, pn.tok);
                        exc.lvalue = true;
                        var v = new Ir.Var(pn.id(), ct, pn.tok, Ir.Var.LOCAL);
                        v.owner = sema.fn;
                        Objects.requireNonNull(sema.fn).locals.add(v);
                        sema.scope.names.put(pn.id(), v);
                        var plan = new Ir.Init();
                        if (ct.isRef()) {
                            plan.expr = exc;
                        } else if (ct.isRecord()) {
                            setPlan(plan, ex.copyInit(ct, exc, pn.tok));
                        } else {
                            plan.expr = sema.rv(exc);
                        }
                        endFull(plan);
                        v.init = plan;
                        var ds = new S(SOp.DECL, pn.tok);
                        ds.var = v;
                        hb.body.add(ds);
                        if (!ct.isRef()) registerLocalDtor(v, hb.body, pn.tok);
                        var = v;
                    }
                }
                hb.body.add(block(h.body));
            } finally {
                popCleanup(cs, hb);
                sema.scope = old;
            }
            s.handlers.add(new Ir.Handler(h.tok, match, var, hb));
        }
        return s;
    }

    private S rangeFor(Ast.RangeFor rf) {
        var old = sema.scope;
        sema.scope = new Scope(old, Scope.BLOCK);
        var cs = pushCleanup(CleanupScope.BLOCK);
        var outer = new S(SOp.BLOCK, rf.tok);
        var tok = rf.tok;
        try {
            if (rf.init != null) {
                var i = sema.stmt(rf.init);
                if (i != null) outer.body.add(i);
            }
            E range;
            if (rf.range instanceof Ast.InitList il) {
                range = ex.initListFromBraces(il, null, tok);
            } else {
                range = sema.expr(rf.range);
            }
            if (range.type.isError()) return outer;
            var rt = range.type;
            var rangeType = range.lvalue && !range.xvalue ? CType.ref(rt, false) : CType.ref(rt.unqual(), true);
            var rv = hiddenLocal("range", rangeType, tok);
            rv.init = new Ir.Init();
            rv.init.expr = conv.bindRef(range, rangeType, tok, true);
            endFull(rv.init);
            var rd = new S(SOp.DECL, tok);
            rd.var = rv;
            outer.body.add(rd);
            var rref = varRef(rv, tok);
            E begin;
            E end;
            if (rt.isArray()) {
                if (rt.len < 0) {
                    diags.error(rf.range.tok, "cannot use incomplete type " + typeStr(rt) + " as a range");
                    return outer;
                }
                begin = sema.rv(rref);
                end = sema.binaryOp("+", sema.rv(varRef(rv, tok)), sema.iconst(rt.len, CType.LONG, tok), tok);
            } else if (rt.isRecord() && rt.rec != null) {
                var b = ex.rangeCall(varRef(rv, tok), "begin", tok, rf.range);
                var e = ex.rangeCall(varRef(rv, tok), "end", tok, rf.range);
                if (b == null || e == null) return outer;
                begin = b;
                end = e;
            } else {
                diags.error(rf.range.tok, "invalid range expression of type " + typeStr(rt) + "; no viable 'begin' function available");
                return outer;
            }
            var bt = begin.type.isRef() ? begin.type.elem() : begin.type;
            var bv = hiddenLocal("begin", bt.unqual(), tok);
            bv.init = new Ir.Init();
            if (bt.isRecord()) {
                setPlan(bv.init, ex.copyInit(bt.unqual(), begin, tok));
            } else {
                bv.init.expr = conv.convert(sema.rv(begin), bt.unqual(), null, tok);
            }
            endFull(bv.init);
            var bd = new S(SOp.DECL, tok);
            bd.var = bv;
            outer.body.add(bd);
            registerLocalDtor(bv, outer.body, tok);
            var et = end.type.isRef() ? end.type.elem() : end.type;
            var ev = hiddenLocal("end", et.unqual(), tok);
            ev.init = new Ir.Init();
            if (et.isRecord()) {
                setPlan(ev.init, ex.copyInit(et.unqual(), end, tok));
            } else {
                ev.init.expr = conv.convert(sema.rv(end), et.unqual(), null, tok);
            }
            endFull(ev.init);
            var ed = new S(SOp.DECL, tok);
            ed.var = ev;
            outer.body.add(ed);
            registerLocalDtor(ev, outer.body, tok);
            var loop = new S(SOp.FOR, tok);
            loop.e = fullExpr(sema.toCondition(sema.rv(ex.binaryOp("!=", varRef(bv, tok), varRef(ev, tok), tok)), tok));
            loop.e2 = fullExpr(ex.incDec(varRef(bv, tok), true, false, tok));
            var marker = pushCleanup(CleanupScope.LOOP);
            sema.loops++;
            var bodyBlock = new S(SOp.BLOCK, tok);
            var bodyScope = sema.scope;
            sema.scope = new Scope(bodyScope, Scope.BLOCK);
            var bcs = pushCleanup(CleanupScope.BLOCK);
            try {
                var star = ex.derefOp(varRef(bv, tok), tok);
                var spec = rf.decl.spec;
                var base = sema.baseType(spec, false);
                var st = sema.storage(spec);
                for (var d : rf.decl.decls) {
                    if (d.bindings != null) {
                        var tmpDecl = new Ast.Declarator(d.tok);
                        tmpDecl.parts.addAll(d.parts);
                        var declared = sema.applyDeclarator(base, tmpDecl, false);
                        var vt = deduceAuto(declared, star, d.tok);
                        var hv = localVar("__elem" + ++hiddenIds, vt, d.tok, tmpDecl, bodyBlock.body, star);
                        if (hv != null && hv.var != null) {
                            bindingsOver(hv.var, d, base, spec, st, bodyBlock.body);
                        }
                        continue;
                    }
                    if (d.name == null) continue;
                    var declared = sema.applyDeclarator(base, d, false);
                    if (st.isStatic) diags.error(d.tok, "loop variable '" + d.name.id() + "' may not be declared 'static'");
                    localVar(d.name.id(), declared, d.name.tok, d, bodyBlock.body, star);
                }
                var body = sub(rf.body);
                bodyBlock.body.add(body);
            } finally {
                popCleanup(bcs, bodyBlock);
                sema.scope = bodyScope;
                sema.loops--;
                popCleanup(marker, null);
            }
            loop.s2 = bodyBlock;
            outer.body.add(loop);
        } finally {
            popCleanup(cs, outer);
            sema.scope = old;
        }
        return outer;
    }

    private void bindingsOver(Ir.Var hidden, Ast.Declarator d, CType base, Ast.DeclSpec spec, Sema.Storage st, List<S> out) {
        var bindings = Objects.requireNonNull(d.bindings);
        var tok = d.tok;
        var obj = varRef(hidden, tok);
        var ot = obj.type;
        var n = bindings.size();
        if (ot.isArray()) {
            for (var i = 0; i < n && i < ot.len; i++) {
                var idx = sema.binaryOp("+", sema.rv(obj), sema.iconst(i, CType.LONG, tok), tok);
                bindAlias(bindings.get(i), sema.deref(idx, tok));
            }
            return;
        }
        if (!ot.isRecord() || ot.rec == null) {
            diags.error(tok, "cannot decompose non-class, non-array type " + typeStr(ot));
            return;
        }
        var size = tm.tupleSize(ot.rec, tok);
        if (size != null) {
            if (size != n) {
                diags.error(tok, "type " + typeStr(ot.unqual()) + " decomposes into " + size + " elements, but " + n + " names were provided");
                return;
            }
            for (var i = 0; i < n; i++) {
                var bt = bindings.get(i);
                var get = ex.tupleGet(obj, i, bt);
                if (get.lvalue) {
                    bindAlias(bt, get);
                } else {
                    var s = localVar("__elem" + ++hiddenIds, get.type, bt, d, out, get);
                    if (s != null && s.var != null) bindAlias(bt, varRef(s.var, bt));
                }
            }
            return;
        }
        var fields = cls.bindableFields(ot.rec);
        if (fields.size() != n) {
            diags.error(tok, "type " + typeStr(ot.unqual()) + " decomposes into " + fields.size() + " elements, but " + n + " names were provided");
            return;
        }
        for (var i = 0; i < n; i++) {
            var path = basePath(ot.rec, fields.get(i).owner);
            var o = path == null ? obj : ex.toBase(obj, path);
            var m = sema.fieldAccess(o, fields.get(i), bindings.get(i));
            if (m.type.isRef()) m = deref(m);
            bindAlias(bindings.get(i), m);
        }
    }

    CxxSyms.TypeInfo typeInfo(CType t) {
        var u = t.unqual();
        var name = cls.mangle(u);
        var ti = typeInfos.get(name);
        if (ti == null) {
            ti = new CxxSyms.TypeInfo(u, typeInfos.size() + 1, name, cls.demangled(u));
            typeInfos.put(name, ti);
            if (u.isRecord() && u.rec != null) {
                for (var b : u.rec.bases) typeInfo(CType.record(b.rec));
            }
            if (u.isPointer()) typeInfo(u.elem());
        }
        return ti;
    }

    E contextualBool(E e, Token tok) {
        return conv.contextualBool(e, tok);
    }

    Ir.@Nullable Init initializer(CType t, Ast.Expr init, boolean isStatic, Token tok) {
        return null;
    }

    boolean isAggregate(CType t) {
        return cls.isAggregate(t);
    }

    E constructTemp(CType t, Ast.Expr init, Token tok) {
        if (init instanceof Ast.InitList il) return ex.listInit(t, il, false, tok);
        return ex.copyInit(t, sema.expr(init), tok);
    }

    E convertTo(E e, CType to, @Nullable String context, Token tok) {
        return conv.convert(e, to, context, tok);
    }

    @Nullable E expr(Ast.Expr x) {
        return ex.expr(x);
    }

    E stringUdl(E e, Ast.StrLit sl) {
        return ex.stringUdl(e, sl);
    }

    String prettyFunction(Ir.Func f) {
        var sb = new StringBuilder();
        if (!f.isCtor && !f.isDtor) sb.append(f.ret().str(false, true)).append(' ');
        sb.append(f.display).append('(');
        var ps = f.type.params == null ? new CType[0] : f.type.params;
        for (var i = 0; i < ps.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(ps[i].str(false, true));
        }
        if (f.type.variadic) sb.append(ps.length > 0 ? ", ..." : "...");
        sb.append(')');
        if (f.isConst) sb.append(" const");
        if (f.targs != null && f.templateInfo instanceof Template t) {
            sb.append(" [");
            for (var i = 0; i < t.params.size() && i < f.targs.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(t.params.get(i).name).append(" = ").append(tm.argText(f.targs.get(i)));
            }
            sb.append(']');
        }
        return sb.toString();
    }

    E derefRef(E e) {
        return sema.rv(deref(e));
    }

    E overloadedIncDec(E e, boolean inc, boolean post, Token tok) {
        return ex.incDec(e, inc, post, tok);
    }

    E assignRecord(E l, Ast.Expr r, Token tok) {
        return ex.assign(l, r, tok);
    }

    E overloadedBinary(String op, E l, E r, Token tok) {
        return ex.binaryOp(op, l, r, tok);
    }

    @Nullable E maybeOverloadedBinary(String op, E l, E r, Token tok) {
        return ex.maybeOverloaded(op, l, r, tok);
    }

    boolean relatedClasses(CType a, CType b) {
        if (a.rec == null || b.rec == null) return false;
        return basePath(a.rec, b.rec) != null || basePath(b.rec, a.rec) != null;
    }

    E conditional(E cond, E a, E b, Token tok) {
        return ex.conditional(cond, a, b, tok);
    }

    @Nullable E maybeOverloadedIndex(E a, E i, Token tok, Ast.Expr syntax) {
        return ex.index(a, i, tok, syntax);
    }

    E member(Ast.Member m, E base) {
        return ex.member(m, base);
    }

    E namedCast(Ast.Cast c) {
        return ex.namedCast(c);
    }

    E cStyleCast(CType t, E e, Token tok) {
        return ex.cStyleCast(t, e, tok);
    }

    E call(Ast.Call c) {
        return ex.call(c);
    }

    @Nullable Long constEval(E e) {
        return ex.constEval(e);
    }

    static String kindOf(Object o) {
        if (o instanceof Record || o instanceof Scope.Typedef) return "type";
        if (o instanceof Overload) return "function";
        if (o instanceof Namespace) return "namespace";
        return "variable";
    }

    static final Map<String, Object> EMPTY = new HashMap<>();
}
