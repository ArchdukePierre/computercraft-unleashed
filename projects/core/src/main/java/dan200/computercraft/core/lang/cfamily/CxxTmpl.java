// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.cfamily.CxxSyms.ConstVal;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Namespace;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Overload;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Pack;
import dan200.computercraft.core.lang.cfamily.CxxSyms.Template;
import dan200.computercraft.core.lang.cfamily.Ir.E;
import dan200.computercraft.core.lang.cfamily.Ir.Op;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

final class CxxTmpl {
    private static final Object FAILED = new Object();
    static final long PH = Long.MIN_VALUE / 2;

    private final Cxx cx;
    private final Sema sema;
    private final Diags diags;
    private final Map<Record, List<Template>> ctorTemplates = new IdentityHashMap<>();
    private final Map<Template, Record[]> placeholders = new IdentityHashMap<>();
    private final Map<Template, Record> ctadPlaceholders = new IdentityHashMap<>();
    private final Map<String, Record> dependentIds = new HashMap<>();
    private final Map<Record, Object[]> partialOf = new IdentityHashMap<>();
    private int depth;
    private int placeholderIds;

    CxxTmpl(Cxx cx) {
        this.cx = cx;
        this.sema = cx.sema;
        this.diags = cx.diags;
    }

    void declare(Ast.TemplateDecl td) {
        if (td.instantiation) {
            explicitInstantiation(td);
            return;
        }
        if (td.params.isEmpty()) {
            explicitSpecialization(td);
            return;
        }
        var d = td.decl;
        if (d instanceof Ast.SimpleDecl sd) {
            var rs = sd.spec.record;
            if (rs != null && sd.decls.isEmpty()) {
                var lastPart = rs.name == null ? null : Cxx.last(rs.name);
                if (lastPart == null) {
                    diags.error(td.tok, "declaration does not declare anything");
                    return;
                }
                if (lastPart.targs != null) {
                    partialSpecialization(td, sd, rs, lastPart);
                    return;
                }
                classTemplate(td, sd, rs, lastPart, sema.scope, null);
                return;
            }
            for (var decl : sd.decls) {
                if (decl.name == null) continue;
                if (decl.name.parts.size() > 1) {
                    var owner = classTemplateOfPrefix(decl.name);
                    if (owner != null) {
                        staticDefOfTemplate(owner, td, sd, decl);
                        continue;
                    }
                }
                if (decl.funcPart() != null) {
                    var one = new Ast.SimpleDecl(sd.tok, sd.spec);
                    one.decls.add(decl);
                    if (guide(td.params, sd.spec, decl, one)) continue;
                    functionTemplate(td, sd.spec, decl, one, null, scopeFor(decl.name), null);
                    continue;
                }
                variableTemplate(td, sd, decl);
            }
            return;
        }
        if (d instanceof Ast.FuncDef fd) {
            if (fd.decl.name != null && fd.decl.name.parts.size() > 1) {
                var owner = classTemplateOfPrefix(fd.decl.name);
                if (owner != null) {
                    memberDef(owner, fd, td.params);
                    return;
                }
            }
            if (fd.decl.name == null) {
                diags.error(fd.tok, "expected unqualified-id");
                return;
            }
            functionTemplate(td, fd.spec, fd.decl, fd, fd, scopeFor(fd.decl.name), null);
            return;
        }
        if (d instanceof Ast.Alias a) {
            var t = new Template(a.name, td.params, a, sema.scope, 'a');
            t.prefix = cx.prefixOf(sema.scope);
            sema.scope.names.put(a.name, t);
            return;
        }
        if (d instanceof Ast.Concept c) {
            concept(c);
            return;
        }
        if (d instanceof Ast.TemplateDecl) {
            return;
        }
        if (d instanceof Ast.Empty) return;
        diags.error(td.tok, "unsupported template declaration");
    }

    boolean guide(List<Ast.TemplateParam> params, Ast.DeclSpec spec, Ast.Declarator decl, Ast.SimpleDecl one) {
        var fp = decl.funcPart();
        if (fp == null || fp.trailing == null || spec.hasTypeSpec() || decl.name == null || decl.name.parts.size() != 1) return false;
        var o = sema.scope.names.get(Cxx.last(decl.name).id);
        if (!(o instanceof Template ct) || ct.kind != 'c') return false;
        ct.guides.add(new Template(ct.name, params, one, sema.scope, 'f'));
        return true;
    }

    private @Nullable Record ctadFromGuides(Template t, List<E> args, Token tok) {
        for (var g : t.guides) {
            var fp = declOf(g).funcPart();
            if (fp == null || fp.trailing == null) continue;
            if (fp.params.size() < args.size() && !fp.variadic && !hasPackParam(fp)) continue;
            List<Object> b;
            diags.muted++;
            var errors = diags.mutedErrors;
            try {
                b = deduceBindings(g, null, args);
                if (b != null && g.params.isEmpty()) {
                    var ok = fp.params.size() == args.size();
                    for (var i = 0; ok && i < args.size(); i++) {
                        var p = fp.params.get(i);
                        var pt = cx.inScope(g.scope, () -> sema.applyDeclarator(sema.baseType(p.spec, false), p.decl, false));
                        if (cx.conv.ics(args.get(i), pt).bad()) ok = false;
                    }
                    if (!ok) b = null;
                }
            } finally {
                diags.muted--;
                diags.mutedErrors = errors;
            }
            cx.temps.clear();
            if (b == null) continue;
            var bind = g.params.isEmpty() ? g.scope : partialBindings(g, b);
            var trailing = Objects.requireNonNull(fp.trailing);
            var rt = cx.inScope(bind, () -> sema.typeName(trailing));
            if (rt.isRecord() && rt.rec != null) return rt.rec;
        }
        return null;
    }

    private static boolean hasPackParam(Ast.DeclPart fp) {
        for (var p : fp.params) {
            if (p.decl.pack) return true;
        }
        return false;
    }

    private Scope scopeFor(Ast.Name n) {
        if (n.parts.size() > 1) {
            var owner = cx.resolveParts(n, n.parts.size() - 1, false);
            if (owner instanceof Namespace ns) return ns.scope;
        }
        return sema.scope;
    }

    void declareMember(Record r, Ast.TemplateDecl td) {
        var cs = cx.scopeOf(r);
        var d = td.decl;
        if (td.params.isEmpty()) {
            explicitSpecialization(td);
            return;
        }
        if (d instanceof Ast.SimpleDecl sd) {
            if (sd.spec.friend) return;
            var rs = sd.spec.record;
            if (rs != null && sd.decls.isEmpty()) {
                var lastPart = rs.name == null ? null : Cxx.last(rs.name);
                if (lastPart == null) return;
                if (lastPart.targs != null) {
                    partialSpecialization(td, sd, rs, lastPart);
                    return;
                }
                classTemplate(td, sd, rs, lastPart, cs, r);
                return;
            }
            for (var decl : sd.decls) {
                if (decl.name == null || decl.funcPart() == null) {
                    if (decl.name != null) variableTemplate(td, sd, decl);
                    continue;
                }
                var one = new Ast.SimpleDecl(sd.tok, sd.spec);
                one.decls.add(decl);
                functionTemplate(td, sd.spec, decl, one, null, cs, r);
            }
            return;
        }
        if (d instanceof Ast.FuncDef fd) {
            if (fd.spec.friend) {
                friendTemplate(r, td, fd);
                return;
            }
            functionTemplate(td, fd.spec, fd.decl, fd, fd, cs, r);
            return;
        }
        if (d instanceof Ast.Alias a) {
            var t = new Template(a.name, td.params, a, cs, 'a');
            t.owner = r;
            cs.names.put(a.name, t);
        }
    }

    private void friendTemplate(Record r, Ast.TemplateDecl td, Ast.FuncDef fd) {
        var t = functionTemplate(td, fd.spec, fd.decl, fd, fd, cx.namespaceScope(), null);
        if (t != null) {
            r.friends.add(t);
            t.bindings = cx.scopeOf(r);
        }
    }

    private void classTemplate(Ast.TemplateDecl td, Ast.SimpleDecl sd, Ast.RecordSpec rs, Ast.NamePart lastPart, Scope scope, @Nullable Record owner) {
        var name = lastPart.id;
        var existing = scope.names.get(name);
        if (existing instanceof Template et && et.isClass()) {
            if (rs.hasBody) {
                if (hasBody(et)) {
                    diags.error(lastPart.tok, "redefinition of '" + name + "'");
                    return;
                }
                et.decl = sd;
                et.params = mergeDefaults(et.params, td.params);
                for (var inst : new ArrayList<>(et.instances.values())) {
                    if (inst instanceof Record ir && !ir.complete) complete(ir);
                }
            } else {
                et.params = mergeDefaults(et.params, td.params);
            }
            return;
        }
        if (existing != null && !(existing instanceof Record) && !(existing instanceof Overload)) {
            diags.error(lastPart.tok, "redefinition of '" + name + "' as different kind of symbol");
            return;
        }
        var t = new Template(name, td.params, sd, scope, 'c');
        t.owner = owner;
        t.prefix = cx.prefixOf(scope);
        scope.names.put(name, t);
        scope.tags.put(name, t);
    }

    private static boolean hasBody(Template t) {
        if (t.decl instanceof Ast.SimpleDecl sd) return sd.spec.record != null && sd.spec.record.hasBody;
        if (t.decl instanceof Ast.FuncDef fd) return fd.body != null || fd.decl.isDefault || fd.decl.isDelete;
        return true;
    }

    private static List<Ast.TemplateParam> mergeDefaults(List<Ast.TemplateParam> old, List<Ast.TemplateParam> fresh) {
        if (old.size() != fresh.size()) return fresh;
        for (var i = 0; i < old.size(); i++) {
            var o = old.get(i);
            var n = fresh.get(i);
            if (n.defaultType == null && n.defaultValue == null && n.defaultTemplate == null) {
                n.defaultType = o.defaultType;
                n.defaultValue = o.defaultValue;
                n.defaultTemplate = o.defaultTemplate;
            }
        }
        return fresh;
    }

    private void partialSpecialization(Ast.TemplateDecl td, Ast.SimpleDecl sd, Ast.RecordSpec rs, Ast.NamePart lastPart) {
        var primary = primaryFor(Objects.requireNonNull(rs.name), lastPart);
        if (primary == null) return;
        var p = new Template(primary.name, td.params, sd, sema.scope, 'c');
        p.pattern = lastPart.targs;
        p.owner = primary.owner;
        p.prefix = primary.prefix;
        primary.partials.add(p);
    }

    private @Nullable Template primaryFor(Ast.Name n, Ast.NamePart lastPart) {
        Object o;
        if (n.parts.size() > 1) {
            var prefix = cx.resolveParts(n, n.parts.size() - 1, true);
            o = prefix == null ? null : cx.lookupQualified(prefix, lastPart.id);
        } else {
            o = cx.lookup(lastPart.id);
        }
        if (o instanceof Record r && r.template instanceof Template rt) o = rt;
        if (!(o instanceof Template t) || !t.isClass()) {
            diags.error(lastPart.tok, "no template named '" + lastPart.id + "'");
            return null;
        }
        return t;
    }

    private void explicitSpecialization(Ast.TemplateDecl td) {
        var d = td.decl;
        if (d instanceof Ast.SimpleDecl sd && sd.spec.record != null && sd.decls.isEmpty()) {
            var rs = sd.spec.record;
            var lastPart = rs.name == null ? null : Cxx.last(rs.name);
            if (lastPart == null || lastPart.targs == null) {
                diags.error(td.tok, "explicit specialization requires template arguments");
                return;
            }
            var primary = primaryFor(Objects.requireNonNull(rs.name), lastPart);
            if (primary == null) return;
            var args = completeArgs(primary, evalTargs(lastPart.targs, lastPart.tok), lastPart.tok, true);
            if (args == null) return;
            var k = key(args);
            primary.explicit.put(k, sd);
            primary.explicitScopes.put(k, sema.scope);
            var inst = primary.instances.get(k);
            if (inst instanceof Record ir && !ir.complete && !ir.beingDefined) {
                complete(ir);
            } else if (inst instanceof Record ir && ir.complete && rs.hasBody) {
                diags.error(lastPart.tok, "explicit specialization of '" + ir.qualName + "' after instantiation");
            }
            return;
        }
        Ast.Declarator decl;
        Ast.DeclSpec spec;
        if (d instanceof Ast.FuncDef fd) {
            decl = fd.decl;
            spec = fd.spec;
        } else if (d instanceof Ast.SimpleDecl sd && sd.decls.size() == 1) {
            decl = sd.decls.get(0);
            spec = sd.spec;
        } else {
            return;
        }
        if (decl.name == null || decl.funcPart() == null) {
            if (d instanceof Ast.SimpleDecl sd) cx.simpleDecl(sd, null);
            return;
        }
        var name = decl.name;
        var lastPart = Cxx.last(name);
        if (name.parts.size() > 1) {
            var owner = cx.resolveParts(name, name.parts.size() - 1, true);
            if (owner instanceof Record r && d instanceof Ast.FuncDef fd) {
                cx.cls.outOfClassMember(r, fd, null);
                return;
            }
            if (owner instanceof Namespace) {
                // Fall through to the function template in that namespace.
            } else {
                return;
            }
        }
        var o = name.parts.size() > 1 ? cx.resolveParts(name, name.parts.size(), true) : cx.lookup(lastPart.id);
        if (!(o instanceof Overload ov)) {
            diags.error(lastPart.tok, "no function template matches function template specialization '" + lastPart.id + "'");
            return;
        }
        var type = sema.applyDeclarator(sema.baseType(spec, false), decl, true);
        var explicitArgs = lastPart.targs == null ? null : evalTargs(lastPart.targs, lastPart.tok);
        for (var x : ov.fns) {
            if (!(x instanceof Template t)) continue;
            var bindings = deduceTypeBindings(t, explicitArgs, type);
            if (bindings == null) continue;
            var k = key(bindings);
            t.explicit.put(k, d);
            t.explicitScopes.put(k, sema.scope);
            var inst = t.instances.get(k);
            if (inst instanceof Ir.Func f && d instanceof Ast.FuncDef fd) {
                cx.setParams(f, Objects.requireNonNull(fd.decl.funcPart()), f.type);
                f.syntax = fd;
                f.defined = true;
                f.bodyAnalysed = false;
                cx.funcScope.put(f, sema.scope);
                if (f.used) cx.pending.add(f);
            }
            return;
        }
        diags.error(lastPart.tok, "no function template matches function template specialization '" + lastPart.id + "'");
    }

    private void explicitInstantiation(Ast.TemplateDecl td) {
        if (td.decl instanceof Ast.SimpleDecl sd && sd.spec.record != null && sd.spec.record.name != null) {
            var n = sd.spec.record.name;
            cx.resolveParts(n, n.parts.size(), true);
        }
    }

    private @Nullable Template functionTemplate(Ast.TemplateDecl td, Ast.DeclSpec spec, Ast.Declarator d, Ast.Decl decl,
                                                Ast.@Nullable FuncDef def, Scope scope, @Nullable Record owner) {
        var lastPart = Cxx.last(Objects.requireNonNull(d.name));
        var name = lastPart.convType != null ? "operator conversion" : lastPart.id;
        var isCtor = owner != null && name.equals(cx.cls.injectedName(owner));
        Overload ov = null;
        if (!isCtor) {
            var o = scope.names.get(name);
            if (o instanceof Overload eo) {
                ov = eo;
            } else if (o == null || o instanceof Record || o instanceof Template t0 && t0.isClass()) {
                ov = new Overload(name, owner);
                scope.names.put(name, ov);
            } else {
                diags.error(lastPart.tok, "redefinition of '" + name + "' as different kind of symbol");
                return null;
            }
        }
        var sig = signature(td.params, spec, d);
        List<?> list = isCtor ? ctorTemplates.computeIfAbsent(Objects.requireNonNull(owner), k -> new ArrayList<>()) : Objects.requireNonNull(ov).fns;
        for (var x : list) {
            if (x instanceof Template et && et.isFunc() && signature(et.params, specOf(et), declOf(et)).equals(sig)) {
                if (def != null) {
                    if (hasBody(et)) {
                        diags.error(lastPart.tok, "redefinition of '" + name + "'");
                        return et;
                    }
                    et.decl = def;
                    et.params = mergeDefaults(et.params, td.params);
                    for (var inst : et.instances.values()) {
                        if (inst instanceof Ir.Func f && f.syntax == null) {
                            cx.setParams(f, Objects.requireNonNull(def.decl.funcPart()), f.type);
                            f.syntax = def;
                            f.defined = true;
                            if (f.used && !f.bodyAnalysed) cx.pending.add(f);
                        }
                    }
                }
                return et;
            }
        }
        var t = new Template(name, td.params, decl, scope, 'f');
        t.owner = owner;
        t.prefix = cx.prefixOf(scope);
        if (isCtor) {
            ctorTemplates.computeIfAbsent(Objects.requireNonNull(owner), k -> new ArrayList<>()).add(t);
            owner.userCtor = true;
        } else {
            Objects.requireNonNull(ov).fns.add(t);
        }
        return t;
    }

    private static String signature(List<Ast.TemplateParam> params, Ast.DeclSpec spec, Ast.Declarator d) {
        var names = new HashMap<String, String>();
        for (var i = 0; i < params.size(); i++) {
            var pn = params.get(i).name;
            if (pn != null) names.put(pn, "#" + i);
        }
        var sb = new StringBuilder();
        sb.append(params.size()).append(':');
        specText(spec, names, sb);
        sb.append('|');
        var fp = d.funcPart();
        if (fp != null) {
            for (var p : fp.params) {
                specText(p.spec, names, sb);
                for (var part : p.decl.parts) sb.append(part.kind.name()).append(part.isConst ? "c" : "").append('/');
                if (p.decl.pack) sb.append("...");
                sb.append(',');
            }
            if (fp.isConst) sb.append("const");
        }
        return sb.toString();
    }

    private static void specText(Ast.DeclSpec s, Map<String, String> names, StringBuilder sb) {
        if (s.isConst) sb.append("const ");
        if (s.typeName != null) {
            for (var part : s.typeName.parts) {
                sb.append(names.getOrDefault(part.id, part.id));
                if (part.targs != null) {
                    sb.append('<');
                    for (var a : part.targs) {
                        if (a.type != null) specText(a.type.spec, names, sb);
                        for (var dp : a.type == null ? List.<Ast.DeclPart>of() : a.type.decl.parts) sb.append(dp.kind.name()).append('/');
                        if (a.expr != null) exprText(a.expr, names, sb, 0);
                        sb.append(',');
                    }
                    sb.append('>');
                }
                sb.append("::");
            }
        }
        sb.append(s.nInt).append(s.nChar).append(s.nLong).append(s.nShort).append(s.nUnsigned).append(s.nDouble).append(s.nFloat).append(s.nBool).append(s.autoType ? "a" : "");
    }

    private static void exprText(Ast.Expr e, Map<String, String> names, StringBuilder sb, int depth) {
        if (depth > 50) return;
        sb.append('(');
        if (e instanceof Ast.Ident id) {
            for (var part : id.name.parts) {
                sb.append(names.getOrDefault(part.id, part.id));
                if (part.targs != null) {
                    sb.append('<');
                    for (var a : part.targs) {
                        if (a.type != null) specText(a.type.spec, names, sb);
                        if (a.expr != null) exprText(a.expr, names, sb, depth + 1);
                        sb.append(',');
                    }
                    sb.append('>');
                }
                sb.append("::");
            }
        } else if (e instanceof Ast.Unary u) {
            sb.append(u.op).append(u.postfix ? "post" : "");
            exprText(u.e, names, sb, depth + 1);
        } else if (e instanceof Ast.Binary b) {
            exprText(b.l, names, sb, depth + 1);
            sb.append(b.op);
            exprText(b.r, names, sb, depth + 1);
        } else if (e instanceof Ast.Cond c) {
            exprText(c.c, names, sb, depth + 1);
            sb.append('?');
            if (c.a != null) exprText(c.a, names, sb, depth + 1);
            exprText(c.b, names, sb, depth + 1);
        } else if (e instanceof Ast.Call c) {
            exprText(c.fn, names, sb, depth + 1);
            for (var a : c.args) exprText(a, names, sb, depth + 1);
        } else if (e instanceof Ast.Member m) {
            exprText(m.base, names, sb, depth + 1);
            sb.append(m.arrow ? "->" : ".").append(m.member);
        } else if (e instanceof Ast.Cast c) {
            sb.append(c.kind).append(' ');
            specText(c.type.spec, names, sb);
            exprText(c.e, names, sb, depth + 1);
        } else if (e instanceof Ast.SizeOf so) {
            sb.append(so.align ? "alignof" : "sizeof");
            if (so.type != null) specText(so.type.spec, names, sb);
            if (so.e != null) exprText(so.e, names, sb, depth + 1);
        } else if (e instanceof Ast.SizeofPack sp) {
            sb.append("sizeof...").append(names.getOrDefault(sp.name.id(), sp.name.id()));
        } else {
            sb.append(e.getClass().getSimpleName()).append(' ').append(e.tok.text);
        }
        sb.append(')');
    }

    static Ast.DeclSpec specOf(Template t) {
        if (t.decl instanceof Ast.FuncDef fd) return fd.spec;
        if (t.decl instanceof Ast.SimpleDecl sd) return sd.spec;
        return new Ast.DeclSpec(t.decl.tok);
    }

    static Ast.Declarator declOf(Template t) {
        if (t.decl instanceof Ast.FuncDef fd) return fd.decl;
        if (t.decl instanceof Ast.SimpleDecl sd && !sd.decls.isEmpty()) return sd.decls.get(0);
        return new Ast.Declarator(t.decl.tok);
    }

    private void variableTemplate(Ast.TemplateDecl td, Ast.SimpleDecl sd, Ast.Declarator decl) {
        var name = Cxx.last(Objects.requireNonNull(decl.name)).id;
        var one = new Ast.SimpleDecl(sd.tok, sd.spec);
        one.decls.add(decl);
        var t = new Template(name, td.params, one, sema.scope, 'v');
        t.prefix = cx.prefixOf(sema.scope);
        sema.scope.names.put(name, t);
    }

    private @Nullable Template classTemplateOfPrefix(Ast.Name n) {
        if (n.parts.size() < 2) return null;
        var holder = n.parts.get(n.parts.size() - 2);
        if (holder.targs == null) return null;
        var q = new Ast.Name(n.tok);
        q.global = n.global;
        for (var i = 0; i < n.parts.size() - 2; i++) q.parts.add(n.parts.get(i));
        q.parts.add(new Ast.NamePart(holder.tok, holder.id));
        var o = cx.resolveParts(q, q.parts.size(), false);
        if (o instanceof Template t && t.isClass()) return t;
        if (o instanceof Record r && r.template instanceof Template rt) return rt;
        return null;
    }

    private void memberDef(Template owner, Ast.FuncDef fd, List<Ast.TemplateParam> params) {
        var target = owner;
        var holder = fd.decl.name == null ? null : fd.decl.name.parts.get(fd.decl.name.parts.size() - 2);
        if (holder != null && holder.targs != null && !owner.partials.isEmpty()) {
            for (var p : owner.partials) {
                if (p.params.size() == params.size() && p.pattern != null && p.pattern.size() == holder.targs.size() && !isIdentityArgs(holder.targs, params)) {
                    target = p;
                }
            }
        }
        target.memberDefs.add(fd);
        target.memberDefParams.add(params);
        target.memberDefScopes.add(sema.scope);
        for (var inst : new ArrayList<>(owner.instances.values())) {
            if (inst instanceof Record r && r.complete && instanceOf(r) == target) attachMemberDef(r, fd, params);
        }
    }

    private static boolean isIdentityArgs(List<Ast.TArg> targs, List<Ast.TemplateParam> params) {
        if (targs.size() != params.size()) return false;
        for (var i = 0; i < targs.size(); i++) {
            var a = targs.get(i);
            var pn = params.get(i).name;
            if (a.type != null) {
                if (a.type.spec.typeName == null || !a.type.decl.parts.isEmpty() || !Cxx.last(a.type.spec.typeName).id.equals(pn)) return false;
            } else if (!(a.expr instanceof Ast.Ident id) || !id.name.id().equals(pn)) {
                return false;
            }
        }
        return true;
    }

    private @Nullable Template instanceOf(Record r) {
        var p = partialOf.get(r);
        if (p != null) return (Template) p[0];
        return r.template instanceof Template t ? t : null;
    }

    private void attachMemberDef(Record inst, Ast.FuncDef fd, List<Ast.TemplateParam> params) {
        var bind = new Scope(cx.scopeOf(inst), Scope.TEMPLATE);
        var p = partialOf.get(inst);
        @SuppressWarnings("unchecked")
        var args = p != null ? (List<Object>) p[1] : Objects.requireNonNull(inst.targs);
        for (var i = 0; i < params.size() && i < args.size(); i++) {
            var name = params.get(i).name;
            if (name != null) bind.names.put(name, bindingFor(name, args.get(i)));
        }
        cx.cls.outOfClassMember(inst, fd, bind);
    }

    private void staticDefOfTemplate(Template owner, Ast.TemplateDecl td, Ast.SimpleDecl sd, Ast.Declarator decl) {
        var one = new Ast.SimpleDecl(sd.tok, sd.spec);
        one.decls.add(decl);
        owner.staticDefs.add(one);
        var name = Cxx.last(Objects.requireNonNull(decl.name)).id;
        for (var inst : new ArrayList<>(owner.instances.values())) {
            if (inst instanceof Record r && r.complete && cx.scopeOf(r).names.get(name) instanceof Ir.Var v && !v.defined) {
                cx.cls.staticMemberDef(r, name, v.type, decl, decl.tok);
            }
        }
    }

    Ast.@Nullable Declarator staticDefFor(Record r, String name) {
        if (!(r.template instanceof Template t)) return null;
        for (var sd : t.staticDefs) {
            var d = sd.decls.get(0);
            if (d.name != null && Cxx.last(d.name).id.equals(name)) return d;
        }
        return null;
    }

    void concept(Ast.Concept c) {
        var t = new Template(c.name, List.of(), c, sema.scope, 'C');
        sema.scope.names.put(c.name, t);
    }

    boolean requiresExpr(Ast.Requires r) {
        return true;
    }

    boolean isAbbreviated(Ast.FuncDef fd) {
        var fp = fd.decl.funcPart();
        if (fp == null) return false;
        for (var p : fp.params) {
            if (p.spec.autoType) return true;
        }
        return false;
    }

    private List<Ast.TemplateParam> invent(List<Ast.Param> params, List<Ast.Param> out, @Nullable List<Ast.TemplateParam> explicit) {
        var tparams = new ArrayList<Ast.TemplateParam>();
        if (explicit != null) tparams.addAll(explicit);
        var k = 0;
        for (var p : params) {
            if (!p.spec.autoType) {
                out.add(p);
                continue;
            }
            var name = "auto:" + ++k;
            var tp = new Ast.TemplateParam(p.spec.tok, 't', name);
            tp.pack = p.decl.pack;
            tparams.add(tp);
            var spec = copySpec(p.spec);
            spec.autoType = false;
            spec.typeName = Ast.Name.of(p.spec.tok, name);
            spec.anyType = true;
            var np = new Ast.Param(spec, p.decl);
            np.defaultArg = p.defaultArg;
            out.add(np);
        }
        return tparams;
    }

    private static Ast.DeclSpec copySpec(Ast.DeclSpec s) {
        var c = new Ast.DeclSpec(s.tok);
        c.isConst = s.isConst;
        c.isVolatile = s.isVolatile;
        c.isStatic = s.isStatic;
        c.inline = s.inline;
        c.constexpr = s.constexpr;
        c.typeTok = s.typeTok;
        return c;
    }

    void declareAbbreviated(Ast.FuncDef fd, Scope target) {
        var fp = Objects.requireNonNull(fd.decl.funcPart());
        var params = new ArrayList<Ast.Param>();
        var tparams = invent(fp.params, params, null);
        var nfp = new Ast.DeclPart(Ast.PartKind.FUNC, fp.tok);
        nfp.params.addAll(params);
        nfp.variadic = fp.variadic;
        nfp.isConst = fp.isConst;
        nfp.trailing = fp.trailing;
        nfp.noexcept = fp.noexcept;
        var nd = new Ast.Declarator(fd.decl.tok);
        nd.name = fd.decl.name;
        nd.parts.add(nfp);
        nd.parts.addAll(fd.decl.parts.subList(1, fd.decl.parts.size()));
        var nfd = new Ast.FuncDef(fd.tok, fd.spec, nd);
        nfd.body = fd.body;
        var td = new Ast.TemplateDecl(fd.tok, tparams, nfd);
        functionTemplate(td, fd.spec, nd, nfd, nfd, target, null);
    }

    Template declareLambdaTemplate(Record r, Ast.FuncDef fd, Ast.Lambda l, Scope cs) {
        var fp = Objects.requireNonNull(fd.decl.funcPart());
        var params = new ArrayList<Ast.Param>();
        var tparams = invent(fp.params, params, l.tparams);
        var nfp = new Ast.DeclPart(Ast.PartKind.FUNC, fp.tok);
        nfp.params.addAll(params);
        nfp.variadic = fp.variadic;
        nfp.isConst = fp.isConst;
        nfp.trailing = fp.trailing;
        var nd = new Ast.Declarator(fd.decl.tok);
        nd.name = fd.decl.name;
        nd.parts.add(nfp);
        var nfd = new Ast.FuncDef(fd.tok, fd.spec, nd);
        nfd.body = fd.body;
        var t = new Template("operator()", tparams, nfd, cs, 'f');
        t.owner = r;
        t.lambda = l;
        var ov = new Overload("operator()", r);
        ov.fns.add(t);
        cs.names.put("operator()", ov);
        return t;
    }

    List<Object> evalTargs(List<Ast.TArg> targs, Token tok) {
        var out = new ArrayList<Object>();
        for (var a : targs) {
            if (a.type != null) {
                if (a.pack) {
                    out.addAll(expandTypes(a.type));
                } else {
                    out.add(sema.typeName(a.type));
                }
                continue;
            }
            var x = Objects.requireNonNull(a.expr);
            if (x instanceof Ast.Ident id) {
                var o = cx.resolveParts(id.name, id.name.parts.size(), false);
                if (o instanceof Template t && (t.isClass() || t.kind == 'a')) {
                    out.add(t);
                    continue;
                }
                if (o instanceof Scope.Typedef || o instanceof Record || o instanceof EnumInfo || o instanceof CType) {
                    out.add(cx.typeOf(o, id.tok));
                    continue;
                }
                if (o instanceof Pack p) {
                    out.addAll(p.items);
                    continue;
                }
                if (o instanceof ConstVal cv) {
                    out.add(cv);
                    continue;
                }
            }
            if (a.pack && x instanceof Ast.Ident id2 && cx.lookup(id2.name.id()) instanceof CxxSyms.ParamPack) {
                diags.error(x.tok, "function parameter packs are not template arguments");
                continue;
            }
            var e = sema.rv(sema.expr(x));
            if (e.type.isError()) {
                out.add(new ConstVal(CType.INT, 0));
                continue;
            }
            if (e.type.k == CType.K.NULLPTR || e.type.isPointer()) {
                out.add(new ConstVal(CType.LONG, 0));
                continue;
            }
            var v = sema.constInt(e);
            if (v == null) {
                diags.error(x.tok, "non-type template argument is not a constant expression");
                v = 0L;
            }
            out.add(new ConstVal(e.type.unqual(), v));
        }
        return out;
    }

    private List<Object> expandTypes(Ast.TypeName tn) {
        var names = new ArrayList<String>();
        Cxx.packNames(tn.spec, tn.decl, names);
        Pack pack = null;
        for (var n : names) {
            if (cx.lookup(n) instanceof Pack p) {
                pack = p;
                break;
            }
        }
        var out = new ArrayList<Object>();
        if (pack == null) {
            out.add(sema.typeName(tn));
            return out;
        }
        for (var i = 0; i < pack.items.size(); i++) {
            var bind = new Scope(sema.scope, Scope.TEMPLATE);
            for (var n : names) {
                if (cx.lookup(n) instanceof Pack p && i < p.items.size()) bind.names.put(n, bindingFor(n, p.items.get(i)));
            }
            out.add(cx.inScope(bind, () -> sema.typeName(tn)));
        }
        return out;
    }

    @Nullable Object applyTargs(Object o, Ast.NamePart part, boolean report) {
        var targs = Objects.requireNonNull(part.targs);
        var tok = part.tok;
        if (o instanceof Record r && r.template instanceof Template rt) o = rt;
        if (o instanceof Template t) {
            var args = evalTargs(targs, tok);
            switch (t.kind) {
                case 'c' -> {
                    return instantiateClass(t, args, tok);
                }
                case 'a' -> {
                    return instantiateAlias(t, args, tok);
                }
                case 'v' -> {
                    return instantiateVar(t, args, tok);
                }
                case 'f' -> {
                    var ov = new Overload(t.name, t.owner);
                    ov.fns.add(t);
                    ov.targs = args;
                    return ov;
                }
                case 'C' -> {
                    return new ConstVal(CType.BOOL, 1);
                }
                default -> {
                    return null;
                }
            }
        }
        if (o instanceof Overload ov) {
            var copy = new Overload(ov.name, ov.owner);
            copy.fns.addAll(ov.fns);
            copy.targs = evalTargs(targs, tok);
            copy.qualified = ov.qualified;
            return copy;
        }
        if (report) diags.error(tok, "'" + part.id + "' is not a template");
        return null;
    }

    Object bindingFor(String name, Object item) {
        if (item instanceof CType t) return new Scope.Typedef(name, t, null);
        return item;
    }

    String argText(Object a) {
        if (a instanceof CType t) return t.str(false, true);
        if (a instanceof ConstVal c) {
            if (c.type.k == CType.K.BOOL) return c.value != 0 ? "true" : "false";
            return Fold.text(c.value, c.type.isInteger() ? c.type : CType.LONG);
        }
        if (a instanceof Template t) return t.prefix + t.name;
        if (a instanceof Pack p) {
            var parts = new ArrayList<String>();
            for (var x : p.items) parts.add(argText(x));
            return String.join(", ", parts);
        }
        return "?";
    }

    static String key(List<Object> args) {
        var sb = new StringBuilder();
        for (var a : args) sb.append(argKey(a)).append(',');
        return sb.toString();
    }

    static String argKey(Object a) {
        if (a instanceof CType t) return typeKey(t);
        if (a instanceof ConstVal c) return "v" + c.value;
        if (a instanceof Template t) return "T" + System.identityHashCode(t);
        if (a instanceof Pack p) {
            var sb = new StringBuilder("[");
            for (var x : p.items) sb.append(argKey(x)).append(',');
            return sb.append(']').toString();
        }
        return "?";
    }

    static String typeKey(CType t) {
        var sb = new StringBuilder();
        if (t.cnst) sb.append('K');
        if (t.vol) sb.append('V');
        switch (t.k) {
            case PTR -> sb.append('P').append(typeKey(t.elem()));
            case REF -> sb.append('R').append(typeKey(t.elem()));
            case RREF -> sb.append('O').append(typeKey(t.elem()));
            case ARRAY -> sb.append('A').append(t.len).append('_').append(typeKey(t.elem()));
            case FUNC -> {
                sb.append('F').append(typeKey(t.elem()));
                if (t.params != null) {
                    for (var p : t.params) sb.append(typeKey(p));
                }
                if (t.variadic) sb.append('z');
                sb.append('E');
                if (t.fconst) sb.append('c');
                if (t.fref != 0) sb.append(t.fref);
            }
            case RECORD -> {
                var r = Objects.requireNonNull(t.rec);
                if (r.tparamIndex >= 0) {
                    sb.append('p').append(r.tparamIndex).append('_').append(System.identityHashCode(r));
                } else if (r.dependentId && r.targs != null) {
                    sb.append('d').append(System.identityHashCode(r.template)).append('<').append(key(r.targs)).append('>');
                } else {
                    sb.append('r').append(r.id);
                }
            }
            case ENUM -> sb.append('e').append(System.identityHashCode(t.en));
            case MEMPTR -> sb.append('M').append(t.memOf == null ? 0 : t.memOf.id).append(typeKey(t.elem()));
            default -> sb.append(t.k.name());
        }
        return sb.toString();
    }

    @Nullable List<Object> completeArgs(Template t, List<Object> args, Token tok, boolean report) {
        var out = new ArrayList<Object>();
        var ai = 0;
        for (var pi = 0; pi < t.params.size(); pi++) {
            var p = t.params.get(pi);
            if (p.pack) {
                out.add(new Pack(new ArrayList<>(args.subList(Math.min(ai, args.size()), args.size()))));
                ai = args.size();
                continue;
            }
            if (ai < args.size()) {
                var a = args.get(ai++);
                if (p.kind == 't' && !(a instanceof CType)) {
                    if (report) diags.error(tok, "template argument for template type parameter must be a type");
                    return null;
                }
                if (p.kind == 'v' && a instanceof CType) {
                    if (report) diags.error(tok, "template argument for non-type template parameter must be an expression");
                    return null;
                }
                if (p.kind == 'v' && a instanceof ConstVal cv && p.valueType != null && !anyPlaceholder(cv)) {
                    var bind = partialBindings(t, out);
                    var vt = cx.inScope(bind, () -> sema.typeName(Objects.requireNonNull(p.valueType)));
                    if (vt.isInteger()) a = new ConstVal(vt.unqual(), Fold.normalize(cv.value, vt.arith()));
                }
                out.add(a);
                continue;
            }
            var bind = partialBindings(t, out);
            if (p.defaultType != null) {
                out.add(cx.inScope(bind, () -> sema.typeName(Objects.requireNonNull(p.defaultType))));
            } else if (p.defaultValue != null) {
                var e = cx.inScope(bind, () -> sema.rv(sema.expr(Objects.requireNonNull(p.defaultValue))));
                var v = sema.constInt(e);
                out.add(new ConstVal(e.type.isError() ? CType.INT : e.type.unqual(), v == null ? 0 : v));
            } else if (p.defaultTemplate != null) {
                out.add(Objects.requireNonNullElse(cx.inScope(bind, () -> cx.resolveParts(Objects.requireNonNull(p.defaultTemplate), p.defaultTemplate.parts.size(), true)), CType.ERROR));
            } else {
                if (report) diags.error(tok, "too few template arguments for " + (t.isClass() ? "class" : t.kind == 'a' ? "alias" : "") + " template '" + t.name + "'");
                return null;
            }
        }
        if (ai < args.size()) {
            if (report) diags.error(tok, "too many template arguments for " + (t.isClass() ? "class" : "") + " template '" + t.name + "'");
            return null;
        }
        return out;
    }

    private Scope partialBindings(Template t, List<Object> done) {
        var s = new Scope(t.bindings != null ? t.bindings : t.scope, Scope.TEMPLATE);
        for (var i = 0; i < done.size() && i < t.params.size(); i++) {
            var n = t.params.get(i).name;
            if (n != null) s.names.put(n, bindingFor(n, done.get(i)));
        }
        return s;
    }

    Scope bind(Template t, List<Object> args) {
        return partialBindings(t, args);
    }

    private Record placeholder(Template t, int i) {
        var arr = placeholders.computeIfAbsent(t, k -> new Record[k.params.size()]);
        if (arr.length <= i) {
            var bigger = new Record[t.params.size()];
            System.arraycopy(arr, 0, bigger, 0, arr.length);
            arr = bigger;
            placeholders.put(t, arr);
        }
        var r = arr[i];
        if (r == null) {
            var p = t.params.get(i);
            r = new Record("class", p.name == null ? "T" + i : p.name, p.tok, -(1000000 + ++placeholderIds));
            r.tparamIndex = i;
            r.tparamPack = p.pack;
            r.template = t;
            r.qualName = r.name;
            r.complete = true;
            r.size = 1;
            arr[i] = r;
        }
        return r;
    }

    private Scope patternScope(Template t, Object[] b) {
        var s = new Scope(t.bindings != null ? t.bindings : t.scope, Scope.TEMPLATE);
        for (var i = 0; i < t.params.size(); i++) {
            var p = t.params.get(i);
            if (p.name == null) continue;
            if (b[i] != null) {
                s.names.put(p.name, bindingFor(p.name, b[i]));
            } else if (p.kind == 't') {
                s.names.put(p.name, new Scope.Typedef(p.name, CType.record(placeholder(t, i)), null));
            } else if (p.kind == 'v') {
                var vt = p.valueType == null ? CType.INT : cx.inScope(s, () -> sema.typeName(Objects.requireNonNull(p.valueType)));
                s.names.put(p.name, new ConstVal(vt.isInteger() && vt.size() == 8 ? vt.unqual() : CType.LONG, PH - i));
            }
        }
        return s;
    }

    private static int placeholderIndex(CType t, Template owner) {
        if (t.k == CType.K.RECORD && t.rec != null && t.rec.tparamIndex >= 0 && t.rec.template == owner) return t.rec.tparamIndex;
        return -1;
    }

    static boolean anyPlaceholder(Object a) {
        if (a instanceof CType t) return typeHasPlaceholder(t);
        if (a instanceof ConstVal c) return c.value < PH + 1000000 && c.value > PH - 1000000;
        if (a instanceof Pack p) {
            for (var x : p.items) {
                if (anyPlaceholder(x)) return true;
            }
        }
        return false;
    }

    static boolean typeHasPlaceholder(CType t) {
        switch (t.k) {
            case PTR, REF, RREF, MEMPTR -> {
                if (t.k == CType.K.MEMPTR && t.memOf != null && typeHasPlaceholder(CType.record(t.memOf))) return true;
                return typeHasPlaceholder(t.elem());
            }
            case ARRAY -> {
                return t.len <= PH && t.len > PH - 10000 || typeHasPlaceholder(t.elem());
            }
            case FUNC -> {
                if (typeHasPlaceholder(t.elem())) return true;
                if (t.params != null) {
                    for (var p : t.params) {
                        if (typeHasPlaceholder(p)) return true;
                    }
                }
                return false;
            }
            case RECORD -> {
                var r = Objects.requireNonNull(t.rec);
                if (r.tparamIndex >= 0) return true;
                if (r.dependentId && r.targs != null) {
                    for (var a : r.targs) {
                        if (anyPlaceholder(a)) return true;
                    }
                }
                return false;
            }
            default -> {
                return false;
            }
        }
    }

    private static boolean hasPlaceholderOf(CType t, Template owner) {
        switch (t.k) {
            case PTR, REF, RREF, MEMPTR -> {
                if (t.k == CType.K.MEMPTR && t.memOf != null && hasPlaceholderOf(CType.record(t.memOf), owner)) return true;
                return hasPlaceholderOf(t.elem(), owner);
            }
            case ARRAY -> {
                return t.len <= PH && t.len > PH - 10000 || hasPlaceholderOf(t.elem(), owner);
            }
            case FUNC -> {
                if (hasPlaceholderOf(t.elem(), owner)) return true;
                if (t.params != null) {
                    for (var p : t.params) {
                        if (hasPlaceholderOf(p, owner)) return true;
                    }
                }
                return false;
            }
            case RECORD -> {
                var r = Objects.requireNonNull(t.rec);
                if (r.tparamIndex >= 0) return r.template == owner;
                if (r.dependentId && r.targs != null) {
                    for (var a : r.targs) {
                        if (a instanceof CType ct && hasPlaceholderOf(ct, owner)) return true;
                        if (a instanceof ConstVal c && c.value <= PH && c.value > PH - 10000) return true;
                        if (a instanceof Pack p) {
                            for (var x : p.items) {
                                if (x instanceof CType ct && hasPlaceholderOf(ct, owner)) return true;
                                if (x instanceof ConstVal c && c.value <= PH && c.value > PH - 10000) return true;
                            }
                        }
                    }
                }
                return false;
            }
            default -> {
                return false;
            }
        }
    }

    private boolean bindTo(Object[] b, int i, Object v) {
        if (i < 0 || i >= b.length) return false;
        if (b[i] == null) {
            b[i] = v;
            return true;
        }
        return argKey(b[i]).equals(argKey(v));
    }

    private boolean match(CType p, CType a, Object[] b, Template owner, boolean deduce, boolean strict) {
        if (a.isError() || p.isError()) return !strict;
        var ph = placeholderIndex(p, owner);
        if (ph >= 0) {
            if (!deduce && (p.cnst && !a.cnst || p.vol && !a.vol)) return false;
            var v = a.withQuals(a.cnst && !p.cnst, a.vol && !p.vol);
            return bindTo(b, ph, v);
        }
        if (!hasPlaceholderOf(p, owner)) {
            if (strict) return p.unqual().equals(a.unqual());
            return true;
        }
        switch (p.k) {
            case PTR -> {
                if (!a.isPointer()) return false;
                return match(p.elem(), a.elem(), b, owner, deduce, strict);
            }
            case REF, RREF -> {
                if (a.k != p.k) return false;
                return match(p.elem(), a.elem(), b, owner, deduce, strict);
            }
            case MEMPTR -> {
                if (a.k != CType.K.MEMPTR || a.memOf == null || p.memOf == null) return false;
                if (!match(CType.record(p.memOf), CType.record(a.memOf), b, owner, false, strict)) return false;
                return match(p.elem(), a.elem(), b, owner, false, strict);
            }
            case ARRAY -> {
                if (!a.isArray()) return false;
                if (p.len <= PH && p.len > PH - 10000) {
                    var idx = (int) (PH - p.len);
                    if (!bindTo(b, idx, new ConstVal(CType.ULONG, a.len))) return false;
                } else if (p.len != a.len) {
                    return false;
                }
                return match(p.elem(), a.elem(), b, owner, deduce, strict);
            }
            case FUNC -> {
                if (!a.isFunc()) return false;
                if (!match(p.elem(), a.elem(), b, owner, deduce, strict)) return false;
                var pp = p.params == null ? new CType[0] : p.params;
                var ap = a.params == null ? new CType[0] : a.params;
                for (var i = 0; i < pp.length; i++) {
                    var pi = pp[i];
                    if (pi.rec != null && pi.rec.tparamPack && pi.rec.template == owner) {
                        var rest = new ArrayList<Object>();
                        for (var j = i; j < ap.length; j++) rest.add(ap[j]);
                        return bindTo(b, pi.rec.tparamIndex, new Pack(rest));
                    }
                    if (i >= ap.length) return false;
                    if (!match(pi, ap[i], b, owner, false, strict)) return false;
                }
                return pp.length == ap.length;
            }
            case RECORD -> {
                var pr = Objects.requireNonNull(p.rec);
                if (!pr.dependentId) return pr == a.rec;
                if (!a.isRecord() || a.rec == null) return false;
                var inst = findInstance(a.rec, pr.template, deduce);
                if (inst == null) return false;
                if (p.cnst && !a.cnst && !deduce) return false;
                return matchArgs(Objects.requireNonNull(pr.targs), flatten(Objects.requireNonNull(inst.targs)), b, owner, strict);
            }
            default -> {
                return p.unqual().equals(a.unqual());
            }
        }
    }

    private static @Nullable Record findInstance(Record r, @Nullable Object template, boolean bases) {
        if (r.template == template && r.targs != null && !r.dependentId) return r;
        if (bases) {
            for (var b : r.bases) {
                var f = findInstance(b.rec, template, true);
                if (f != null) return f;
            }
        }
        return null;
    }

    private static List<Object> flatten(List<Object> args) {
        var out = new ArrayList<Object>();
        for (var a : args) {
            if (a instanceof Pack p) out.addAll(p.items);
            else out.add(a);
        }
        return out;
    }

    private boolean matchArgs(List<Object> pats, List<Object> acts, Object[] b, Template owner, boolean strict) {
        var flatPats = new ArrayList<Object>();
        for (var x : pats) {
            if (x instanceof Pack p) flatPats.addAll(p.items);
            else flatPats.add(x);
        }
        for (var i = 0; i < flatPats.size(); i++) {
            var pat = flatPats.get(i);
            if (pat instanceof CType pt && pt.rec != null && pt.rec.tparamPack && pt.rec.template == owner && pt.rec.tparamIndex >= 0) {
                var rest = new ArrayList<Object>(acts.subList(Math.min(i, acts.size()), acts.size()));
                return bindTo(b, pt.rec.tparamIndex, new Pack(rest));
            }
            if (pat instanceof ConstVal pp && pp.value <= PH && pp.value > PH - 10000) {
                var idx = (int) (PH - pp.value);
                if (idx < owner.params.size() && owner.params.get(idx).pack) {
                    var rest = new ArrayList<Object>(acts.subList(Math.min(i, acts.size()), acts.size()));
                    for (var x : rest) {
                        if (!(x instanceof ConstVal)) return false;
                    }
                    return bindTo(b, idx, new Pack(rest));
                }
            }
            if (i >= acts.size()) return false;
            var act = acts.get(i);
            if (pat instanceof CType pt) {
                if (!(act instanceof CType at)) return false;
                if (!match(pt, at, b, owner, false, true)) return false;
            } else if (pat instanceof ConstVal pv) {
                if (!(act instanceof ConstVal av)) return false;
                if (pv.value <= PH && pv.value > PH - 10000) {
                    if (!bindTo(b, (int) (PH - pv.value), av)) return false;
                } else if (pv.value != av.value) {
                    return false;
                }
            } else if (pat instanceof Template pt) {
                if (act != pt) return false;
            }
        }
        return flatPats.size() == acts.size();
    }

    @Nullable Record instantiateClass(Template t, List<Object> raw, Token tok) {
        Languages.checkCancelled();
        var args = completeArgs(t, raw, tok, true);
        if (args == null) return null;
        var k = key(args);
        var existing = t.instances.get(k);
        if (existing instanceof Record r) return r;
        for (var a : args) {
            if (anyPlaceholder(a)) return dependentId(t, args, k);
        }
        if (depth > 900) {
            diags.error(tok, "recursive template instantiation exceeded maximum depth of 1024");
            return null;
        }
        var kind = "struct";
        var spec = specFor(t, args, k);
        if (spec != null && spec[0] instanceof Ast.SimpleDecl sd && sd.spec.record != null) kind = sd.spec.record.kind;
        var r = sema.newRecord(kind, displayName(t, raw, args), tok);
        r.qualName = t.prefix + r.name;
        r.template = t;
        r.targs = args;
        t.instances.put(k, r);
        cx.cls.injected.put(r, t.name);
        define(r, t, args, k);
        return r;
    }

    private Record dependentId(Template t, List<Object> args, String k) {
        var r = dependentIds.get(System.identityHashCode(t) + ":" + k);
        if (r != null) return r;
        r = new Record("class", t.name, t.decl.tok, -(2000000 + dependentIds.size()));
        r.dependentId = true;
        r.template = t;
        r.targs = args;
        r.qualName = t.prefix + t.name + "<...>";
        dependentIds.put(System.identityHashCode(t) + ":" + k, r);
        return r;
    }

    private Object @Nullable [] specFor(Template t, List<Object> args, String k) {
        var ex = t.explicit.get(k);
        if (ex != null) return new Object[]{ ex, t.explicitScopes.get(k), null, null };
        Template best = null;
        List<Object> bestArgs = null;
        for (var p : t.partials) {
            var m = matchPartial(p, args);
            if (m == null) continue;
            if (best == null || p.params.size() < best.params.size()) {
                best = p;
                bestArgs = m;
            }
        }
        if (best != null) return new Object[]{ best.decl, best.scope, best, bestArgs };
        return new Object[]{ t.decl, t.scope, t, args };
    }

    private @Nullable List<Object> matchPartial(Template p, List<Object> args) {
        var pattern = Objects.requireNonNull(p.pattern);
        var b = new Object[p.params.size()];
        var ps = patternScope(p, b);
        List<Object> pats;
        diags.muted++;
        var noise = diags.mutedErrors;
        try {
            pats = cx.inScope(ps, () -> evalTargs(pattern, p.decl.tok));
        } finally {
            diags.muted--;
            diags.mutedErrors = noise;
        }
        if (!matchArgs(pats, flatten(args), b, p, true)) return null;
        for (var i = 0; i < b.length; i++) {
            if (b[i] == null) {
                if (p.params.get(i).pack) b[i] = new Pack(new ArrayList<>());
                else return null;
            }
        }
        return new ArrayList<>(Arrays.asList(b));
    }

    private void define(Record r, Template t, List<Object> args, String k) {
        var spec = specFor(t, args, k);
        if (spec == null || !(spec[0] instanceof Ast.SimpleDecl sd) || sd.spec.record == null || !sd.spec.record.hasBody) return;
        var scope = (Scope) Objects.requireNonNull(spec[1]);
        var from = (Template) spec[2];
        @SuppressWarnings("unchecked")
        var bindArgs = (List<Object>) spec[3];
        Scope bindings;
        if (from != null && bindArgs != null) {
            bindings = partialBindingsFrom(from, bindArgs);
            if (from != t) partialOf.put(r, new Object[]{ from, bindArgs });
        } else {
            bindings = new Scope(scope, Scope.TEMPLATE);
        }
        var oldScope = sema.scope;
        var oldFn = sema.fn;
        var oldUneval = sema.unevaluated;
        var saved = cx.enterNested();
        sema.scope = bindings;
        sema.fn = null;
        depth++;
        try {
            cx.cls.defineClass(r, sd.spec.record);
        } catch (Parser.SyntaxError ignored) {
        } finally {
            depth--;
            sema.scope = oldScope;
            sema.fn = oldFn;
            cx.leaveNested(saved);
            sema.unevaluated = oldUneval;
        }
        var owner = from != null ? from : t;
        for (var i = 0; i < owner.memberDefs.size(); i++) attachMemberDef(r, owner.memberDefs.get(i), owner.memberDefParams.get(i));
    }

    private Scope partialBindingsFrom(Template from, List<Object> args) {
        var s = new Scope(from.bindings != null ? from.bindings : from.scope, Scope.TEMPLATE);
        for (var i = 0; i < from.params.size() && i < args.size(); i++) {
            var n = from.params.get(i).name;
            if (n != null) s.names.put(n, bindingFor(n, args.get(i)));
        }
        return s;
    }

    void complete(Record r) {
        if (r.complete || r.beingDefined || r.dependentId || r.tparamIndex >= 0) return;
        if (!(r.template instanceof Template t) || r.targs == null) return;
        define(r, t, r.targs, key(r.targs));
    }

    boolean isTemplatePattern(Record r) {
        return r.dependentId || r.tparamIndex >= 0;
    }

    private String displayName(Template t, List<Object> raw, List<Object> full) {
        var parts = new ArrayList<String>();
        for (var i = 0; i < full.size(); i++) {
            var a = full.get(i);
            if (i >= raw.size() && !(a instanceof Pack)) break;
            if (a instanceof Pack p && p.items.isEmpty()) continue;
            parts.add(argText(a));
        }
        return t.name + "<" + String.join(", ", parts) + ">";
    }

    @Nullable CType instantiateAlias(Template t, List<Object> raw, Token tok) {
        Languages.checkCancelled();
        var args = completeArgs(t, raw, tok, true);
        if (args == null) return null;
        var k = key(args);
        var existing = t.instances.get(k);
        if (existing instanceof CType ct) return ct;
        var a = (Ast.Alias) t.decl;
        var bindings = bind(t, args);
        depth++;
        try {
            if (depth > 900) {
                diags.error(tok, "recursive template instantiation exceeded maximum depth of 1024");
                return CType.ERROR;
            }
            var type = cx.inScope(bindings, () -> sema.typeName(a.type));
            var any = false;
            for (var x : args) any |= anyPlaceholder(x);
            if (!any) t.instances.put(k, type);
            return type;
        } finally {
            depth--;
        }
    }

    Ir.@Nullable Var instantiateVar(Template t, List<Object> raw, Token tok) {
        Languages.checkCancelled();
        var args = completeArgs(t, raw, tok, true);
        if (args == null) return null;
        var k = key(args);
        var existing = t.instances.get(k);
        if (existing instanceof Ir.Var v) return v;
        var sd = (Ast.SimpleDecl) t.decl;
        var d = sd.decls.get(0);
        var bindings = bind(t, args);
        var name = t.name + "<" + argsText(args) + ">";
        var v = new Ir.Var(name, CType.ERROR, tok, Ir.Var.GLOBAL);
        t.instances.put(k, v);
        var oldFn = sema.fn;
        sema.fn = null;
        var saved = cx.enterNested();
        try {
            cx.inScope(bindings, () -> {
                var base = sema.baseType(sd.spec, false);
                var type = sema.applyDeclarator(base, d, true);
                if (sd.spec.constexpr && !type.isRef() && !type.isArray()) type = type.withQuals(true, type.vol);
                E pre = null;
                if (Cxx.containsAuto(type)) {
                    var x = cx.singleInit(d);
                    if (x != null) {
                        pre = sema.expr(x);
                        type = cx.deduceAuto(type, pre, tok);
                    }
                }
                v.type = type;
                v.defined = true;
                v.isConst = type.cnst;
                if (Cxx.hasInit(d)) v.init = cx.initPlan(type, d, true, tok, pre);
                cx.recordConst(v);
            });
        } finally {
            sema.fn = oldFn;
            cx.leaveNested(saved);
        }
        sema.globals.add(v);
        return v;
    }

    private String argsText(List<Object> args) {
        var parts = new ArrayList<String>();
        for (var a : args) parts.add(argText(a));
        return String.join(", ", parts);
    }

    Ir.@Nullable Func instantiateFunc(Template t, List<Object> args, Token tok) {
        Languages.checkCancelled();
        var k = key(args);
        var existing = t.instances.get(k);
        if (existing == FAILED) return null;
        if (existing instanceof Ir.Func f) return f;
        var ex = t.explicit.get(k);
        var decl = ex != null ? ex : t.decl;
        var bindings = ex != null ? new Scope(Objects.requireNonNull(t.explicitScopes.get(k)), Scope.TEMPLATE) : bind(t, args);
        Ast.DeclSpec spec;
        Ast.Declarator d;
        if (decl instanceof Ast.FuncDef fd) {
            spec = fd.spec;
            d = fd.decl;
        } else if (decl instanceof Ast.SimpleDecl sd && !sd.decls.isEmpty()) {
            spec = sd.spec;
            d = sd.decls.get(0);
        } else {
            return null;
        }
        if (depth > 900) {
            diags.error(tok, "recursive template instantiation exceeded maximum depth of 1024");
            t.instances.put(k, FAILED);
            return null;
        }
        var before = diags.mutedErrors;
        var errorsBefore = diags.errorCount();
        CType type;
        depth++;
        var oldFn = sema.fn;
        try {
            type = cx.inScope(bindings, () -> sema.applyDeclarator(sema.baseType(spec, false), d, false));
        } finally {
            depth--;
            sema.fn = oldFn;
        }
        if (diags.mutedErrors != before || diags.errorCount() != errorsBefore || !type.isFunc()) {
            t.instances.put(k, FAILED);
            return null;
        }
        var lastPart = Cxx.last(Objects.requireNonNull(d.name));
        var owner = t.owner;
        var name = t.name;
        var fp = Objects.requireNonNull(d.funcPart());
        var isCtor = owner != null && lastPart.id.equals(cx.cls.injectedName(owner));
        if (isCtor) type = type.withReturn(CType.VOID);
        if (lastPart.convType != null) {
            final var ft = type;
            type = cx.inScope(bindings, () -> ft.withReturn(sema.typeName(Objects.requireNonNull(lastPart.convType))));
        }
        var f = new Ir.Func(isCtor ? cx.cls.injectedName(Objects.requireNonNull(owner)) : name, type, lastPart.tok);
        f.templateInfo = t;
        f.targs = args;
        f.inline = true;
        f.system = sema.isSystem(lastPart.tok);
        f.noexcept = fp.noexcept;
        if (owner != null) {
            f.owner = owner;
            f.isCtor = isCtor;
            f.isStaticMember = spec.isStatic;
            f.isExplicit = spec.explicit;
            f.isConst = type.fconst;
            f.isConversion = lastPart.convType != null;
            f.access = t.decl.access == 0 ? Cxx.PUBLIC : t.decl.access;
            f.display = owner.qualName + "::" + (isCtor ? cx.cls.injectedName(owner) : name);
            if (t.lambda != null) {
                f.isLambdaCall = true;
                f.isConst = !t.lambda.mutable;
                f.type = f.type.withMethodQuals(!t.lambda.mutable, 0);
                f.display = owner.qualName + "::operator()";
            }
        } else {
            f.display = t.prefix + name;
        }
        cx.setParams(f, fp, f.type);
        if (decl instanceof Ast.FuncDef fd) {
            if (fd.decl.isDefault || fd.decl.isDelete) {
                f.isDeleted = fd.decl.isDelete;
                f.isDefaulted = fd.decl.isDefault;
                f.defined = true;
                f.bodyAnalysed = true;
            } else if (fd.body != null) {
                f.defined = true;
                f.syntax = fd;
            }
        }
        cx.funcScope.put(f, bindings);
        sema.funcs.add(f);
        t.instances.put(k, f);
        return f;
    }

    Ir.@Nullable Func deduceCall(Template t, @Nullable List<Object> explicit, List<E> args, @Nullable E obj) {
        diags.muted++;
        var noise = diags.mutedErrors;
        try {
            var b = cx.conv.fresh(() -> deduceBindings(t, explicit, args));
            diags.mutedErrors = noise;
            if (b == null) return null;
            return instantiateFunc(t, b, t.decl.tok);
        } finally {
            diags.muted--;
            diags.mutedErrors = noise;
        }
    }

    private @Nullable List<Object> deduceBindings(Template t, @Nullable List<Object> explicit, List<E> args) {
        if (t.kind != 'f') return null;
        var d = declOf(t);
        var fp = d.funcPart();
        if (fp == null) return null;
        var n = t.params.size();
        var b = new Object[n];
        if (explicit != null) {
            var ei = 0;
            for (var i = 0; i < n && ei < explicit.size(); i++) {
                var p = t.params.get(i);
                if (p.pack) {
                    b[i] = new Pack(new ArrayList<>(explicit.subList(ei, explicit.size())));
                    ei = explicit.size();
                    break;
                }
                var a = explicit.get(ei++);
                if (p.kind == 't' && !(a instanceof CType) || p.kind == 'v' && a instanceof CType) return null;
                b[i] = a;
            }
            if (ei < explicit.size()) return null;
        }
        var ps = patternScope(t, b);
        var ai = 0;
        var nonPack = 0;
        for (var param : fp.params) {
            if (!param.decl.pack) nonPack++;
        }
        for (var param : fp.params) {
            if (param.decl.pack) {
                var pt = cx.inScope(ps, () -> sema.paramType(param));
                var packIdx = packIndexIn(pt, t);
                var items = new ArrayList<Object>();
                var explicitPack = packIdx >= 0 && b[packIdx] instanceof Pack;
                while (ai < args.size()) {
                    var b2 = new Object[n];
                    for (var i = 0; i < n; i++) {
                        if (i != packIdx && b[i] != null) b2[i] = b[i];
                    }
                    var a = args.get(ai);
                    if (explicitPack) {
                        ai++;
                        continue;
                    }
                    if (!deduceArg(pt, a, b2, t, packIdx)) return null;
                    items.add(packIdx >= 0 && b2[packIdx] != null ? b2[packIdx] : CType.ERROR);
                    for (var i = 0; i < n; i++) {
                        if (i != packIdx && b[i] == null && b2[i] != null) b[i] = b2[i];
                    }
                    ai++;
                }
                if (packIdx >= 0 && b[packIdx] == null) b[packIdx] = new Pack(items);
                continue;
            }
            if (ai >= args.size()) break;
            var pt = cx.inScope(ps, () -> sema.paramType(param));
            if (!deduceArg(pt, args.get(ai++), b, t, -1)) return null;
            ps = patternScope(t, b);
        }
        if (ai < args.size() && !fp.variadic) return null;
        var full = new ArrayList<Object>();
        for (var i = 0; i < n; i++) {
            var p = t.params.get(i);
            if (b[i] == null) {
                if (p.pack) {
                    b[i] = new Pack(new ArrayList<>());
                } else if (p.defaultType != null || p.defaultValue != null || p.defaultTemplate != null) {
                    var done = new ArrayList<Object>();
                    for (var j = 0; j < i; j++) done.add(b[j]);
                    var bind = partialBindings(t, done);
                    var errs = diags.mutedErrors;
                    var errs2 = diags.errorCount();
                    if (p.defaultType != null) {
                        b[i] = cx.inScope(bind, () -> sema.typeName(Objects.requireNonNull(p.defaultType)));
                    } else if (p.defaultValue != null) {
                        var e = cx.inScope(bind, () -> sema.rv(sema.expr(Objects.requireNonNull(p.defaultValue))));
                        var v = sema.constInt(e);
                        b[i] = new ConstVal(e.type.isError() ? CType.INT : e.type.unqual(), v == null ? 0 : v);
                    } else {
                        return null;
                    }
                    if (diags.mutedErrors != errs || diags.errorCount() != errs2 || b[i] instanceof CType dt && dt.isError()) return null;
                } else {
                    return null;
                }
            }
            if (anyPlaceholder(b[i])) return null;
            full.add(b[i]);
        }
        return full;
    }

    private static int packIndexIn(CType t, Template owner) {
        switch (t.k) {
            case PTR, REF, RREF, ARRAY -> {
                return packIndexIn(t.elem(), owner);
            }
            case RECORD -> {
                var r = Objects.requireNonNull(t.rec);
                if (r.tparamIndex >= 0 && r.template == owner && r.tparamPack) return r.tparamIndex;
                if (r.dependentId && r.targs != null) {
                    for (var a : r.targs) {
                        if (a instanceof CType ct) {
                            var i = packIndexIn(ct, owner);
                            if (i >= 0) return i;
                        }
                    }
                }
                return -1;
            }
            case FUNC -> {
                var i = packIndexIn(t.elem(), owner);
                if (i >= 0) return i;
                if (t.params != null) {
                    for (var p : t.params) {
                        i = packIndexIn(p, owner);
                        if (i >= 0) return i;
                    }
                }
                return -1;
            }
            default -> {
                return -1;
            }
        }
    }

    private boolean deduceArg(CType p, E arg, Object[] b, Template t, int packIdx) {
        if (p.isError()) return true;
        if (CxxExpr.isBraced(arg)) {
            var inner = p.isRef() ? p.elem() : p;
            if (inner.rec != null && inner.rec.dependentId && inner.rec.template instanceof Template it && it.name.equals("initializer_list")) {
                var il = CxxExpr.bracedList(arg);
                if (il.items.isEmpty()) return true;
                for (var item : il.items) {
                    if (item.value instanceof Ast.InitList) return true;
                    var e = sema.expr(item.value);
                    var et = CxxConv.decayed(e).unqual();
                    var pats = Objects.requireNonNull(inner.rec.targs);
                    if (pats.isEmpty() || !(pats.get(0) instanceof CType pt0)) return true;
                    if (!match(pt0, et, b, t, true, false)) return false;
                }
                cx.temps.clear();
                return true;
            }
            return true;
        }
        if (arg.op == Op.FUNC && arg.ref instanceof Overload ov) {
            var f = ov.fns.size() == 1 && ov.fns.get(0) instanceof Ir.Func ff ? ff : null;
            if (f == null) return true;
            arg = cx.ex.funcRefExpr(f, arg.tok);
        }
        var a = arg.type;
        if (a.isError()) return false;
        var pp = p;
        if (pp.isRef()) {
            var inner = pp.elem();
            var ph = placeholderIndex(inner, t);
            if (pp.k == CType.K.RREF && ph >= 0 && !inner.cnst && !inner.vol && arg.lvalue && !arg.xvalue) {
                return bindTo(b, ph, CType.ref(a, false));
            }
            pp = inner;
            if (a.isFunc() && !pp.isFunc()) a = CType.ptr(a);
        } else {
            if (a.isArray()) {
                a = CType.ptr(a.elem());
            } else if (a.isFunc()) {
                a = CType.ptr(a);
            }
            a = a.unqual();
            pp = pp.unqual();
        }
        return match(pp, a, b, t, true, false);
    }

    private @Nullable List<Object> deduceTypeBindings(Template t, @Nullable List<Object> explicit, CType ft) {
        if (t.kind != 'f' || !ft.isFunc()) return null;
        var d = declOf(t);
        var fp = d.funcPart();
        if (fp == null) return null;
        var n = t.params.size();
        var b = new Object[n];
        if (explicit != null) {
            for (var i = 0; i < n && i < explicit.size(); i++) b[i] = explicit.get(i);
        }
        diags.muted++;
        try {
            var ps = patternScope(t, b);
            var pt = cx.inScope(ps, () -> sema.applyDeclarator(sema.baseType(specOf(t), false), d, false));
            if (!pt.isFunc()) return null;
            if (!match(pt.withMethodQuals(false, 0), ft.withMethodQuals(false, 0), b, t, false, false)) return null;
        } finally {
            diags.muted--;
        }
        var full = new ArrayList<Object>();
        for (var i = 0; i < n; i++) {
            if (b[i] == null) {
                if (t.params.get(i).pack) b[i] = new Pack(new ArrayList<>());
                else return null;
            }
            full.add(b[i]);
        }
        return full;
    }

    Ir.@Nullable Func deduceFromType(Template t, @Nullable List<Object> explicit, CType ft) {
        var b = deduceTypeBindings(t, explicit, ft);
        if (b == null) return null;
        return instantiateFunc(t, b, t.decl.tok);
    }

    int moreSpecialized(Template a, Template b) {
        var ab = deducibleFrom(b, a);
        var ba = deducibleFrom(a, b);
        if (ab && !ba) return -1;
        if (ba && !ab) return 1;
        return 0;
    }

    private boolean deducibleFrom(Template general, Template specific) {
        var gt = paramPatterns(general);
        var st = paramPatterns(specific);
        if (gt == null || st == null || gt.size() != st.size()) return false;
        var b = new Object[general.params.size()];
        for (var i = 0; i < gt.size(); i++) {
            var p = strip(gt.get(i));
            var a = strip(st.get(i));
            if (!match(p, a, b, general, false, true)) return false;
        }
        return true;
    }

    private static CType strip(CType t) {
        var x = t.isRef() ? t.elem() : t;
        return x.unqual();
    }

    private @Nullable List<CType> paramPatterns(Template t) {
        if (t.kind != 'f') return null;
        var d = declOf(t);
        var fp = d.funcPart();
        if (fp == null) return null;
        var b = new Object[t.params.size()];
        var ps = patternScope(t, b);
        var out = new ArrayList<CType>();
        diags.muted++;
        try {
            for (var p : fp.params) out.add(cx.inScope(ps, () -> sema.paramType(p)));
        } finally {
            diags.muted--;
        }
        return out;
    }

    List<Template> ctorTemplates(Record r) {
        var l = ctorTemplates.get(r);
        return l == null ? List.of() : l;
    }

    List<Ir.Func> conversionTemplates(Record r) {
        return List.of();
    }

    CType ctadPlaceholder(Template t, Token tok) {
        var r = ctadPlaceholders.get(t);
        if (r == null) {
            r = new Record("class", t.name, tok, -(3000000 + ctadPlaceholders.size()));
            r.dependentId = true;
            r.template = t;
            r.qualName = t.prefix + t.name;
            ctadPlaceholders.put(t, r);
        }
        return CType.record(r);
    }

    @Nullable Record ctad(Template t, Ast.Declarator d, Token tok) {
        if (d.init instanceof Ast.InitList il) {
            var items = new ArrayList<Ast.Expr>();
            for (var item : il.items) items.add(item.value);
            return ctadFromList(t, items, tok);
        }
        var args = new ArrayList<E>();
        if (d.parenInit != null) {
            args.addAll(cx.ex.args(d.parenInit));
        } else if (d.init != null) {
            args.add(sema.expr(d.init));
        }
        cx.temps.clear();
        return ctadFromArgs(t, args, tok);
    }

    @Nullable Record ctadFromList(Template t, List<Ast.Expr> items, Token tok) {
        var spec = primaryRecordSpec(t);
        if (spec != null && !items.isEmpty()) {
            for (var m : spec.members) {
                var ctor = ctorDecl(t, m);
                if (ctor == null) continue;
                var fp = Objects.requireNonNull(ctor.decl.funcPart());
                if (fp.params.isEmpty()) continue;
                var p0 = fp.params.get(0);
                var tn = p0.spec.typeName;
                if (tn == null || !Cxx.last(tn).id.equals("initializer_list") || Cxx.last(tn).targs == null) continue;
                var targs = Cxx.last(tn).targs;
                if (targs == null || targs.size() != 1) continue;
                var targ = targs.get(0).type;
                if (targ == null || targ.spec.typeName == null) continue;
                var elemName = Cxx.last(Objects.requireNonNull(targ.spec.typeName)).id;
                var idx = -1;
                for (var i = 0; i < t.params.size(); i++) {
                    if (elemName.equals(t.params.get(i).name)) idx = i;
                }
                if (idx < 0) continue;
                var first = sema.expr(items.get(0));
                cx.temps.clear();
                var et = CxxConv.decayed(first).unqual();
                var b = new ArrayList<@Nullable Object>();
                for (var i = 0; i < t.params.size(); i++) b.add(i == idx ? et : null);
                var filled = fillDefaults(t, b, tok);
                if (filled != null) return instantiateClass(t, filled, tok);
            }
        }
        var args = new ArrayList<E>();
        for (var x : items) args.add(x instanceof Ast.InitList il ? cx.ex.bracedArg(il) : sema.expr(x));
        cx.temps.clear();
        var r = ctadFromArgs(t, args, tok);
        if (r != null) return r;
        return null;
    }

    private @Nullable List<Object> fillDefaults(Template t, List<@Nullable Object> partial, Token tok) {
        var out = new ArrayList<Object>();
        for (var i = 0; i < t.params.size(); i++) {
            var v = i < partial.size() ? partial.get(i) : null;
            if (v != null) {
                out.add(v);
                continue;
            }
            var p = t.params.get(i);
            if (p.pack) {
                out.add(new Pack(new ArrayList<>()));
                continue;
            }
            var bind = partialBindings(t, out);
            if (p.defaultType != null) {
                out.add(cx.inScope(bind, () -> sema.typeName(Objects.requireNonNull(p.defaultType))));
            } else if (p.defaultValue != null) {
                var e = cx.inScope(bind, () -> sema.rv(sema.expr(Objects.requireNonNull(p.defaultValue))));
                var c = sema.constInt(e);
                out.add(new ConstVal(e.type.unqual(), c == null ? 0 : c));
            } else {
                return null;
            }
        }
        return out;
    }

    private Ast.@Nullable RecordSpec primaryRecordSpec(Template t) {
        if (t.decl instanceof Ast.SimpleDecl sd && sd.spec.record != null && sd.spec.record.hasBody) return sd.spec.record;
        return null;
    }

    private Ast.@Nullable FuncDef ctorDecl(Template t, Ast.Decl m) {
        Ast.DeclSpec spec;
        Ast.Declarator d;
        if (m instanceof Ast.FuncDef fd) {
            spec = fd.spec;
            d = fd.decl;
        } else if (m instanceof Ast.SimpleDecl sd && sd.decls.size() == 1) {
            spec = sd.spec;
            d = sd.decls.get(0);
        } else {
            return null;
        }
        if (d.name == null || d.funcPart() == null || !Cxx.last(d.name).id.equals(t.name) || spec.hasTypeSpec()) return null;
        var fd = new Ast.FuncDef(d.tok, spec, d);
        return fd;
    }

    @Nullable Record ctadFromArgs(Template t, List<E> args, Token tok) {
        if (!t.guides.isEmpty()) {
            var gr = ctadFromGuides(t, args, tok);
            if (gr != null) return gr;
        }
        var spec = primaryRecordSpec(t);
        if (spec != null) {
            for (var m : spec.members) {
                List<Ast.TemplateParam> extra = List.of();
                var decl = m;
                if (m instanceof Ast.TemplateDecl td) {
                    extra = td.params;
                    decl = td.decl;
                }
                var ctor = ctorDecl(t, decl);
                if (ctor == null) continue;
                var params = new ArrayList<>(t.params);
                params.addAll(extra);
                var pseudo = new Template(t.name, params, ctor, t.scope, 'f');
                diags.muted++;
                List<Object> b;
                try {
                    b = deduceBindings(pseudo, null, args);
                } finally {
                    diags.muted--;
                }
                cx.temps.clear();
                if (b == null) continue;
                var classArgs = new ArrayList<Object>(b.subList(0, t.params.size()));
                var r = instantiateClass(t, classArgs, tok);
                if (r == null) continue;
                diags.muted++;
                Ir.Func f;
                try {
                    var cands = new ArrayList<Object>(cx.ex.ctorsOf(r));
                    cands.addAll(ctorTemplates(r));
                    f = cx.conv.resolve(cands, null, args, null);
                } finally {
                    diags.muted--;
                }
                if (f != null) return r;
            }
            var fieldParams = new ArrayList<Ast.Param>();
            var hasCtor = false;
            for (var m : spec.members) {
                if (ctorDecl(t, m instanceof Ast.TemplateDecl td ? td.decl : m) != null) hasCtor = true;
                if (m instanceof Ast.SimpleDecl sd && !sd.spec.isStatic && !sd.spec.typedef && !sd.spec.friend) {
                    for (var d : sd.decls) {
                        if (d.name != null && d.funcPart() == null) fieldParams.add(new Ast.Param(sd.spec, d));
                    }
                }
            }
            if (!hasCtor && !fieldParams.isEmpty() && fieldParams.size() >= args.size()) {
                var spec2 = new Ast.DeclSpec(tok);
                var d2 = new Ast.Declarator(tok);
                d2.name = Ast.Name.of(tok, t.name);
                var part = new Ast.DeclPart(Ast.PartKind.FUNC, tok);
                for (var i = 0; i < args.size(); i++) {
                    var fpar = fieldParams.get(i);
                    var copy = new Ast.Declarator(fpar.decl.tok);
                    copy.parts.addAll(fpar.decl.parts);
                    part.params.add(new Ast.Param(fpar.spec, copy));
                }
                d2.parts.add(part);
                var pseudo = new Template(t.name, t.params, new Ast.FuncDef(tok, spec2, d2), t.scope, 'f');
                diags.muted++;
                List<Object> b;
                try {
                    b = deduceBindings(pseudo, null, args);
                } finally {
                    diags.muted--;
                }
                cx.temps.clear();
                if (b != null) return instantiateClass(t, b, tok);
            }
        }
        if (args.size() == 1 && args.get(0).type.rec != null && args.get(0).type.rec.template == t) return args.get(0).type.rec;
        diags.error(tok, "no viable constructor or deduction guide for deduction of template arguments of '" + t.name + "'");
        return null;
    }

    private @Nullable Object stdMember(String name) {
        var std = sema.global.names.get("std");
        if (!(std instanceof Namespace ns)) return null;
        return cx.lookupHere(ns.scope, name);
    }

    @Nullable Record instantiateStd(String name, List<Object> args, Token tok) {
        var o = stdMember(name);
        if (o instanceof Template t && t.isClass()) return instantiateClass(t, args, tok);
        return null;
    }

    @Nullable Record instantiateStdClass(String name, Token tok) {
        return stdRecord(name);
    }

    @Nullable Record stdRecord(String name) {
        var o = stdMember(name);
        if (o instanceof Record r) return r;
        if (o instanceof Scope.Typedef td && td.type.rec != null) return td.type.rec;
        return null;
    }

    @Nullable Long tupleSize(Record r, Token tok) {
        var o = stdMember("tuple_size");
        if (!(o instanceof Template t) || !t.isClass()) return null;
        var any = false;
        for (var p : t.partials) {
            diags.muted++;
            try {
                if (matchPartial(p, List.of(CType.record(r))) != null) any = true;
            } finally {
                diags.muted--;
            }
        }
        if (!any && !t.explicit.containsKey(key(List.of(CType.record(r))))) return null;
        var inst = instantiateClass(t, List.of(CType.record(r)), tok);
        if (inst == null || !inst.complete) return null;
        var v = cx.scopeOf(inst).names.get("value");
        if (v == null) {
            var f = cx.findMember(inst, "value");
            v = f == null ? null : f.entity;
        }
        if (v instanceof Ir.Var var) {
            if (var.constValue != null) return var.constValue;
            if (var.init != null && var.init.expr != null) return sema.constInt(var.init.expr);
        }
        return null;
    }

    static boolean isPackName(Object o) {
        return o instanceof Pack || o instanceof CxxSyms.ParamPack;
    }

    @SuppressWarnings("unused")
    private static final LinkedHashSet<String> UNUSED = new LinkedHashSet<>();
}
