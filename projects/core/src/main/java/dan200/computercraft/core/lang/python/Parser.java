// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.python;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.python.Node.Expr;
import dan200.computercraft.core.lang.python.Node.Pattern;
import dan200.computercraft.core.lang.python.Node.Stmt;
import org.jspecify.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class Parser {
    private static final int MAX_DEPTH = 300;
    private static final Set<String> KEYWORDS = Set.of(
        "False", "None", "True", "and", "as", "assert", "async", "await", "break", "class", "continue", "def", "del",
        "elif", "else", "except", "finally", "for", "from", "global", "if", "import", "in", "is", "lambda", "nonlocal",
        "not", "or", "pass", "raise", "return", "try", "while", "with", "yield"
    );
    private static final Set<String> AUG_OPS = Set.of(
        "+=", "-=", "*=", "/=", "//=", "%=", "**=", ">>=", "<<=", "&=", "|=", "^=", "@="
    );

    private final String src;
    private final List<Token> toks;
    private final Lexer lexer;
    private int p;
    private int depth;
    private @Nullable String privateName;
    private final List<Node.ImportFrom> futureImports = new ArrayList<>();

    private Parser(String src, Lexer lexer) {
        this.src = src;
        this.lexer = lexer;
        this.toks = lexer.tokens();
    }

    private String mangle(String name) {
        var cls = privateName;
        if (cls == null || !name.startsWith("__") || name.endsWith("__") || name.indexOf('.') >= 0) return name;
        var i = 0;
        while (i < cls.length() && cls.charAt(i) == '_') i++;
        if (i == cls.length()) return name;
        return "_" + cls.substring(i) + name;
    }

    static Node.Module parse(String src) {
        var lexer = Lexer.tokenize(src);
        var parser = new Parser(src, lexer);
        try {
            return parser.module();
        } catch (PySyntaxError e) {
            throw parser.preferUnclosed(e);
        }
    }

    private PySyntaxError preferUnclosed(PySyntaxError e) {
        var errorLine = String.valueOf(e.getMessage()).startsWith("invalid syntax. Perhaps you forgot a comma?") ? e.endLine : e.line;
        if (lexer.unclosedLine > 0 && errorLine > lexer.unclosedLine && !e.type.equals("IndentationError")) {
            return new PySyntaxError("'" + lexer.unclosedChar + "' was never closed", lexer.unclosedLine, lexer.unclosedCol);
        }
        return e;
    }

    private Token tok() {
        Languages.checkCancelled();
        return toks.get(p);
    }

    private Token peekTok(int k) {
        return toks.get(Math.min(p + k, toks.size() - 1));
    }

    private Token prev() {
        return toks.get(Math.max(0, p - 1));
    }

    private Token next() {
        Languages.checkCancelled();
        var t = toks.get(p);
        if (p < toks.size() - 1) p++;
        return t;
    }

    private boolean at(String s) {
        var t = tok();
        return (t.kind == Token.Kind.OP || t.kind == Token.Kind.NAME) && t.text.equals(s);
    }

    private boolean atOp(String s) {
        var t = tok();
        return t.kind == Token.Kind.OP && t.text.equals(s);
    }

    private boolean atKind(Token.Kind kind) {
        return tok().kind == kind;
    }

    private boolean accept(String s) {
        if (at(s)) {
            next();
            return true;
        }
        return false;
    }

    private Token expect(String s) {
        if (at(s)) return next();
        throw error();
    }

    private Token expectColon() {
        if (atOp(":")) return next();
        if (atKind(Token.Kind.NEWLINE)) throw PySyntaxError.at("expected ':'", tok());
        throw error();
    }

    private static boolean isKeyword(Token t) {
        return t.kind == Token.Kind.NAME && KEYWORDS.contains(t.text);
    }

    private boolean atName() {
        return tok().kind == Token.Kind.NAME && !KEYWORDS.contains(tok().text);
    }

    private String expectName() {
        if (atName()) return next().text;
        throw error();
    }

    private PySyntaxError error() {
        var t = tok();
        if (t.kind == Token.Kind.INDENT) {
            return new PySyntaxError("IndentationError", "unexpected indent", t.line, t.col, t.endLine, t.endCol);
        }
        if (t.kind == Token.Kind.DEDENT && t.line <= lineCount()) {
            return new PySyntaxError("IndentationError", "unexpected unindent", t.line, t.col, t.endLine, t.endCol);
        }
        if (t.kind == Token.Kind.END || (t.kind == Token.Kind.NEWLINE || t.kind == Token.Kind.DEDENT) && isLastLine(t)) {
            if (lexer.unclosedLine > 0) {
                return new PySyntaxError("'" + lexer.unclosedChar + "' was never closed", lexer.unclosedLine, lexer.unclosedCol);
            }
        }
        if (t.kind == Token.Kind.END) {
            return new PySyntaxError("unexpected EOF while parsing", t.line, t.col);
        }
        return PySyntaxError.at("invalid syntax", t);
    }

    private int lineCount() {
        return toks.get(toks.size() - 1).line;
    }

    private boolean isLastLine(Token t) {
        for (var i = p; i < toks.size(); i++) {
            var k = toks.get(i).kind;
            if (k != Token.Kind.NEWLINE && k != Token.Kind.DEDENT && k != Token.Kind.END) return false;
        }
        return true;
    }

    private void enter() {
        if (++depth > MAX_DEPTH) throw PySyntaxError.at("too deeply nested", tok());
    }

    private void leave() {
        depth--;
    }

    private Node.Module module() {
        var body = new ArrayList<Stmt>();
        while (!atKind(Token.Kind.END)) {
            if (atKind(Token.Kind.NEWLINE)) {
                next();
                continue;
            }
            statement(body);
        }
        checkFuture(body);
        return new Node.Module(body).at(1, 1, tok().line, tok().col);
    }

    private static final Set<String> FUTURE_FEATURES = Set.of(
        "nested_scopes", "generators", "division", "absolute_import", "with_statement", "print_function",
        "unicode_literals", "barry_as_FLUFL", "generator_stop", "annotations"
    );

    private Stmt future(Stmt s) {
        if (s instanceof Node.ImportFrom f && f.level == 0 && "__future__".equals(f.module)) futureImports.add(f);
        return s;
    }

    private void checkFuture(List<Stmt> body) {
        if (futureImports.isEmpty()) return;
        var valid = new HashSet<Node.ImportFrom>();
        var first = true;
        for (var s : body) {
            if (first && s instanceof Node.ExprStmt e && e.value instanceof Node.StrLit) {
                first = false;
                continue;
            }
            first = false;
            if (!(s instanceof Node.ImportFrom f) || !futureImports.contains(f)) break;
            for (var a : f.names) {
                if (a.name.equals("braces")) throw new PySyntaxError("not a chance", s.line, s.col, s.line, s.col);
                if (!FUTURE_FEATURES.contains(a.name)) {
                    throw new PySyntaxError("future feature " + a.name + " is not defined", s.line, s.col, s.line, s.col);
                }
            }
            valid.add(f);
        }
        for (var f : futureImports) {
            if (!valid.contains(f)) throw PySyntaxError.at("from __future__ imports must occur at the beginning of the file", f);
        }
    }

    private void statement(List<Stmt> out) {
        enter();
        try {
            var t = tok();
            if (t.kind == Token.Kind.INDENT) throw error();
            if (t.kind == Token.Kind.NAME) {
                switch (t.text) {
                    case "if" -> {
                        out.add(ifStmt());
                        return;
                    }
                    case "while" -> {
                        out.add(whileStmt());
                        return;
                    }
                    case "for" -> {
                        out.add(forStmt(false, t));
                        return;
                    }
                    case "try" -> {
                        out.add(tryStmt());
                        return;
                    }
                    case "with" -> {
                        out.add(withStmt(false, t));
                        return;
                    }
                    case "def" -> {
                        out.add(funcDef(new ArrayList<>(), false, t));
                        return;
                    }
                    case "class" -> {
                        out.add(classDef(new ArrayList<>(), t));
                        return;
                    }
                    case "async" -> {
                        throw new PySyntaxError("async and await are not supported", t.line, t.col, t.endLine, t.endCol);
                    }
                    case "match" -> {
                        var match = tryMatchStmt();
                        if (match != null) {
                            out.add(match);
                            return;
                        }
                    }
                    default -> {
                    }
                }
            } else if (t.isOp("@")) {
                out.add(decorated());
                return;
            }
            simpleStmts(out);
        } finally {
            leave();
        }
    }

    private void simpleStmts(List<Stmt> out) {
        while (true) {
            out.add(simpleStmt());
            if (accept(";")) {
                if (atKind(Token.Kind.NEWLINE)) break;
                continue;
            }
            break;
        }
        if (!atKind(Token.Kind.NEWLINE)) {
            throw invalidAfterStatement();
        }
        next();
    }

    private PySyntaxError invalidAfterStatement() {
        return error();
    }

    private Stmt simpleStmt() {
        var t = tok();
        if (t.kind == Token.Kind.NAME) {
            switch (t.text) {
                case "pass":
                    next();
                    return new Node.Pass().at(t, t);
                case "break":
                    next();
                    return new Node.Break().at(t, t);
                case "continue":
                    next();
                    return new Node.Continue().at(t, t);
                case "return": {
                    next();
                    Expr value = null;
                    if (!atSimpleEnd()) value = starExpressions();
                    var r = new Node.Return(value);
                    return value == null ? r.at(t, t) : r.at(t, value);
                }
                case "raise": {
                    next();
                    Expr exc = null;
                    Expr cause = null;
                    if (!atSimpleEnd()) {
                        exc = expression();
                        if (accept("from")) cause = expression();
                    }
                    var r = new Node.Raise(exc, cause);
                    return cause != null ? r.at(t, cause) : exc != null ? r.at(t, exc) : r.at(t, t);
                }
                case "global":
                case "nonlocal": {
                    next();
                    var names = new ArrayList<String>();
                    names.add(mangle(expectName()));
                    while (accept(",")) names.add(mangle(expectName()));
                    Stmt s = t.text.equals("global") ? new Node.Global(names) : new Node.Nonlocal(names);
                    return s.at(t, prev());
                }
                case "del": {
                    next();
                    var targets = new ArrayList<Expr>();
                    while (true) {
                        var e = bitwiseOrOrStar();
                        checkDelTarget(e);
                        targets.add(e);
                        if (!accept(",")) break;
                        if (atSimpleEnd()) break;
                    }
                    return new Node.Delete(targets).at(t, prev());
                }
                case "assert": {
                    next();
                    var test = expression();
                    Expr msg = null;
                    if (accept(",")) msg = expression();
                    return new Node.Assert(test, msg).at(t, prev());
                }
                case "import":
                    return importName();
                case "from":
                    return importFrom();
                default:
                    break;
            }
        }
        return exprOrAssign();
    }

    private boolean atSimpleEnd() {
        return atKind(Token.Kind.NEWLINE) || atOp(";") || atKind(Token.Kind.END);
    }

    private Stmt exprOrAssign() {
        var start = tok();
        var first = starExpressionsOrYield();
        if (atOp("=")) {
            var targets = new ArrayList<Expr>();
            targets.add(first);
            Expr value = null;
            while (accept("=")) {
                if (atSimpleEnd()) throw error();
                value = starExpressionsOrYield();
                if (atOp("=")) targets.add(value);
            }
            for (var target : targets) checkAssignTarget(target, true);
            if (value == null) throw error();
            return new Node.Assign(targets, value).at(start, value);
        }
        if (tok().kind == Token.Kind.OP && AUG_OPS.contains(tok().text)) {
            var op = next().text;
            checkAugTarget(first);
            var value = starExpressionsOrYield();
            return new Node.AugAssign(first, op.substring(0, op.length() - 1), value).at(start, value);
        }
        if (atOp(":")) {
            next();
            if (first instanceof Node.TupleExpr tuple && !tuple.parenthesized) {
                throw new PySyntaxError("only single target (not tuple) can be annotated", first.line, first.col, first.endLine, first.endCol);
            }
            if (first instanceof Node.ListExpr) {
                throw new PySyntaxError("only single target (not list) can be annotated", first.line, first.col, first.endLine, first.endCol);
            }
            if (first instanceof Node.TupleExpr) {
                throw new PySyntaxError("only single target (not tuple) can be annotated", first.line, first.col, first.endLine, first.endCol);
            }
            if (!(first instanceof Node.Name || first instanceof Node.Attribute || first instanceof Node.Subscript)) {
                throw new PySyntaxError("illegal target for annotation", first.line, first.col, first.endLine, first.endCol);
            }
            var annotation = expression();
            Expr value = null;
            if (accept("=")) value = starExpressionsOrYield();
            var simple = first instanceof Node.Name && !isParenthesizedName(start);
            var end = value != null ? value : annotation;
            return new Node.AnnAssign(first, annotation, value, simple).at(start, end);
        }
        if (first instanceof Node.Starred) {
            throw new PySyntaxError("can't use starred expression here", first.line, first.col, first.endLine, first.endCol);
        }
        if (atName() || tok().kind == Token.Kind.NUMBER || tok().kind == Token.Kind.STRING) {
            legacyPrint(first);
        }
        return new Node.ExprStmt(first).at(first, first);
    }

    private static boolean isParenthesizedName(Token start) {
        return start.isOp("(");
    }

    private void legacyPrint(Expr first) {
        if (first instanceof Node.Name name && (name.id.equals("print") || name.id.equals("exec"))) {
            var save = p;
            Expr rest;
            try {
                rest = starExpressions();
            } catch (PySyntaxError e) {
                p = save;
                return;
            }
            throw new PySyntaxError("Missing parentheses in call to '" + name.id + "'. Did you mean " + name.id + "(...)?",
                first.line, first.col, rest.endLine, rest.endCol);
        }
    }

    private Expr starExpressionsOrYield() {
        if (at("yield")) return yieldExpr();
        return starExpressions();
    }

    private Stmt importName() {
        var t = next();
        var names = new ArrayList<Node.Alias>();
        while (true) {
            var start = tok();
            var name = dottedName();
            String as = null;
            if (accept("as")) {
                as = mangle(expectName());
            } else if (!mangle(name).equals(name)) {
                as = mangle(name);
            }
            names.add(new Node.Alias(name, as).at(start, prev()));
            if (!accept(",")) break;
        }
        return new Node.Import(names).at(t, prev());
    }

    private String dottedName() {
        var name = new StringBuilder(expectName());
        while (atOp(".")) {
            next();
            name.append('.').append(expectName());
        }
        return name.toString();
    }

    private Stmt importFrom() {
        var t = next();
        var level = 0;
        while (atOp(".") || atOp("...")) {
            level += tok().text.length();
            next();
        }
        String module = null;
        if (!at("import")) {
            module = dottedName();
        } else if (level == 0) {
            throw error();
        }
        expect("import");
        var names = new ArrayList<Node.Alias>();
        if (atOp("*")) {
            var star = next();
            names.add(new Node.Alias("*", null).at(star, star));
            return future(new Node.ImportFrom(module, names, level).at(t, prev()));
        }
        var paren = accept("(");
        while (true) {
            var start = tok();
            var name = expectName();
            String as = null;
            if (accept("as")) {
                as = mangle(expectName());
            } else if (!mangle(name).equals(name)) {
                as = mangle(name);
            }
            names.add(new Node.Alias(name, as).at(start, prev()));
            if (!accept(",")) break;
            if (paren && atOp(")")) break;
            if (!paren && atSimpleEnd()) {
                throw PySyntaxError.at("trailing comma not allowed without surrounding parentheses", prev());
            }
        }
        if (paren) expect(")");
        return future(new Node.ImportFrom(module, names, level).at(t, prev()));
    }

    private List<Stmt> block(String what, Token header) {
        var body = new ArrayList<Stmt>();
        if (atKind(Token.Kind.NEWLINE)) {
            next();
            if (!atKind(Token.Kind.INDENT)) {
                var t = tok();
                throw new PySyntaxError("IndentationError", "expected an indented block after " + what + " on line " + header.line,
                    t.line, t.col, t.endLine, t.endCol);
            }
            next();
            while (!atKind(Token.Kind.DEDENT) && !atKind(Token.Kind.END)) {
                if (atKind(Token.Kind.NEWLINE)) {
                    next();
                    continue;
                }
                statement(body);
            }
            if (atKind(Token.Kind.DEDENT)) next();
        } else {
            simpleStmts(body);
        }
        return body;
    }

    private Stmt ifStmt() {
        var t = next();
        var test = namedExpression();
        if (atOp("=")) {
            throw new PySyntaxError("invalid syntax. Maybe you meant '==' or ':=' instead of '='?", test.line, test.col, tok().endLine, tok().endCol);
        }
        expectColon();
        var body = block("'if' statement", t);
        List<Stmt> orelse = new ArrayList<>();
        var isElif = false;
        if (at("elif")) {
            var e = tok();
            orelse.add(elifStmt());
            isElif = true;
            if (orelse.get(0).line == 0) orelse.get(0).at(e, e);
        } else if (at("else")) {
            var e = next();
            expectColon();
            orelse = block("'else' statement", e);
        }
        var node = new Node.If(test, body, orelse);
        node.isElif = isElif;
        return node.at(t.line, t.col, prev().endLine, prev().endCol);
    }

    private Stmt elifStmt() {
        var t = next();
        var test = namedExpression();
        expectColon();
        var body = block("'elif' statement", t);
        List<Stmt> orelse = new ArrayList<>();
        var isElif = false;
        if (at("elif")) {
            orelse.add(elifStmt());
            isElif = true;
        } else if (at("else")) {
            var e = next();
            expectColon();
            orelse = block("'else' statement", e);
        }
        var node = new Node.If(test, body, orelse);
        node.isElif = isElif;
        return node.at(t.line, t.col, prev().endLine, prev().endCol);
    }

    private Stmt whileStmt() {
        var t = next();
        var test = namedExpression();
        expectColon();
        var body = block("'while' statement", t);
        List<Stmt> orelse = new ArrayList<>();
        if (at("else")) {
            var e = next();
            expectColon();
            orelse = block("'else' statement", e);
        }
        return new Node.While(test, body, orelse).at(t.line, t.col, prev().endLine, prev().endCol);
    }

    private Stmt forStmt(boolean isAsync, Token start) {
        var t = next();
        var target = starTargets();
        if (!at("in")) {
            throw error();
        }
        next();
        var iter = starExpressions();
        expectColon();
        var body = block("'for' statement", t);
        List<Stmt> orelse = new ArrayList<>();
        if (at("else")) {
            var e = next();
            expectColon();
            orelse = block("'else' statement", e);
        }
        return new Node.For(target, iter, body, orelse, isAsync).at(start.line, start.col, prev().endLine, prev().endCol);
    }

    private Expr starTargets() {
        var start = tok();
        var first = starTargetItem();
        if (!atOp(",")) {
            checkAssignTarget(first, false);
            return first;
        }
        var elts = new ArrayList<Expr>();
        elts.add(first);
        while (accept(",")) {
            if (at("in") || atOp("=")) break;
            elts.add(starTargetItem());
        }
        Expr tuple = new Node.TupleExpr(elts).at(start, prev());
        checkAssignTarget(tuple, false);
        return tuple;
    }

    private Expr starTargetItem() {
        if (atOp("*")) {
            var star = next();
            var value = bitwiseOr();
            return new Node.Starred(value).at(star, value);
        }
        return bitwiseOr();
    }

    private Stmt tryStmt() {
        var t = next();
        expectColon();
        var body = block("'try' statement", t);
        var handlers = new ArrayList<Node.ExceptHandler>();
        List<Stmt> orelse = new ArrayList<>();
        List<Stmt> finalbody = new ArrayList<>();
        while (at("except")) {
            var e = next();
            Expr type = null;
            String name = null;
            if (!atOp(":")) {
                if (atOp("*")) throw new PySyntaxError("except* is not supported", tok().line, tok().col);
                type = expression();
                if (atOp(",")) {
                    var save = p;
                    next();
                    var elts = new ArrayList<Expr>();
                    elts.add(type);
                    try {
                        elts.add(expression());
                        while (accept(",")) elts.add(expression());
                    } catch (PySyntaxError err) {
                        p = save;
                        throw err;
                    }
                    if (atOp(":") || at("as")) {
                        throw new PySyntaxError("multiple exception types must be parenthesized", type.line, type.col,
                            prev().endLine, prev().endCol);
                    }
                    throw error();
                }
                if (accept("as")) name = mangle(expectName());
            } else if (!handlers.isEmpty() && handlers.get(handlers.size() - 1).type == null) {
                throw PySyntaxError.at("default 'except:' must be last", handlers.get(handlers.size() - 1));
            }
            expectColon();
            var handlerBody = block("'except' statement", e);
            handlers.add(new Node.ExceptHandler(type, name, handlerBody).at(e.line, e.col, prev().endLine, prev().endCol));
        }
        for (var i = 0; i < handlers.size() - 1; i++) {
            if (handlers.get(i).type == null) throw PySyntaxError.at("default 'except:' must be last", handlers.get(i));
        }
        if (at("else")) {
            if (handlers.isEmpty()) throw error();
            var e = next();
            expectColon();
            orelse = block("'else' statement", e);
        }
        if (at("finally")) {
            var f = next();
            expectColon();
            finalbody = block("'finally' statement", f);
        }
        if (handlers.isEmpty() && finalbody.isEmpty()) {
            throw PySyntaxError.at("expected 'except' or 'finally' block", tok());
        }
        return new Node.Try(body, handlers, orelse, finalbody).at(t.line, t.col, prev().endLine, prev().endCol);
    }

    private Stmt withStmt(boolean isAsync, Token start) {
        var t = next();
        var items = new ArrayList<Node.WithItem>();
        var parenthesized = false;
        if (atOp("(")) {
            var save = p;
            try {
                next();
                var list = new ArrayList<Node.WithItem>();
                while (true) {
                    list.add(withItem());
                    if (!accept(",")) break;
                    if (atOp(")")) break;
                }
                expect(")");
                if (atOp(":")) {
                    items.addAll(list);
                    parenthesized = true;
                } else {
                    p = save;
                }
            } catch (PySyntaxError e) {
                p = save;
            }
        }
        if (!parenthesized) {
            while (true) {
                items.add(withItem());
                if (!accept(",")) break;
            }
        }
        expectColon();
        var body = block("'with' statement", t);
        return new Node.With(items, body, isAsync).at(start.line, start.col, prev().endLine, prev().endCol);
    }

    private Node.WithItem withItem() {
        var start = tok();
        var ctx = expression();
        Expr vars = null;
        if (accept("as")) {
            vars = starTargetItemForWith();
            checkAssignTarget(vars, false);
        }
        return new Node.WithItem(ctx, vars).at(start, prev());
    }

    private Expr starTargetItemForWith() {
        var start = tok();
        if (atOp("(") || atOp("[")) {
            var e = bitwiseOr();
            return e;
        }
        var e = starTargetItem();
        if (atOp(",") && !peekTok(1).isOp(")")) {
            return e;
        }
        return e.line == 0 ? e.at(start, prev()) : e;
    }

    private Stmt decorated() {
        var decorators = new ArrayList<Expr>();
        var first = tok();
        while (atOp("@")) {
            next();
            decorators.add(namedExpression());
            if (!atKind(Token.Kind.NEWLINE)) throw error();
            next();
        }
        var t = tok();
        if (at("def")) return funcDef(decorators, false, first);
        if (at("class")) return classDef(decorators, first);
        if (at("async")) throw new PySyntaxError("async and await are not supported", t.line, t.col, t.endLine, t.endCol);
        throw error();
    }

    private Stmt funcDef(List<Expr> decorators, boolean isAsync, Token start) {
        var t = next();
        var name = expectName();
        if (!atOp("(")) throw error();
        next();
        var args = parameters(")", true);
        expect(")");
        Expr returns = null;
        if (accept("->")) returns = expression();
        expectColon();
        var body = block("function definition", t);
        var def = new Node.FunctionDef(name, args, body, decorators, returns, isAsync);
        def.bindName = mangle(name);
        def.at(t.line, t.col, prev().endLine, prev().endCol);
        if (start != t) def.line = start.line;
        return def;
    }

    private Stmt classDef(List<Expr> decorators, Token start) {
        var t = next();
        var name = expectName();
        var bases = new ArrayList<Expr>();
        var keywords = new ArrayList<Node.Keyword>();
        if (atOp("(")) {
            next();
            arguments(bases, keywords, ")");
            expect(")");
        }
        expectColon();
        var savedPrivate = privateName;
        privateName = name;
        List<Stmt> body;
        try {
            body = block("class definition", t);
        } finally {
            privateName = savedPrivate;
        }
        var def = new Node.ClassDef(name, bases, keywords, body, decorators);
        def.bindName = mangle(name);
        return def.at(t.line, t.col, prev().endLine, prev().endCol);
    }

    private Node.Arguments parameters(String close, boolean annotations) {
        var args = new Node.Arguments();
        var seenDefault = false;
        var seenSlash = false;
        var star = false;
        var start = tok();
        var names = new HashSet<String>();
        while (!at(close)) {
            if (atOp("/")) {
                var slash = next();
                if (seenSlash) throw PySyntaxError.at("/ may appear only once", slash);
                if (star) throw PySyntaxError.at("/ must be ahead of *", slash);
                if (args.args.isEmpty()) throw PySyntaxError.at("at least one argument must precede /", slash);
                seenSlash = true;
                args.posonly.addAll(args.args);
                args.args.clear();
            } else if (atOp("*")) {
                var s = next();
                if (star) throw PySyntaxError.at("* argument may appear only once", s);
                star = true;
                if (atOp(",") || at(close)) {
                    if (at(close) || (peekTok(1).isOp(close) || peekTok(1).isOp("**"))) {
                        if (at(close) || peekTok(1).isOp(close)) {
                            throw PySyntaxError.at("named arguments must follow bare *", s);
                        }
                    }
                } else {
                    args.vararg = param(annotations, names, true);
                }
            } else if (atOp("**")) {
                next();
                args.kwarg = param(annotations, names, false);
                if (atOp(",")) next();
                if (!at(close)) {
                    throw PySyntaxError.at("arguments cannot follow var-keyword argument", tok());
                }
                break;
            } else {
                var arg = param(annotations, names, false);
                Expr def = null;
                if (accept("=")) def = expression();
                if (star) {
                    args.kwonly.add(arg);
                    args.kwDefaults.add(def);
                } else {
                    args.args.add(arg);
                    if (def != null) {
                        args.defaults.add(def);
                        seenDefault = true;
                    } else if (seenDefault) {
                        throw new PySyntaxError("non-default argument follows default argument", arg.line, arg.col, arg.endLine, arg.endCol);
                    }
                }
            }
            if (!accept(",")) break;
        }
        if (star && args.vararg == null && args.kwonly.isEmpty()) {
            throw PySyntaxError.at("named arguments must follow bare *", start);
        }
        return args;
    }

    private Node.Arg param(boolean annotations, Set<String> names, boolean star) {
        var t = tok();
        if (!atName()) throw error();
        var name = next().text;
        Expr annotation = null;
        if (annotations && atOp(":")) {
            next();
            annotation = star && atOp("*") ? starExpression() : expression();
        }
        if (!names.add(name)) {
            throw new PySyntaxError("duplicate argument '" + name + "' in function definition", t.line, t.col, t.endLine, t.endCol);
        }
        return new Node.Arg(mangle(name), annotation).at(t, t);
    }

    private Node.@Nullable Match tryMatchStmt() {
        var t = tok();
        var next = peekTok(1);
        if (next.kind == Token.Kind.NEWLINE || next.isOp("=") || next.isOp(".") || next.isOp(",") || next.isOp(")")
            || next.kind == Token.Kind.OP && AUG_OPS.contains(next.text) || next.isOp(":") || next.isOp(";")) {
            return null;
        }
        var save = p;
        Expr subject;
        try {
            next();
            subject = matchSubject();
            if (!atOp(":") || peekTok(1).kind != Token.Kind.NEWLINE) {
                p = save;
                return null;
            }
        } catch (PySyntaxError e) {
            p = save;
            return null;
        }
        next();
        next();
        if (!atKind(Token.Kind.INDENT)) {
            var bad = tok();
            throw new PySyntaxError("IndentationError", "expected an indented block after 'match' statement on line " + t.line,
                bad.line, bad.col, bad.endLine, bad.endCol);
        }
        next();
        var cases = new ArrayList<Node.MatchCase>();
        while (!atKind(Token.Kind.DEDENT) && !atKind(Token.Kind.END)) {
            if (atKind(Token.Kind.NEWLINE)) {
                next();
                continue;
            }
            if (!(tok().kind == Token.Kind.NAME && tok().text.equals("case"))) throw error();
            var c = next();
            var pattern = patterns();
            Expr guard = null;
            if (accept("if")) guard = namedExpression();
            expectColon();
            var body = block("'case' statement", c);
            cases.add(new Node.MatchCase(pattern, guard, body).at(c.line, c.col, prev().endLine, prev().endCol));
        }
        if (atKind(Token.Kind.DEDENT)) next();
        if (cases.isEmpty()) throw error();
        return new Node.Match(subject, cases).at(t.line, t.col, prev().endLine, prev().endCol);
    }

    private Expr matchSubject() {
        var start = tok();
        var first = starNamedExpression();
        if (!atOp(",")) {
            if (first instanceof Node.Starred) throw error();
            return first;
        }
        var elts = new ArrayList<Expr>();
        elts.add(first);
        while (accept(",")) {
            if (atOp(":")) break;
            elts.add(starNamedExpression());
        }
        return new Node.TupleExpr(elts).at(start, prev());
    }

    private Pattern patterns() {
        var start = tok();
        var first = maybeStarPattern();
        if (!atOp(",")) {
            if (first instanceof Node.MatchStar) {
                return new Node.MatchSequence(List.of(first)).at(first, first);
            }
            return first;
        }
        var list = new ArrayList<Pattern>();
        list.add(first);
        while (accept(",")) {
            if (atOp(":") || at("if")) break;
            list.add(maybeStarPattern());
        }
        return new Node.MatchSequence(list).at(start, prev());
    }

    private Pattern maybeStarPattern() {
        if (atOp("*")) {
            var s = next();
            var name = expectName();
            return new Node.MatchStar(name.equals("_") ? null : mangle(name)).at(s, prev());
        }
        return pattern();
    }

    private Pattern pattern() {
        enter();
        try {
            var start = tok();
            var or = orPattern();
            if (accept("as")) {
                var t = tok();
                var name = expectName();
                if (name.equals("_")) throw PySyntaxError.at("cannot use '_' as a target", t);
                return new Node.MatchAs(or, mangle(name)).at(start, prev());
            }
            return or;
        } finally {
            leave();
        }
    }

    private Pattern orPattern() {
        var start = tok();
        var first = closedPattern();
        if (!atOp("|")) return first;
        var list = new ArrayList<Pattern>();
        list.add(first);
        while (accept("|")) list.add(closedPattern());
        return new Node.MatchOr(list).at(start, prev());
    }

    private Pattern closedPattern() {
        var t = tok();
        if (t.kind == Token.Kind.NUMBER || t.isOp("-")) {
            var value = signedNumber();
            return new Node.MatchValue(value).at(value, value);
        }
        if (t.kind == Token.Kind.STRING) {
            var value = strings();
            if (value instanceof Node.JoinedStr) throw PySyntaxError.at("patterns may only match literals and attribute lookups", value);
            return new Node.MatchValue(value).at(value, value);
        }
        if (t.is("None") || t.is("True") || t.is("False")) {
            var value = atom();
            return new Node.MatchSingleton(value).at(value, value);
        }
        if (t.isOp("(")) {
            next();
            if (atOp(")")) {
                next();
                return new Node.MatchSequence(new ArrayList<>()).at(t, prev());
            }
            var first = maybeStarPattern();
            if (atOp(",")) {
                var list = new ArrayList<Pattern>();
                list.add(first);
                while (accept(",")) {
                    if (atOp(")")) break;
                    list.add(maybeStarPattern());
                }
                expect(")");
                return new Node.MatchSequence(list).at(t, prev());
            }
            expect(")");
            if (first instanceof Node.MatchStar) return new Node.MatchSequence(List.of(first)).at(t, prev());
            return first;
        }
        if (t.isOp("[")) {
            next();
            var list = new ArrayList<Pattern>();
            while (!atOp("]")) {
                list.add(maybeStarPattern());
                if (!accept(",")) break;
            }
            expect("]");
            return new Node.MatchSequence(list).at(t, prev());
        }
        if (t.isOp("{")) return mappingPattern();
        if (atName()) {
            var name = next();
            Expr value = new Node.Name(mangle(name.text)).at(name, name);
            var dotted = false;
            while (atOp(".")) {
                next();
                var attr = tok();
                var a = expectName();
                value = new Node.Attribute(value, a).at(value, attr);
                dotted = true;
            }
            if (atOp("(")) return classPattern(value);
            if (dotted) return new Node.MatchValue(value).at(value, value);
            if (name.text.equals("_")) return new Node.MatchAs(null, null).at(name, name);
            return new Node.MatchAs(null, mangle(name.text)).at(name, name);
        }
        throw error();
    }

    private Expr signedNumber() {
        var start = tok();
        var negative = accept("-");
        if (tok().kind != Token.Kind.NUMBER) throw error();
        Expr value = number(next());
        if (negative) value = new Node.UnaryOp("-", value).at(start, value);
        if (atOp("+") || atOp("-")) {
            var op = next().text;
            if (tok().kind != Token.Kind.NUMBER) throw error();
            var imag = number(next());
            if (!(imag instanceof Node.ImagLit)) throw PySyntaxError.at("imaginary number required in complex literal", imag);
            value = new Node.BinOp(op, value, imag).at(start, imag);
        }
        return value;
    }

    private Pattern mappingPattern() {
        var t = next();
        var keys = new ArrayList<Expr>();
        var pats = new ArrayList<Pattern>();
        String rest = null;
        while (!atOp("}")) {
            if (atOp("**")) {
                next();
                rest = mangle(expectName());
                accept(",");
                if (!atOp("}")) throw error();
                break;
            }
            Expr key;
            var k = tok();
            if (k.kind == Token.Kind.NUMBER || k.isOp("-")) {
                key = signedNumber();
            } else if (k.kind == Token.Kind.STRING) {
                key = strings();
            } else if (k.is("None") || k.is("True") || k.is("False")) {
                key = atom();
            } else if (atName()) {
                var name = next();
                key = new Node.Name(mangle(name.text)).at(name, name);
                if (!atOp(".")) throw error();
                while (atOp(".")) {
                    next();
                    var attr = tok();
                    key = new Node.Attribute(key, expectName()).at(key, attr);
                }
            } else {
                throw error();
            }
            expect(":");
            keys.add(key);
            pats.add(pattern());
            if (!accept(",")) break;
        }
        expect("}");
        return new Node.MatchMapping(keys, pats, rest).at(t, prev());
    }

    private Pattern classPattern(Expr cls) {
        next();
        var pats = new ArrayList<Pattern>();
        var kwNames = new ArrayList<String>();
        var kwPats = new ArrayList<Pattern>();
        while (!atOp(")")) {
            if (atName() && peekTok(1).isOp("=")) {
                kwNames.add(next().text);
                next();
                kwPats.add(pattern());
            } else {
                if (!kwNames.isEmpty()) {
                    var bad = tok();
                    var pat = pattern();
                    throw new PySyntaxError("positional patterns follow keyword patterns", bad.line, bad.col, pat.endLine, pat.endCol);
                }
                pats.add(pattern());
            }
            if (!accept(",")) break;
        }
        expect(")");
        return new Node.MatchClass(cls, pats, kwNames, kwPats).at(cls, prev());
    }

    Expr starExpressions() {
        var start = tok();
        var first = starExpression();
        if (!atOp(",")) return first;
        var elts = new ArrayList<Expr>();
        elts.add(first);
        while (accept(",")) {
            if (!startsExpression()) break;
            elts.add(starExpression());
        }
        return new Node.TupleExpr(elts).at(start, prev());
    }

    private boolean startsExpression() {
        var t = tok();
        switch (t.kind) {
            case NAME:
                if (!KEYWORDS.contains(t.text)) return true;
                return switch (t.text) {
                    case "None", "True", "False", "not", "lambda", "await", "yield" -> true;
                    default -> false;
                };
            case NUMBER:
            case STRING:
                return true;
            case OP:
                return switch (t.text) {
                    case "(", "[", "{", "-", "+", "~", "*", "...", "**" -> !t.text.equals("**");
                    default -> false;
                };
            default:
                return false;
        }
    }

    private Expr starExpression() {
        if (atOp("*")) {
            var t = next();
            var value = bitwiseOr();
            return new Node.Starred(value).at(t, value);
        }
        return expression();
    }

    private Expr starNamedExpression() {
        if (atOp("*")) {
            var t = next();
            var value = bitwiseOr();
            return new Node.Starred(value).at(t, value);
        }
        return namedExpression();
    }

    private Expr bitwiseOrOrStar() {
        if (atOp("*")) {
            var t = next();
            var value = bitwiseOr();
            return new Node.Starred(value).at(t, value);
        }
        return bitwiseOr();
    }

    Expr namedExpression() {
        if (atName() && peekTok(1).isOp(":=")) {
            var t = next();
            next();
            var value = expression();
            return new Node.NamedExpr(new Node.Name(mangle(t.text)).at(t, t), value).at(t, value);
        }
        var e = expression();
        if (atOp(":=")) {
            var what = describeTarget(e);
            throw new PySyntaxError("cannot use assignment expressions with " + what, e.line, e.col, e.endLine, e.endCol);
        }
        return e;
    }

    Expr expression() {
        enter();
        try {
            if (at("lambda")) return lambda();
            var start = tok();
            var body = disjunction();
            if (at("if")) {
                next();
                var test = disjunction();
                if (!at("else")) {
                    throw new PySyntaxError("expected 'else' after 'if' expression", body.line, body.col, test.endLine, test.endCol);
                }
                next();
                var orelse = expression();
                return new Node.IfExp(test, body, orelse).at(start, orelse);
            }
            return body;
        } finally {
            leave();
        }
    }

    private Expr lambda() {
        var t = next();
        var args = parameters(":", false);
        if (!atOp(":")) throw error();
        next();
        var body = expression();
        return new Node.Lambda(args, body).at(t, body);
    }

    private Expr disjunction() {
        var first = conjunction();
        if (!at("or")) return first;
        var values = new ArrayList<Expr>();
        values.add(first);
        while (accept("or")) values.add(conjunction());
        return new Node.BoolOp(false, values).at(first, values.get(values.size() - 1));
    }

    private Expr conjunction() {
        var first = inversion();
        if (!at("and")) return first;
        var values = new ArrayList<Expr>();
        values.add(first);
        while (accept("and")) values.add(inversion());
        return new Node.BoolOp(true, values).at(first, values.get(values.size() - 1));
    }

    private Expr inversion() {
        if (at("not")) {
            enter();
            try {
                var t = next();
                var operand = inversion();
                return new Node.UnaryOp("not", operand).at(t, operand);
            } finally {
                leave();
            }
        }
        return comparison();
    }

    private Expr comparison() {
        var left = bitwiseOr();
        List<String> ops = new ArrayList<>();
        List<Expr> comparators = new ArrayList<>();
        while (true) {
            String op = null;
            var t = tok();
            if (t.kind == Token.Kind.OP) {
                switch (t.text) {
                    case "==", "!=", "<", "<=", ">", ">=" -> op = t.text;
                    default -> {
                    }
                }
                if (op != null) next();
            } else if (t.is("in")) {
                next();
                op = "in";
            } else if (t.is("not") && peekTok(1).is("in")) {
                next();
                next();
                op = "not in";
            } else if (t.is("is")) {
                next();
                if (accept("not")) {
                    op = "is not";
                } else {
                    op = "is";
                }
            }
            if (op == null) break;
            ops.add(op);
            comparators.add(bitwiseOr());
        }
        if (ops.isEmpty()) return left;
        return new Node.Compare(left, ops, comparators).at(left, comparators.get(comparators.size() - 1));
    }

    private Expr bitwiseOr() {
        var left = bitwiseXor();
        while (atOp("|")) {
            next();
            var right = bitwiseXor();
            left = new Node.BinOp("|", left, right).at(left, right);
        }
        return left;
    }

    private Expr bitwiseXor() {
        var left = bitwiseAnd();
        while (atOp("^")) {
            next();
            var right = bitwiseAnd();
            left = new Node.BinOp("^", left, right).at(left, right);
        }
        return left;
    }

    private Expr bitwiseAnd() {
        var left = shiftExpr();
        while (atOp("&")) {
            next();
            var right = shiftExpr();
            left = new Node.BinOp("&", left, right).at(left, right);
        }
        return left;
    }

    private Expr shiftExpr() {
        var left = sum();
        while (atOp("<<") || atOp(">>")) {
            var op = next().text;
            var right = sum();
            left = new Node.BinOp(op, left, right).at(left, right);
        }
        return left;
    }

    private Expr sum() {
        var left = term();
        while (atOp("+") || atOp("-")) {
            var op = next().text;
            var right = term();
            left = new Node.BinOp(op, left, right).at(left, right);
        }
        return left;
    }

    private Expr term() {
        var left = factor();
        while (true) {
            var t = tok();
            if (t.kind != Token.Kind.OP) break;
            var op = t.text;
            if (!(op.equals("*") || op.equals("/") || op.equals("//") || op.equals("%") || op.equals("@"))) break;
            next();
            var right = factor();
            left = new Node.BinOp(op, left, right).at(left, right);
        }
        return left;
    }

    private Expr factor() {
        var t = tok();
        if (t.isOp("+") || t.isOp("-") || t.isOp("~")) {
            enter();
            try {
                next();
                var operand = factor();
                return new Node.UnaryOp(t.text, operand).at(t, operand);
            } finally {
                leave();
            }
        }
        return power();
    }

    private Expr power() {
        var base = awaitPrimary();
        if (atOp("**")) {
            next();
            var exponent = factor();
            return new Node.BinOp("**", base, exponent).at(base, exponent);
        }
        return base;
    }

    private Expr awaitPrimary() {
        if (at("await")) {
            var t = tok();
            throw new PySyntaxError("async and await are not supported", t.line, t.col, t.endLine, t.endCol);
        }
        return primary();
    }

    private Expr primary() {
        var e = atom();
        while (true) {
            var t = tok();
            if (t.isOp(".")) {
                next();
                var nameTok = tok();
                if (!atName()) {
                    if (nameTok.kind == Token.Kind.NAME) {
                        throw PySyntaxError.at("invalid syntax", nameTok);
                    }
                    throw error();
                }
                next();
                e = new Node.Attribute(e, nameTok.text).at(e, nameTok);
            } else if (t.isOp("(")) {
                next();
                var args = new ArrayList<Expr>();
                var keywords = new ArrayList<Node.Keyword>();
                arguments(args, keywords, ")");
                var close = tok();
                if (!atOp(")")) throw error();
                next();
                e = new Node.Call(e, args, keywords).at(e, close);
            } else if (t.isOp("[")) {
                next();
                var slice = slices();
                var close = tok();
                expect("]");
                e = new Node.Subscript(e, slice).at(e, close);
            } else {
                break;
            }
        }
        return e;
    }

    private Expr slices() {
        var start = tok();
        var first = slice();
        if (!atOp(",")) return first;
        var elts = new ArrayList<Expr>();
        elts.add(first);
        while (accept(",")) {
            if (atOp("]")) break;
            elts.add(slice());
        }
        return new Node.TupleExpr(elts).at(start, prev());
    }

    private Expr slice() {
        var start = tok();
        if (atOp("*")) {
            var t = next();
            var value = bitwiseOr();
            return new Node.Starred(value).at(t, value);
        }
        Expr lower = null;
        if (!atOp(":")) {
            lower = namedExpression();
            if (!atOp(":")) return lower;
        }
        next();
        Expr upper = null;
        Expr step = null;
        if (!atOp(":") && !atOp("]") && !atOp(",")) upper = expression();
        if (accept(":")) {
            if (!atOp("]") && !atOp(",")) step = expression();
        }
        return new Node.Slice(lower, upper, step).at(start, prev());
    }

    private void arguments(List<Expr> args, List<Node.Keyword> keywords, String close) {
        var seenKeyword = false;
        var seenDoubleStar = false;
        while (!atOp(close)) {
            var t = tok();
            if (atOp("*")) {
                next();
                var value = expression();
                if (seenDoubleStar) {
                    throw new PySyntaxError("iterable argument unpacking follows keyword argument unpacking", t.line, t.col,
                        value.endLine, value.endCol);
                }
                args.add(new Node.Starred(value).at(t, value));
            } else if (atOp("**")) {
                next();
                var value = expression();
                keywords.add(new Node.Keyword(null, value).at(t, value));
                seenDoubleStar = true;
            } else if (atName() && peekTok(1).isOp("=")) {
                next();
                next();
                var value = expression();
                keywords.add(new Node.Keyword(t.text, value).at(t, value));
                seenKeyword = true;
            } else {
                if (tok().kind == Token.Kind.NAME && isKeyword(tok()) && peekTok(1).isOp("=")) {
                    var kw = tok();
                    if (kw.text.equals("True") || kw.text.equals("False") || kw.text.equals("None")) {
                        throw new PySyntaxError("cannot assign to " + kw.text, kw.line, kw.col, kw.endLine, kw.endCol);
                    }
                    throw new PySyntaxError("expression cannot contain assignment, perhaps you meant \"==\"?", kw.line, kw.col,
                        peekTok(1).endLine, peekTok(1).endCol);
                }
                var value = namedExpression();
                if (at("for") || at("async")) {
                    var comp = comprehensionTail("gen", value, null, t);
                    if (!args.isEmpty() || !keywords.isEmpty() || atOp(",") && !peekTok(1).isOp(close)) {
                        if (atOp(",") && peekTok(1).isOp(close) && args.isEmpty() && keywords.isEmpty()) {
                            args.add(comp);
                            next();
                            continue;
                        }
                        throw new PySyntaxError("Generator expression must be parenthesized", comp.line, comp.col, comp.endLine, comp.endCol);
                    }
                    args.add(comp);
                    continue;
                }
                if (atOp("=")) {
                    var eq = tok();
                    throw new PySyntaxError("expression cannot contain assignment, perhaps you meant \"==\"?", value.line, value.col,
                        eq.endLine, eq.endCol);
                }
                if (seenDoubleStar) {
                    throw new PySyntaxError("positional argument follows keyword argument unpacking", value.line, value.col, value.endLine,
                        value.endCol);
                }
                if (seenKeyword) {
                    throw new PySyntaxError("positional argument follows keyword argument", value.line, value.col, value.endLine,
                        value.endCol);
                }
                args.add(value);
            }
            if (!accept(",")) {
                if (!atOp(close)) {
                    var bad = tok();
                    if (startsExpression() && !args.isEmpty()) {
                        var last = args.get(args.size() - 1);
                        var save = p;
                        try {
                            var other = expression();
                            throw new PySyntaxError("invalid syntax. Perhaps you forgot a comma?", last.line, last.col, other.endLine,
                                other.endCol);
                        } catch (PySyntaxError e) {
                            if (String.valueOf(e.getMessage()).startsWith("invalid syntax. Perhaps")) throw e;
                            p = save;
                        }
                    }
                }
                break;
            }
        }
    }

    private Expr atom() {
        var t = tok();
        switch (t.kind) {
            case NAME -> {
                switch (t.text) {
                    case "None":
                        next();
                        return new Node.NoneLit().at(t, t);
                    case "True":
                        next();
                        return new Node.BoolLit(true).at(t, t);
                    case "False":
                        next();
                        return new Node.BoolLit(false).at(t, t);
                    default:
                        if (KEYWORDS.contains(t.text)) throw error();
                        next();
                        return new Node.Name(mangle(t.text)).at(t, t);
                }
            }
            case NUMBER -> {
                next();
                return number(t);
            }
            case STRING -> {
                return strings();
            }
            case OP -> {
                switch (t.text) {
                    case "(":
                        return parenthesized();
                    case "[":
                        return listDisplay();
                    case "{":
                        return dictOrSet();
                    case "...":
                        next();
                        return new Node.EllipsisLit().at(t, t);
                    default:
                        throw error();
                }
            }
            default -> throw error();
        }
    }

    private Expr number(Token t) {
        var text = t.text.replace("_", "");
        var lower = text.toLowerCase(Locale.ROOT);
        if (lower.endsWith("j")) {
            return new Node.ImagLit(Double.parseDouble(lower.substring(0, lower.length() - 1))).at(t, t);
        }
        if (lower.startsWith("0x")) return new Node.IntLit(new BigInteger(text.substring(2), 16).toString()).at(t, t);
        if (lower.startsWith("0o")) return new Node.IntLit(new BigInteger(text.substring(2), 8).toString()).at(t, t);
        if (lower.startsWith("0b")) return new Node.IntLit(new BigInteger(text.substring(2), 2).toString()).at(t, t);
        if (lower.contains(".") || lower.contains("e")) {
            return new Node.FloatLit(Double.parseDouble(lower)).at(t, t);
        }
        return new Node.IntLit(new BigInteger(text).toString()).at(t, t);
    }

    private Expr parenthesized() {
        var open = next();
        enter();
        try {
            if (atOp(")")) {
                var close = next();
                var empty = new Node.TupleExpr(new ArrayList<>());
                empty.parenthesized = true;
                return empty.at(open, close);
            }
            if (at("yield")) {
                var y = yieldExpr();
                expect(")");
                return y;
            }
            var first = starNamedExpression();
            if (at("for") || at("async")) {
                if (first instanceof Node.Starred) {
                    throw new PySyntaxError("iterable unpacking cannot be used in comprehension", first.line, first.col, first.endLine,
                        first.endCol);
                }
                var comp = comprehensionTail("gen", first, null, open);
                var close = tok();
                if (!atOp(")")) throw error();
                next();
                return comp.at(open, close);
            }
            if (atOp(")")) {
                var close = next();
                if (first instanceof Node.Starred) {
                    throw new PySyntaxError("can't use starred expression here", first.line, first.col, first.endLine, first.endCol);
                }
                if (first instanceof Node.TupleExpr tuple) tuple.parenthesized = true;
                markParenthesized(first, open, close);
                return first;
            }
            if (!atOp(",")) {
                if (atOp("=") && first instanceof Node.Name) {
                    throw new PySyntaxError("invalid syntax. Maybe you meant '==' or ':=' instead of '='?", first.line, first.col,
                        tok().endLine, tok().endCol);
                }
                commaHint(first, ")");
                throw error();
            }
            var elts = new ArrayList<Expr>();
            elts.add(first);
            while (accept(",")) {
                if (atOp(")")) break;
                elts.add(starNamedExpression());
                if (!atOp(",") && !atOp(")")) commaHint(elts.get(elts.size() - 1), ")");
            }
            var close = tok();
            if (!atOp(")")) throw error();
            next();
            var tuple = new Node.TupleExpr(elts);
            tuple.parenthesized = true;
            return tuple.at(open, close);
        } finally {
            leave();
        }
    }

    private void markParenthesized(Expr e, Token open, Token close) {
    }

    private void commaHint(Expr last, String close) {
        if (!startsExpression() || atOp("*") || atOp("-") || atOp("+") || atOp("~")) return;
        if (at("not") || at("lambda") || at("yield")) return;
        var save = p;
        Expr other;
        try {
            other = expression();
        } catch (PySyntaxError e) {
            p = save;
            return;
        }
        throw new PySyntaxError("invalid syntax. Perhaps you forgot a comma?", last.line, last.col, other.endLine, other.endCol);
    }

    private Expr listDisplay() {
        var open = next();
        enter();
        try {
            var elts = new ArrayList<Expr>();
            if (atOp("]")) {
                var close = next();
                return new Node.ListExpr(elts).at(open, close);
            }
            var first = starNamedExpression();
            if (at("for") || at("async")) {
                if (first instanceof Node.Starred) {
                    throw new PySyntaxError("iterable unpacking cannot be used in comprehension", first.line, first.col, first.endLine,
                        first.endCol);
                }
                var comp = comprehensionTail("list", first, null, open);
                var close = tok();
                if (!atOp("]")) throw error();
                next();
                return comp.at(open, close);
            }
            elts.add(first);
            if (!atOp(",") && !atOp("]")) commaHint(first, "]");
            while (accept(",")) {
                if (atOp("]")) break;
                elts.add(starNamedExpression());
                if (!atOp(",") && !atOp("]")) commaHint(elts.get(elts.size() - 1), "]");
            }
            var close = tok();
            if (!atOp("]")) throw error();
            next();
            return new Node.ListExpr(elts).at(open, close);
        } finally {
            leave();
        }
    }

    private Expr dictOrSet() {
        var open = next();
        enter();
        try {
            if (atOp("}")) {
                var close = next();
                return new Node.DictExpr(new ArrayList<>(), new ArrayList<>()).at(open, close);
            }
            if (atOp("**")) {
                next();
                var value = bitwiseOr();
                return dictRest(open, null, value);
            }
            var first = starNamedExpression();
            if (atOp(":") && !(first instanceof Node.Starred)) {
                next();
                var value = expression();
                if (at("for") || at("async")) {
                    var comp = comprehensionTail("dict", first, value, open);
                    var close = tok();
                    if (!atOp("}")) throw error();
                    next();
                    return comp.at(open, close);
                }
                return dictRest(open, first, value);
            }
            if (at("for") || at("async")) {
                if (first instanceof Node.Starred) {
                    throw new PySyntaxError("iterable unpacking cannot be used in comprehension", first.line, first.col, first.endLine,
                        first.endCol);
                }
                var comp = comprehensionTail("set", first, null, open);
                var close = tok();
                if (!atOp("}")) throw error();
                next();
                return comp.at(open, close);
            }
            var elts = new ArrayList<Expr>();
            elts.add(first);
            if (!atOp(",") && !atOp("}")) commaHint(first, "}");
            while (accept(",")) {
                if (atOp("}")) break;
                elts.add(starNamedExpression());
                if (!atOp(",") && !atOp("}")) commaHint(elts.get(elts.size() - 1), "}");
            }
            var close = tok();
            if (!atOp("}")) throw error();
            next();
            return new Node.SetExpr(elts).at(open, close);
        } finally {
            leave();
        }
    }

    private Expr dictRest(Token open, @Nullable Expr firstKey, Expr firstValue) {
        var keys = new ArrayList<@Nullable Expr>();
        var values = new ArrayList<Expr>();
        keys.add(firstKey);
        values.add(firstValue);
        while (accept(",")) {
            if (atOp("}")) break;
            if (atOp("**")) {
                next();
                keys.add(null);
                values.add(bitwiseOr());
                continue;
            }
            var key = expression();
            if (!atOp(":")) {
                if (atOp("}") || atOp(",")) {
                    throw new PySyntaxError("':' expected after dictionary key", key.line, key.col, key.endLine, key.endCol);
                }
                throw error();
            }
            next();
            keys.add(key);
            values.add(expression());
        }
        var close = tok();
        if (!atOp("}")) throw error();
        next();
        return new Node.DictExpr(keys, values).at(open, close);
    }

    private Node.Comp comprehensionTail(String kind, Expr elt, @Nullable Expr value, Token start) {
        var generators = new ArrayList<Node.Comprehension>();
        while (at("for") || at("async")) {
            var t = tok();
            if (at("async")) throw new PySyntaxError("async and await are not supported", t.line, t.col, t.endLine, t.endCol);
            next();
            var target = starTargets();
            if (!at("in")) throw error();
            next();
            var iter = disjunction();
            var ifs = new ArrayList<Expr>();
            while (at("if")) {
                next();
                ifs.add(disjunction());
            }
            generators.add(new Node.Comprehension(target, iter, ifs, false).at(t, prev()));
        }
        return new Node.Comp(kind, elt, value, generators).at(start, prev());
    }

    private Expr yieldExpr() {
        var t = next();
        if (accept("from")) {
            var value = expression();
            return new Node.YieldFrom(value).at(t, value);
        }
        if (atSimpleEnd() || atOp(")") || atOp("]") || atOp("}") || atOp("=")) {
            return new Node.Yield(null).at(t, t);
        }
        var value = starExpressions();
        return new Node.Yield(value).at(t, value);
    }

    private Expr strings() {
        var first = tok();
        var parts = new ArrayList<Expr>();
        var isBytes = false;
        var sawBytes = false;
        var sawStr = false;
        var fstring = false;
        var plain = new StringBuilder();
        Token last = first;
        while (atKind(Token.Kind.STRING)) {
            var t = next();
            last = t;
            var text = t.text;
            var q = 0;
            while (text.charAt(q) != '"' && text.charAt(q) != '\'') q++;
            var prefix = text.substring(0, q).toLowerCase(Locale.ROOT);
            var raw = prefix.indexOf('r') >= 0;
            var bytes = prefix.indexOf('b') >= 0;
            var f = prefix.indexOf('f') >= 0;
            var triple = text.length() - q >= 6 && text.charAt(q + 1) == text.charAt(q) && text.charAt(q + 2) == text.charAt(q);
            var quoteLen = triple ? 3 : 1;
            var body = text.substring(q + quoteLen, text.length() - quoteLen);
            if (bytes) {
                sawBytes = true;
            } else {
                sawStr = true;
            }
            if (sawBytes && sawStr) throw PySyntaxError.at("cannot mix bytes and nonbytes literals", t);
            isBytes = bytes;
            if (bytes) {
                for (var i = 0; i < body.length(); i++) {
                    if (body.charAt(i) >= 0x80) throw PySyntaxError.at("bytes can only contain ASCII literal characters", t);
                }
            }
            var bodyStart = t.offset + q + quoteLen;
            if (f) {
                fstring = true;
                if (!plain.isEmpty()) {
                    parts.add(new Node.StrLit(plain.toString()).at(first, t));
                    plain.setLength(0);
                }
                parseFString(body, bodyStart, raw, t, parts);
            } else {
                plain.append(raw ? decodeUtf8(body) : decodeEscapes(body, bytes, t));
            }
        }
        if (isBytes) return new Node.BytesLit(plain.toString()).at(first, last);
        if (!fstring) return new Node.StrLit(plain.toString()).at(first, last);
        if (!plain.isEmpty()) parts.add(new Node.StrLit(plain.toString()).at(first, last));
        return new Node.JoinedStr(mergeStrings(parts)).at(first, last);
    }

    private static List<Expr> mergeStrings(List<Expr> parts) {
        var out = new ArrayList<Expr>();
        for (var part : parts) {
            if (part instanceof Node.StrLit s && !out.isEmpty() && out.get(out.size() - 1) instanceof Node.StrLit prevLit) {
                out.set(out.size() - 1, new Node.StrLit(prevLit.value + s.value).at(prevLit, s));
            } else if (!(part instanceof Node.StrLit s && s.value.isEmpty())) {
                out.add(part);
            }
        }
        return out;
    }

    private static String decodeUtf8(String text) {
        var n = text.length();
        var i = 0;
        while (i < n && text.charAt(i) < 0x80) i++;
        if (i == n) return text;
        var out = new StringBuilder(n);
        out.append(text, 0, i);
        while (i < n) {
            var c = text.charAt(i);
            var cp = c >= 0x80 ? Utf8.decodeAt(text, i) : -1;
            if (cp >= 0) {
                appendCodePoint(out, cp);
                i += Utf8.sizeAt(text, i);
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    private static String decodeEscapes(String body, boolean bytes, Token t) {
        if (body.indexOf('\\') < 0) return bytes ? body : decodeUtf8(body);
        var out = new StringBuilder(body.length());
        var i = -1;
        while (++i < body.length()) {
            var c = body.charAt(i);
            if (c >= 0x80 && !bytes) {
                var cp = Utf8.decodeAt(body, i);
                if (cp >= 0) {
                    appendCodePoint(out, cp);
                    i += Utf8.sizeAt(body, i) - 1;
                    continue;
                }
            }
            if (c != '\\' || i + 1 >= body.length()) {
                out.append(c);
                continue;
            }
            i++;
            var e = body.charAt(i);
            switch (e) {
                case '\n' -> {
                }
                case '\r' -> {
                    if (i + 1 < body.length() && body.charAt(i + 1) == '\n') i++;
                }
                case '\\' -> out.append('\\');
                case '\'' -> out.append('\'');
                case '"' -> out.append('"');
                case 'a' -> out.append('\u0007');
                case 'b' -> out.append('\b');
                case 'f' -> out.append('\f');
                case 'n' -> out.append('\n');
                case 'r' -> out.append('\r');
                case 't' -> out.append('\t');
                case 'v' -> out.append('\u000b');
                case 'x' -> {
                    if (!isHex(body, i + 1, 2)) {
                        throw new PySyntaxError("(" + (bytes ? "value" : "unicode") + " error) "
                            + (bytes ? "invalid \\x escape at position " + (i - 1)
                            : "'unicodeescape' codec can't decode bytes in position " + (i - 1) + "-" + (i + hexRun(body, i + 1, 2))
                            + ": truncated \\xXX escape"), t.endLine, t.endCol, t.endLine, t.endCol);
                    }
                    out.append((char) Integer.parseInt(body.substring(i + 1, i + 3), 16));
                    i += 2;
                }
                case 'u', 'U', 'N' -> {
                    if (bytes) {
                        out.append('\\').append(e);
                        continue;
                    }
                    if (e == 'N') {
                        var close = body.indexOf('}', i);
                        if (i + 1 >= body.length() || body.charAt(i + 1) != '{' || close < 0) {
                            var end = i + 1 < body.length() && body.charAt(i + 1) == '{' ? body.length() - 1 : i;
                            throw new PySyntaxError("(unicode error) 'unicodeescape' codec can't decode bytes in position " + (i - 1) + "-"
                                + end + ": malformed \\N character escape", t.endLine, t.endCol, t.endLine, t.endCol);
                        }
                        var name = body.substring(i + 2, close);
                        var cp = unicodeName(name);
                        if (cp < 0) {
                            throw new PySyntaxError("(unicode error) 'unicodeescape' codec can't decode bytes in position " + (i - 1) + "-"
                                + close + ": unknown Unicode character name", t.endLine, t.endCol, t.endLine, t.endCol);
                        }
                        appendCodePoint(out, cp);
                        i = close;
                        continue;
                    }
                    var n = e == 'u' ? 4 : 8;
                    if (!isHex(body, i + 1, n)) {
                        throw new PySyntaxError("(unicode error) 'unicodeescape' codec can't decode bytes in position " + (i - 1) + "-"
                            + (i + hexRun(body, i + 1, n)) + ": truncated \\" + (e == 'u' ? "uXXXX" : "UXXXXXXXX") + " escape",
                            t.endLine, t.endCol, t.endLine, t.endCol);
                    }
                    var cp = Integer.parseUnsignedInt(body.substring(i + 1, i + 1 + n), 16);
                    if (cp > 0x10FFFF) {
                        throw new PySyntaxError("(unicode error) 'unicodeescape' codec can't decode bytes in position " + (i - 1) + "-"
                            + (i + n) + ": illegal Unicode character", t.endLine, t.endCol, t.endLine, t.endCol);
                    }
                    appendCodePoint(out, cp);
                    i += n;
                }
                default -> {
                    if (e >= '0' && e <= '7') {
                        var v = e - '0';
                        var k = 1;
                        while (k < 3 && i + 1 < body.length() && body.charAt(i + 1) >= '0' && body.charAt(i + 1) <= '7') {
                            v = v * 8 + (body.charAt(++i) - '0');
                            k++;
                        }
                        if (bytes) {
                            out.append((char) (v & 0xFF));
                        } else {
                            appendCodePoint(out, v);
                        }
                    } else {
                        out.append('\\').append(e);
                    }
                }
            }
        }
        return out.toString();
    }

    private static void appendCodePoint(StringBuilder out, int cp) {
        if (cp < 256) {
            out.append((char) cp);
        } else {
            Utf8.encode(out, cp);
        }
    }

    private static int unicodeName(String name) {
        return switch (name.toUpperCase(Locale.ROOT)) {
            case "BULLET" -> 0x2022;
            case "DEGREE SIGN" -> 0xB0;
            case "EM DASH" -> 0x2014;
            case "EN DASH" -> 0x2013;
            case "SPACE" -> 0x20;
            case "NO-BREAK SPACE" -> 0xA0;
            case "COPYRIGHT SIGN" -> 0xA9;
            case "REGISTERED SIGN" -> 0xAE;
            case "MULTIPLICATION SIGN" -> 0xD7;
            case "DIVISION SIGN" -> 0xF7;
            case "MICRO SIGN" -> 0xB5;
            case "POUND SIGN" -> 0xA3;
            case "YEN SIGN" -> 0xA5;
            case "SECTION SIGN" -> 0xA7;
            case "PILCROW SIGN" -> 0xB6;
            case "EURO SIGN" -> 0x20AC;
            case "HORIZONTAL ELLIPSIS" -> 0x2026;
            case "GREEK SMALL LETTER ALPHA" -> 0x3B1;
            case "GREEK SMALL LETTER PI" -> 0x3C0;
            case "BLACK HEART SUIT" -> 0x2665;
            case "CHECK MARK" -> 0x2713;
            case "LATIN SMALL LETTER E WITH ACUTE" -> 0xE9;
            case "NULL" -> 0;
            case "LINE FEED", "NEW LINE" -> 10;
            case "CARRIAGE RETURN" -> 13;
            case "CHARACTER TABULATION", "TAB" -> 9;
            case "ESCAPE" -> 27;
            case "DELETE" -> 127;
            default -> -1;
        };
    }

    private static int hexRun(String s, int from, int max) {
        var n = 0;
        while (n < max && from + n < s.length() && Character.digit(s.charAt(from + n), 16) >= 0) n++;
        return n;
    }

    private static boolean isHex(String s, int start, int n) {
        if (start + n > s.length()) return false;
        for (var i = start; i < start + n; i++) {
            var c = s.charAt(i);
            if (!(Lexer.isDigit(c) || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F'))) return false;
        }
        return true;
    }

    private void parseFString(String body, int bodyStart, boolean raw, Token t, List<Expr> parts) {
        var i = 0;
        var literal = new StringBuilder();
        while (i < body.length()) {
            var c = body.charAt(i);
            if (c == '{') {
                if (i + 1 < body.length() && body.charAt(i + 1) == '{') {
                    literal.append('{');
                    i += 2;
                    continue;
                }
                if (!literal.isEmpty()) {
                    parts.add(new Node.StrLit(raw ? decodeUtf8(literal.toString()) : decodeEscapes(literal.toString(), false, t)).at(t, t));
                    literal.setLength(0);
                }
                i = fStringField(body, i + 1, bodyStart, raw, t, parts, 0);
                continue;
            }
            if (c == '}') {
                if (i + 1 < body.length() && body.charAt(i + 1) == '}') {
                    literal.append('}');
                    i += 2;
                    continue;
                }
                throw PySyntaxError.at("f-string: single '}' is not allowed", t);
            }
            literal.append(c);
            i++;
        }
        if (!literal.isEmpty()) {
            parts.add(new Node.StrLit(raw ? decodeUtf8(literal.toString()) : decodeEscapes(literal.toString(), false, t)).at(t, t));
        }
    }

    private int fStringField(String body, int start, int bodyStart, boolean raw, Token t, List<Expr> parts, int nesting) {
        if (nesting > 1) throw PySyntaxError.at("f-string: expressions nested too deeply", t);
        var i = start;
        var bracket = 0;
        char quote = 0;
        var exprEnd = -1;
        while (i < body.length()) {
            var c = body.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
                i++;
                continue;
            }
            if (c == '\\') throw PySyntaxError.at("f-string expression part cannot include a backslash", t);
            if (c == '\'' || c == '"') {
                quote = c;
                i++;
                continue;
            }
            if (c == '#') throw PySyntaxError.at("f-string expression part cannot include '#'", t);
            if (c == '(' || c == '[' || c == '{') {
                bracket++;
            } else if (c == ')' || c == ']' || c == '}') {
                if (bracket == 0) {
                    if (c == '}') {
                        exprEnd = i;
                        break;
                    }
                    throw PySyntaxError.at("f-string: unmatched '" + c + "'", t);
                }
                bracket--;
            } else if (bracket == 0) {
                if (c == '!' && i + 1 < body.length() && body.charAt(i + 1) != '=') {
                    exprEnd = i;
                    break;
                }
                if (c == ':') {
                    exprEnd = i;
                    break;
                }
                if (c == '=' && i + 1 < body.length() && body.charAt(i + 1) != '=' && i > start
                    && "=!<>".indexOf(body.charAt(i - 1)) < 0) {
                    exprEnd = i;
                    break;
                }
            }
            i++;
        }
        if (quote != 0) throw PySyntaxError.at("f-string: unterminated string", t);
        if (exprEnd < 0) throw PySyntaxError.at("f-string: expecting '}'", t);
        var exprText = body.substring(start, exprEnd);
        if (exprText.isBlank()) throw PySyntaxError.at("f-string: empty expression not allowed", t);
        var expr = parseFStringExpr(exprText, bodyStart + start, t);
        i = exprEnd;
        String selfDoc = null;
        if (body.charAt(i) == '=') {
            selfDoc = exprText + "=";
            i++;
            var ws = i;
            while (i < body.length() && body.charAt(i) == ' ') i++;
            selfDoc += body.substring(ws, i);
        }
        char conversion = 0;
        if (i < body.length() && body.charAt(i) == '!') {
            if (i + 1 >= body.length()) throw PySyntaxError.at("f-string: expecting '}'", t);
            conversion = body.charAt(i + 1);
            if (conversion != 's' && conversion != 'r' && conversion != 'a') {
                if (conversion == '}' || conversion == ':') throw PySyntaxError.at("f-string: missed conversion character", t);
                throw PySyntaxError.at("f-string: invalid conversion character '" + conversion + "': expected 's', 'r', or 'a'", t);
            }
            i += 2;
        }
        Node.JoinedStr spec = null;
        if (i < body.length() && body.charAt(i) == ':') {
            i++;
            var specParts = new ArrayList<Expr>();
            var lit = new StringBuilder();
            while (i < body.length() && body.charAt(i) != '}') {
                var c = body.charAt(i);
                if (c == '{') {
                    if (!lit.isEmpty()) {
                        specParts.add(new Node.StrLit(raw ? decodeUtf8(lit.toString()) : decodeEscapes(lit.toString(), false, t)).at(t, t));
                        lit.setLength(0);
                    }
                    i = fStringField(body, i + 1, bodyStart, raw, t, specParts, nesting + 1);
                    continue;
                }
                lit.append(c);
                i++;
            }
            if (!lit.isEmpty()) specParts.add(new Node.StrLit(raw ? decodeUtf8(lit.toString()) : decodeEscapes(lit.toString(), false, t)).at(t, t));
            spec = new Node.JoinedStr(specParts).at(t, t);
        }
        if (i >= body.length() || body.charAt(i) != '}') throw PySyntaxError.at("f-string: expecting '}'", t);
        if (selfDoc != null) {
            parts.add(new Node.StrLit(selfDoc).at(t, t));
            if (conversion == 0 && spec == null) conversion = 'r';
        }
        parts.add(new Node.FormattedValue(expr, conversion, spec).at(t, t));
        return i + 1;
    }

    private Expr parseFStringExpr(String text, int offset, Token t) {
        var wrapped = "(" + text + ")";
        Lexer sub;
        try {
            sub = Lexer.tokenize(wrapped);
        } catch (PySyntaxError e) {
            throw PySyntaxError.at("f-string: " + e.getMessage(), t);
        }
        var parser = new Parser(wrapped, sub);
        parser.depth = depth;
        parser.privateName = privateName;
        Expr e;
        try {
            if (parser.at("yield")) {
                parser.next();
            }
            e = parser.starExpressionsInFString();
        } catch (PySyntaxError err) {
            throw PySyntaxError.at("f-string: " + err.getMessage(), t);
        }
        relocate(e, t);
        return e;
    }

    private Expr starExpressionsInFString() {
        expect("(");
        Expr e;
        if (at("yield")) {
            e = yieldExpr();
        } else {
            e = starExpressions();
        }
        if (!atOp(")")) throw error();
        next();
        if (!atKind(Token.Kind.NEWLINE) && !atKind(Token.Kind.END)) throw error();
        return e;
    }

    private static void relocate(Node node, Token t) {
        new NodeVisitor() {
            @Override
            void visitNode(Node n) {
                n.line = t.line;
                n.col = t.col;
                n.endLine = t.endLine;
                n.endCol = t.endCol;
            }
        }.visit(node);
    }

    private static String describeTarget(Expr e) {
        if (e instanceof Node.Call) return "function call";
        if (e instanceof Node.Compare) return "comparison";
        if (e instanceof Node.BoolOp || e instanceof Node.BinOp || e instanceof Node.UnaryOp && !((Node.UnaryOp) e).op.equals("not")) {
            return "expression";
        }
        if (e instanceof Node.UnaryOp) return "expression";
        if (e instanceof Node.Lambda) return "lambda";
        if (e instanceof Node.IfExp) return "conditional expression";
        if (e instanceof Node.NamedExpr) return "named expression";
        if (e instanceof Node.Comp comp) {
            return switch (comp.kind) {
                case "list" -> "list comprehension";
                case "set" -> "set comprehension";
                case "dict" -> "dict comprehension";
                default -> "generator expression";
            };
        }
        if (e instanceof Node.DictExpr) return "dict literal";
        if (e instanceof Node.SetExpr) return "set display";
        if (e instanceof Node.JoinedStr) return "f-string expression";
        if (e instanceof Node.NoneLit) return "None";
        if (e instanceof Node.BoolLit b) return b.value ? "True" : "False";
        if (e instanceof Node.EllipsisLit) return "ellipsis";
        if (e instanceof Node.IntLit || e instanceof Node.FloatLit || e instanceof Node.StrLit || e instanceof Node.BytesLit
            || e instanceof Node.ImagLit) {
            return "literal";
        }
        if (e instanceof Node.Yield || e instanceof Node.YieldFrom) return "yield expression";
        if (e instanceof Node.Await) return "await expression";
        if (e instanceof Node.Subscript) return "subscript";
        if (e instanceof Node.Attribute) return "attribute";
        if (e instanceof Node.Starred) return "starred";
        if (e instanceof Node.TupleExpr) return "tuple";
        if (e instanceof Node.ListExpr) return "list";
        return "expression";
    }

    private static @Nullable Expr invalidTarget(Expr e, boolean allowStar) {
        if (e instanceof Node.Name || e instanceof Node.Attribute || e instanceof Node.Subscript) return null;
        if (e instanceof Node.Starred s) return invalidTarget(s.value, false);
        if (e instanceof Node.TupleExpr t) {
            for (var elt : t.elts) {
                var bad = invalidTarget(elt, true);
                if (bad != null) return bad;
            }
            return null;
        }
        if (e instanceof Node.ListExpr l) {
            for (var elt : l.elts) {
                var bad = invalidTarget(elt, true);
                if (bad != null) return bad;
            }
            return null;
        }
        return e;
    }

    private static void checkAssignTarget(Expr target, boolean assignment) {
        if (target instanceof Node.Name name) {
            checkName(name);
            return;
        }
        if (target instanceof Node.Starred) {
            throw new PySyntaxError("starred assignment target must be in a list or tuple", target.line, target.col, target.endLine,
                target.endCol);
        }
        var bad = invalidTarget(target, true);
        if (bad != null) {
            var what = describeTarget(bad);
            if (bad instanceof Node.NoneLit || bad instanceof Node.BoolLit) {
                throw new PySyntaxError("cannot assign to " + what, bad.line, bad.col, bad.endLine, bad.endCol);
            }
            if (assignment && (bad == target || isTopLevelElement(target, bad))) {
                if (bad instanceof Node.Comp || bad instanceof Node.DictExpr || bad instanceof Node.SetExpr || bad instanceof Node.Yield
                    || bad instanceof Node.Lambda || bad instanceof Node.IfExp || bad instanceof Node.JoinedStr || bad instanceof Node.NamedExpr) {
                    throw new PySyntaxError("cannot assign to " + what, bad.line, bad.col, bad.endLine, bad.endCol);
                }
                throw new PySyntaxError("cannot assign to " + what + " here. Maybe you meant '==' instead of '='?", bad.line, bad.col,
                    bad.endLine, bad.endCol);
            }
            throw new PySyntaxError("cannot assign to " + what, bad.line, bad.col, bad.endLine, bad.endCol);
        }
        checkStars(target);
        checkNames(target);
    }

    private static boolean isTopLevelElement(Expr target, Expr bad) {
        return false;
    }

    private static void checkNames(Expr target) {
        if (target instanceof Node.Name name) {
            checkName(name);
        } else if (target instanceof Node.Starred s) {
            checkNames(s.value);
        } else if (target instanceof Node.TupleExpr t) {
            for (var e : t.elts) checkNames(e);
        } else if (target instanceof Node.ListExpr l) {
            for (var e : l.elts) checkNames(e);
        }
    }

    private static void checkName(Node.Name name) {
        if (name.id.equals("__debug__")) {
            throw new PySyntaxError("cannot assign to __debug__", name.line, name.col, name.endLine, name.endCol);
        }
    }

    private static void checkStars(Expr target) {
        List<Expr> elts = null;
        if (target instanceof Node.TupleExpr t) elts = t.elts;
        if (target instanceof Node.ListExpr l) elts = l.elts;
        if (elts == null) return;
        var stars = 0;
        for (var e : elts) {
            if (e instanceof Node.Starred) {
                stars++;
                if (stars > 1) {
                    throw new PySyntaxError("multiple starred expressions in assignment", target.line, target.col, target.endLine,
                        target.endCol);
                }
            }
            if (e instanceof Node.TupleExpr || e instanceof Node.ListExpr) checkStars(e);
            if (e instanceof Node.Starred s && (s.value instanceof Node.TupleExpr || s.value instanceof Node.ListExpr)) checkStars(s.value);
        }
    }

    private static void checkAugTarget(Expr target) {
        if (target instanceof Node.Name name) {
            checkName(name);
            return;
        }
        if (target instanceof Node.Attribute || target instanceof Node.Subscript) return;
        var what = describeTarget(target);
        throw new PySyntaxError("'" + what + "' is an illegal expression for augmented assignment", target.line, target.col,
            target.endLine, target.endCol);
    }

    private static void checkDelTarget(Expr target) {
        if (target instanceof Node.Name || target instanceof Node.Attribute || target instanceof Node.Subscript) return;
        if (target instanceof Node.TupleExpr t) {
            for (var e : t.elts) checkDelTarget(e);
            return;
        }
        if (target instanceof Node.ListExpr l) {
            for (var e : l.elts) checkDelTarget(e);
            return;
        }
        var what = describeTarget(target);
        throw new PySyntaxError("cannot delete " + what, target.line, target.col, target.endLine, target.endCol);
    }
}
