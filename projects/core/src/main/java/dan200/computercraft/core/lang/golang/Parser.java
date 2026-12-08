// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.golang.Ast.*;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

final class Parser {
    static final int MAX_DEPTH = 200;

    private final Lexer lexer;
    private int xnest;
    private int depth;

    Parser(String src) {
        lexer = new Lexer(src);
        lexer.next();
    }

    private Tok tok() {
        Languages.checkCancelled();
        return lexer.tok;
    }

    private int pos() {
        return lexer.pos;
    }

    private void next() {
        Languages.checkCancelled();
        lexer.next();
    }

    private boolean got(Tok t) {
        if (lexer.tok == t) {
            next();
            return true;
        }
        return false;
    }

    private void want(Tok t) {
        if (!got(t)) throw syntaxError("expected " + t.describe());
    }

    private boolean isOp(Op op) {
        return (lexer.tok == Tok.OPERATOR || lexer.tok == Tok.STAR) && lexer.op == op;
    }

    private Lexer.SyntaxFailure syntaxError(String msg) {
        return syntaxErrorAt(lexer.pos, msg);
    }

    private Lexer.SyntaxFailure syntaxErrorAt(int at, String msg) {
        if (msg.startsWith("in ") || msg.startsWith("at ") || msg.startsWith("after ")) {
            msg = " " + msg;
        } else if (msg.startsWith("expected ")) {
            msg = ", " + msg;
        } else {
            return new Lexer.SyntaxFailure(at, at + 1, "syntax error: " + msg);
        }
        String token;
        var op = lexer.op;
        switch (lexer.tok) {
            case NAME -> token = "name " + lexer.lit;
            case SEMI -> token = lexer.lit;
            case LITERAL -> token = "literal " + lexer.lit;
            case OPERATOR -> token = op == null ? "operator" : op.text;
            case ASSIGNOP -> token = (op == null ? "" : op.text) + "=";
            case INCOP -> token = op == Op.ADD ? "++" : "--";
            case STAR -> token = "*";
            default -> token = lexer.tok.describe();
        }
        return new Lexer.SyntaxFailure(at, Math.max(at + 1, lexer.end), "syntax error: unexpected " + token + msg);
    }

    private Lexer.SyntaxFailure errorAt(int at, String msg) {
        return new Lexer.SyntaxFailure(at, at + 1, msg);
    }

    private void enter() {
        if (++depth > MAX_DEPTH) throw new Lexer.SyntaxFailure(lexer.pos, lexer.pos + 1, "too deeply nested");
    }

    private void leave() {
        depth--;
    }

    private int list(String context, Tok sep, Tok close, BooleanSupplier f) {
        var done = false;
        while (tok() != Tok.EOF && tok() != close && !done) {
            done = f.getAsBoolean();
            if (!got(sep) && tok() != close) {
                throw syntaxError("in " + context + "; possibly missing " + sep.describe() + " or " + close.describe());
            }
        }
        var at = pos();
        want(close);
        return at;
    }

    File file() {
        var f = new File();
        if (!got(Tok.PACKAGE)) throw syntaxError("package statement must be first");
        f.pkgName = name();
        want(Tok.SEMI);

        var prev = Tok.IMPORT;
        while (tok() != Tok.EOF) {
            if (tok() == Tok.IMPORT && prev != Tok.IMPORT) {
                throw syntaxError("imports must appear before other declarations");
            }
            prev = tok();
            switch (tok()) {
                case IMPORT -> {
                    next();
                    appendGroup(f.decls, this::importDecl);
                }
                case CONST -> {
                    next();
                    appendGroup(f.decls, this::constDecl);
                }
                case TYPE -> {
                    next();
                    appendGroup(f.decls, this::typeDecl);
                }
                case VAR -> {
                    next();
                    appendGroup(f.decls, this::varDecl);
                }
                case FUNC -> {
                    next();
                    f.decls.add(funcDecl());
                }
                default -> {
                    if (tok() == Tok.LBRACE && !f.decls.isEmpty()
                        && f.decls.get(f.decls.size() - 1) instanceof FuncDecl fd && fd.body == null) {
                        throw syntaxError("unexpected semicolon or newline before {");
                    }
                    throw syntaxError("non-declaration statement outside function body");
                }
            }
            if (tok() != Tok.EOF && !got(Tok.SEMI)) throw syntaxError("after top level declaration");
        }
        return f;
    }

    private interface DeclParser {
        Decl parse(@Nullable Group group);
    }

    private void appendGroup(List<Decl> list, DeclParser f) {
        if (tok() == Tok.LPAREN) {
            var group = new Group();
            next();
            list("grouped declaration", Tok.SEMI, Tok.RPAREN, () -> {
                list.add(f.parse(group));
                return false;
            });
        } else {
            list.add(f.parse(null));
        }
    }

    private Decl importDecl(@Nullable Group group) {
        var at = pos();
        Name local = null;
        if (tok() == Tok.NAME) {
            local = name();
        } else if (tok() == Tok.DOT) {
            local = new Name(pos(), ".");
            next();
        }
        if (tok() != Tok.LITERAL) throw syntaxError("missing import path");
        var path = literal();
        if (path.kind != LitKind.STRING) throw syntaxErrorAt(path.pos, "import path must be a string");
        return new ImportDecl(at, local, path);
    }

    private Decl constDecl(@Nullable Group group) {
        var at = pos();
        var names = nameList(name());
        Expr type = null;
        List<Expr> values = new ArrayList<>();
        if (tok() != Tok.EOF && tok() != Tok.SEMI && tok() != Tok.RPAREN) {
            type = typeOrNil();
            if (gotAssign()) values = exprList();
        }
        return new ConstDecl(at, names, type, values, group);
    }

    private Decl typeDecl(@Nullable Group group) {
        var at = pos();
        var name = name();
        List<Field> tparams = new ArrayList<>();
        var alias = false;
        Expr type;
        if (tok() == Tok.LBRACK) {
            var lbrack = pos();
            next();
            if (tok() == Tok.NAME) {
                Expr x = name();
                if (tok() != Tok.LBRACK) {
                    xnest++;
                    x = binaryExpr(pexpr(x), 0);
                    xnest--;
                }
                var split = extractName(x, tok() == Tok.COMMA);
                if (split != null && (split.type != null || tok() != Tok.RBRACK)) {
                    tparams = paramList(split.name, split.type, Tok.RBRACK, true);
                    alias = gotAssign();
                    type = typeOrNil();
                } else {
                    type = arrayType(lbrack, x);
                }
            } else if (tok() == Tok.RBRACK) {
                next();
                type = new SliceType(lbrack, type());
            } else {
                type = arrayType(lbrack, null);
            }
        } else {
            alias = gotAssign();
            type = typeOrNil();
        }
        if (type == null) throw syntaxError("in type declaration");
        return new TypeDecl(at, name, tparams, alias, type);
    }

    private record NameAndType(Name name, @Nullable Expr type) {
    }

    private static @Nullable NameAndType extractName(Expr x, boolean force) {
        if (x instanceof Name n) return new NameAndType(n, null);
        if (x instanceof Operation op && op.y != null) {
            if (op.op == Op.MUL && op.x instanceof Name name && (force || isTypeElem(op.y))) {
                return new NameAndType(name, new Operation(op.pos, Op.MUL, op.y, null));
            }
            if (op.op == Op.OR) {
                var inner = extractName(op.x, force || isTypeElem(op.y));
                if (inner != null && inner.type != null) {
                    return new NameAndType(inner.name, new Operation(op.pos, Op.OR, inner.type, op.y));
                }
            }
        }
        if (x instanceof CallExpr call && call.fun instanceof Name name) {
            if (call.args.size() == 1 && !call.hasDots && (force || isTypeElem(call.args.get(0)))) {
                return new NameAndType(name, call.args.get(0));
            }
        }
        return null;
    }

    private static boolean isTypeElem(Expr x) {
        if (x instanceof ArrayType || x instanceof StructType || x instanceof FuncType || x instanceof InterfaceType
            || x instanceof SliceType || x instanceof MapType || x instanceof ChanType) {
            return true;
        }
        if (x instanceof Operation op) {
            return isTypeElem(op.x) || (op.y != null && isTypeElem(op.y)) || op.op == Op.TILDE;
        }
        if (x instanceof ParenExpr p) return isTypeElem(p.x);
        return false;
    }

    private Decl varDecl(@Nullable Group group) {
        var at = pos();
        var names = nameList(name());
        Expr type = null;
        List<Expr> values = new ArrayList<>();
        if (gotAssign()) {
            values = exprList();
        } else {
            type = type();
            if (gotAssign()) values = exprList();
        }
        return new VarDecl(at, names, type, values);
    }

    private boolean gotAssign() {
        if (tok() == Tok.DEFINE) throw syntaxError("expected =");
        return got(Tok.ASSIGN);
    }

    private FuncDecl funcDecl() {
        var at = lexer.pos;
        Field recv = null;
        var context = "";
        if (tok() == Tok.LPAREN) {
            var lparen = pos();
            next();
            context = "method";
            var rcvr = paramList(null, null, Tok.RPAREN, false);
            if (rcvr.isEmpty()) throw errorAt(lparen, "method has no receiver");
            if (rcvr.size() > 1) throw errorAt(lparen, "method has multiple receivers");
            recv = rcvr.get(0);
        }
        if (tok() != Tok.NAME) throw syntaxError(context.isEmpty() ? "expected name or (" : "expected name");
        var name = name();
        var typeAt = pos();
        List<Field> tparams = new ArrayList<>();
        if (got(Tok.LBRACK)) {
            if (!context.isEmpty()) throw syntaxErrorAt(typeAt, context + " must have no type parameters");
            if (tok() == Tok.RBRACK) throw syntaxError("empty type parameter list");
            tparams = paramList(null, null, Tok.RBRACK, true);
        }
        var type = new FuncType();
        type.pos = typeAt;
        want(Tok.LPAREN);
        type.params.addAll(paramList(null, null, Tok.RPAREN, false));
        type.results.addAll(funcResult());
        type.end = lexer.pos;
        BlockStmt body = null;
        if (tok() == Tok.LBRACE) body = funcBody();
        return new FuncDecl(at, recv, name, tparams, type, body);
    }

    private BlockStmt funcBody() {
        var saved = xnest;
        xnest = 0;
        var body = blockStmt("");
        xnest = saved;
        return body;
    }

    private FuncType funcType(String context) {
        var type = new FuncType();
        type.pos = pos();
        if (got(Tok.LBRACK)) {
            throw syntaxErrorAt(type.pos, context + " must have no type parameters");
        }
        want(Tok.LPAREN);
        type.params.addAll(paramList(null, null, Tok.RPAREN, false));
        type.results.addAll(funcResult());
        type.end = lexer.pos;
        return type;
    }

    private List<Field> funcResult() {
        if (got(Tok.LPAREN)) return paramList(null, null, Tok.RPAREN, false);
        var at = pos();
        var type = typeOrNil();
        if (type != null) {
            var list = new ArrayList<Field>();
            list.add(new Field(at, null, type));
            return list;
        }
        return new ArrayList<>();
    }

    private List<Field> paramList(@Nullable Name name, @Nullable Expr typ, Tok close, boolean requireNames) {
        var list = new ArrayList<Field>();
        if (name != null && typ != null && tok() == close) {
            next();
            list.add(new Field(name.pos, name, typ));
            return list;
        }
        var named = new int[2];
        var first = new @Nullable Object[]{ name, typ };
        var end = list("parameter list", Tok.COMMA, close, () -> {
            Field par;
            var n = (Name) first[0];
            var t = (Expr) first[1];
            if (t != null && n != null) {
                par = new Field(n.pos, n, t);
            } else {
                par = paramDeclOrNil(n, close);
            }
            first[0] = null;
            first[1] = null;
            if (par != null) {
                if (par.name != null && !(par.type instanceof BadExpr)) named[0]++;
                if (!(par.type instanceof BadExpr)) named[1]++;
                list.add(par);
            }
            return false;
        });
        if (list.isEmpty()) return list;

        var nNamed = named[0];
        var nTyped = named[1];
        if (nNamed == 0 && !requireNames) {
            for (var i = 0; i < list.size(); i++) {
                var par = list.get(i);
                if (par.name != null && par.type instanceof BadExpr) {
                    list.set(i, new Field(par.pos, null, par.name));
                }
            }
        } else if (nNamed != list.size()) {
            var errPos = -1;
            Expr t = null;
            for (var i = list.size() - 1; i >= 0; i--) {
                var par = list.get(i);
                if (!(par.type instanceof BadExpr)) {
                    t = par.type;
                    if (par.name == null) {
                        errPos = Ast.startPos(t);
                        list.set(i, new Field(par.pos, new Name(errPos, "_"), t));
                    }
                } else if (t != null) {
                    list.set(i, new Field(par.pos, par.name, t));
                } else {
                    errPos = par.name == null ? par.pos : par.name.pos;
                }
            }
            if (errPos >= 0) {
                String msg;
                if (requireNames) {
                    if (nNamed == nTyped) {
                        errPos = end;
                        msg = "missing type constraint";
                    } else {
                        msg = "missing type parameter name";
                        if (list.size() == 1) msg += " or invalid array length";
                    }
                } else {
                    msg = "mixed named and unnamed parameters";
                }
                throw syntaxErrorAt(errPos, msg);
            }
        }
        return list;
    }

    private @Nullable Field paramDeclOrNil(@Nullable Name name, Tok follow) {
        var typeSetsOk = follow == Tok.RBRACK;
        var at = pos();
        if (name != null) {
            at = name.pos;
        } else if (typeSetsOk && isOp(Op.TILDE)) {
            return embeddedElem(null);
        }

        Name fieldName = null;
        if (tok() == Tok.NAME || name != null) {
            if (name == null) name = name();
            if (tok() == Tok.LBRACK) {
                var t = arrayOrTArgs();
                Field f;
                if (t instanceof IndexExpr ix) {
                    f = new Field(at, null, new IndexExpr(ix.pos, name, ix.index));
                } else {
                    f = new Field(at, name, t);
                }
                if (typeSetsOk && isOp(Op.OR)) f = embeddedElem(f);
                return f;
            }
            if (tok() == Tok.DOT) {
                var f = new Field(at, null, qualifiedName(name));
                if (typeSetsOk && isOp(Op.OR)) f = embeddedElem(f);
                return f;
            }
            if (typeSetsOk && isOp(Op.OR)) {
                return embeddedElem(new Field(at, null, name));
            }
            fieldName = name;
        }

        if (tok() == Tok.DOTDOTDOT) {
            var dotsAt = pos();
            next();
            var elem = typeOrNil();
            if (elem == null) throw syntaxError("... is missing type");
            return new Field(at, fieldName, new DotsType(dotsAt, elem));
        }

        if (typeSetsOk && isOp(Op.TILDE)) {
            return new Field(at, fieldName, embeddedElem(null).type);
        }

        var t = typeOrNil();
        if (t != null && typeSetsOk && isOp(Op.OR)) {
            return embeddedElem(new Field(at, fieldName, t));
        }
        if (fieldName == null && t == null) throw syntaxError("expected " + follow.describe());
        if (t == null) return new Field(at, fieldName, new BadExpr(at));
        return new Field(at, fieldName, t);
    }

    private List<Name> nameList(Name first) {
        var names = new ArrayList<Name>();
        names.add(first);
        while (got(Tok.COMMA)) names.add(name());
        return names;
    }

    private Name name() {
        if (tok() == Tok.NAME) {
            var n = new Name(pos(), lexer.lit);
            next();
            return n;
        }
        throw syntaxError("expected name");
    }

    private BasicLit literal() {
        var lit = new BasicLit(pos(), lexer.lit, lexer.kind, lexer.bad);
        next();
        return lit;
    }

    private @Nullable BasicLit oliteral() {
        if (tok() == Tok.LITERAL) return literal();
        return null;
    }

    private Expr type() {
        var t = typeOrNil();
        if (t == null) throw syntaxError("expected type");
        return t;
    }

    private @Nullable Expr typeOrNil() {
        enter();
        try {
            var at = pos();
            switch (tok()) {
                case STAR -> {
                    next();
                    return new Operation(at, Op.MUL, type(), null);
                }
                case ARROW -> {
                    next();
                    want(Tok.CHAN);
                    return new ChanType(at, Ast.CHAN_RECV, chanElem());
                }
                case FUNC -> {
                    next();
                    return funcType("function type");
                }
                case LBRACK -> {
                    next();
                    if (got(Tok.RBRACK)) return new SliceType(at, type());
                    return arrayType(at, null);
                }
                case CHAN -> {
                    next();
                    var dir = Ast.CHAN_BOTH;
                    if (got(Tok.ARROW)) dir = Ast.CHAN_SEND;
                    return new ChanType(at, dir, chanElem());
                }
                case MAP -> {
                    next();
                    want(Tok.LBRACK);
                    var key = type();
                    want(Tok.RBRACK);
                    return new MapType(at, key, type());
                }
                case STRUCT -> {
                    return structType();
                }
                case INTERFACE -> {
                    return interfaceType();
                }
                case NAME -> {
                    return qualifiedName(null);
                }
                case LPAREN -> {
                    next();
                    var p = new ParenExpr(at, type());
                    p.rparen = pos();
                    want(Tok.RPAREN);
                    return p;
                }
                default -> {
                    return null;
                }
            }
        } finally {
            leave();
        }
    }

    private Expr chanElem() {
        var t = typeOrNil();
        if (t == null) throw syntaxError("missing channel element type");
        return t;
    }

    private Expr qualifiedName(@Nullable Name name) {
        Expr x;
        if (name != null) {
            x = name;
        } else if (tok() == Tok.NAME) {
            x = name();
        } else {
            throw syntaxError("expected name");
        }
        if (tok() == Tok.DOT) {
            var dot = pos();
            next();
            x = new SelectorExpr(dot, x, name());
        }
        if (tok() == Tok.LBRACK) x = typeInstance(x);
        return x;
    }

    private Expr typeInstance(Expr typ) {
        var at = pos();
        want(Tok.LBRACK);
        if (tok() == Tok.RBRACK) throw syntaxError("expected type argument list");
        var list = typeList(true);
        var x = new IndexExpr(at, typ, list.list);
        x.rbrack = pos();
        want(Tok.RBRACK);
        return x;
    }

    private Expr arrayType(int at, @Nullable Expr len) {
        if (len == null) {
            if (tok() == Tok.DOTDOTDOT) {
                len = new DotsType(pos(), null);
                next();
            } else {
                xnest++;
                len = expr();
                xnest--;
            }
        }
        if (tok() == Tok.COMMA) throw syntaxError("unexpected comma; expected ]");
        want(Tok.RBRACK);
        return new ArrayType(at, len, type());
    }

    private StructType structType() {
        var st = new StructType();
        st.pos = pos();
        want(Tok.STRUCT);
        want(Tok.LBRACE);
        st.rbrace = list("struct type", Tok.SEMI, Tok.RBRACE, () -> {
            fieldDecl(st);
            return false;
        });
        return st;
    }

    private void fieldDecl(StructType st) {
        var at = pos();
        switch (tok()) {
            case NAME -> {
                var name = name();
                if (tok() == Tok.DOT || tok() == Tok.LITERAL || tok() == Tok.SEMI || tok() == Tok.RBRACE) {
                    var type = qualifiedName(name);
                    st.fields.add(new Field(at, null, type));
                    st.tags.add(oliteral());
                    return;
                }
                var names = nameList(name);
                Expr type;
                if (names.size() == 1 && tok() == Tok.LBRACK) {
                    type = arrayOrTArgs();
                    if (type instanceof IndexExpr ix) {
                        st.fields.add(new Field(at, null, new IndexExpr(ix.pos, name, ix.index)));
                        st.tags.add(oliteral());
                        return;
                    }
                } else {
                    type = type();
                }
                var tag = oliteral();
                for (var n : names) {
                    st.fields.add(new Field(n.pos, n, type));
                    st.tags.add(tag);
                }
            }
            case STAR -> {
                next();
                if (tok() == Tok.LPAREN) throw syntaxError("cannot parenthesize embedded type");
                var type = qualifiedName(null);
                st.fields.add(new Field(at, null, new Operation(at, Op.MUL, type, null)));
                st.tags.add(oliteral());
            }
            case LPAREN -> throw syntaxError("cannot parenthesize embedded type");
            default -> throw syntaxError("expected field name or embedded type");
        }
    }

    private Expr arrayOrTArgs() {
        var at = pos();
        want(Tok.LBRACK);
        if (got(Tok.RBRACK)) return new SliceType(at, type());
        var list = typeList(false);
        var rbrack = pos();
        want(Tok.RBRACK);
        if (!list.comma) {
            var elem = typeOrNil();
            if (elem != null) return new ArrayType(at, list.list.get(0), elem);
        }
        var ix = new IndexExpr(at, new BadExpr(at), list.list);
        ix.rbrack = rbrack;
        return ix;
    }

    private InterfaceType interfaceType() {
        var it = new InterfaceType();
        it.pos = pos();
        want(Tok.INTERFACE);
        want(Tok.LBRACE);
        it.rbrace = list("interface type", Tok.SEMI, Tok.RBRACE, () -> {
            Field f = null;
            if (tok() == Tok.NAME) f = methodDecl();
            if (f == null || f.name == null) f = embeddedElem(f);
            it.methods.add(f);
            return false;
        });
        return it;
    }

    private Field methodDecl() {
        var at = pos();
        var name = name();
        switch (tok()) {
            case LPAREN -> {
                return new Field(at, name, funcType("interface method"));
            }
            case LBRACK -> {
                var lbrack = pos();
                next();
                if (tok() == Tok.RBRACK) throw errorAt(pos(), "empty type argument list");
                var list = paramList(null, null, Tok.RBRACK, false);
                if (!list.isEmpty() && list.get(0).name != null) {
                    throw errorAt(lbrack, "interface method must have no type parameters");
                }
                var args = new ArrayList<Expr>();
                for (var f : list) args.add(f.type);
                return new Field(at, null, new IndexExpr(lbrack, name, args));
            }
            default -> {
                return new Field(at, null, qualifiedName(name));
            }
        }
    }

    private Field embeddedElem(@Nullable Field f) {
        if (f == null) f = new Field(pos(), null, embeddedTerm());
        while (isOp(Op.OR)) {
            var at = pos();
            next();
            f = new Field(f.pos, f.name, new Operation(at, Op.OR, f.type, embeddedTerm()));
        }
        return f;
    }

    private Expr embeddedTerm() {
        if (isOp(Op.TILDE)) {
            var at = pos();
            next();
            return new Operation(at, Op.TILDE, type(), null);
        }
        var t = typeOrNil();
        if (t == null) throw syntaxError("expected ~ term or type");
        return t;
    }

    private record TypeList(List<Expr> list, boolean comma) {
    }

    private TypeList typeList(boolean strict) {
        xnest++;
        var list = new ArrayList<Expr>();
        list.add(strict ? type() : expr());
        var comma = false;
        if (got(Tok.COMMA)) {
            comma = true;
            var t = typeOrNil();
            if (t != null) {
                list.add(t);
                while (got(Tok.COMMA)) {
                    t = typeOrNil();
                    if (t == null) break;
                    list.add(t);
                }
            }
        }
        xnest--;
        return new TypeList(list, comma);
    }

    Expr expr() {
        return binaryExpr(null, 0);
    }

    private Expr binaryExpr(@Nullable Expr x, int prec) {
        enter();
        try {
            if (x == null) x = unaryExpr();
            while (true) {
                var op = lexer.op;
                if ((tok() != Tok.OPERATOR && tok() != Tok.STAR) || op == null || op.prec <= prec) break;
                var at = pos();
                next();
                var y = binaryExpr(null, op.prec);
                x = new Operation(at, op, x, y);
            }
            return x;
        } finally {
            leave();
        }
    }

    private Expr unaryExpr() {
        enter();
        try {
            var op = lexer.op;
            if ((tok() == Tok.OPERATOR || tok() == Tok.STAR) && op != null) {
                switch (op) {
                    case MUL, ADD, SUB, NOT, XOR, TILDE -> {
                        var at = pos();
                        next();
                        return new Operation(at, op, unaryExpr(), null);
                    }
                    case AND -> {
                        var at = pos();
                        next();
                        return new Operation(at, Op.AND, unparen(unaryExpr()), null);
                    }
                    default -> {
                    }
                }
            } else if (tok() == Tok.ARROW) {
                var at = pos();
                next();
                var x = unaryExpr();
                if (x instanceof ChanType) {
                    var dir = Ast.CHAN_SEND;
                    Expr t = x;
                    while (dir == Ast.CHAN_SEND && t instanceof ChanType c) {
                        dir = c.dir;
                        if (dir == Ast.CHAN_RECV) throw syntaxError("unexpected <-, expected chan");
                        c.dir = Ast.CHAN_RECV;
                        t = c.elem;
                    }
                    if (dir == Ast.CHAN_SEND) throw syntaxError("unexpected " + Printer.expr(t) + ", expected chan");
                    x.pos = at;
                    return x;
                }
                return new Operation(at, Op.RECV, x, null);
            }
            return pexpr(null);
        } finally {
            leave();
        }
    }

    private static Expr unparen(Expr x) {
        while (x instanceof ParenExpr p) x = p.x;
        return x;
    }

    private Expr operand() {
        var at = pos();
        switch (tok()) {
            case NAME -> {
                return name();
            }
            case LITERAL -> {
                return literal();
            }
            case LPAREN -> {
                next();
                xnest++;
                var x = expr();
                xnest--;
                var p = new ParenExpr(at, x);
                p.rparen = pos();
                want(Tok.RPAREN);
                return p;
            }
            case FUNC -> {
                next();
                var type = funcType("function type");
                if (tok() == Tok.LBRACE) {
                    xnest++;
                    var body = funcBody();
                    xnest--;
                    return new FuncLit(at, type, body);
                }
                return type;
            }
            case LBRACK, CHAN, MAP, STRUCT, INTERFACE -> {
                return type();
            }
            default -> throw syntaxError("expected expression");
        }
    }

    private Expr pexpr(@Nullable Expr start) {
        var x = start != null ? start : operand();
        var steps = 0;
        while (true) {
            if (++steps > 10000) throw syntaxError("too deeply nested");
            var at = pos();
            switch (tok()) {
                case DOT -> {
                    next();
                    if (tok() == Tok.NAME) {
                        x = new SelectorExpr(at, x, name());
                    } else if (tok() == Tok.LPAREN) {
                        next();
                        if (got(Tok.TYPE)) {
                            var guard = new TypeSwitchGuard(at, x);
                            guard.rparen = pos();
                            x = guard;
                        } else {
                            var as = new AssertExpr(at, x, type());
                            as.rparen = pos();
                            x = as;
                        }
                        want(Tok.RPAREN);
                    } else {
                        throw syntaxError("expected name or (");
                    }
                }
                case LBRACK -> {
                    next();
                    Expr i = null;
                    if (tok() != Tok.COLON) {
                        if (tok() == Tok.RBRACK) throw syntaxError("expected operand");
                        var list = typeList(false);
                        if (list.comma || tok() == Tok.RBRACK) {
                            var ix = new IndexExpr(at, x, list.list);
                            ix.rbrack = pos();
                            want(Tok.RBRACK);
                            x = ix;
                            continue;
                        }
                        i = list.list.get(0);
                    }
                    if (!got(Tok.COLON)) throw syntaxError("expected comma, : or ]");
                    xnest++;
                    var s = new SliceExpr(at, x);
                    s.lo = i;
                    if (tok() != Tok.COLON && tok() != Tok.RBRACK) s.hi = expr();
                    if (tok() == Tok.COLON) {
                        s.full = true;
                        if (s.hi == null) throw errorAt(pos(), "middle index required in 3-index slice");
                        next();
                        if (tok() == Tok.RBRACK) throw errorAt(pos(), "final index required in 3-index slice");
                        s.max = expr();
                    }
                    xnest--;
                    s.rbrack = pos();
                    want(Tok.RBRACK);
                    x = s;
                }
                case LPAREN -> {
                    next();
                    var args = new ArrayList<Expr>();
                    var dots = new boolean[1];
                    xnest++;
                    var rparen = list("argument list", Tok.COMMA, Tok.RPAREN, () -> {
                        args.add(expr());
                        dots[0] = got(Tok.DOTDOTDOT);
                        return dots[0];
                    });
                    xnest--;
                    var call = new CallExpr(at, x, args, dots[0]);
                    call.rparen = rparen;
                    x = call;
                }
                case LBRACE -> {
                    var t = unparen(x);
                    var ok = false;
                    if (t instanceof Name || t instanceof SelectorExpr) {
                        ok = xnest >= 0;
                    } else if (t instanceof IndexExpr) {
                        ok = xnest >= 0;
                    } else if (t instanceof ArrayType || t instanceof SliceType || t instanceof StructType || t instanceof MapType) {
                        ok = true;
                    }
                    if (!ok) return x;
                    if (t != x) throw syntaxError("cannot parenthesize type in composite literal");
                    var lit = complitexpr();
                    lit.type = x;
                    x = lit;
                }
                default -> {
                    return x;
                }
            }
        }
    }

    private CompositeLit complitexpr() {
        enter();
        try {
            var lit = new CompositeLit();
            lit.pos = pos();
            xnest++;
            want(Tok.LBRACE);
            lit.rbrace = list("composite literal", Tok.COMMA, Tok.RBRACE, () -> {
                var e = tok() == Tok.LBRACE ? complitexpr() : expr();
                if (tok() == Tok.COLON) {
                    var colon = pos();
                    next();
                    var value = tok() == Tok.LBRACE ? complitexpr() : expr();
                    e = new KeyValueExpr(colon, e, value);
                    lit.nkeys++;
                }
                lit.elems.add(e);
                return false;
            });
            xnest--;
            return lit;
        } finally {
            leave();
        }
    }

    private List<Expr> exprList() {
        var list = new ArrayList<Expr>();
        list.add(expr());
        while (got(Tok.COMMA)) list.add(expr());
        return list;
    }

    private @Nullable Stmt stmtOrNil() {
        enter();
        try {
            if (tok() == Tok.NAME) {
                var lhs = exprList();
                if (lhs.size() == 1 && lhs.get(0) instanceof Name label && tok() == Tok.COLON) {
                    return labeledStmt(label);
                }
                return simpleStmt(lhs, null);
            }
            var at = pos();
            switch (tok()) {
                case VAR -> {
                    return declStmt(this::varDecl);
                }
                case CONST -> {
                    return declStmt(this::constDecl);
                }
                case TYPE -> {
                    return declStmt(this::typeDecl);
                }
                case LBRACE -> {
                    return blockStmt("");
                }
                case OPERATOR, STAR -> {
                    var op = lexer.op;
                    if (op == Op.ADD || op == Op.SUB || op == Op.MUL || op == Op.AND || op == Op.XOR || op == Op.NOT) {
                        return simpleStmt(null, null);
                    }
                    return null;
                }
                case LITERAL, FUNC, LPAREN, LBRACK, STRUCT, MAP, CHAN, INTERFACE, ARROW -> {
                    return simpleStmt(null, null);
                }
                case FOR -> {
                    return forStmt();
                }
                case SWITCH -> {
                    return switchStmt();
                }
                case SELECT -> {
                    return selectStmt();
                }
                case IF -> {
                    return ifStmt();
                }
                case FALLTHROUGH -> {
                    next();
                    return new BranchStmt(at, Tok.FALLTHROUGH, null);
                }
                case BREAK, CONTINUE -> {
                    var t = tok();
                    next();
                    Name label = null;
                    if (tok() == Tok.NAME) label = name();
                    return new BranchStmt(at, t, label);
                }
                case GO, DEFER -> {
                    var t = tok();
                    next();
                    var x = pexpr(null);
                    if (x instanceof ParenExpr) {
                        throw errorAt(x.pos, "expression in " + t.text + " must not be parenthesized");
                    }
                    return new CallStmt(at, t, x);
                }
                case GOTO -> {
                    next();
                    return new BranchStmt(at, Tok.GOTO, name());
                }
                case RETURN -> {
                    next();
                    List<Expr> results = new ArrayList<>();
                    if (tok() != Tok.SEMI && tok() != Tok.RBRACE) results = exprList();
                    return new ReturnStmt(at, results);
                }
                case SEMI -> {
                    return new EmptyStmt(at);
                }
                default -> {
                    return null;
                }
            }
        } finally {
            leave();
        }
    }

    private List<Stmt> stmtList() {
        var list = new ArrayList<Stmt>();
        while (tok() != Tok.EOF && tok() != Tok.RBRACE && tok() != Tok.CASE && tok() != Tok.DEFAULT) {
            var s = stmtOrNil();
            if (s == null) break;
            list.add(s);
            if (!got(Tok.SEMI) && tok() != Tok.RBRACE) throw syntaxError("at end of statement");
        }
        return list;
    }

    private Stmt labeledStmt(Name label) {
        var at = pos();
        want(Tok.COLON);
        if (tok() == Tok.RBRACE) return new LabeledStmt(at, label, new EmptyStmt(pos()));
        var s = stmtOrNil();
        if (s == null) throw syntaxErrorAt(at, "missing statement after label");
        return new LabeledStmt(at, label, s);
    }

    private BlockStmt blockStmt(String context) {
        var b = new BlockStmt();
        b.pos = pos();
        if (!got(Tok.LBRACE)) throw syntaxError("expected { after " + context);
        b.list.addAll(stmtList());
        b.rbrace = pos();
        want(Tok.RBRACE);
        return b;
    }

    private Stmt declStmt(DeclParser f) {
        var at = pos();
        next();
        var decls = new ArrayList<Decl>();
        appendGroup(decls, f);
        return new DeclStmt(at, decls);
    }

    private Stmt simpleStmt(@Nullable List<Expr> lhs, @Nullable Tok keyword) {
        if (keyword == Tok.FOR && tok() == Tok.RANGE) return rangeClause(new ArrayList<>(), false);
        if (lhs == null) lhs = exprList();

        if (lhs.size() == 1 && tok() != Tok.ASSIGN && tok() != Tok.DEFINE) {
            var at = pos();
            var x = lhs.get(0);
            switch (tok()) {
                case ASSIGNOP -> {
                    var op = lexer.op;
                    next();
                    var rhs = new ArrayList<Expr>();
                    rhs.add(expr());
                    return new AssignStmt(at, op, lhs, rhs, false);
                }
                case INCOP -> {
                    var op = lexer.op;
                    next();
                    return new AssignStmt(at, op, lhs, new ArrayList<>(), true);
                }
                case ARROW -> {
                    next();
                    return new SendStmt(at, x, expr());
                }
                default -> {
                    return new ExprStmt(x.pos, x);
                }
            }
        }

        if (tok() == Tok.ASSIGN || tok() == Tok.DEFINE) {
            var at = pos();
            var def = tok() == Tok.DEFINE;
            next();
            if (keyword == Tok.FOR && tok() == Tok.RANGE) return rangeClause(lhs, def);
            var rhs = exprList();
            if (rhs.size() == 1 && rhs.get(0) instanceof TypeSwitchGuard guard && keyword == Tok.SWITCH && def
                && lhs.size() == 1 && lhs.get(0) instanceof Name name) {
                guard.lhs = name;
                return new ExprStmt(guard.pos, guard);
            }
            return new AssignStmt(at, def ? Op.DEF : null, lhs, rhs, false);
        }
        throw syntaxError("expected := or = or comma");
    }

    private Stmt rangeClause(List<Expr> lhs, boolean def) {
        var at = pos();
        next();
        return new RangeClause(at, lhs, def, expr());
    }

    private record Header(@Nullable Stmt init, @Nullable Expr cond, @Nullable Stmt post) {
    }

    private Header header(Tok keyword) {
        want(keyword);
        if (tok() == Tok.LBRACE) {
            if (keyword == Tok.IF) throw syntaxError("missing condition in if statement");
            return new Header(null, null, null);
        }
        var outer = xnest;
        xnest = -1;
        try {
            Stmt init = null;
            if (tok() != Tok.SEMI) {
                if (tok() == Tok.VAR) {
                    throw syntaxError("var declaration not allowed in " + keyword.text + " initializer");
                }
                init = simpleStmt(null, keyword);
                if (init instanceof RangeClause) return new Header(init, null, null);
            }

            Stmt condStmt = null;
            Stmt post = null;
            var semiPos = -1;
            var semiLit = "";
            if (tok() != Tok.LBRACE) {
                if (tok() == Tok.SEMI) {
                    semiPos = pos();
                    semiLit = lexer.lit;
                    next();
                } else {
                    want(Tok.LBRACE);
                }
                if (keyword == Tok.FOR) {
                    if (tok() != Tok.SEMI) {
                        if (tok() == Tok.LBRACE) throw syntaxError("expected for loop condition");
                        condStmt = simpleStmt(null, null);
                    }
                    want(Tok.SEMI);
                    if (tok() != Tok.LBRACE) {
                        post = simpleStmt(null, null);
                        if (post instanceof AssignStmt a && a.op == Op.DEF) {
                            throw syntaxErrorAt(a.pos, "cannot declare in post statement of for loop");
                        }
                    }
                } else if (tok() != Tok.LBRACE) {
                    condStmt = simpleStmt(null, keyword);
                }
            } else {
                condStmt = init;
                init = null;
            }

            Expr cond = null;
            if (condStmt == null) {
                if (keyword == Tok.IF && semiPos >= 0) {
                    if (semiLit.equals("semicolon")) throw syntaxErrorAt(semiPos, "missing condition in if statement");
                    throw syntaxErrorAt(semiPos, "unexpected newline, expected { after if clause");
                }
            } else if (condStmt instanceof ExprStmt es) {
                cond = es.x;
            } else {
                String text;
                if (condStmt instanceof AssignStmt as && as.op == null) {
                    text = "assignment " + Printer.emphasize(as.lhs) + " = " + Printer.emphasize(as.rhs);
                } else {
                    text = Printer.stmt(condStmt);
                }
                throw syntaxErrorAt(condStmt.pos, "cannot use " + text + " as value");
            }
            return new Header(init, cond, post);
        } finally {
            xnest = outer;
        }
    }

    private Stmt forStmt() {
        var s = new ForStmt();
        s.pos = pos();
        var h = header(Tok.FOR);
        s.init = h.init;
        s.cond = h.cond;
        s.post = h.post;
        s.body = blockStmt("for clause");
        return s;
    }

    private Stmt ifStmt() {
        var s = new IfStmt();
        s.pos = pos();
        var h = header(Tok.IF);
        s.init = h.init;
        s.cond = h.cond;
        s.then = blockStmt("if clause");
        if (got(Tok.ELSE)) {
            if (tok() == Tok.IF) {
                s.elseStmt = ifStmt();
            } else if (tok() == Tok.LBRACE) {
                s.elseStmt = blockStmt("");
            } else {
                throw syntaxError("else must be followed by if or statement block");
            }
        }
        return s;
    }

    private Stmt switchStmt() {
        var s = new SwitchStmt();
        s.pos = pos();
        var h = header(Tok.SWITCH);
        s.init = h.init;
        s.tag = h.cond;
        if (!got(Tok.LBRACE)) throw syntaxError("missing { after switch clause");
        while (tok() != Tok.EOF && tok() != Tok.RBRACE) {
            var at = pos();
            Expr cases = null;
            if (tok() == Tok.CASE) {
                next();
                var list = exprList();
                cases = list.size() == 1 ? list.get(0) : new ListExpr(list.get(0).pos, list);
            } else if (tok() == Tok.DEFAULT) {
                next();
            } else {
                throw syntaxError("expected case or default or }");
            }
            var c = new CaseClause(at, cases);
            c.colon = pos();
            want(Tok.COLON);
            c.body.addAll(stmtList());
            s.body.add(c);
        }
        s.rbrace = pos();
        want(Tok.RBRACE);
        return s;
    }

    private Stmt selectStmt() {
        var s = new SelectStmt();
        s.pos = pos();
        want(Tok.SELECT);
        if (!got(Tok.LBRACE)) throw syntaxError("missing { after select clause");
        while (tok() != Tok.EOF && tok() != Tok.RBRACE) {
            var at = pos();
            Stmt comm = null;
            if (tok() == Tok.CASE) {
                next();
                comm = simpleStmt(null, null);
            } else if (tok() == Tok.DEFAULT) {
                next();
            } else {
                throw syntaxError("expected case or default or }");
            }
            var c = new CommClause(at, comm);
            c.colon = pos();
            want(Tok.COLON);
            c.body.addAll(stmtList());
            s.body.add(c);
        }
        s.rbrace = pos();
        want(Tok.RBRACE);
        return s;
    }
}
