// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.cfamily.CxxSyms.CleanupScope;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Namespace;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Overload;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Pack;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Template;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Vtable;
import dan200.computercraft.core.lang.cfamily.Ir.E;
import dan200.computercraft.core.lang.cfamily.Ir.Op;
import dan200.computercraft.core.lang.cfamily.Ir.S;
import dan200.computercraft.core.lang.cfamily.Ir.SOp;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

final class CxxClass {
    private final Cxx cx;
    private final Sema sema;
    private final Diags diags;
    private int vtableIds;
    final List<Record> polymorphic = new ArrayList<>();
    private final Set<Ir.Func> trivialFns = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Ir.Func> delayed = new ArrayList<>();
    private int classDepth;
    private final Set<Ir.Func> building = Collections.newSetFromMap(new IdentityHashMap<>());
    final Map<Record, String> injected = new IdentityHashMap<>();

    CxxClass(Cxx cx) {
        this.cx = cx;
        this.sema = cx.sema;
        this.diags = cx.diags;
    }

    boolean isTrivial(Ir.Func f) {
        return trivialFns.contains(f);
    }

    String injectedName(Record r) {
        var n = injected.get(r);
        return n != null ? n : r.name;
    }

    CType recordType(Ast.RecordSpec rs, boolean standalone) {
        var scope = sema.scope;
        if (rs.name != null && (rs.name.parts.size() > 1 || rs.name.global)) {
            var owner = rs.name.parts.size() > 1 ? cx.resolveParts(rs.name, rs.name.parts.size() - 1, true) : cx.globalNs;
            if (owner == null) return CType.ERROR;
            if (owner instanceof Record or) {
                scope = cx.scopeOf(or);
            } else if (owner instanceof Namespace ns) {
                scope = ns.scope;
            } else {
                diags.error(rs.name.tok, "expected class name");
                return CType.ERROR;
            }
        }
        var lastPart = rs.name == null ? null : Cxx.last(rs.name);
        if (lastPart != null && lastPart.targs != null) {
            if (rs.hasBody) {
                diags.error(lastPart.tok, "explicit specialization of '" + lastPart.id + "' must be introduced by 'template <>'");
                return CType.ERROR;
            }
            var o = cx.resolveParts(Objects.requireNonNull(rs.name), rs.name.parts.size(), true);
            return cx.typeOf(o, lastPart.tok);
        }
        var name = lastPart == null ? "" : lastPart.id;
        var tok = lastPart == null ? rs.tok : lastPart.tok;
        Record r = null;
        if (!name.isEmpty()) {
            Object found;
            if (rs.hasBody || standalone) {
                found = scope.tags.get(name);
                if (found == null && scope.names.get(name) instanceof Record nr) found = nr;
            } else {
                found = lookupTag(name);
            }
            if (found instanceof Record fr) {
                r = fr;
            } else if (found instanceof Scope.Typedef td && td.type.rec != null && !rs.hasBody && !standalone) {
                r = td.type.rec;
            } else if (found instanceof Template t && t.isClass() && !rs.hasBody) {
                diags.error(tok, "use of class template '" + name + "' requires template arguments");
                return CType.ERROR;
            } else if (found != null && !(found instanceof Template)) {
                diags.error(tok, "use of '" + name + "' with tag type that does not match previous declaration");
                return CType.ERROR;
            }
        }
        if (r == null) {
            r = sema.newRecord(rs.kind, name, tok);
            var target = scope;
            if (!rs.hasBody && !standalone) {
                while (target.parent != null && (target.kind == Scope.CLASS || target.kind == Scope.PROTO || target.kind == Scope.TEMPLATE)) {
                    target = target.parent;
                }
            }
            r.qualName = name.isEmpty() ? "(anonymous " + rs.kind + " at " + sema.fileNames.get(Math.max(0, tok.file)) + ":" + tok.lline + ":" + tok.col + ")"
                : cx.prefixOf(target) + name;
            if (!name.isEmpty()) {
                target.tags.put(name, r);
                var existing = target.names.get(name);
                if (existing == null) target.names.put(name, r);
            }
        }
        if (rs.hasBody) {
            if (r.complete || r.beingDefined) {
                diags.error(tok, "redefinition of '" + name + "'");
                return CType.record(r);
            }
            var old = sema.scope;
            sema.scope = scope;
            try {
                defineClass(r, rs);
            } finally {
                sema.scope = old;
            }
        }
        return CType.record(r);
    }

    private @Nullable Object lookupTag(String name) {
        for (var s = sema.scope; s != null; s = s.parent) {
            var o = s.tags.get(name);
            if (o != null) return o;
            var n = cx.lookupHere(s, name);
            if (n instanceof Record || n instanceof Scope.Typedef || n instanceof Template || n instanceof EnumInfo) return n;
        }
        return null;
    }

    CType enumType(Ast.EnumSpec es, boolean standalone) {
        var lastPart = es.name == null ? null : Cxx.last(es.name);
        var name = lastPart == null ? "" : lastPart.id;
        var tok = lastPart == null ? es.tok : lastPart.tok;
        EnumInfo en = null;
        if (!name.isEmpty()) {
            Object found;
            if (es.name != null && es.name.parts.size() > 1) {
                found = cx.resolveParts(es.name, es.name.parts.size(), true);
            } else if (es.hasBody || standalone && es.underlying != null) {
                found = sema.scope.tags.get(name);
            } else {
                found = lookupTag(name);
            }
            if (found instanceof EnumInfo fe) {
                en = fe;
            } else if (found instanceof Scope.Typedef td && td.type.en != null) {
                en = td.type.en;
            } else if (found != null && !(found instanceof Template)) {
                diags.error(tok, "use of '" + name + "' with tag type that does not match previous declaration");
                return CType.ERROR;
            }
        }
        if (en == null) {
            en = new EnumInfo(name, tok);
            en.qualName = name.isEmpty() ? "(unnamed enum at " + sema.fileNames.get(Math.max(0, tok.file)) + ":" + tok.lline + ":" + tok.col + ")" : cx.prefixOf(sema.scope) + name;
            en.scoped = es.scoped;
            if (!name.isEmpty()) {
                sema.scope.tags.put(name, en);
                if (sema.scope.names.get(name) == null) sema.scope.names.put(name, en);
            }
        }
        if (es.underlying != null) {
            en.underlying = sema.typeName(es.underlying).unqual();
            en.fixed = true;
        } else if (es.scoped && !en.fixed) {
            en.underlying = CType.INT;
            en.fixed = true;
        }
        if (es.hasBody) {
            if (en.complete && !en.items.isEmpty()) {
                diags.error(tok, "redefinition of '" + name + "'");
                return CType.enumType(en);
            }
            var et = CType.enumType(en);
            if (en.scoped) {
                var old = sema.scope;
                var inner = new Scope(old, Scope.BLOCK);
                sema.scope = inner;
                try {
                    sema.defineEnumerators(en, es, et);
                } finally {
                    sema.scope = old;
                }
            } else {
                sema.defineEnumerators(en, es, et);
            }
            for (var k : en.items) k.type = et;
            en.complete = true;
        } else if (en.fixed) {
            en.complete = true;
        }
        return CType.enumType(en);
    }

    void defineClass(Record r, Ast.RecordSpec rs) {
        r.beingDefined = true;
        var cs = new Scope(sema.scope, Scope.CLASS);
        cs.owner = r;
        cs.name = r.name;
        r.scope = cs;
        if (sema.scope.owner instanceof Record outer) r.outer = outer;
        r.namespace = cx.ownerNamespace(sema.scope);
        var inj = injectedName(r);
        if (!inj.isEmpty()) cs.names.put(inj, r);
        r.isFinal = rs.isFinal;
        r.pack = Sema.hasAttr(rs.attrs, "packed") ? 1 : sema.pack;
        for (var b : rs.bases) {
            var types = new ArrayList<CType>();
            if (b.pack) {
                var o = cx.lookup(Cxx.last(b.name).id);
                if (o instanceof Pack p) {
                    for (var item : p.items) {
                        if (item instanceof CType t) types.add(t);
                    }
                }
            } else {
                types.add(cx.typeOf(cx.resolveParts(b.name, b.name.parts.size(), true), b.tok));
            }
            for (var bt : types) {
                if (bt.isError()) continue;
                if (!bt.isRecord() || bt.rec == null) {
                    diags.error(b.tok, "expected class name");
                    continue;
                }
                var br = bt.rec;
                if (!br.complete && br.template != null) cx.tm.complete(br);
                if (!br.complete) {
                    diags.error(b.tok, "base class has incomplete type");
                    continue;
                }
                if (br.isFinal) {
                    diags.error(b.tok, "base " + sema.typeStr(bt) + " is marked 'final'");
                }
                var access = b.access != 0 ? b.access : rs.kind.equals("class") ? Cxx.PRIVATE : Cxx.PUBLIC;
                r.bases.add(new Record.Base(br, b.isVirtual, access));
            }
        }
        var old = sema.scope;
        sema.scope = cs;
        classDepth++;
        try {
            for (var m : rs.members) {
                try {
                    member(r, m);
                } catch (Parser.SyntaxError ignored) {
                }
            }
            finishClass(r, rs);
        } finally {
            sema.scope = old;
            classDepth--;
            r.beingDefined = false;
            r.complete = true;
        }
        if (classDepth == 0) runDelayed();
    }

    private void runDelayed() {
        while (!delayed.isEmpty()) {
            var list = new ArrayList<>(delayed);
            delayed.clear();
            for (var f : list) {
                if (cx.isLazy(f)) {
                    if (f.used && !f.bodyAnalysed) cx.pending.add(f);
                } else {
                    cx.analyzeFunc(f);
                }
            }
        }
    }

    private void member(Record r, Ast.Decl m) {
        if (m instanceof Ast.AccessSpec || m instanceof Ast.Empty) return;
        if (m instanceof Ast.SimpleDecl sd) {
            memberDecl(r, sd);
        } else if (m instanceof Ast.FuncDef fd) {
            if (fd.spec.friend) {
                friendFunction(r, fd.spec, fd.decl, fd);
                return;
            }
            var base = sema.baseType(fd.spec, false);
            var t = sema.applyDeclarator(base, fd.decl, false);
            if (!t.isFunc()) {
                diags.error(fd.decl.tok, "expected ';' at end of declaration list");
                return;
            }
            declareMethod(r, fd.spec, fd.decl, t, fd.access, fd);
        } else if (m instanceof Ast.TemplateDecl td) {
            cx.tm.declareMember(r, td);
        } else if (m instanceof Ast.Alias a) {
            sema.declareTypedef(a.name, sema.typeName(a.type), a.tok);
        } else if (m instanceof Ast.UsingDecl ud) {
            usingMember(r, ud);
        } else if (m instanceof Ast.StaticAssert sa) {
            sema.staticAssert(sa);
        } else if (m instanceof Ast.PragmaPack pp) {
            sema.pragmaPack(pp);
        } else if (m instanceof Ast.Group g) {
            for (var x : g.decls) member(r, x);
        } else {
            diags.error(m.tok, "expected member name or ';' after declaration specifiers");
        }
    }

    private void usingMember(Record r, Ast.UsingDecl ud) {
        var n = ud.name;
        var lastId = Cxx.last(n).id;
        var prefix = n.parts.size() > 1 ? cx.resolveParts(n, n.parts.size() - 1, true) : null;
        if (prefix instanceof CxxSyms.Pack) {
            cx.usingDecl(ud, cx.scopeOf(r));
            return;
        }
        var pt = prefix == null ? null : cx.typeOf(prefix, n.tok);
        if (pt != null && pt.rec != null && (lastId.equals(pt.rec.name) || lastId.equals(injectedName(pt.rec)) || pt.rec.template instanceof Template t && t.name.equals(lastId))) {
            r.inheritsCtors = pt.rec;
            return;
        }
        cx.usingDecl(ud, cx.scopeOf(r));
    }

    private void memberDecl(Record r, Ast.SimpleDecl sd) {
        var spec = sd.spec;
        if (spec.friend) {
            friendDecl(r, sd);
            return;
        }
        var base = sema.baseType(spec, sd.decls.isEmpty());
        var st = sema.storage(spec);
        if (sd.decls.isEmpty()) {
            if (base.isRecord() && spec.record != null && spec.record.name == null && spec.record.hasBody) {
                var f = new Record.Field("", base, sd.tok, r);
                f.anonymous = true;
                f.access = sd.access;
                r.fields.add(f);
                anonymousMembers(r, f, Objects.requireNonNull(base.rec), new ArrayList<>());
            } else if (spec.record == null && spec.enumSpec == null && !base.isError()) {
                diags.warning(sd.tok, "declaration does not declare anything");
            }
            return;
        }
        for (var d : sd.decls) {
            if (d.name == null) {
                if (d.bitWidth != null) {
                    var f = new Record.Field("", base, d.tok, r);
                    var w = sema.constInt(sema.rv(sema.expr(d.bitWidth)));
                    f.bitWidth = w == null ? 0 : (int) (long) w;
                    r.fields.add(f);
                } else {
                    diags.error(d.tok, "expected member name or ';' after declaration specifiers");
                }
                continue;
            }
            var t0 = sema.applyDeclarator(base, d, false);
            var t = (spec.constexpr || spec.consteval) && !t0.isFunc() && !t0.isRef() && !t0.isArray() ? t0.withQuals(true, t0.vol) : t0;
            var lastPart = Cxx.last(d.name);
            var name = lastPart.id;
            if (st.typedef) {
                sema.declareTypedef(name, t, lastPart.tok);
                continue;
            }
            if (t.isFunc()) {
                declareMethod(r, spec, d, t, sd.access, null);
                continue;
            }
            if (st.isStatic) {
                staticMember(r, name, t, d, spec, sd.access);
                continue;
            }
            field(r, name, t, d, spec, sd.access);
        }
    }

    private void anonymousMembers(Record r, Record.Field anon, Record inner, List<Record.Field> path) {
        var cs = cx.scopeOf(r);
        for (var f : inner.fields) {
            if (f.anonymous && f.type.rec != null) {
                var p = new ArrayList<>(path);
                p.add(f);
                anonymousMembers(r, anon, f.type.rec, p);
            } else if (!f.name.isEmpty()) {
                cs.names.put(f.name, new AnonMember(anon, path, f));
            }
        }
    }

    static final class AnonMember {
        final Record.Field anon;
        final List<Record.Field> path;
        final Record.Field field;

        AnonMember(Record.Field anon, List<Record.Field> path, Record.Field field) {
            this.anon = anon;
            this.path = path;
            this.field = field;
        }
    }

    private void field(Record r, String name, CType t, Ast.Declarator d, Ast.DeclSpec spec, int access) {
        var tok = Cxx.last(Objects.requireNonNull(d.name)).tok;
        if (Cxx.containsAuto(t)) {
            diags.error(tok, "'auto' not allowed in non-static " + (r.isUnion ? "union" : "struct") + " member");
            t = CType.ERROR;
        }
        var f = new Record.Field(name, t, tok, r);
        f.access = access;
        f.mutable = spec.mutable;
        if (d.bitWidth != null) {
            var w = sema.constInt(sema.rv(sema.expr(d.bitWidth)));
            if (w == null) {
                diags.error(d.bitWidth.tok, "expression is not an integer constant expression");
                w = 1L;
            }
            if (!t.isInteger()) {
                diags.error(tok, "bit-field '" + name + "' has non-integral type " + sema.typeStr(t));
                w = 1L;
            } else if (w > t.bits()) {
                w = (long) t.bits();
            } else if (w < 0) {
                diags.error(d.bitWidth.tok, "bit-field '" + name + "' has negative width (" + w + ")");
                w = 1L;
            }
            f.bitWidth = (int) (long) w;
        } else if (!t.isComplete() && !(t.isArray() && t.len < 0) && !t.isRef()) {
            if (t.isRecord() && t.rec == r) {
                diags.error(tok, "field has incomplete type " + sema.typeStr(t));
                return;
            }
            if (t.isRecord() && t.rec != null && t.rec.template != null) cx.tm.complete(t.rec);
            if (!t.isComplete() && !t.isError()) {
                diags.error(tok, "field has incomplete type " + sema.typeStr(t));
                return;
            }
        }
        if (t.isRecord() && t.rec != null && t.rec.isAbstract) {
            diags.error(tok, "field type " + sema.typeStr(t) + " is an abstract class");
        }
        var cs = cx.scopeOf(r);
        if (cs.names.get(name) instanceof Record.Field) {
            diags.error(tok, "duplicate member '" + name + "'");
            return;
        }
        if (d.init != null) {
            f.defaultInit = d;
            r.hasDefaultMemberInits = true;
        }
        r.fields.add(f);
        cs.names.put(name, f);
    }

    private void staticMember(Record r, String name, CType t, Ast.Declarator d, Ast.DeclSpec spec, int access) {
        var tok = Cxx.last(Objects.requireNonNull(d.name)).tok;
        var cs = cx.scopeOf(r);
        if (cs.names.get(name) != null && !(cs.names.get(name) instanceof Record)) {
            diags.error(tok, "duplicate member '" + name + "'");
            return;
        }
        var v = new Ir.Var(name, t, tok, Ir.Var.GLOBAL);
        v.isExtern = true;
        cs.names.put(name, v);
        sema.globals.add(v);
        staticAccess.put(v, access);
        staticOwner.put(v, r);
        var inlineDef = spec.inline || spec.constexpr || Cxx.hasInit(d);
        Ast.Declarator def = inlineDef ? d : cx.tm.staticDefFor(r, name);
        if (def != null) {
            var types = new CType[]{ t };
            if (Cxx.containsAuto(t) && Cxx.hasInit(def)) {
                var x = cx.singleInit(def);
                if (x != null) {
                    var e = sema.expr(x);
                    v.type = cx.deduceAuto(t, e, tok);
                    v.init = cx.initPlan(v.type, def, true, tok, e);
                }
            } else {
                v.type = types[0];
                if (Cxx.hasInit(def) || cx.needsConstruction(v.type)) v.init = cx.initPlan(v.type, def, true, tok, null);
            }
            sema.fixArrayLength(v);
            v.defined = true;
            v.isExtern = false;
        }
        v.isConst = v.type.cnst;
        cx.recordConst(v);
    }

    final Map<Ir.Var, Integer> staticAccess = new IdentityHashMap<>();
    final Map<Ir.Var, Record> staticOwner = new IdentityHashMap<>();

    void staticMemberDef(Record r, String name, CType type, Ast.Declarator d, Token tok) {
        var cs = cx.scopeOf(r);
        var o = cs.names.get(name);
        if (!(o instanceof Ir.Var v)) {
            diags.error(tok, "no member named '" + name + "' in '" + r.qualName + "'");
            return;
        }
        if (v.defined && !v.isExtern) {
            if (Cxx.hasInit(d) || v.init != null) diags.error(tok, "redefinition of '" + name + "'");
            return;
        }
        if (v.type.isArray() && v.type.len < 0 && type.isArray()) v.type = type;
        cx.inScope(cs, () -> {
            if (Cxx.hasInit(d) || cx.needsConstruction(v.type)) v.init = cx.initPlan(v.type, d, true, tok, null);
        });
        sema.fixArrayLength(v);
        v.defined = true;
        v.isExtern = false;
        v.isConst = v.type.cnst;
        cx.recordConst(v);
        var et = Cxx.baseElem(v.type);
        if (et.isRecord() && et.rec != null) {
            v.dtor = dtorOf(et.rec);
            if (v.dtor != null) cx.use(v.dtor, tok);
        }
    }

    private void friendDecl(Record r, Ast.SimpleDecl sd) {
        var spec = sd.spec;
        if (sd.decls.isEmpty()) {
            CType t;
            if (spec.record != null && !spec.record.hasBody) {
                var rs = spec.record;
                var lastPart = rs.name == null ? null : Cxx.last(rs.name);
                Object found = null;
                if (rs.name != null) found = cx.resolveParts(rs.name, rs.name.parts.size(), false);
                if (found == null && lastPart != null) {
                    var target = cx.namespaceScope();
                    var nr = sema.newRecord(rs.kind, lastPart.id, lastPart.tok);
                    nr.qualName = cx.prefixOf(target) + lastPart.id;
                    target.tags.put(lastPart.id, nr);
                    if (target.names.get(lastPart.id) == null) target.names.put(lastPart.id, nr);
                    found = nr;
                }
                t = cx.typeOf(found, rs.tok);
            } else {
                t = sema.baseType(spec, true);
            }
            if (t.rec != null) r.friends.add(t.rec);
            if (t.rec == null && t.k == CType.K.RECORD) r.friends.add(t);
            return;
        }
        for (var d : sd.decls) friendFunction(r, spec, d, null);
    }

    private void friendFunction(Record r, Ast.DeclSpec spec, Ast.Declarator d, Ast.@Nullable FuncDef def) {
        if (d.name == null) return;
        var lastPart = Cxx.last(d.name);
        var base = sema.baseType(spec, false);
        var t = sema.applyDeclarator(base, d, false);
        if (!t.isFunc()) {
            diags.error(d.tok, "friends can only be classes or functions");
            return;
        }
        if (d.name.parts.size() > 1) {
            var owner = cx.resolveParts(d.name, d.name.parts.size() - 1, false);
            if (owner instanceof Record or) {
                var o = cx.scopeOf(or).names.get(lastPart.id);
                if (o instanceof Overload ov) r.friends.addAll(ov.fns);
            }
            return;
        }
        var st = sema.storage(spec);
        var target = cx.namespaceScope();
        var f = cx.declareFunction(lastPart.id, t, d, spec, st, target, lastPart.tok);
        if (f == null) return;
        r.friends.add(f);
        if (def == null && d.isDefault && d.funcPart() != null) {
            f.type = t;
            cx.setParams(f, Objects.requireNonNull(d.funcPart()), t);
            f.isDefaulted = true;
            f.defined = true;
            f.inline = true;
            cx.funcScope.put(f, cx.scopeOf(r));
            return;
        }
        if (def != null) {
            if (f.defined) {
                diags.error(lastPart.tok, "redefinition of '" + lastPart.id + "'");
                return;
            }
            f.type = t;
            cx.setParams(f, Objects.requireNonNull(d.funcPart()), t);
            f.defined = true;
            f.syntax = def;
            f.inline = true;
            f.system = sema.isSystem(def.tok);
            f.runtime = null;
            cx.funcScope.put(f, cx.scopeOf(r));
            if (r.template != null) friendOfTemplate.add(f);
            delayed.add(f);
        }
    }

    final Set<Ir.Func> friendOfTemplate = Collections.newSetFromMap(new IdentityHashMap<>());

    Ir.@Nullable Func declareMethod(Record r, Ast.DeclSpec spec, Ast.Declarator d, CType t, int access, Ast.@Nullable FuncDef def) {
        var lastPart = Cxx.last(Objects.requireNonNull(d.name));
        var name = lastPart.id;
        var tok = lastPart.tok;
        var inj = injectedName(r);
        var isCtor = !name.isEmpty() && (name.equals(inj) || name.equals(r.name)) && !spec.hasTypeSpec();
        var isDtor = name.startsWith("~");
        var isConv = lastPart.convType != null;
        var fp = d.funcPart();
        if (fp == null) return null;
        var type = t;
        var display = name;
        if (isCtor || isDtor) {
            type = t.withReturn(CType.VOID);
            if (isDtor && !name.substring(1).equals(inj) && !name.substring(1).equals(r.name)) {
                diags.error(tok, "expected the class name after '~' to name a destructor");
            }
        } else if (isConv) {
            var ct = sema.typeName(Objects.requireNonNull(lastPart.convType));
            type = t.withReturn(ct);
            display = "operator " + ct.str(false, true);
        } else if (name.equals(inj) && spec.hasTypeSpec()) {
            diags.error(tok, "constructor cannot have a return type");
        }
        var cs = cx.scopeOf(r);
        for (var g : methodsNamed(r, isCtor ? null : isDtor ? "~" : name, isConv)) {
            if (Cxx.sameParams(g.type, type) && (!isConv || g.ret().equals(type.elem()))) {
                diags.error(tok, "class member cannot be redeclared");
                return null;
            }
        }
        var f = new Ir.Func(isCtor ? inj : isConv ? display : name, type, tok);
        f.owner = r;
        f.access = access;
        f.isStaticMember = spec.isStatic;
        f.isVirtual = spec.isVirtual;
        f.isPure = fp.pureVirtual;
        f.isOverride = fp.isOverride;
        f.overrideTok = fp.overrideTok;
        f.isFinal = fp.isFinal;
        f.isConst = type.fconst;
        f.isCtor = isCtor;
        f.isDtor = isDtor;
        f.isConversion = isConv;
        f.isExplicit = spec.explicit;
        f.isDefaulted = d.isDefault;
        f.isDeleted = d.isDelete;
        f.inline = true;
        f.noexcept = fp.noexcept;
        f.system = sema.isSystem(tok);
        f.display = r.qualName + "::" + (isCtor ? inj : display);
        if (spec.isStatic && (spec.isVirtual || type.fconst)) {
            diags.error(tok, spec.isVirtual ? "'virtual' can only appear on non-static member functions" : "static member function cannot have 'const' qualifier");
        }
        if (isCtor && spec.isVirtual) diags.error(spec.tok, "constructor cannot be declared 'virtual'");
        cx.setParams(f, fp, type);
        cx.funcScope.put(f, cs);
        sema.funcs.add(f);
        if (isCtor) {
            r.ctors.add(f);
            if (!d.isDefault || def == null) r.userCtor = true;
            r.userCtor = true;
            var kind = copyKind(r, f);
            if (kind == 1) r.userCopyCtor = true;
            if (kind == 2) r.userMoveCtor = true;
        } else if (isDtor) {
            if (r.dtor != null) {
                diags.error(tok, "class member cannot be redeclared");
            }
            r.dtor = f;
            r.userDtor = true;
        } else {
            if (isConv) r.conversions.add(f);
            r.methods.computeIfAbsent(f.name, k -> new ArrayList<>()).add(f);
            var key = isConv ? "operator conversion" : name;
            var o = cs.names.get(key);
            Overload ov;
            if (o instanceof Overload eo && eo.owner == r) {
                ov = eo;
            } else {
                ov = new Overload(key, r);
                if (o instanceof Overload used) ov.fns.addAll(used.fns);
                cs.names.put(key, ov);
            }
            ov.fns.add(f);
            if (name.equals("operator=")) {
                var kind = copyKind(r, f);
                if (kind == 1) r.userCopyAssign = true;
                if (kind == 2) r.userMoveAssign = true;
            }
        }
        if (def != null || d.isDefault || d.isDelete) {
            f.defined = true;
            if (d.isDefault || d.isDelete) {
                f.bodyAnalysed = true;
            } else {
                f.syntax = def;
                delayed.add(f);
            }
        }
        return f;
    }

    static int copyKind(Record r, Ir.Func f) {
        if (f.params.isEmpty()) return 0;
        var p = f.params.get(0).type;
        if (!p.isRef() || p.elem().rec != r) return 0;
        for (var i = 1; i < f.params.size(); i++) {
            if (i >= f.defaults.size() || f.defaults.get(i) == null) return 0;
        }
        return p.k == CType.K.RREF ? 2 : 1;
    }

    List<Ir.Func> methodsNamed(Record r, @Nullable String name, boolean conversions) {
        if (name == null) return r.ctors;
        if (name.equals("~")) return r.dtor == null ? List.of() : List.of(r.dtor);
        if (conversions) return r.conversions;
        var l = r.methods.get(name);
        return l == null ? List.of() : l;
    }

    private void finishClass(Record r, Ast.RecordSpec rs) {
        var own = new ArrayList<Ir.Func>();
        for (var l : r.methods.values()) own.addAll(l);
        if (r.dtor != null) own.add(r.dtor);
        for (var m : own) {
            if (m.isStaticMember || m.isCtor) continue;
            var declaredVirtual = m.isVirtual;
            var overrides = overridesAny(r, m);
            if (overrides) m.isVirtual = true;
            if (m.isOverride && !overrides) {
                var at = m.overrideTok != null ? m.overrideTok : m.tok;
                if (declaredVirtual) {
                    diags.error(m.tok, "'" + m.name + "' marked 'override' but does not override any member functions");
                } else if (hidesVirtual(r, m)) {
                    diags.error(at, "non-virtual member function marked 'override' hides virtual member function");
                } else {
                    diags.error(at, "only virtual member functions can be marked 'override'");
                }
            }
            if ((m.isPure || m.isFinal) && !m.isVirtual) {
                diags.error(m.tok, m.isPure ? "'" + m.name + "' is not virtual and cannot be declared pure" : "only virtual member functions can be marked 'final'");
            }
            checkFinalOverride(r, m);
        }
        var poly = false;
        for (var b : r.bases) poly |= b.rec.polymorphic;
        for (var m : own) poly |= m.isVirtual;
        if (poly && r.dtor == null && baseHasVirtualDtor(r)) {
            implicitDtor(r);
        }
        if (r.dtor != null && baseHasVirtualDtor(r)) r.dtor.isVirtual = true;
        r.polymorphic = poly;
        layout(r, rs);
        r.complete = true;
        r.beingDefined = false;
        declareImplicit(r);
        triviality(r);
        if (r.polymorphic) {
            buildSlots(r);
            buildVtables(r);
            polymorphic.add(r);
        }
    }

    private void checkFinalOverride(Record r, Ir.Func m) {
        for (var b : r.bases) {
            for (var g : allVirtuals(b.rec)) {
                if (g.isFinal && overrides(m, g)) {
                    diags.error(m.tok, "declaration of '" + m.name + "' overrides a 'final' function");
                    return;
                }
            }
        }
    }

    private boolean baseHasVirtualDtor(Record r) {
        for (var b : r.bases) {
            if (b.rec.dtor != null && b.rec.dtor.isVirtual) return true;
            if (baseHasVirtualDtor(b.rec)) return true;
        }
        return false;
    }

    static boolean overrides(Ir.Func m, Ir.Func g) {
        if (!g.isVirtual) return false;
        if (m.isDtor || g.isDtor) return m.isDtor && g.isDtor;
        if (m.isConversion != g.isConversion) return false;
        return m.name.equals(g.name) && Cxx.sameParams(m.type, g.type);
    }

    private boolean overridesAny(Record r, Ir.Func m) {
        for (var b : r.bases) {
            for (var g : allVirtuals(b.rec)) {
                if (overrides(m, g)) return true;
            }
        }
        return false;
    }

    private static boolean hidesVirtual(Record r, Ir.Func m) {
        for (var b : r.bases) {
            for (var g : allVirtuals(b.rec)) {
                if (g.name.equals(m.name)) return true;
            }
        }
        return false;
    }

    private static List<Ir.Func> allVirtuals(Record r) {
        var out = new ArrayList<Ir.Func>();
        for (var l : r.methods.values()) {
            for (var f : l) {
                if (f.isVirtual) out.add(f);
            }
        }
        if (r.dtor != null && r.dtor.isVirtual) out.add(r.dtor);
        for (var b : r.bases) out.addAll(allVirtuals(b.rec));
        return out;
    }

    private Record.Field hiddenField(Record r, String name, CType t) {
        var f = new Record.Field(name, t, r.tok, r);
        f.access = Cxx.PUBLIC;
        return f;
    }

    private void layout(Record r, Ast.RecordSpec rs) {
        var data = new ArrayList<>(r.fields);
        var fields = new ArrayList<Record.Field>();
        Record.Base primary = null;
        for (var b : r.bases) {
            if (b.rec.polymorphic) {
                primary = b;
                break;
            }
        }
        r.primary = primary;
        r.ownVptr = r.polymorphic && primary == null;
        if (r.ownVptr) fields.add(hiddenField(r, "$vptr", CType.ULONG));
        if (primary != null) {
            primary.field = hiddenField(r, "$base:" + primary.rec.name, CType.record(primary.rec));
            fields.add(primary.field);
        }
        for (var b : r.bases) {
            if (b == primary) continue;
            b.field = hiddenField(r, "$base:" + b.rec.name, CType.record(b.rec));
            if (!b.rec.empty) fields.add(b.field);
        }
        fields.addAll(data);
        r.fields.clear();
        r.fields.addAll(fields);
        sema.layout(r, sema.attrAlign(rs.attrs));
        for (var b : r.bases) {
            var bf = Objects.requireNonNull(b.field);
            if (b.rec.empty && b != primary) bf.offset = 0;
            b.offset = bf.offset;
        }
        var empty = data.isEmpty() && !r.polymorphic;
        for (var b : r.bases) empty &= b.rec.empty;
        for (var f : data) {
            if (f.bitWidth != 0 || !f.name.isEmpty()) empty = false;
        }
        r.empty = empty;
    }

    static final int DEFAULT = 0;
    static final int COPY = 1;
    static final int MOVE = 2;
    static final int COPY_ASSIGN = 3;
    static final int MOVE_ASSIGN = 4;

    private Ir.Func implicitMember(Record r, String name, CType type, int kind) {
        var tok = r.tok != null ? r.tok : new Token(Token.Kind.IDENT, r.name, 1, 1, 0, 1);
        var f = new Ir.Func(name, type, tok);
        f.owner = r;
        f.access = Cxx.PUBLIC;
        f.isDefaulted = true;
        f.defined = true;
        f.bodyAnalysed = true;
        f.inline = true;
        f.system = true;
        f.display = r.qualName + "::" + name;
        var ps = type.params == null ? new CType[0] : type.params;
        for (var i = 0; i < ps.length; i++) {
            var v = new Ir.Var(i == 0 ? "other" : "p" + i, ps[i], tok, Ir.Var.PARAM);
            v.owner = f;
            if (v.type.isRecord()) v.byAddr = true;
            f.params.add(v);
            f.defaults.add(null);
        }
        cx.funcScope.put(f, cx.scopeOf(r));
        sema.funcs.add(f);
        implicitKind.put(f, kind);
        return f;
    }

    final Map<Ir.Func, Integer> implicitKind = new IdentityHashMap<>();

    private void implicitDtor(Record r) {
        var f = implicitMember(r, "~" + injectedName(r), CType.method(CType.VOID, List.of(), false, false, 0, true), -1);
        f.isDtor = true;
        r.dtor = f;
    }

    private void declareImplicit(Record r) {
        var self = CType.record(r);
        var cls = cx.scopeOf(r);
        if (!r.userCtor && r.inheritsCtors == null || !r.userCtor && r.inheritsCtors != null) {
            var f = implicitMember(r, injectedName(r), CType.method(CType.VOID, List.of(), false, false, 0, false), DEFAULT);
            f.isCtor = true;
            r.ctors.add(f);
            if (!canDefault(r)) f.isDeleted = true;
        }
        var movesDeclared = r.userMoveCtor || r.userMoveAssign;
        if (!r.userCopyCtor) {
            var f = implicitMember(r, injectedName(r), CType.method(CType.VOID, List.of(CType.ref(self.withConst(), false)), false, false, 0, false), COPY);
            f.isCtor = true;
            r.ctors.add(f);
            if (movesDeclared || !canCopy(r)) f.isDeleted = true;
        }
        if (!r.userCopyCtor && !r.userCopyAssign && !r.userMoveAssign && !r.userDtor && !r.userMoveCtor) {
            var f = implicitMember(r, injectedName(r), CType.method(CType.VOID, List.of(CType.ref(self, true)), false, false, 0, false), MOVE);
            f.isCtor = true;
            r.ctors.add(f);
            if (!canCopy(r)) f.isDeleted = true;
        }
        if (!r.userCopyAssign) {
            var f = implicitMember(r, "operator=", CType.method(CType.ref(self, false), List.of(CType.ref(self.withConst(), false)), false, false, 0, false), COPY_ASSIGN);
            addMethod(r, cls, f);
            if (movesDeclared || !canAssign(r)) f.isDeleted = true;
        }
        if (!r.userCopyCtor && !r.userCopyAssign && !r.userMoveAssign && !r.userDtor && !r.userMoveCtor) {
            var f = implicitMember(r, "operator=", CType.method(CType.ref(self, false), List.of(CType.ref(self, true)), false, false, 0, false), MOVE_ASSIGN);
            addMethod(r, cls, f);
            if (!canAssign(r)) f.isDeleted = true;
        }
        if (r.dtor == null) implicitDtor(r);
        for (var f : r.ctors) {
            if (f.isDefaulted && !implicitKind.containsKey(f)) implicitKind.put(f, f.params.isEmpty() ? DEFAULT : copyKind(r, f));
        }
        for (var f : r.methods.getOrDefault("operator=", List.of())) {
            if (f.isDefaulted && !implicitKind.containsKey(f)) implicitKind.put(f, copyKind(r, f) == 2 ? MOVE_ASSIGN : COPY_ASSIGN);
        }
        if (r.dtor != null && r.dtor.isDefaulted && !implicitKind.containsKey(r.dtor)) implicitKind.put(r.dtor, -1);
        var eqs = r.methods.getOrDefault("operator==", List.of());
        for (var f : eqs) {
            if (f.isDefaulted && !implicitKind.containsKey(f)) implicitKind.put(f, EQ_OP);
        }
        var defaultedCmp = false;
        for (var f : r.methods.getOrDefault("operator<=>", List.of())) {
            if (!f.isDefaulted) continue;
            defaultedCmp = true;
            if (!implicitKind.containsKey(f)) implicitKind.put(f, CMP_OP);
        }
        if (defaultedCmp && eqs.isEmpty() && !friendEq(r)) {
            var f = implicitMember(r, "operator==", CType.method(CType.BOOL, List.of(CType.ref(self.withConst(), false)), false, true, 0, false), EQ_OP);
            f.bodyAnalysed = false;
            f.defined = false;
            addMethod(r, cls, f);
        }
    }

    private boolean friendEq(Record r) {
        for (var f : sema.funcs) {
            if (f.owner == null && f.name.equals("operator==") && !f.params.isEmpty()) {
                var t = f.params.get(0).type;
                if (t.isRef()) t = t.elem();
                if (t.isRecord() && t.rec == r) return true;
            }
        }
        return false;
    }

    private static void addMethod(Record r, Scope cs, Ir.Func f) {
        r.methods.computeIfAbsent(f.name, k -> new ArrayList<>()).add(f);
        var o = cs.names.get(f.name);
        if (o instanceof Overload ov && ov.owner == r) {
            ov.fns.add(f);
        } else {
            var ov = new Overload(f.name, r);
            if (o instanceof Overload used) ov.fns.addAll(used.fns);
            ov.fns.add(f);
            cs.names.put(f.name, ov);
        }
    }

    private boolean canDefault(Record r) {
        for (var f : r.fields) {
            if (f.name.startsWith("$")) continue;
            if (f.defaultInit != null) continue;
            if (f.type.isRef()) return false;
            if (f.type.cnst && f.type.isScalar() && !r.isUnion) return false;
            var et = Cxx.baseElem(f.type);
            if (et.isRecord() && et.rec != null && !hasDefaultCtor(et.rec)) return false;
        }
        for (var b : r.bases) {
            if (!hasDefaultCtor(b.rec)) return false;
        }
        return true;
    }

    private boolean hasDefaultCtor(Record r) {
        for (var c : r.ctors) {
            if (c.isDeleted) continue;
            var ok = true;
            for (var i = 0; i < c.params.size(); i++) {
                if (i >= c.defaults.size() || c.defaults.get(i) == null) ok = false;
            }
            if (ok || c.type.variadic && c.params.isEmpty()) return true;
        }
        return false;
    }

    private boolean canCopy(Record r) {
        for (var f : r.fields) {
            if (f.name.startsWith("$")) continue;
            var et = Cxx.baseElem(f.type);
            if (et.isRecord() && et.rec != null && !hasCopy(et.rec)) return false;
        }
        for (var b : r.bases) {
            if (!hasCopy(b.rec)) return false;
        }
        return true;
    }

    private static boolean hasCopy(Record r) {
        for (var c : r.ctors) {
            if (!c.isDeleted && copyKind(r, c) == 1) return true;
        }
        return false;
    }

    private boolean canAssign(Record r) {
        for (var f : r.fields) {
            if (f.name.startsWith("$")) continue;
            if (f.type.isRef() || f.type.cnst && !f.type.isRecord()) return false;
            var et = Cxx.baseElem(f.type);
            if (et.cnst && et.isScalar()) return false;
        }
        return true;
    }

    static boolean callableWithoutArgs(Ir.Func c) {
        for (var i = 0; i < c.params.size(); i++) {
            if (i >= c.defaults.size() || c.defaults.get(i) == null) return false;
        }
        return true;
    }

    private void triviality(Record r) {
        var trivialDefault = !r.polymorphic && !r.hasDefaultMemberInits && !r.lambda;
        var trivialCopy = !r.polymorphic;
        var trivialDtor = !(r.dtor != null && r.dtor.isVirtual);
        var anyDefault = false;
        for (var c : r.ctors) {
            if (callableWithoutArgs(c)) anyDefault = true;
            var k = implicitKind.get(c);
            if (k == null) {
                var ck = copyKind(r, c);
                if (ck != 0) trivialCopy = false;
                if (callableWithoutArgs(c)) trivialDefault = false;
            }
        }
        if (!anyDefault && !r.ctors.isEmpty()) trivialDefault = false;
        if (r.userCopyAssign || r.userMoveAssign) {
            for (var f : r.methods.getOrDefault("operator=", List.of())) {
                if (!implicitKind.containsKey(f) && copyKind(r, f) != 0) trivialCopy = false;
            }
        }
        if (r.dtor != null && !implicitKind.containsKey(r.dtor)) trivialDtor = false;
        for (var b : r.bases) {
            trivialDefault &= b.rec.trivialDefault;
            trivialCopy &= b.rec.trivialCopy;
            trivialDtor &= b.rec.trivialDtor;
        }
        for (var f : r.fields) {
            var et = Cxx.baseElem(f.type);
            if (et.isRecord() && et.rec != null && !f.name.startsWith("$")) {
                trivialDefault &= et.rec.trivialDefault;
                trivialCopy &= et.rec.trivialCopy;
                trivialDtor &= et.rec.trivialDtor;
            }
            if (f.type.isRef() || f.type.cnst && f.type.isScalar()) trivialDefault = false;
        }
        r.trivialDefault = trivialDefault;
        r.trivialCopy = trivialCopy;
        r.trivialDtor = trivialDtor;
        for (var c : r.ctors) {
            var k = implicitKind.get(c);
            if (k == null) continue;
            if (k == DEFAULT && trivialDefault || (k == COPY || k == MOVE) && trivialCopy) trivialFns.add(c);
        }
        for (var f : r.methods.getOrDefault("operator=", List.of())) {
            var k = implicitKind.get(f);
            if (k != null && trivialCopy) trivialFns.add(f);
        }
        if (r.dtor != null && implicitKind.containsKey(r.dtor) && trivialDtor) trivialFns.add(r.dtor);
    }

    boolean trivialDefault(Record r) {
        return !r.complete || r.trivialDefault;
    }

    Ir.@Nullable Func dtorOf(Record r) {
        if (!r.complete && r.template != null) cx.tm.complete(r);
        if (r.dtor == null || r.trivialDtor && implicitKind.containsKey(r.dtor)) return null;
        if (r.dtor.isDeleted) return null;
        return r.dtor;
    }

    boolean isAggregate(CType t) {
        if (t.isArray()) return true;
        if (!t.isRecord() || t.rec == null) return false;
        var r = t.rec;
        if (r.lambda) return false;
        for (var c : r.ctors) {
            if (!implicitKind.containsKey(c) || !c.isDefaulted) return false;
        }
        if (r.userCtor && !allDefaulted(r)) return false;
        if (r.polymorphic) return false;
        for (var b : r.bases) {
            if (b.isVirtual || b.access != Cxx.PUBLIC) return false;
        }
        for (var f : r.fields) {
            if (f.name.startsWith("$")) continue;
            if (f.access != Cxx.PUBLIC && f.access != 0) return false;
        }
        return true;
    }

    private boolean allDefaulted(Record r) {
        for (var c : r.ctors) {
            if (!c.isDefaulted) return false;
        }
        return true;
    }

    private void buildSlots(Record r) {
        r.vtable.clear();
        if (r.primary != null) r.vtable.addAll(r.primary.rec.vtable);
        var own = new ArrayList<Ir.Func>();
        if (r.dtor != null && r.dtor.isVirtual) own.add(r.dtor);
        for (var l : r.methods.values()) {
            for (var m : l) {
                if (m.isVirtual) own.add(m);
            }
        }
        for (var m : own) {
            var replaced = false;
            for (var i = 0; i < r.vtable.size(); i++) {
                if (overrides(m, r.vtable.get(i))) {
                    r.vtable.set(i, m);
                    if (!replaced) m.vslot = i;
                    replaced = true;
                }
            }
            if (!replaced) {
                m.vslot = r.vtable.size();
                r.vtable.add(m);
            }
        }
    }

    private void buildVtables(Record r) {
        r.vtables.clear();
        subobjectTables(r, r, 0, new ArrayList<>(), null, null);
        var abstractClass = false;
        for (var o : r.vtables) {
            var vt = (Vtable) o;
            for (var e : vt.entries) {
                if (e == null || e.isPure) abstractClass = true;
            }
        }
        r.isAbstract = abstractClass;
        r.vtableId = r.vtables.isEmpty() ? 0 : ((Vtable) r.vtables.get(0)).id;
    }

    private void subobjectTables(Record complete, Record y, long offset, List<Record.Base> path, Record.@Nullable Base via, @Nullable Record parent) {
        if (y.polymorphic && (via == null || parent == null || parent.primary != via)) {
            var vt = new Vtable(complete, offset, ++vtableIds, y);
            for (var g : y.vtable) {
                var found = finalOverrider(complete, path, g);
                var f = (Ir.Func) found[0];
                var oz = (long) found[1];
                vt.entries.add(f.isPure && !f.defined ? null : f);
                vt.adjust.add(offset - oz);
            }
            complete.vtables.add(vt);
        }
        for (var b : y.bases) {
            var p = new ArrayList<>(path);
            p.add(b);
            subobjectTables(complete, b.rec, offset + b.offset, p, b, y);
        }
    }

    private Object[] finalOverrider(Record complete, List<Record.Base> path, Ir.Func g) {
        var classes = new ArrayList<Record>();
        var offsets = new ArrayList<Long>();
        classes.add(complete);
        offsets.add(0L);
        long off = 0;
        for (var b : path) {
            off += b.offset;
            classes.add(b.rec);
            offsets.add(off);
        }
        for (var k = 0; k < classes.size(); k++) {
            var x = classes.get(k);
            if (x.dtor != null && overrides(x.dtor, g)) return new Object[]{ x.dtor, offsets.get(k) };
            for (var l : x.methods.values()) {
                for (var m : l) {
                    if (m.isVirtual && (m == g || overrides(m, g))) return new Object[]{ m, offsets.get(k) };
                }
            }
        }
        return new Object[]{ g, offsets.get(offsets.size() - 1) };
    }

    void setVptrs(Record r, E thisPtr, List<S> out, Token tok) {
        for (var o : r.vtables) {
            var vt = (Vtable) o;
            out.add(Cxx.exprStmt(Cxx.lua("@vptr", CType.VOID, tok, thisPtr, sema.iconst(vt.offset, CType.LONG, tok), sema.iconst(vt.id, CType.LONG, tok))));
        }
        if (!r.vtables.isEmpty()) r.vtableUsed = true;
    }

    boolean finish() {
        var before = cx.pending.size();
        var added = false;
        for (var r : new ArrayList<>(polymorphic)) {
            if (!r.vtableUsed) continue;
            for (var o : r.vtables) {
                for (var f : ((Vtable) o).entries) {
                    if (f == null) continue;
                    if (!f.used || f.isDefaulted && f.body == null || !f.bodyAnalysed && f.syntax != null) {
                        var wasUsed = f.used && f.body != null;
                        cx.use(f, f.tok);
                        f.used = true;
                        if (!wasUsed) added = true;
                    }
                }
            }
        }
        return added || cx.pending.size() > before;
    }

    E thisPtr(Record r, Token tok) {
        var t = mk(Op.THIS, CType.ptr(CType.record(r)), tok);
        return t;
    }

    static E mk(Op op, CType t, Token tok) {
        return new E(op, t, tok);
    }

    E thisObj(Record r, Token tok) {
        var d = mk(Op.DEREF, CType.record(r), tok);
        d.a = thisPtr(r, tok);
        d.lvalue = true;
        return d;
    }

    E basePtr(E ptr, Record.Base b, Token tok) {
        if (b.offset == 0) {
            var c = mk(Op.CAST, CType.ptr(CType.record(b.rec)), tok);
            c.a = ptr;
            return c;
        }
        var u = mk(Op.UPCAST, CType.ptr(CType.record(b.rec)), tok);
        u.a = ptr;
        u.i = b.offset;
        return u;
    }

    void ctorPrologue(Ir.Func f, Ast.FuncDef fd, List<S> out) {
        var r = Objects.requireNonNull(f.owner);
        var tok = fd.tok;
        Map<Record.Base, Ast.MemInit> baseInits = new IdentityHashMap<>();
        Map<String, Ast.MemInit> fieldInits = new HashMap<>();
        for (var mi : fd.inits) {
            var lastPart = Cxx.last(mi.name);
            var id = lastPart.id;
            if (mi.name.parts.size() == 1 && lastPart.targs == null && cx.scopeOf(r).names.get(id) instanceof Record.Field fld && fld.owner == r) {
                if (fieldInits.containsKey(id)) diags.error(mi.tok, "multiple initializations given for non-static member '" + id + "'");
                fieldInits.put(id, mi);
                continue;
            }
            if (mi.name.parts.size() == 1 && cx.scopeOf(r).names.get(id) instanceof CxxClass.AnonMember am) {
                fieldInits.put(am.field.name, mi);
                continue;
            }
            var named = cx.resolveParts(mi.name, mi.name.parts.size(), false);
            if (named == null && !diags.lenient) {
                diags.error(lastPart.tok, "member initializer '" + id + "' does not name a non-static data member or base class");
                continue;
            }
            var t = cx.typeOf(named, mi.tok);
            if (t.rec == r) {
                if (fd.inits.size() > 1) diags.error(mi.tok, "an initializer for a delegating constructor must appear alone");
                var args = args(mi);
                var c = cx.ex.constructAt(thisPtr(r, tok), CType.record(r), args, mi.braces, mi.tok);
                if (c != null) out.add(Cxx.exprStmt(cx.fullExpr(c)));
                return;
            }
            Record.Base base = null;
            if (t.rec != null) {
                for (var b : r.bases) {
                    if (b.rec == t.rec) base = b;
                }
            }
            if (base == null) {
                if (!t.isError()) {
                    diags.error(lastPart.tok, "member initializer '" + id + "' does not name a non-static data member or base class");
                }
                continue;
            }
            baseInits.put(base, mi);
        }
        for (var b : r.bases) {
            var mi = baseInits.get(b);
            var bt = CType.record(b.rec);
            E c;
            if (mi != null) {
                c = cx.ex.constructAt(basePtr(thisPtr(r, tok), b, tok), bt, args(mi), mi.braces, mi.tok);
            } else {
                var d = cx.ex.defaultInit(bt, tok);
                c = d == null ? null : initAtPlan(basePtr(thisPtr(r, tok), b, tok), d, bt, tok);
            }
            if (c != null) out.add(Cxx.exprStmt(cx.fullExpr(c)));
            registerPartial(bt, basePtr(thisPtr(r, tok), b, tok), out, tok);
        }
        setVptrs(r, thisPtr(r, tok), out, tok);
        for (var fld : r.fields) {
            if (fld.name.startsWith("$")) continue;
            if (fld.name.isEmpty() && !fld.anonymous) continue;
            var mi = fieldInits.get(fld.name);
            if (fld.anonymous) {
                for (var e : fieldInits.entrySet()) {
                    if (cx.scopeOf(r).names.get(e.getKey()) instanceof AnonMember am && am.anon == fld) {
                        var lv = anonAccess(thisObj(r, tok), am, tok);
                        var s = memberInit(lv, am.field, e.getValue(), tok);
                        if (s != null) out.add(s);
                    }
                }
                continue;
            }
            var lv = sema.fieldAccess(thisObj(r, tok), fld, tok);
            var s = memberInit(lv, fld, mi, tok);
            if (s != null) out.add(s);
            if (Cxx.baseElem(fld.type).isRecord()) registerPartial(fld.type, cx.addressOf(sema.fieldAccess(thisObj(r, tok), fld, tok), tok), out, tok);
        }
    }

    private void registerPartial(CType t, E addr, List<S> out, Token tok) {
        var et = Cxx.baseElem(t);
        if (!et.isRecord() || et.rec == null) return;
        var d = dtorOf(et.rec);
        if (d == null) return;
        cx.use(d, tok);
        var count = t.isArray() ? Cxx.elemCount(t) : 0;
        out.add(Cxx.exprStmt(Cxx.lua("@cspush", CType.VOID, tok, cx.funcRef(d, tok), addr, sema.iconst(count, CType.LONG, tok))));
        cx.addCleanup(Cxx.lua("@cspop", CType.VOID, tok));
    }

    E anonAccess(E obj, AnonMember am, Token tok) {
        var cur = sema.fieldAccess(obj, am.anon, tok);
        for (var p : am.path) cur = sema.fieldAccess(cur, p, tok);
        return sema.fieldAccess(cur, am.field, tok);
    }

    private List<E> args(Ast.MemInit mi) {
        var out = new ArrayList<E>();
        for (var a : mi.args) {
            if (a instanceof Ast.PackExpansion pe) {
                out.addAll(cx.ex.expandPack(pe));
            } else if (a instanceof Ast.InitList il && !mi.braces) {
                out.add(cx.ex.bracedArg(il));
            } else {
                out.add(sema.expr(a));
            }
        }
        return out;
    }

    private E initAtPlan(E addr, E ctor, CType t, Token tok) {
        var plan = new Ir.Init();
        Cxx.setPlan(plan, ctor);
        return Cxx.initAt(addr, plan, t, tok);
    }

    private @Nullable S memberInit(E lv, Record.Field fld, Ast.@Nullable MemInit mi, Token tok) {
        var t = fld.type;
        Ir.Init plan;
        if (mi != null) {
            var d = new Ast.Declarator(mi.tok);
            if (mi.braces) {
                var il = new Ast.InitList(mi.tok);
                for (var a : mi.args) il.items.add(new Ast.InitItem(a));
                d.init = il;
                d.braceInit = true;
            } else {
                d.parenInit = new ArrayList<>(mi.args);
            }
            plan = cx.initPlan(t, d, false, mi.tok, null);
        } else if (fld.defaultInit instanceof Ast.Declarator d) {
            plan = cx.initPlan(t, d, false, d.init != null ? d.init.tok : tok, null);
        } else {
            if (t.isRef()) {
                diags.error(tok, "constructor for '" + fld.owner.qualName + "' must explicitly initialize the reference member '" + fld.name + "'");
                return null;
            }
            var et = Cxx.baseElem(t);
            if (et.isRecord() && et.rec != null && !trivialDefault(et.rec)) {
                var c = cx.ex.defaultInit(et, tok);
                if (c == null) return null;
                if (t.isArray()) c.i = Cxx.elemCount(t);
                plan = new Ir.Init();
                plan.ctor = c;
            } else {
                return null;
            }
        }
        if (plan.isEmpty() && plan.after == null) return null;
        if (fld.bitWidth >= 0 && plan.expr != null) {
            var a = mk(Op.ASSIGN, lv.type.unqual(), tok);
            a.a = lv;
            a.b = plan.expr;
            return Cxx.exprStmt(a);
        }
        var addr = t.isArray() ? arrayStart(lv, tok) : cx.addressOf(lv, tok);
        return Cxx.exprStmt(Cxx.initAt(addr, plan, t, tok));
    }

    private E arrayStart(E lv, Token tok) {
        var a = mk(Op.ADDR, CType.ptr(lv.type), tok);
        a.a = lv;
        return a;
    }

    void dtorPrologue(Ir.Func f, List<S> out) {
        var r = Objects.requireNonNull(f.owner);
        var tok = f.tok;
        setVptrs(r, thisPtr(r, tok), out, tok);
        for (var b : r.bases) {
            var d = dtorOf(b.rec);
            if (d == null) continue;
            cx.use(d, tok);
            cx.addCleanup(cx.ex.dtorCall(d, basePtr(thisPtr(r, tok), b, tok), 0, tok));
        }
        for (var fld : r.fields) {
            if (fld.name.startsWith("$") || fld.bitWidth >= 0) continue;
            var et = Cxx.baseElem(fld.type);
            if (!et.isRecord() || et.rec == null) continue;
            var d = dtorOf(et.rec);
            if (d == null) continue;
            cx.use(d, tok);
            var lv = sema.fieldAccess(thisObj(r, tok), fld, tok);
            E addr = fld.type.isArray() ? firstElement(lv, tok) : cx.addressOf(lv, tok);
            cx.addCleanup(cx.ex.dtorCall(d, addr, fld.type.isArray() ? Cxx.elemCount(fld.type) : 0, tok));
        }
    }

    private E firstElement(E lv, Token tok) {
        var e = lv;
        var t = lv.type;
        while (t.isArray()) {
            var a = mk(Op.ADDR, CType.ptr(t.elem()), tok);
            a.a = e;
            a.implicit = true;
            t = t.elem();
            if (!t.isArray()) return a;
            var d = mk(Op.DEREF, t, tok);
            d.a = a;
            d.lvalue = true;
            e = d;
        }
        return cx.addressOf(lv, tok);
    }

    void buildDefaulted(Ir.Func f) {
        if (f.body != null || !building.add(f)) return;
        var r = Objects.requireNonNull(f.owner);
        var kind = implicitKind.get(f);
        if (kind == null) kind = f.isDtor ? -1 : f.params.isEmpty() ? DEFAULT : copyKind(r, f) == 2 ? (f.isCtor ? MOVE : MOVE_ASSIGN) : (f.isCtor ? COPY : COPY_ASSIGN);
        final var k = kind;
        var saved = cx.enterNested();
        var old = sema.scope;
        sema.scope = cx.scopeOf(r);
        try {
            sema.analyzeBodyWith(f, f.tok, () -> {
                var body = new S(SOp.BLOCK, f.tok);
                var cs = cx.pushCleanup(CleanupScope.FUNC);
                try {
                    if (k == -1) {
                        dtorPrologue(f, body.body);
                    } else if (k == INHERITED) {
                        inheritedCtorBody(f, r, body.body);
                    } else if (k == DEFAULT) {
                        var fd = new Ast.FuncDef(f.tok, new Ast.DeclSpec(f.tok), new Ast.Declarator(f.tok));
                        ctorPrologue(f, fd, body.body);
                    } else if (k == EQ_OP || k == CMP_OP) {
                        var other = f.params.isEmpty() ? thisObj(r, f.tok) : cx.varRef(f.params.get(0), f.tok);
                        compareBody(f, r, thisObj(r, f.tok), other, k == CMP_OP, body.body);
                    } else if (k == COPY || k == MOVE) {
                        copyCtorBody(f, r, k == MOVE, body.body);
                    } else {
                        assignBody(f, r, k == MOVE_ASSIGN, body.body);
                    }
                } finally {
                    cx.popCleanup(cs, body);
                }
                return body;
            });
        } finally {
            sema.scope = old;
            cx.leaveNested(saved);
            building.remove(f);
        }
        f.defined = true;
        f.bodyAnalysed = true;
    }

    void buildDefaultedFriend(Ir.Func f) {
        if (f.body != null || f.params.size() != 2) return;
        var cmp = f.name.equals("operator<=>");
        if (!cmp && !f.name.equals("operator==")) return;
        var t = f.params.get(0).type;
        if (t.isRef()) t = t.elem();
        if (!t.isRecord() || t.rec == null) return;
        if (!building.add(f)) return;
        var r = t.rec;
        var saved = cx.enterNested();
        var old = sema.scope;
        sema.scope = cx.scopeOf(r);
        try {
            sema.analyzeBodyWith(f, f.tok, () -> {
                var body = new S(SOp.BLOCK, f.tok);
                var cs = cx.pushCleanup(CleanupScope.FUNC);
                try {
                    compareBody(f, r, cx.varRef(f.params.get(0), f.tok), cx.varRef(f.params.get(1), f.tok), cmp, body.body);
                } finally {
                    cx.popCleanup(cs, body);
                }
                return body;
            });
        } finally {
            sema.scope = old;
            cx.leaveNested(saved);
            building.remove(f);
        }
        f.defined = true;
        f.bodyAnalysed = true;
    }

    private List<E[]> comparedParts(Record r, E lhs, E rhs, Token tok) {
        var parts = new ArrayList<E[]>();
        for (var b : r.bases) parts.add(new E[]{ cx.ex.toBase(lhs, List.of(b)), cx.ex.toBase(rhs, List.of(b)) });
        for (var fld : r.fields) {
            if (fld.name.startsWith("$") || fld.name.isEmpty()) continue;
            var l = sema.fieldAccess(lhs, fld, tok);
            var rr = sema.fieldAccess(rhs, fld, tok);
            if (fld.type.isArray() && fld.type.len > 0) {
                for (long i = 0; i < fld.type.len; i++) parts.add(new E[]{ element(l, i, tok), element(rr, i, tok) });
            } else {
                parts.add(new E[]{ l, rr });
            }
        }
        return parts;
    }

    private void compareBody(Ir.Func f, Record r, E lhs, E rhs, boolean threeWay, List<S> out) {
        var tok = f.tok;
        var parts = comparedParts(r, lhs, rhs, tok);
        if (!threeWay) {
            E acc = null;
            for (var p : parts) {
                var c = sema.toCondition(sema.rv(cx.ex.binaryOp("==", p[0], p[1], tok)), tok);
                acc = acc == null ? c : sema.arithBinary(Op.LAND, "&&", acc, c, tok);
            }
            var ret = new S(SOp.RETURN, tok);
            ret.e = cx.fullExpr(cx.conv.convert(acc == null ? sema.iconst(1, CType.BOOL, tok) : acc, CType.BOOL, null, tok));
            out.add(ret);
            return;
        }
        var cmps = new ArrayList<E>();
        var category = 0;
        for (var p : parts) {
            var c = cx.ex.binaryOp("<=>", p[0], p[1], tok);
            cmps.add(c);
            var name = c.type.isRecord() && c.type.rec != null ? c.type.rec.name : "";
            if (name.equals("weak_ordering")) category = Math.max(category, 1);
            if (name.equals("partial_ordering")) category = Math.max(category, 2);
        }
        var ord = cx.tm.instantiateStdClass(category == 2 ? "partial_ordering" : category == 1 ? "weak_ordering" : "strong_ordering", tok);
        if (ord == null) {
            diags.error(tok, "cannot default 'operator<=>' because type 'std::strong_ordering' was not found; include <compare>");
            return;
        }
        if (Cxx.containsAuto(f.ret())) f.type = f.type.withReturn(CType.record(ord));
        var rt = f.ret().unqual();
        cx.noteNrvo(f, null);
        for (var c : cmps) {
            var v = cx.hiddenLocal("cmp", rt, tok);
            v.init = new Ir.Init();
            Cxx.setPlan(v.init, cx.ex.copyInit(rt, c, tok));
            cx.endFull(v.init);
            var d = new S(SOp.DECL, tok);
            d.var = v;
            out.add(d);
            var test = new S(SOp.IF, tok);
            test.e = cx.fullExpr(sema.toCondition(sema.rv(cx.ex.binaryOp("!=", cx.varRef(v, tok), sema.iconst(0, CType.INT, tok), tok)), tok));
            var ret = new S(SOp.RETURN, tok);
            ret.e = cx.fullExpr(cx.ex.copyInit(rt, cx.varRef(v, tok), tok));
            test.s1 = ret;
            out.add(test);
        }
        var ret = new S(SOp.RETURN, tok);
        ret.e = cx.fullExpr(cx.ex.construct(rt, List.of(sema.iconst(0, CType.INT, tok)), tok, true, tok));
        out.add(ret);
    }

    private void copyCtorBody(Ir.Func f, Record r, boolean move, List<S> out) {
        var tok = f.tok;
        var other = cx.varRef(f.params.get(0), tok);
        for (var b : r.bases) {
            var src = cx.ex.toBase(other, List.of(b));
            if (move) src = cx.ex.asXvalue(src);
            var c = cx.ex.copyInit(CType.record(b.rec), src, tok);
            out.add(Cxx.exprStmt(cx.fullExpr(initAtPlan(basePtr(thisPtr(r, tok), b, tok), c, CType.record(b.rec), tok))));
        }
        setVptrs(r, thisPtr(r, tok), out, tok);
        for (var fld : r.fields) {
            if (fld.name.startsWith("$") || fld.name.isEmpty() && !fld.anonymous) continue;
            var dst = sema.fieldAccess(thisObj(r, tok), fld, tok);
            var src = sema.fieldAccess(other, fld, tok);
            if (move && !fld.type.isRef()) src = cx.ex.asXvalue(src);
            copyMember(dst, src, fld, out, tok, false);
        }
    }

    private void assignBody(Ir.Func f, Record r, boolean move, List<S> out) {
        var tok = f.tok;
        var other = cx.varRef(f.params.get(0), tok);
        for (var b : r.bases) {
            var src = cx.ex.toBase(other, List.of(b));
            if (move) src = cx.ex.asXvalue(src);
            var dst = cx.ex.toBase(thisObj(r, tok), List.of(b));
            out.add(Cxx.exprStmt(cx.fullExpr(cx.ex.assignValue(dst, src, tok))));
        }
        for (var fld : r.fields) {
            if (fld.name.startsWith("$") || fld.name.isEmpty() && !fld.anonymous) continue;
            var dst = sema.fieldAccess(thisObj(r, tok), fld, tok);
            var src = sema.fieldAccess(other, fld, tok);
            if (move) src = cx.ex.asXvalue(src);
            copyMember(dst, src, fld, out, tok, true);
        }
        var ret = new S(SOp.RETURN, tok);
        ret.e = thisObj(r, tok);
        out.add(ret);
    }

    private void copyMember(E dst, E src, Record.Field fld, List<S> out, Token tok, boolean assign) {
        var t = fld.type;
        if (fld.anonymous || t.isUnion() || t.isArray() && !Cxx.baseElem(t).isRecord()
            || t.isRecord() && t.rec != null && t.rec.trivialCopy) {
            if (t.isRecord() && !t.isUnion() && !fld.anonymous && !assign) {
                var c = cx.ex.copyInit(t.unqual(), src, tok);
                out.add(Cxx.exprStmt(cx.fullExpr(initAtPlan(cx.addressOf(dst, tok), c, t, tok))));
                return;
            }
            out.add(Cxx.exprStmt(Cxx.lua("@memcpy", CType.VOID, tok, addrOfAny(dst, tok), addrOfAny(src, tok), sema.iconst(t.size(), CType.LONG, tok))));
            return;
        }
        if (t.isRef()) {
            if (assign) return;
            var plan = new Ir.Init();
            plan.expr = cx.deref(addressAsRef(src));
            out.add(Cxx.exprStmt(Cxx.initAt(cx.addressOf(dst, tok), plan, t, tok)));
            return;
        }
        if (t.isArray()) {
            var n = t.len;
            for (long i = 0; i < n; i++) {
                var di = element(dst, i, tok);
                var si = element(src, i, tok);
                if (src.xvalue) si = cx.ex.asXvalue(si);
                var ef = new Record.Field(fld.name, t.elem(), fld.tok, fld.owner);
                copyMember(di, si, ef, out, tok, assign);
            }
            return;
        }
        if (t.isRecord()) {
            if (assign) {
                out.add(Cxx.exprStmt(cx.fullExpr(cx.ex.assignValue(dst, src, tok))));
            } else {
                var c = cx.ex.copyInit(t.unqual(), src, tok);
                out.add(Cxx.exprStmt(cx.fullExpr(initAtPlan(cx.addressOf(dst, tok), c, t, tok))));
            }
            return;
        }
        var a = mk(Op.ASSIGN, dst.type.unqual(), tok);
        a.a = dst;
        a.b = sema.rv(src);
        out.add(Cxx.exprStmt(a));
    }

    private E addressAsRef(E memberOfRefType) {
        var m = memberOfRefType;
        if (m.op == Op.DEREF && m.a != null && m.a.type.isRef()) return m.a;
        return m;
    }

    private E addrOfAny(E lv, Token tok) {
        var a = mk(Op.ADDR, CType.ptr(lv.type), tok);
        a.a = lv;
        return a;
    }

    private E element(E arr, long i, Token tok) {
        var p = sema.rv(arr);
        var idx = sema.binaryOp("+", p, sema.iconst(i, CType.LONG, tok), tok);
        return sema.deref(idx, tok);
    }

    void outOfClassMember(Record r, Ast.FuncDef fd, @Nullable Scope bindings) {
        var d = fd.decl;
        var lastPart = Cxx.last(Objects.requireNonNull(d.name));
        var cs = bindings != null ? bindings : cx.scopeOf(r);
        if (!r.complete && r.template != null) cx.tm.complete(r);
        if (!r.complete) {
            diags.error(lastPart.tok, "incomplete type '" + r.qualName + "' named in nested name specifier");
            return;
        }
        if (r.template instanceof Template && bindings == null && cx.tm.isTemplatePattern(r)) return;
        var base = cx.inScope(cs, () -> sema.baseType(fd.spec, false));
        var t = cx.inScope(cs, () -> sema.applyDeclarator(base, d, true));
        if (!t.isFunc()) {
            diags.error(d.tok, "expected ';' after top level declarator");
            return;
        }
        var name = lastPart.id;
        var inj = injectedName(r);
        var isCtor = name.equals(inj) || name.equals(r.name);
        var isDtor = name.startsWith("~");
        List<Ir.Func> cands;
        CType convType = null;
        if (lastPart.convType != null) {
            convType = cx.inScope(cs, () -> sema.typeName(Objects.requireNonNull(lastPart.convType)));
            cands = r.conversions;
        } else {
            cands = methodsNamed(r, isCtor ? null : isDtor ? "~" : name, false);
        }
        Ir.Func f = null;
        for (var g : cands) {
            if (implicitKind.containsKey(g) && !g.isDefaulted) continue;
            if (Cxx.sameParams(g.type, t) && (convType == null || g.ret().equals(convType))) f = g;
        }
        if (f == null) {
            diags.error(lastPart.tok, "out-of-line definition of '" + name + "' does not match any declaration in '" + r.qualName + "'");
            return;
        }
        if (implicitKind.containsKey(f) && f.syntax == null && !d.isDefault) {
            diags.error(lastPart.tok, "definition of implicitly declared " + (isDtor ? "destructor" : "copy constructor"));
            return;
        }
        if (f.syntax != null || f.defined && !f.isPure && !f.isDefaulted && f.body != null) {
            diags.error(lastPart.tok, "redefinition of '" + name + "'");
            return;
        }
        var defaults = new ArrayList<>(f.defaults);
        cx.setParams(f, Objects.requireNonNull(d.funcPart()), f.type);
        for (var i = 0; i < f.defaults.size() && i < defaults.size(); i++) {
            if (f.defaults.get(i) == null) f.defaults.set(i, defaults.get(i));
        }
        f.defined = true;
        if (d.isDefault) {
            f.isDefaulted = true;
            f.bodyAnalysed = true;
            implicitKind.put(f, f.isDtor ? -1 : f.params.isEmpty() ? DEFAULT : copyKind(r, f) == 2 ? (f.isCtor ? MOVE : MOVE_ASSIGN) : (f.isCtor ? COPY : COPY_ASSIGN));
            return;
        }
        f.syntax = fd;
        f.bodyAnalysed = false;
        f.system = sema.isSystem(fd.tok);
        cx.funcScope.put(f, cs);
        if (cx.isLazy(f)) {
            if (f.used) cx.pending.add(f);
            return;
        }
        cx.analyzeFunc(f);
    }

    void completeAggregate(Ir.Init plan, CType t, long offset, Token tok) {
        if (t.isArray()) {
            var et = t.elem();
            if (!Cxx.baseElem(et).isRecord()) return;
            var es = et.size();
            for (long i = 0; i < Math.max(0, t.len); i++) {
                var start = offset + i * es;
                var cover = coverage(plan, start, es);
                if (cover == 0) {
                    addDefault(plan, et, start, tok, null);
                } else if (cover == 1 && (et.isRecord() || et.isArray())) {
                    completeAggregate(plan, et, start, tok);
                }
            }
            return;
        }
        if (!t.isRecord() || t.rec == null || t.isUnion()) return;
        var r = t.rec;
        for (var fld : r.fields) {
            if (fld.name.isEmpty() && !fld.anonymous || fld.bitWidth >= 0) continue;
            var start = offset + fld.offset;
            var size = Math.max(1, fld.type.size());
            var cover = coverage(plan, start, size);
            if (cover == 0) {
                addDefault(plan, fld.type, start, tok, fld);
            } else if (cover == 1 && (fld.type.isRecord() && isAggregate(fld.type) || fld.type.isArray())) {
                completeAggregate(plan, fld.type, start, tok);
            }
        }
    }

    private static int coverage(Ir.Init plan, long start, long size) {
        var any = false;
        for (var el : plan.elems) {
            var es = el.units != null ? el.units.length : Math.max(1, el.type.size());
            if (el.offset == start && el.type.size() == size && el.units == null && (el.value == null || !el.type.isArray())) return 2;
            if (el.offset < start + size && el.offset + es > start) any = true;
        }
        return any ? 1 : 0;
    }

    private void addDefault(Ir.Init plan, CType t, long offset, Token tok, Record.@Nullable Field fld) {
        if (fld != null && fld.defaultInit instanceof Ast.Declarator d) {
            var p = cx.initPlan(t, d, false, tok, null);
            if (p.ctor != null) {
                plan.elems.add(new Ir.Elem(offset, t, p.ctor, null));
            } else if (p.expr != null) {
                plan.elems.add(new Ir.Elem(offset, t, p.expr, null));
            } else {
                for (var el : p.elems) {
                    var ne = new Ir.Elem(offset + el.offset, el.type, el.value, el.units);
                    ne.bitWidth = el.bitWidth;
                    ne.bitOffset = el.bitOffset;
                    plan.elems.add(ne);
                }
            }
            return;
        }
        var et = Cxx.baseElem(t);
        if (!et.isRecord() || et.rec == null) return;
        if (fld == null && isAggregate(t) && t.isRecord()) {
            completeAggregate(plan, t, offset, tok);
            return;
        }
        if (trivialDefault(et.rec)) {
            if (isAggregate(et) && et.rec.hasDefaultMemberInits) {
                if (t.isArray()) {
                    for (long i = 0; i < Cxx.elemCount(t); i++) completeAggregate(plan, et, offset + i * et.size(), tok);
                } else {
                    completeAggregate(plan, et, offset, tok);
                }
            }
            return;
        }
        if (isAggregate(et) && !t.isArray()) {
            completeAggregate(plan, et, offset, tok);
            return;
        }
        var c = cx.ex.defaultInit(et, tok);
        if (c == null) return;
        if (t.isArray()) c.i = Cxx.elemCount(t);
        plan.elems.add(new Ir.Elem(offset, t.isArray() ? et : t, c, null));
    }

    List<Record.Field> bindableFields(Record r) {
        var out = new ArrayList<Record.Field>();
        for (var f : r.fields) {
            if (f.name.startsWith("$") || f.name.isEmpty()) continue;
            out.add(f);
        }
        if (out.isEmpty()) {
            for (var b : r.bases) {
                var inner = bindableFields(b.rec);
                if (!inner.isEmpty()) return inner;
            }
        }
        return out;
    }

    final List<Object[]> staticTempDtors = new ArrayList<>();
    boolean typeidUsed;
    boolean dyncastUsed;
    private final Map<Ir.Func, Ir.Func> inheritedFrom = new IdentityHashMap<>();
    private final Set<Record> inherited = Collections.newSetFromMap(new IdentityHashMap<>());
    static final int INHERITED = 5;
    static final int EQ_OP = 6;
    static final int CMP_OP = 7;

    void finishLambda(Record r) {
        r.complete = true;
        r.beingDefined = false;
        declareImplicit(r);
        r.ctors.removeIf(c -> implicitKind.get(c) != null && implicitKind.get(c) == DEFAULT);
        triviality(r);
    }

    void inheritCtors(Record r) {
        var base = r.inheritsCtors;
        if (base == null || !inherited.add(r)) return;
        for (var bc : new ArrayList<>(base.ctors)) {
            if (implicitKind.containsKey(bc) && bc.syntax == null) continue;
            if (copyKind(base, bc) != 0 || bc.params.isEmpty()) continue;
            var dup = false;
            for (var c : r.ctors) {
                if (Cxx.sameParams(c.type, bc.type) && !implicitKind.containsKey(c)) dup = true;
            }
            if (dup) continue;
            var f = implicitMember(r, injectedName(r), bc.type, INHERITED);
            f.isCtor = true;
            f.isExplicit = bc.isExplicit;
            f.access = bc.access;
            for (var i = 0; i < f.params.size() && i < bc.params.size(); i++) {
                f.defaults.set(i, i < bc.defaults.size() ? bc.defaults.get(i) : null);
            }
            inheritedFrom.put(f, bc);
            r.ctors.add(f);
        }
    }

    private void inheritedCtorBody(Ir.Func f, Record r, List<S> out) {
        var tok = f.tok;
        var bc = Objects.requireNonNull(inheritedFrom.get(f));
        for (var b : r.bases) {
            E c;
            if (b.rec == bc.owner) {
                var args = new ArrayList<E>();
                for (var p : f.params) {
                    var a = cx.varRef(p, tok);
                    args.add(p.type.isRef() && p.type.k == CType.K.RREF || p.type.isRecord() ? cx.ex.asXvalue(a) : a);
                }
                c = initAtPlan(basePtr(thisPtr(r, tok), b, tok), cx.ex.ctorExpr(bc, CType.record(b.rec), args, tok), CType.record(b.rec), tok);
            } else {
                var d = cx.ex.defaultInit(CType.record(b.rec), tok);
                c = d == null ? null : initAtPlan(basePtr(thisPtr(r, tok), b, tok), d, CType.record(b.rec), tok);
            }
            if (c != null) out.add(Cxx.exprStmt(cx.fullExpr(c)));
        }
        setVptrs(r, thisPtr(r, tok), out, tok);
        for (var fld : r.fields) {
            if (fld.name.startsWith("$") || fld.name.isEmpty()) continue;
            var lv = sema.fieldAccess(thisObj(r, tok), fld, tok);
            var s = memberInit(lv, fld, null, tok);
            if (s != null) out.add(s);
        }
    }

    String mangle(CType t) {
        var sb = new StringBuilder();
        mangleInto(t, sb);
        return sb.toString();
    }

    private void mangleInto(CType t, StringBuilder sb) {
        switch (t.k) {
            case VOID -> sb.append('v');
            case BOOL -> sb.append('b');
            case CHAR -> sb.append('c');
            case SCHAR -> sb.append('a');
            case UCHAR -> sb.append('h');
            case SHORT -> sb.append('s');
            case USHORT -> sb.append('t');
            case INT -> sb.append('i');
            case UINT -> sb.append('j');
            case LONG -> sb.append('l');
            case ULONG -> sb.append('m');
            case LLONG -> sb.append('x');
            case ULLONG -> sb.append('y');
            case INT128 -> sb.append('n');
            case UINT128 -> sb.append('o');
            case FLOAT -> sb.append('f');
            case DOUBLE -> sb.append('d');
            case LDOUBLE -> sb.append('e');
            case WCHAR -> sb.append('w');
            case CHAR8 -> sb.append("Du");
            case CHAR16 -> sb.append("Ds");
            case CHAR32 -> sb.append("Di");
            case NULLPTR -> sb.append("Dn");
            case PTR, REF, RREF -> {
                sb.append(t.k == CType.K.PTR ? 'P' : t.k == CType.K.REF ? 'R' : 'O');
                var e = t.elem();
                if (e.vol) sb.append('V');
                if (e.cnst) sb.append('K');
                mangleInto(e.unqual(), sb);
            }
            case ARRAY -> {
                sb.append('A').append(Math.max(0, t.len)).append('_');
                mangleInto(t.elem(), sb);
            }
            case FUNC -> {
                sb.append('F');
                mangleInto(t.elem(), sb);
                var ps = t.params == null ? new CType[0] : t.params;
                if (ps.length == 0) sb.append('v');
                for (var p : ps) mangleInto(p, sb);
                sb.append('E');
            }
            case RECORD -> mangleName(t.rec == null ? "?" : t.rec.qualName, t.rec, sb);
            case ENUM -> mangleName(t.en == null ? "?" : t.en.qualName, null, sb);
            default -> sb.append('?');
        }
    }

    private void mangleName(String qual, @Nullable Record r, StringBuilder sb) {
        var base = qual;
        String targs = null;
        if (r != null && r.template instanceof Template && r.targs != null) {
            var lt = qual.indexOf('<');
            if (lt >= 0) base = qual.substring(0, lt);
            var tsb = new StringBuilder("I");
            for (var a : r.targs) {
                if (a instanceof CType ct) {
                    mangleInto(ct, tsb);
                } else if (a instanceof CxxSyms.ConstVal cv) {
                    tsb.append('L');
                    mangleInto(cv.type, tsb);
                    tsb.append(cv.value < 0 ? "n" + -cv.value : Long.toString(cv.value)).append('E');
                } else if (a instanceof CxxSyms.Pack p) {
                    tsb.append('J');
                    for (var x : p.items) {
                        if (x instanceof CType ct) mangleInto(ct, tsb);
                    }
                    tsb.append('E');
                }
            }
            targs = tsb.append('E').toString();
        }
        var parts = new ArrayList<String>();
        for (var p : base.split("::")) parts.add(p);
        var std = parts.size() > 1 && parts.get(0).equals("std");
        if (std) parts.remove(0);
        if (parts.size() == 1 && !std) {
            sb.append(parts.get(0).length()).append(parts.get(0));
            if (targs != null) sb.append(targs);
            return;
        }
        if (parts.size() == 1) {
            sb.append("St").append(parts.get(0).length()).append(parts.get(0));
            if (targs != null) sb.append(targs);
            return;
        }
        sb.append('N');
        if (std) sb.append("St");
        for (var p : parts) sb.append(p.length()).append(p);
        if (targs != null) sb.append(targs);
        sb.append('E');
    }

    String demangled(CType t) {
        switch (t.k) {
            case PTR, REF, RREF -> {
                var e = t.elem();
                var inner = demangled(e.unqual());
                if (e.cnst) inner += " const";
                if (e.vol) inner += " volatile";
                return inner + (t.k == CType.K.PTR ? "*" : t.k == CType.K.REF ? "&" : "&&");
            }
            case RECORD -> {
                if (t.rec == null) return "?";
                var q = t.rec.qualName;
                return q.replace(">>", "> >");
            }
            case ENUM -> {
                return t.en == null ? "?" : t.en.qualName;
            }
            case NULLPTR -> {
                return "decltype(nullptr)";
            }
            default -> {
                return t.unqual().str(true, true);
            }
        }
    }
}
