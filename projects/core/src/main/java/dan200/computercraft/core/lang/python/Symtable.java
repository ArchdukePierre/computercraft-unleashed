// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.python.Node.Expr;
import dan200.computercraft.core.lang.python.Node.Stmt;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.List;

final class Symtable {
    private Scope current;
    private int loopDepth;
    private int blockDepth;
    private final boolean interactive;

    private Symtable(Scope module, boolean interactive) {
        this.current = module;
        this.interactive = interactive;
    }

    static Scope build(Node.Module module, boolean interactive) {
        var scope = new Scope(Scope.Kind.MODULE, null, "<module>", module);
        module.scope = scope;
        var table = new Symtable(scope, interactive);
        for (var stmt : module.body) table.stmt(stmt);
        table.checkNonlocals(scope);
        scope.resolve();
        return scope;
    }

    private void checkNonlocals(Scope scope) {
        for (var name : scope.nonlocals) {
            if (scope.findEnclosingOrNull(name) == null) {
                var node = nonlocalNode(scope.node, name);
                throw PySyntaxError.at("no binding for nonlocal '" + name + "' found", node == null ? scope.node : node);
            }
        }
        for (var child : scope.children) checkNonlocals(child);
    }

    private static @Nullable Node nonlocalNode(Node root, String name) {
        var found = new Node[1];
        new NodeVisitor() {
            @Override
            void visitNode(Node node) {
                Languages.checkCancelled();
                if (found[0] == null && node instanceof Node.Nonlocal n && n.names.contains(name)) found[0] = node;
            }
        }.visit(root);
        return found[0];
    }

    private void bind(String name) {
        current.assigned.add(name);
    }

    private void use(String name) {
        current.used.add(name);
        if ((name.equals("super") || name.equals("__class__")) && current.kind != Scope.Kind.MODULE) {
            markClassCell();
        }
    }

    private void markClassCell() {
        Scope fn = null;
        for (var s = current; s != null; s = s.parent) {
            if (s.kind == Scope.Kind.FUNCTION && fn == null) fn = s;
            if (s.kind == Scope.Kind.CLASS && fn != null) {
                s.needsClassCell = true;
                for (var f = current; f != s; f = f.parent) {
                    if (f == null) break;
                    f.usesClassCell = true;
                }
                return;
            }
        }
    }

    private void stmts(List<Stmt> body) {
        for (var stmt : body) stmt(stmt);
    }

    private void stmt(Stmt s) {
        if (s instanceof Node.FunctionDef f) {
            exprs(f.decorators);
            arguments(f.args, true);
            if (f.returns != null) expr(f.returns);
            bind(f.bindName);
            var scope = new Scope(Scope.Kind.FUNCTION, current, f.name, f);
            scope.qualname = qualname(f.name);
            f.scope = scope;
            enterFunction(scope, f.args, () -> stmts(f.body));
        } else if (s instanceof Node.ClassDef c) {
            exprs(c.decorators);
            exprs(c.bases);
            for (var k : c.keywords) expr(k.value);
            checkKeywords(c.keywords);
            bind(c.bindName);
            var scope = new Scope(Scope.Kind.CLASS, current, c.name, c);
            scope.qualname = qualname(c.name);
            c.scope = scope;
            var saved = current;
            var savedLoop = loopDepth;
            var savedBlock = blockDepth;
            current = scope;
            loopDepth = 0;
            blockDepth = 0;
            stmts(c.body);
            current = saved;
            loopDepth = savedLoop;
            blockDepth = savedBlock;
        } else if (s instanceof Node.Assign a) {
            expr(a.value);
            for (var t : a.targets) target(t);
        } else if (s instanceof Node.AugAssign a) {
            if (a.target instanceof Node.Name n) {
                use(n.id);
                bind(n.id);
            } else {
                expr(a.target);
            }
            expr(a.value);
        } else if (s instanceof Node.AnnAssign a) {
            if (a.target instanceof Node.Name n) {
                if (current.globals.contains(n.id) && current.kind != Scope.Kind.MODULE && a.simple) {
                    throw PySyntaxError.at("annotated name '" + n.id + "' can't be global", a);
                }
                if (current.nonlocals.contains(n.id) && a.simple) {
                    throw PySyntaxError.at("annotated name '" + n.id + "' can't be nonlocal", a);
                }
                if (a.value != null || current.kind != Scope.Kind.FUNCTION) bind(n.id);
                else bind(n.id);
            } else {
                expr(a.target);
            }
            if (current.kind != Scope.Kind.FUNCTION) expr(a.annotation);
            if (a.value != null) expr(a.value);
        } else if (s instanceof Node.Delete d) {
            for (var t : d.targets) delTarget(t);
        } else if (s instanceof Node.Return r) {
            if (current.kind != Scope.Kind.FUNCTION) throw PySyntaxError.at("'return' outside function", r);
            if (r.value != null) expr(r.value);
        } else if (s instanceof Node.Raise r) {
            if (r.exc != null) expr(r.exc);
            if (r.cause != null) expr(r.cause);
        } else if (s instanceof Node.Global g) {
            for (var name : g.names) {
                if (current.parameters.contains(name)) throw PySyntaxError.at("name '" + name + "' is parameter and global", g);
                if (current.nonlocals.contains(name)) throw PySyntaxError.at("name '" + name + "' is nonlocal and global", g);
                if (current.kind != Scope.Kind.MODULE || interactive) {
                    if (current.used.contains(name)) throw PySyntaxError.at("name '" + name + "' is used prior to global declaration", g);
                    if (current.assigned.contains(name)) {
                        throw PySyntaxError.at("name '" + name + "' is assigned to before global declaration", g);
                    }
                }
                current.globals.add(name);
            }
        } else if (s instanceof Node.Nonlocal n) {
            if (current.kind == Scope.Kind.MODULE) throw PySyntaxError.at("nonlocal declaration not allowed at module level", n);
            for (var name : n.names) {
                if (current.parameters.contains(name)) throw PySyntaxError.at("name '" + name + "' is parameter and nonlocal", n);
                if (current.globals.contains(name)) throw PySyntaxError.at("name '" + name + "' is nonlocal and global", n);
                if (current.used.contains(name)) throw PySyntaxError.at("name '" + name + "' is used prior to nonlocal declaration", n);
                if (current.assigned.contains(name)) {
                    throw PySyntaxError.at("name '" + name + "' is assigned to before nonlocal declaration", n);
                }
                current.nonlocals.add(name);
            }
        } else if (s instanceof Node.If i) {
            expr(i.test);
            stmts(i.body);
            stmts(i.orelse);
        } else if (s instanceof Node.While w) {
            expr(w.test);
            block(s);
            loopDepth++;
            stmts(w.body);
            loopDepth--;
            blockDepth--;
            stmts(w.orelse);
        } else if (s instanceof Node.For f) {
            expr(f.iter);
            target(f.target);
            block(s);
            loopDepth++;
            stmts(f.body);
            loopDepth--;
            blockDepth--;
            stmts(f.orelse);
        } else if (s instanceof Node.Try t) {
            block(s);
            stmts(t.body);
            for (var h : t.handlers) {
                if (h.type != null) expr(h.type);
                if (h.name != null) {
                    bind(h.name);
                    current.deleted.add(h.name);
                }
                stmts(h.body);
            }
            stmts(t.orelse);
            stmts(t.finalbody);
            blockDepth--;
        } else if (s instanceof Node.With w) {
            block(s);
            for (var item : w.items) {
                expr(item.contextExpr);
                if (item.optionalVars != null) target(item.optionalVars);
            }
            stmts(w.body);
            blockDepth--;
        } else if (s instanceof Node.Import imp) {
            for (var alias : imp.names) {
                var name = alias.asname != null ? alias.asname : alias.name.split("\\.")[0];
                bind(name);
            }
        } else if (s instanceof Node.ImportFrom imp) {
            for (var alias : imp.names) {
                if (alias.name.equals("*")) {
                    if (current.kind != Scope.Kind.MODULE) throw PySyntaxError.at("import * only allowed at module level", imp);
                    continue;
                }
                bind(alias.asname != null ? alias.asname : alias.name);
            }
        } else if (s instanceof Node.Assert a) {
            expr(a.test);
            if (a.msg != null) expr(a.msg);
        } else if (s instanceof Node.ExprStmt e) {
            expr(e.value);
        } else if (s instanceof Node.Break b) {
            if (loopDepth == 0) throw PySyntaxError.at("'break' outside loop", b);
        } else if (s instanceof Node.Continue c) {
            if (loopDepth == 0) throw PySyntaxError.at("'continue' not properly in loop", c);
        } else if (s instanceof Node.Match m) {
            expr(m.subject);
            for (var c : m.cases) {
                pattern(c.pattern);
                if (c.guard != null) expr(c.guard);
                stmts(c.body);
            }
        }
    }

    private void block(Node s) {
        if (++blockDepth > 20) throw PySyntaxError.at("too many statically nested blocks", s);
    }

    private String qualname(String name) {
        var parentName = current.qualname;
        if (current.kind == Scope.Kind.MODULE) return name;
        if (current.kind == Scope.Kind.FUNCTION) return parentName + ".<locals>." + name;
        return parentName + "." + name;
    }

    private void enterFunction(Scope scope, Node.Arguments args, Runnable body) {
        for (var a : args.posonly) scope.parameters.add(a.name);
        for (var a : args.args) scope.parameters.add(a.name);
        if (args.vararg != null) scope.parameters.add(args.vararg.name);
        for (var a : args.kwonly) scope.parameters.add(a.name);
        if (args.kwarg != null) scope.parameters.add(args.kwarg.name);
        var saved = current;
        var savedLoop = loopDepth;
        var savedBlock = blockDepth;
        current = scope;
        loopDepth = 0;
        blockDepth = 0;
        body.run();
        current = saved;
        loopDepth = savedLoop;
        blockDepth = savedBlock;
    }

    private void arguments(Node.Arguments args, boolean annotations) {
        exprs(args.defaults);
        for (var d : args.kwDefaults) {
            if (d != null) expr(d);
        }
        if (annotations) {
            for (var a : args.positional()) {
                if (a.annotation != null) expr(a.annotation);
            }
            if (args.vararg != null && args.vararg.annotation != null) expr(args.vararg.annotation);
            for (var a : args.kwonly) {
                if (a.annotation != null) expr(a.annotation);
            }
            if (args.kwarg != null && args.kwarg.annotation != null) expr(args.kwarg.annotation);
        }
    }

    private void exprs(List<? extends Expr> list) {
        for (var e : list) expr(e);
    }

    private void target(Expr t) {
        if (t instanceof Node.Name n) {
            bind(n.id);
        } else if (t instanceof Node.Starred s) {
            target(s.value);
        } else if (t instanceof Node.TupleExpr tuple) {
            for (var e : tuple.elts) target(e);
        } else if (t instanceof Node.ListExpr list) {
            for (var e : list.elts) target(e);
        } else {
            expr(t);
        }
    }

    private void delTarget(Expr t) {
        if (t instanceof Node.Name n) {
            bind(n.id);
            current.deleted.add(n.id);
        } else if (t instanceof Node.TupleExpr tuple) {
            for (var e : tuple.elts) delTarget(e);
        } else if (t instanceof Node.ListExpr list) {
            for (var e : list.elts) delTarget(e);
        } else {
            expr(t);
        }
    }

    private void pattern(Node.Pattern p) {
        if (p instanceof Node.MatchValue v) {
            expr(v.value);
        } else if (p instanceof Node.MatchSingleton) {
            return;
        } else if (p instanceof Node.MatchSequence s) {
            for (var q : s.patterns) pattern(q);
        } else if (p instanceof Node.MatchMapping m) {
            exprs(m.keys);
            for (var q : m.patterns) pattern(q);
            if (m.rest != null) bind(m.rest);
        } else if (p instanceof Node.MatchClass c) {
            expr(c.cls);
            for (var q : c.patterns) pattern(q);
            for (var q : c.kwdPatterns) pattern(q);
        } else if (p instanceof Node.MatchStar s) {
            if (s.name != null) bind(s.name);
        } else if (p instanceof Node.MatchAs a) {
            if (a.pattern != null) pattern(a.pattern);
            if (a.name != null) bind(a.name);
        } else if (p instanceof Node.MatchOr o) {
            for (var q : o.patterns) pattern(q);
        }
    }

    private void checkKeywords(List<Node.Keyword> keywords) {
        var seen = new HashSet<String>();
        for (var k : keywords) {
            if (k.arg != null && !seen.add(k.arg)) throw PySyntaxError.at("keyword argument repeated: " + k.arg, k);
        }
    }

    private void expr(Expr e) {
        if (e instanceof Node.Name n) {
            use(n.id);
            if (n.id.equals("locals") || n.id.equals("vars") || n.id.equals("eval") || n.id.equals("exec")) {
                current.usesLocalsDict = true;
            }
        } else if (e instanceof Node.NamedExpr ne) {
            expr(ne.value);
            namedTarget(ne);
        } else if (e instanceof Node.Lambda l) {
            arguments(l.args, false);
            var scope = new Scope(Scope.Kind.FUNCTION, current, "<lambda>", l);
            scope.qualname = qualname("<lambda>");
            l.scope = scope;
            enterFunction(scope, l.args, () -> expr(l.body));
        } else if (e instanceof Node.Comp c) {
            comprehension(c);
        } else if (e instanceof Node.Yield || e instanceof Node.YieldFrom) {
            checkYield(e);
            if (e instanceof Node.Yield y && y.value != null) expr(y.value);
            if (e instanceof Node.YieldFrom y) expr(y.value);
        } else if (e instanceof Node.Await a) {
            throw PySyntaxError.at("async and await are not supported", a);
        } else if (e instanceof Node.Call c) {
            expr(c.func);
            exprs(c.args);
            for (var k : c.keywords) expr(k.value);
            checkKeywords(c.keywords);
        } else {
            new NodeVisitor() {
                @Override
                void visit(Node n) {
                    Languages.checkCancelled();
                    if (n == e) {
                        visitChildren(n);
                    } else if (n instanceof Expr child) {
                        expr(child);
                    } else {
                        visitChildren(n);
                    }
                }

                @Override
                void visitNode(Node node) {
                    Languages.checkCancelled();
                }
            }.visit(e);
        }
    }

    private void checkYield(Expr e) {
        if (current.kind == Scope.Kind.COMPREHENSION) {
            var comp = (Node.Comp) current.node;
            var what = switch (comp.kind) {
                case "list" -> "list comprehension";
                case "set" -> "set comprehension";
                case "dict" -> "dict comprehension";
                default -> "generator expression";
            };
            throw PySyntaxError.at("'yield' inside " + what, e);
        }
        if (current.kind != Scope.Kind.FUNCTION) throw PySyntaxError.at("'yield' outside function", e);
        current.isGenerator = true;
    }

    private void namedTarget(Node.NamedExpr ne) {
        var name = ne.target.id;
        if (current.kind != Scope.Kind.COMPREHENSION) {
            bind(name);
            return;
        }
        var scope = current;
        while (scope.kind == Scope.Kind.COMPREHENSION) {
            var comp = (Node.Comp) scope.node;
            for (var gen : comp.generators) {
                if (targetBinds(gen.target, name)) {
                    throw PySyntaxError.at("assignment expression cannot rebind comprehension iteration variable '" + name + "'", ne);
                }
            }
            scope = scope.parent;
            if (scope == null) return;
        }
        if (scope.kind == Scope.Kind.CLASS) {
            throw PySyntaxError.at("assignment expression within a comprehension cannot be used in a class body", ne);
        }
        scope.assigned.add(name);
        for (var s = current; s != scope && s != null; s = s.parent) {
            if (scope.kind == Scope.Kind.MODULE) {
                s.globals.add(name);
            } else {
                s.nonlocals.add(name);
            }
        }
    }

    private static boolean targetBinds(Expr target, String name) {
        if (target instanceof Node.Name n) return n.id.equals(name);
        if (target instanceof Node.Starred s) return targetBinds(s.value, name);
        if (target instanceof Node.TupleExpr t) {
            for (var e : t.elts) {
                if (targetBinds(e, name)) return true;
            }
        }
        if (target instanceof Node.ListExpr l) {
            for (var e : l.elts) {
                if (targetBinds(e, name)) return true;
            }
        }
        return false;
    }

    private void comprehension(Node.Comp c) {
        var first = c.generators.get(0);
        expr(first.iter);
        var name = switch (c.kind) {
            case "list" -> "<listcomp>";
            case "set" -> "<setcomp>";
            case "dict" -> "<dictcomp>";
            default -> "<genexpr>";
        };
        var scope = new Scope(Scope.Kind.COMPREHENSION, current, name, c);
        scope.qualname = qualname(name);
        if (c.kind.equals("gen")) scope.isGenerator = true;
        c.scope = scope;
        var saved = current;
        var savedLoop = loopDepth;
        current = scope;
        loopDepth = 0;
        for (var i = 0; i < c.generators.size(); i++) {
            var gen = c.generators.get(i);
            if (i > 0) {
                checkNoWalrus(gen.iter);
                expr(gen.iter);
            } else {
                checkNoWalrus(gen.iter);
            }
            target(gen.target);
            for (var cond : gen.ifs) expr(cond);
        }
        expr(c.elt);
        if (c.value != null) expr(c.value);
        current = saved;
        loopDepth = savedLoop;
    }

    private static void checkNoWalrus(Expr iter) {
        new NodeVisitor() {
            @Override
            void visitNode(Node node) {
                Languages.checkCancelled();
                if (node instanceof Node.NamedExpr) {
                    throw PySyntaxError.at("assignment expression cannot be used in a comprehension iterable expression", node);
                }
            }

            @Override
            void visit(Node n) {
                Languages.checkCancelled();
                if (n instanceof Node.Lambda || n instanceof Node.Comp && n != iter) return;
                super.visit(n);
            }
        }.visit(iter);
    }
}
