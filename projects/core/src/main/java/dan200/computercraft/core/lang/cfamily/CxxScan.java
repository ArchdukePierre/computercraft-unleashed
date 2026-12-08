// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

import java.util.Set;

final class CxxScan {
    private CxxScan() {
    }

    static void idents(@Nullable Object node, Set<String> out, boolean @Nullable [] usesThis) {
        if (node == null) return;
        if (node instanceof Ast.Ident id) {
            if (id.name.decltypeQual != null) idents(id.name.decltypeQual, out, usesThis);
            if (!id.name.global && !id.name.parts.isEmpty()) out.add(id.name.parts.get(0).id);
            for (var p : id.name.parts) targs(p, out, usesThis);
        } else if (node instanceof Ast.This) {
            if (usesThis != null) usesThis[0] = true;
        } else if (node instanceof Ast.Unary u) {
            idents(u.e, out, usesThis);
        } else if (node instanceof Ast.Binary b) {
            idents(b.l, out, usesThis);
            idents(b.r, out, usesThis);
        } else if (node instanceof Ast.Cond c) {
            idents(c.c, out, usesThis);
            idents(c.a, out, usesThis);
            idents(c.b, out, usesThis);
        } else if (node instanceof Ast.Call c) {
            idents(c.fn, out, usesThis);
            for (var a : c.args) idents(a, out, usesThis);
        } else if (node instanceof Ast.Index ix) {
            idents(ix.a, out, usesThis);
            idents(ix.i, out, usesThis);
        } else if (node instanceof Ast.Member m) {
            idents(m.base, out, usesThis);
            for (var p : m.member.parts) targs(p, out, usesThis);
        } else if (node instanceof Ast.Cast c) {
            typeName(c.type, out, usesThis);
            idents(c.e, out, usesThis);
        } else if (node instanceof Ast.SizeOf so) {
            idents(so.e, out, usesThis);
            if (so.type != null) typeName(so.type, out, usesThis);
        } else if (node instanceof Ast.SizeofPack sp) {
            out.add(sp.name.id());
        } else if (node instanceof Ast.CompoundLit cl) {
            typeName(cl.type, out, usesThis);
            idents(cl.init, out, usesThis);
        } else if (node instanceof Ast.InitList il) {
            for (var it : il.items) {
                idents(it.value, out, usesThis);
                for (var d : it.designators) {
                    idents(d.index, out, usesThis);
                    idents(d.indexHigh, out, usesThis);
                }
            }
        } else if (node instanceof Ast.Construct c) {
            typeName(c.type, out, usesThis);
            for (var a : c.args) idents(a, out, usesThis);
        } else if (node instanceof Ast.New n) {
            for (var a : n.placement) idents(a, out, usesThis);
            if (n.type != null) typeName(n.type, out, usesThis);
            if (n.init != null) {
                for (var a : n.init) idents(a, out, usesThis);
            }
        } else if (node instanceof Ast.Delete d) {
            idents(d.e, out, usesThis);
        } else if (node instanceof Ast.Throw t) {
            idents(t.e, out, usesThis);
        } else if (node instanceof Ast.Lambda l) {
            for (var c : l.captures) {
                if (c.init != null) {
                    idents(c.init, out, usesThis);
                } else if (!c.name.equals("=") && !c.name.equals("&") && !c.name.equals("this") && !c.name.equals("*this")) {
                    out.add(c.name);
                }
                if (c.name.equals("this") && usesThis != null) usesThis[0] = true;
            }
            if (l.body != null) idents(l.body, out, usesThis);
        } else if (node instanceof Ast.Typeid t) {
            idents(t.e, out, usesThis);
            if (t.type != null) typeName(t.type, out, usesThis);
        } else if (node instanceof Ast.Noexcept n) {
            idents(n.e, out, usesThis);
        } else if (node instanceof Ast.PackExpansion pe) {
            if (!skipsExpansions(usesThis)) idents(pe.e, out, usesThis);
        } else if (node instanceof Ast.Fold f) {
            if (!skipsExpansions(usesThis)) {
                idents(f.lhs, out, usesThis);
                idents(f.rhs, out, usesThis);
            }
        } else if (node instanceof Ast.Generic g) {
            idents(g.control, out, usesThis);
            for (var a : g.assocs) idents(a.value, out, usesThis);
        } else if (node instanceof Ast.StmtExpr se) {
            idents(se.body, out, usesThis);
        } else if (node instanceof Ast.TypeBuiltin tb) {
            for (var a : tb.args) idents(a, out, usesThis);
            for (var t : tb.types) typeName(t, out, usesThis);
        } else if (node instanceof Ast.Compound c) {
            for (var s : c.stmts) idents(s, out, usesThis);
        } else if (node instanceof Ast.ExprStmt es) {
            idents(es.e, out, usesThis);
        } else if (node instanceof Ast.DeclStmt ds) {
            decl(ds.decl, out, usesThis);
        } else if (node instanceof Ast.If is) {
            idents(is.init, out, usesThis);
            idents(is.cond, out, usesThis);
            if (is.condDecl != null) decl(is.condDecl, out, usesThis);
            idents(is.then, out, usesThis);
            idents(is.otherwise, out, usesThis);
        } else if (node instanceof Ast.While ws) {
            idents(ws.cond, out, usesThis);
            if (ws.condDecl != null) decl(ws.condDecl, out, usesThis);
            idents(ws.body, out, usesThis);
        } else if (node instanceof Ast.DoWhile dw) {
            idents(dw.body, out, usesThis);
            idents(dw.cond, out, usesThis);
        } else if (node instanceof Ast.For fs) {
            idents(fs.init, out, usesThis);
            idents(fs.cond, out, usesThis);
            if (fs.condDecl != null) decl(fs.condDecl, out, usesThis);
            idents(fs.step, out, usesThis);
            idents(fs.body, out, usesThis);
        } else if (node instanceof Ast.RangeFor rf) {
            idents(rf.init, out, usesThis);
            decl(rf.decl, out, usesThis);
            idents(rf.range, out, usesThis);
            idents(rf.body, out, usesThis);
        } else if (node instanceof Ast.Switch sw) {
            idents(sw.init, out, usesThis);
            idents(sw.cond, out, usesThis);
            if (sw.condDecl != null) decl(sw.condDecl, out, usesThis);
            idents(sw.body, out, usesThis);
        } else if (node instanceof Ast.Case cs) {
            idents(cs.value, out, usesThis);
            idents(cs.body, out, usesThis);
        } else if (node instanceof Ast.Default df) {
            idents(df.body, out, usesThis);
        } else if (node instanceof Ast.Return r) {
            idents(r.e, out, usesThis);
        } else if (node instanceof Ast.Label l) {
            idents(l.body, out, usesThis);
        } else if (node instanceof Ast.Try t) {
            idents(t.body, out, usesThis);
            for (var h : t.handlers) idents(h.body, out, usesThis);
        }
    }

    private static boolean skipsExpansions(boolean @Nullable [] flags) {
        return flags != null && flags.length > 1 && flags[1];
    }

    private static void targs(Ast.NamePart p, Set<String> out, boolean @Nullable [] usesThis) {
        if (p.targs == null) return;
        for (var a : p.targs) {
            if (a.type != null) typeName(a.type, out, usesThis);
            if (a.expr != null) idents(a.expr, out, usesThis);
        }
    }

    private static void typeName(Ast.TypeName tn, Set<String> out, boolean @Nullable [] usesThis) {
        spec(tn.spec, out, usesThis);
        declarator(tn.decl, out, usesThis);
    }

    private static void spec(Ast.DeclSpec s, Set<String> out, boolean @Nullable [] usesThis) {
        if (s.typeName != null) {
            out.add(s.typeName.parts.isEmpty() ? "" : s.typeName.parts.get(0).id);
            for (var p : s.typeName.parts) targs(p, out, usesThis);
        }
        if (s.typeofExpr != null) idents(s.typeofExpr, out, usesThis);
        if (s.typeofType != null) typeName(s.typeofType, out, usesThis);
    }

    private static void declarator(Ast.Declarator d, Set<String> out, boolean @Nullable [] usesThis) {
        for (var part : d.parts) {
            if (part.size != null) idents(part.size, out, usesThis);
            for (var p : part.params) {
                spec(p.spec, out, usesThis);
                declarator(p.decl, out, usesThis);
            }
        }
        if (d.init != null) idents(d.init, out, usesThis);
        if (d.parenInit != null) {
            for (var a : d.parenInit) idents(a, out, usesThis);
        }
    }

    private static void decl(Ast.Decl d, Set<String> out, boolean @Nullable [] usesThis) {
        if (d instanceof Ast.SimpleDecl sd) {
            spec(sd.spec, out, usesThis);
            for (var x : sd.decls) declarator(x, out, usesThis);
        }
    }

    static void declared(@Nullable Object node, Set<String> out) {
        if (node == null) return;
        if (node instanceof Ast.Compound c) {
            for (var s : c.stmts) declared(s, out);
        } else if (node instanceof Ast.DeclStmt ds && ds.decl instanceof Ast.SimpleDecl sd) {
            for (var x : sd.decls) {
                if (x.name != null && x.name.parts.size() == 1) out.add(x.name.id());
                if (x.bindings != null) {
                    for (var b : x.bindings) out.add(b.text);
                }
            }
        } else if (node instanceof Ast.If is) {
            declared(is.init, out);
            if (is.condDecl != null) declared(new Ast.DeclStmt(is.tok, is.condDecl), out);
            declared(is.then, out);
            declared(is.otherwise, out);
        } else if (node instanceof Ast.While ws) {
            declared(ws.body, out);
        } else if (node instanceof Ast.DoWhile dw) {
            declared(dw.body, out);
        } else if (node instanceof Ast.For fs) {
            declared(fs.init, out);
            declared(fs.body, out);
        } else if (node instanceof Ast.RangeFor rf) {
            declared(new Ast.DeclStmt(rf.tok, rf.decl), out);
            declared(rf.body, out);
        } else if (node instanceof Ast.Switch sw) {
            declared(sw.body, out);
        } else if (node instanceof Ast.Case cs) {
            declared(cs.body, out);
        } else if (node instanceof Ast.Default df) {
            declared(df.body, out);
        } else if (node instanceof Ast.Label l) {
            declared(l.body, out);
        } else if (node instanceof Ast.Try t) {
            declared(t.body, out);
            for (var h : t.handlers) {
                if (h.param != null && h.param.decl.name != null) out.add(h.param.decl.name.id());
                declared(h.body, out);
            }
        }
    }
}
