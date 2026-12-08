// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

abstract class Node {
    int line;
    int col;
    int endLine;
    int endCol;

    final <T extends Node> T at(int line, int col, int endLine, int endCol) {
        this.line = line;
        this.col = col;
        this.endLine = endLine;
        this.endCol = endCol;
        @SuppressWarnings("unchecked") var self = (T) this;
        return self;
    }

    final <T extends Node> T at(Token start, Token end) {
        return at(start.line, start.col, end.endLine, end.endCol);
    }

    final <T extends Node> T at(Node start, Node end) {
        return at(start.line, start.col, end.endLine, end.endCol);
    }

    final <T extends Node> T at(Token start, Node end) {
        return at(start.line, start.col, end.endLine, end.endCol);
    }

    final <T extends Node> T at(Node start, Token end) {
        return at(start.line, start.col, end.endLine, end.endCol);
    }

    abstract static class Expr extends Node {
    }

    static final class Name extends Expr {
        final String id;

        Name(String id) {
            this.id = id;
        }
    }

    static final class IntLit extends Expr {
        final String value;

        IntLit(String value) {
            this.value = value;
        }
    }

    static final class FloatLit extends Expr {
        final double value;

        FloatLit(double value) {
            this.value = value;
        }
    }

    static final class ImagLit extends Expr {
        final double value;

        ImagLit(double value) {
            this.value = value;
        }
    }

    static final class StrLit extends Expr {
        final String value;

        StrLit(String value) {
            this.value = value;
        }
    }

    static final class BytesLit extends Expr {
        final String value;

        BytesLit(String value) {
            this.value = value;
        }
    }

    static final class BoolLit extends Expr {
        final boolean value;

        BoolLit(boolean value) {
            this.value = value;
        }
    }

    static final class NoneLit extends Expr {
    }

    static final class EllipsisLit extends Expr {
    }

    static final class JoinedStr extends Expr {
        final List<Expr> values;

        JoinedStr(List<Expr> values) {
            this.values = values;
        }
    }

    static final class FormattedValue extends Expr {
        final Expr value;
        final char conversion;
        final @Nullable JoinedStr formatSpec;

        FormattedValue(Expr value, char conversion, @Nullable JoinedStr formatSpec) {
            this.value = value;
            this.conversion = conversion;
            this.formatSpec = formatSpec;
        }
    }

    static final class BinOp extends Expr {
        final String op;
        final Expr left;
        final Expr right;

        BinOp(String op, Expr left, Expr right) {
            this.op = op;
            this.left = left;
            this.right = right;
        }
    }

    static final class UnaryOp extends Expr {
        final String op;
        final Expr operand;

        UnaryOp(String op, Expr operand) {
            this.op = op;
            this.operand = operand;
        }
    }

    static final class BoolOp extends Expr {
        final boolean isAnd;
        final List<Expr> values;

        BoolOp(boolean isAnd, List<Expr> values) {
            this.isAnd = isAnd;
            this.values = values;
        }
    }

    static final class Compare extends Expr {
        final Expr left;
        final List<String> ops;
        final List<Expr> comparators;

        Compare(Expr left, List<String> ops, List<Expr> comparators) {
            this.left = left;
            this.ops = ops;
            this.comparators = comparators;
        }
    }

    static final class IfExp extends Expr {
        final Expr test;
        final Expr body;
        final Expr orelse;

        IfExp(Expr test, Expr body, Expr orelse) {
            this.test = test;
            this.body = body;
            this.orelse = orelse;
        }
    }

    static final class Lambda extends Expr {
        final Arguments args;
        final Expr body;
        @Nullable Scope scope;

        Lambda(Arguments args, Expr body) {
            this.args = args;
            this.body = body;
        }
    }

    static final class NamedExpr extends Expr {
        final Name target;
        final Expr value;

        NamedExpr(Name target, Expr value) {
            this.target = target;
            this.value = value;
        }
    }

    static final class Keyword extends Node {
        final @Nullable String arg;
        final Expr value;

        Keyword(@Nullable String arg, Expr value) {
            this.arg = arg;
            this.value = value;
        }
    }

    static final class Call extends Expr {
        final Expr func;
        final List<Expr> args;
        final List<Keyword> keywords;

        Call(Expr func, List<Expr> args, List<Keyword> keywords) {
            this.func = func;
            this.args = args;
            this.keywords = keywords;
        }
    }

    static final class Attribute extends Expr {
        final Expr value;
        final String attr;

        Attribute(Expr value, String attr) {
            this.value = value;
            this.attr = attr;
        }
    }

    static final class Subscript extends Expr {
        final Expr value;
        final Expr slice;

        Subscript(Expr value, Expr slice) {
            this.value = value;
            this.slice = slice;
        }
    }

    static final class Slice extends Expr {
        final @Nullable Expr lower;
        final @Nullable Expr upper;
        final @Nullable Expr step;

        Slice(@Nullable Expr lower, @Nullable Expr upper, @Nullable Expr step) {
            this.lower = lower;
            this.upper = upper;
            this.step = step;
        }
    }

    static final class Starred extends Expr {
        final Expr value;

        Starred(Expr value) {
            this.value = value;
        }
    }

    static final class ListExpr extends Expr {
        final List<Expr> elts;

        ListExpr(List<Expr> elts) {
            this.elts = elts;
        }
    }

    static final class TupleExpr extends Expr {
        final List<Expr> elts;
        boolean parenthesized;

        TupleExpr(List<Expr> elts) {
            this.elts = elts;
        }
    }

    static final class SetExpr extends Expr {
        final List<Expr> elts;

        SetExpr(List<Expr> elts) {
            this.elts = elts;
        }
    }

    static final class DictExpr extends Expr {
        final List<@Nullable Expr> keys;
        final List<Expr> values;

        DictExpr(List<@Nullable Expr> keys, List<Expr> values) {
            this.keys = keys;
            this.values = values;
        }
    }

    static final class Comprehension extends Node {
        final Expr target;
        final Expr iter;
        final List<Expr> ifs;
        final boolean isAsync;

        Comprehension(Expr target, Expr iter, List<Expr> ifs, boolean isAsync) {
            this.target = target;
            this.iter = iter;
            this.ifs = ifs;
            this.isAsync = isAsync;
        }
    }

    static final class Comp extends Expr {
        final String kind;
        final Expr elt;
        final @Nullable Expr value;
        final List<Comprehension> generators;
        @Nullable Scope scope;

        Comp(String kind, Expr elt, @Nullable Expr value, List<Comprehension> generators) {
            this.kind = kind;
            this.elt = elt;
            this.value = value;
            this.generators = generators;
        }
    }

    static final class Await extends Expr {
        final Expr value;

        Await(Expr value) {
            this.value = value;
        }
    }

    static final class Yield extends Expr {
        final @Nullable Expr value;

        Yield(@Nullable Expr value) {
            this.value = value;
        }
    }

    static final class YieldFrom extends Expr {
        final Expr value;

        YieldFrom(Expr value) {
            this.value = value;
        }
    }

    abstract static class Stmt extends Node {
    }

    static final class ExprStmt extends Stmt {
        final Expr value;

        ExprStmt(Expr value) {
            this.value = value;
        }
    }

    static final class Assign extends Stmt {
        final List<Expr> targets;
        final Expr value;

        Assign(List<Expr> targets, Expr value) {
            this.targets = targets;
            this.value = value;
        }
    }

    static final class AugAssign extends Stmt {
        final Expr target;
        final String op;
        final Expr value;

        AugAssign(Expr target, String op, Expr value) {
            this.target = target;
            this.op = op;
            this.value = value;
        }
    }

    static final class AnnAssign extends Stmt {
        final Expr target;
        final Expr annotation;
        final @Nullable Expr value;
        final boolean simple;

        AnnAssign(Expr target, Expr annotation, @Nullable Expr value, boolean simple) {
            this.target = target;
            this.annotation = annotation;
            this.value = value;
            this.simple = simple;
        }
    }

    static final class Delete extends Stmt {
        final List<Expr> targets;

        Delete(List<Expr> targets) {
            this.targets = targets;
        }
    }

    static final class Pass extends Stmt {
    }

    static final class Break extends Stmt {
    }

    static final class Continue extends Stmt {
    }

    static final class Return extends Stmt {
        final @Nullable Expr value;

        Return(@Nullable Expr value) {
            this.value = value;
        }
    }

    static final class Raise extends Stmt {
        final @Nullable Expr exc;
        final @Nullable Expr cause;

        Raise(@Nullable Expr exc, @Nullable Expr cause) {
            this.exc = exc;
            this.cause = cause;
        }
    }

    static final class Global extends Stmt {
        final List<String> names;

        Global(List<String> names) {
            this.names = names;
        }
    }

    static final class Nonlocal extends Stmt {
        final List<String> names;

        Nonlocal(List<String> names) {
            this.names = names;
        }
    }

    static final class If extends Stmt {
        final Expr test;
        final List<Stmt> body;
        final List<Stmt> orelse;
        boolean isElif;

        If(Expr test, List<Stmt> body, List<Stmt> orelse) {
            this.test = test;
            this.body = body;
            this.orelse = orelse;
        }
    }

    static final class While extends Stmt {
        final Expr test;
        final List<Stmt> body;
        final List<Stmt> orelse;

        While(Expr test, List<Stmt> body, List<Stmt> orelse) {
            this.test = test;
            this.body = body;
            this.orelse = orelse;
        }
    }

    static final class For extends Stmt {
        final Expr target;
        final Expr iter;
        final List<Stmt> body;
        final List<Stmt> orelse;
        final boolean isAsync;

        For(Expr target, Expr iter, List<Stmt> body, List<Stmt> orelse, boolean isAsync) {
            this.target = target;
            this.iter = iter;
            this.body = body;
            this.orelse = orelse;
            this.isAsync = isAsync;
        }
    }

    static final class ExceptHandler extends Node {
        final @Nullable Expr type;
        final @Nullable String name;
        final List<Stmt> body;

        ExceptHandler(@Nullable Expr type, @Nullable String name, List<Stmt> body) {
            this.type = type;
            this.name = name;
            this.body = body;
        }
    }

    static final class Try extends Stmt {
        final List<Stmt> body;
        final List<ExceptHandler> handlers;
        final List<Stmt> orelse;
        final List<Stmt> finalbody;

        Try(List<Stmt> body, List<ExceptHandler> handlers, List<Stmt> orelse, List<Stmt> finalbody) {
            this.body = body;
            this.handlers = handlers;
            this.orelse = orelse;
            this.finalbody = finalbody;
        }
    }

    static final class WithItem extends Node {
        final Expr contextExpr;
        final @Nullable Expr optionalVars;

        WithItem(Expr contextExpr, @Nullable Expr optionalVars) {
            this.contextExpr = contextExpr;
            this.optionalVars = optionalVars;
        }
    }

    static final class With extends Stmt {
        final List<WithItem> items;
        final List<Stmt> body;
        final boolean isAsync;

        With(List<WithItem> items, List<Stmt> body, boolean isAsync) {
            this.items = items;
            this.body = body;
            this.isAsync = isAsync;
        }
    }

    static final class Arg extends Node {
        final String name;
        final @Nullable Expr annotation;

        Arg(String name, @Nullable Expr annotation) {
            this.name = name;
            this.annotation = annotation;
        }
    }

    static final class Arguments extends Node {
        final List<Arg> posonly = new ArrayList<>();
        final List<Arg> args = new ArrayList<>();
        @Nullable Arg vararg;
        final List<Arg> kwonly = new ArrayList<>();
        final List<@Nullable Expr> kwDefaults = new ArrayList<>();
        @Nullable Arg kwarg;
        final List<Expr> defaults = new ArrayList<>();

        List<Arg> positional() {
            var all = new ArrayList<Arg>(posonly.size() + args.size());
            all.addAll(posonly);
            all.addAll(args);
            return all;
        }
    }

    static final class FunctionDef extends Stmt {
        final String name;
        final Arguments args;
        final List<Stmt> body;
        final List<Expr> decorators;
        final @Nullable Expr returns;
        final boolean isAsync;
        @Nullable Scope scope;
        String bindName;

        FunctionDef(String name, Arguments args, List<Stmt> body, List<Expr> decorators, @Nullable Expr returns, boolean isAsync) {
            this.name = name;
            this.bindName = name;
            this.args = args;
            this.body = body;
            this.decorators = decorators;
            this.returns = returns;
            this.isAsync = isAsync;
        }
    }

    static final class ClassDef extends Stmt {
        final String name;
        final List<Expr> bases;
        final List<Keyword> keywords;
        final List<Stmt> body;
        final List<Expr> decorators;
        @Nullable Scope scope;
        String bindName;

        ClassDef(String name, List<Expr> bases, List<Keyword> keywords, List<Stmt> body, List<Expr> decorators) {
            this.name = name;
            this.bindName = name;
            this.bases = bases;
            this.keywords = keywords;
            this.body = body;
            this.decorators = decorators;
        }
    }

    static final class Alias extends Node {
        final String name;
        final @Nullable String asname;

        Alias(String name, @Nullable String asname) {
            this.name = name;
            this.asname = asname;
        }
    }

    static final class Import extends Stmt {
        final List<Alias> names;

        Import(List<Alias> names) {
            this.names = names;
        }
    }

    static final class ImportFrom extends Stmt {
        final @Nullable String module;
        final List<Alias> names;
        final int level;

        ImportFrom(@Nullable String module, List<Alias> names, int level) {
            this.module = module;
            this.names = names;
            this.level = level;
        }
    }

    static final class Assert extends Stmt {
        final Expr test;
        final @Nullable Expr msg;

        Assert(Expr test, @Nullable Expr msg) {
            this.test = test;
            this.msg = msg;
        }
    }

    static final class MatchCase extends Node {
        final Pattern pattern;
        final @Nullable Expr guard;
        final List<Stmt> body;

        MatchCase(Pattern pattern, @Nullable Expr guard, List<Stmt> body) {
            this.pattern = pattern;
            this.guard = guard;
            this.body = body;
        }
    }

    static final class Match extends Stmt {
        final Expr subject;
        final List<MatchCase> cases;

        Match(Expr subject, List<MatchCase> cases) {
            this.subject = subject;
            this.cases = cases;
        }
    }

    abstract static class Pattern extends Node {
    }

    static final class MatchValue extends Pattern {
        final Expr value;

        MatchValue(Expr value) {
            this.value = value;
        }
    }

    static final class MatchSingleton extends Pattern {
        final Expr value;

        MatchSingleton(Expr value) {
            this.value = value;
        }
    }

    static final class MatchSequence extends Pattern {
        final List<Pattern> patterns;

        MatchSequence(List<Pattern> patterns) {
            this.patterns = patterns;
        }
    }

    static final class MatchMapping extends Pattern {
        final List<Expr> keys;
        final List<Pattern> patterns;
        final @Nullable String rest;

        MatchMapping(List<Expr> keys, List<Pattern> patterns, @Nullable String rest) {
            this.keys = keys;
            this.patterns = patterns;
            this.rest = rest;
        }
    }

    static final class MatchClass extends Pattern {
        final Expr cls;
        final List<Pattern> patterns;
        final List<String> kwdAttrs;
        final List<Pattern> kwdPatterns;

        MatchClass(Expr cls, List<Pattern> patterns, List<String> kwdAttrs, List<Pattern> kwdPatterns) {
            this.cls = cls;
            this.patterns = patterns;
            this.kwdAttrs = kwdAttrs;
            this.kwdPatterns = kwdPatterns;
        }
    }

    static final class MatchStar extends Pattern {
        final @Nullable String name;

        MatchStar(@Nullable String name) {
            this.name = name;
        }
    }

    static final class MatchAs extends Pattern {
        final @Nullable Pattern pattern;
        final @Nullable String name;

        MatchAs(@Nullable Pattern pattern, @Nullable String name) {
            this.pattern = pattern;
            this.name = name;
        }
    }

    static final class MatchOr extends Pattern {
        final List<Pattern> patterns;

        MatchOr(List<Pattern> patterns) {
            this.patterns = patterns;
        }
    }

    static final class Module extends Node {
        final List<Stmt> body;
        @Nullable Scope scope;

        Module(List<Stmt> body) {
            this.body = body;
        }
    }
}
