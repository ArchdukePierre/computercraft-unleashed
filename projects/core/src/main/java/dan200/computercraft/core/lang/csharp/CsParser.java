// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.csharp;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.managed.Ast;
import dan200.computercraft.core.lang.managed.Ast.Expr;
import dan200.computercraft.core.lang.managed.Ast.Stmt;
import dan200.computercraft.core.lang.managed.Ast.TypeNode;
import dan200.computercraft.core.lang.managed.Diags;
import dan200.computercraft.core.lang.managed.Lexer;
import dan200.computercraft.core.lang.managed.Sym;
import dan200.computercraft.core.lang.managed.Token;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class CsParser {
    private static final int MAX_DEPTH = 200;
    static final Set<String> PREDEFINED = Set.of("bool", "byte", "sbyte", "char", "decimal", "double", "float", "int", "uint",
        "long", "ulong", "object", "short", "ushort", "string", "void", "nint", "nuint", "dynamic");
    private static final Set<String> ASSIGN_OPS = Set.of("=", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "<<=", ">>=", ">>>=", "??=");
    private static final Map<String, Integer> MODIFIERS = Map.ofEntries(
        Map.entry("public", Sym.PUBLIC), Map.entry("private", Sym.PRIVATE), Map.entry("protected", Sym.PROTECTED),
        Map.entry("internal", Sym.INTERNAL), Map.entry("static", Sym.STATIC), Map.entry("abstract", Sym.ABSTRACT),
        Map.entry("sealed", Sym.SEALED), Map.entry("virtual", Sym.VIRTUAL), Map.entry("override", Sym.OVERRIDE),
        Map.entry("new", Sym.NEW), Map.entry("readonly", Sym.READONLY), Map.entry("const", Sym.CONST),
        Map.entry("extern", Sym.EXTERN), Map.entry("async", Sym.ASYNC), Map.entry("partial", Sym.PARTIAL),
        Map.entry("required", Sym.REQUIRED), Map.entry("unsafe", Sym.UNSAFE), Map.entry("volatile", Sym.VOLATILE),
        Map.entry("file", Sym.FILE), Map.entry("ref", Sym.REF)
    );
    private static final Set<String> AFTER_TYPE_ARGS = Set.of("(", ")", "]", "}", ":", ";", ",", ".", "?", "==", "!=", "|", "^",
        "&&", "||", "&", "[", "?.", "=>", "??", "is", "as");

    static final class ParseError extends RuntimeException {
        private static final long serialVersionUID = 1L;

        ParseError() {
            super(null, null, false, false);
        }
    }

    private final List<Token> toks;
    private final Lexer lexer;
    private final Diags diags;
    private final boolean stubs;
    private int p;
    private int depth;
    private @Nullable String namespace;

    CsParser(List<Token> toks, Lexer lexer, Diags diags, boolean stubs) {
        this.toks = toks;
        this.lexer = lexer;
        this.diags = diags;
        this.stubs = stubs;
    }

    private Token t() {
        return toks.get(p);
    }

    private Token la(int k) {
        Languages.checkCancelled();
        return toks.get(Math.min(p + k, toks.size() - 1));
    }

    private Token prev() {
        return toks.get(Math.max(0, p - 1));
    }

    private Token next() {
        Languages.checkCancelled();
        var tok = toks.get(p);
        if (p < toks.size() - 1) p++;
        return tok;
    }

    private boolean is(String s) {
        return t().is(s);
    }

    private boolean isOp(String s) {
        return t().isOp(s);
    }

    private void skipAll(String s) {
        var more = accept(s);
        while (more) more = accept(s);
    }

    private boolean accept(String s) {
        if (t().is(s)) {
            next();
            return true;
        }
        return false;
    }

    private ParseError fail(Token at, String message) {
        if (at.kind == Token.EOF) {
            var pr = prev();
            var col = pr.col + (pr.end - pr.pos);
            diags.error(pr.line, col, col + 1, message);
        } else {
            diags.error(at.line, at.col, at.col + Math.max(1, at.end - at.pos), message);
        }
        return new ParseError();
    }

    private ParseError failAfterPrev(String message) {
        var pr = prev();
        var col = pr.col + (pr.end - pr.pos);
        diags.error(pr.line, col, col + 1, message);
        return new ParseError();
    }

    private void expect(String s) {
        if (accept(s)) return;
        throw failAfterPrev(switch (s) {
            case ";" -> "error CS1002: ; expected";
            case ")" -> "error CS1026: ) expected";
            case "}" -> "error CS1513: } expected";
            case "{" -> "error CS1514: { expected";
            case "]" -> "error CS1003: Syntax error, ']' expected";
            default -> "error CS1003: Syntax error, '" + s + "' expected";
        });
    }

    private void expectSemi() {
        expect(";");
    }

    private boolean isIdent() {
        var tok = t();
        return tok.kind == Token.IDENT && !tok.keyword;
    }

    private String ident() {
        var tok = t();
        if (tok.kind == Token.IDENT && !tok.keyword) {
            next();
            return tok.text;
        }
        if (tok.kind == Token.IDENT && tok.keyword) throw fail(tok, "error CS1041: Identifier expected; '" + tok.text + "' is a keyword");
        throw fail(tok, "error CS1001: Identifier expected");
    }

    private <T extends Ast.Node> T start(T n, Token tok) {
        n.pos = tok.pos;
        n.line = tok.line;
        n.col = tok.col;
        return n;
    }

    private <T extends Ast.Node> T finish(T n) {
        var pr = prev();
        n.end = pr.end;
        n.endLine = pr.line;
        n.endCol = pr.col + (pr.end - pr.pos);
        if (n.endLine < n.line) {
            n.endLine = n.line;
            n.endCol = n.col + 1;
        }
        return n;
    }

    private <T extends Ast.Node> T at(T n, Ast.Node from) {
        n.pos = from.pos;
        n.line = from.line;
        n.col = from.col;
        return finish(n);
    }

    private void enter() {
        if (++depth > MAX_DEPTH) throw fail(t(), "error CS8078: An expression is too long or complex to compile");
    }

    private void leave() {
        depth--;
    }

    Ast.@Nullable CompilationUnit parseUnit() {
        var unit = start(new Ast.CompilationUnit(), t());
        try {
            usings(unit);
            members(unit, false);
            if (t().kind != Token.EOF) throw fail(t(), "error CS1022: Type or namespace definition, or end-of-file expected");
        } catch (ParseError e) {
            return null;
        }
        return unit;
    }

    private void usings(Ast.CompilationUnit unit) {
        while (is("using") || is("global") && la(1).is("using")) {
            if (is("using") && (la(1).isOp("(") || la(1).is("var") || la(1).is("await"))) return;
            var tok = t();
            var global = accept("global");
            next();
            var isStatic = accept("static");
            String alias = null;
            if (isIdent() && la(1).isOp("=")) {
                alias = ident();
                next();
            }
            var name = qualifiedName();
            expectSemi();
            var imp = finish(start(new Ast.Import(name, isStatic, alias == null && !isStatic, alias), tok));
            imp.global = global;
            unit.imports.add(imp);
        }
    }

    private String qualifiedName() {
        var sb = new StringBuilder();
        if (is("global") && la(1).isOp("::")) {
            next();
            next();
        }
        sb.append(ident());
        while (isOp(".")) {
            next();
            sb.append('.').append(ident());
        }
        if (isOp("<")) skipTypeArgs();
        return sb.toString();
    }

    private void skipTypeArgs() {
        var d = 0;
        do {
            if (isOp("<")) d++;
            if (isOp(">")) d--;
            if (isOp(">>")) d -= 2;
            next();
        } while (d > 0 && t().kind != Token.EOF);
    }

    private void members(Ast.CompilationUnit unit, boolean inBlock) {
        var sawType = false;
        while (t().kind != Token.EOF && !(inBlock && isOp("}"))) {
            if (is("namespace")) {
                var nsTok = next();
                var name = qualifiedName();
                var outer = namespace;
                namespace = outer == null ? name : outer + "." + name;
                if (accept(";")) {
                    if (outer != null || sawType) throw fail(nsTok, "error CS8956: File-scoped namespace must precede all other members in a file.");
                    usings(unit);
                    members(unit, false);
                    namespace = outer;
                    return;
                }
                expect("{");
                usings(unit);
                members(unit, true);
                expect("}");
                namespace = outer;
                sawType = true;
                continue;
            }
            if (isTypeDeclStart()) {
                var tok = t();
                var mods = modifiers();
                var cd = typeDecl(mods, tok);
                cd.namespace = namespace;
                unit.types.add(cd);
                unit.namespaces.add(namespace);
                sawType = true;
                continue;
            }
            if (isOp(";") && sawType) {
                next();
                continue;
            }
            if (sawType || namespace != null) throw fail(t(), "error CS8803: Top-level statements must precede namespace and type declarations.");
            unit.topLevel.add(statement());
        }
    }

    private boolean isTypeDeclStart() {
        var k = 0;
        while (true) {
            var tok = la(k);
            if (tok.isOp("[") && k == 0 || tok.isOp("[") && attributeAhead(k)) {
                k = skipAttributeAt(k);
                continue;
            }
            if (tok.kind == Token.IDENT && MODIFIERS.containsKey(tok.text) && !tok.text.equals("ref")) {
                k++;
                continue;
            }
            if (tok.is("class") || tok.is("struct") || tok.is("interface") || tok.is("enum") || tok.is("delegate") && !la(k + 1).isOp("(") && !la(k + 1).isOp("{")) return true;
            if (tok.is("record") && (la(k + 1).isIdent() || la(k + 1).is("class") || la(k + 1).is("struct"))) return true;
            if (tok.is("ref") && la(k + 1).is("struct")) return true;
            return false;
        }
    }

    private boolean attributeAhead(int k) {
        return k > 0;
    }

    private int skipAttributeAt(int k) {
        var d = 0;
        while (true) {
            var tok = la(k);
            if (tok.kind == Token.EOF) return k;
            if (tok.isOp("[")) d++;
            if (tok.isOp("]") && --d == 0) return k + 1;
            k++;
        }
    }

    private Ast.Modifiers modifiers() {
        var mods = new Ast.Modifiers();
        mods.line = t().line;
        mods.col = t().col;
        while (true) {
            if (isOp("[")) {
                attributes(mods);
                continue;
            }
            var tok = t();
            var flag = tok.kind == Token.IDENT ? MODIFIERS.get(tok.text) : null;
            if (flag == null) break;
            if ((tok.text.equals("partial") || tok.text.equals("file") || tok.text.equals("required") || tok.text.equals("async"))
                && !(la(1).kind == Token.IDENT)) {
                break;
            }
            if (tok.text.equals("ref") && !(la(1).is("struct") || la(1).is("readonly"))) break;
            next();
            mods.flags |= flag;
        }
        return mods;
    }

    private void attributes(Ast.Modifiers mods) {
        expect("[");
        if (isIdent() && la(1).isOp(":")) {
            next();
            next();
        }
        do {
            var tok = t();
            var name = qualifiedName();
            var a = start(new Ast.Annotation(name), tok);
            if (accept("(")) {
                if (!isOp(")")) {
                    do {
                        if (isIdent() && (la(1).isOp("=") || la(1).isOp(":"))) {
                            next();
                            next();
                        }
                        a.args.add(expr());
                    } while (accept(","));
                }
                expect(")");
            }
            mods.annotations.add(finish(a));
        } while (accept(",") && !isOp("]"));
        expect("]");
    }

    private Ast.ClassDecl typeDecl(Ast.Modifiers mods, Token startTok) {
        enter();
        try {
            var kw = t();
            Ast.ClassDecl cd;
            if (accept("class")) {
                cd = classLike(Ast.K_CLASS, mods, startTok);
            } else if (accept("struct")) {
                cd = classLike(Ast.K_STRUCT, mods, startTok);
            } else if (accept("interface")) {
                cd = classLike(Ast.K_INTERFACE, mods, startTok);
            } else if (is("ref") && la(1).is("struct")) {
                next();
                next();
                cd = classLike(Ast.K_STRUCT, mods, startTok);
            } else if (accept("record")) {
                var isStruct = accept("struct");
                if (!isStruct) accept("class");
                cd = classLike(Ast.K_RECORD, mods, startTok);
                cd.isRecordStruct = isStruct;
            } else if (accept("enum")) {
                cd = enumDecl(mods, startTok);
            } else if (accept("delegate")) {
                cd = delegateDecl(mods, startTok);
            } else {
                throw fail(t(), "error CS1519: Invalid token '" + t().text + "' in class, record, struct, or interface member declaration");
            }
            return cd;
        } finally {
            leave();
        }
    }

    private Ast.ClassDecl classLike(int kind, Ast.Modifiers mods, Token startTok) {
        var nameTok = t();
        var cd = start(new Ast.ClassDecl(kind, ident()), startTok);
        cd.prefer(nameTok.line, nameTok.col);
        cd.mods = mods;
        typeParams(cd.typeParams);
        if (isOp("(")) {
            var comps = new ArrayList<Ast.Param>();
            params(comps, ")");
            cd.components = comps;
        }
        if (accept(":")) {
            var first = true;
            do {
                var tn = type();
                if (first && isOp("(")) {
                    var args = new ArrayList<Ast.Arg>();
                    arguments(args);
                    cd.baseArgs = args;
                }
                if (first && kind != Ast.K_INTERFACE) {
                    cd.impls.add(tn);
                } else {
                    cd.impls.add(tn);
                }
                first = false;
            } while (accept(","));
        }
        constraints(cd.typeParams);
        if (kind == Ast.K_RECORD && accept(";")) return finish(cd);
        if (cd.components != null && kind != Ast.K_RECORD && accept(";")) return finish(cd);
        expect("{");
        while (!isOp("}") && t().kind != Token.EOF) member(cd);
        cd.bodyEndLine = t().line;
        expect("}");
        accept(";");
        return finish(cd);
    }

    private void typeParams(List<Ast.TypeParam> out) {
        if (!accept("<")) return;
        do {
            var m = new Ast.Modifiers();
            while (isOp("[")) attributes(m);
            var variance = "";
            if (is("in") || is("out")) variance = next().text;
            var tok = t();
            var tp = start(new Ast.TypeParam(ident()), tok);
            if (!variance.isEmpty()) tp.bounds.add(0, start(varianceMarker(variance), tok));
            out.add(finish(tp));
        } while (accept(","));
        expectCloseAngle();
    }

    private static TypeNode varianceMarker(String v) {
        var n = new Ast.NamedType();
        n.names.add("<" + v + ">");
        n.args.add(List.of());
        return n;
    }

    private void constraints(List<Ast.TypeParam> tps) {
        while (is("where") && la(1).isIdent() && la(2).isOp(":")) {
            next();
            var name = ident();
            expect(":");
            Ast.TypeParam tp = null;
            for (var x : tps) {
                if (x.name.equals(name)) tp = x;
            }
            do {
                if (accept("class")) {
                    accept("?");
                    if (tp != null) tp.classConstraint = true;
                } else if (accept("struct")) {
                    if (tp != null) tp.structConstraint = true;
                } else if (is("new") && la(1).isOp("(")) {
                    next();
                    next();
                    expect(")");
                    if (tp != null) tp.newConstraint = true;
                } else if (is("notnull") || is("unmanaged") || is("default")) {
                    next();
                } else {
                    var b = type();
                    if (tp != null) tp.bounds.add(b);
                }
            } while (accept(","));
        }
    }

    private void expectCloseAngle() {
        if (accept(">")) return;
        throw failAfterPrev("error CS1003: Syntax error, '>' expected");
    }

    private Ast.ClassDecl enumDecl(Ast.Modifiers mods, Token startTok) {
        var nameTok = t();
        var cd = start(new Ast.ClassDecl(Ast.K_ENUM, ident()), startTok);
        cd.prefer(nameTok.line, nameTok.col);
        cd.mods = mods;
        if (accept(":")) cd.impls.add(type());
        expect("{");
        while (!isOp("}")) {
            var m = new Ast.Modifiers();
            while (isOp("[")) attributes(m);
            var tok = t();
            var ec = start(new Ast.EnumConstant(ident()), tok);
            if (accept("=")) ec.value = expr();
            cd.constants.add(finish(ec));
            if (!accept(",")) break;
        }
        cd.bodyEndLine = t().line;
        expect("}");
        accept(";");
        return finish(cd);
    }

    private Ast.ClassDecl delegateDecl(Ast.Modifiers mods, Token startTok) {
        var ret = type();
        var nameTok = t();
        var cd = start(new Ast.ClassDecl(Ast.K_DELEGATE, ident()), startTok);
        cd.prefer(nameTok.line, nameTok.col);
        cd.mods = mods;
        cd.delegateReturn = ret;
        typeParams(cd.typeParams);
        params(cd.delegateParams, ")");
        constraints(cd.typeParams);
        expectSemi();
        return finish(cd);
    }

    private void member(Ast.ClassDecl cd) {
        enter();
        try {
            var startTok = t();
            if (accept(";")) return;
            var mods = modifiers();
            if (isTypeDeclStart() || is("class") || is("struct") || is("interface") || is("enum") || is("record") && (la(1).isIdent() || la(1).is("struct") || la(1).is("class"))
                || is("delegate")) {
                var nested = typeDecl(mods, startTok);
                cd.members.add(nested);
                return;
            }
            if (isOp("~")) {
                next();
                ident();
                params(new ArrayList<>(), ")");
                if (isOp("{")) block();
                else {
                    expect("=>");
                    expr();
                    expectSemi();
                }
                return;
            }
            if (isIdent() && t().text.equals(cd.name) && la(1).isOp("(")) {
                var nameTok = next();
                var md = start(new Ast.MethodDecl(mods.has(Sym.STATIC) ? Ast.M_STATIC_CTOR : Ast.M_CTOR, nameTok.text), startTok);
                md.prefer(nameTok.line, nameTok.col);
                md.mods = mods;
                params(md.params, ")");
                if (accept(":")) {
                    var ctok = t();
                    var isBase = accept("base");
                    if (!isBase && !accept("this")) throw fail(t(), "error CS1018: Keyword 'this' or 'base' expected");
                    var cc = start(new Ast.CtorCall(isBase, null), ctok);
                    cc.prefer(t().line, t().col);
                    arguments(cc.args);
                    md.ctorInit = finish(cc);
                }
                methodBody(md);
                cd.members.add(finish(md));
                return;
            }
            if (is("implicit") || is("explicit")) {
                var kind = next().text;
                expect("operator");
                var ret = type();
                var md = start(new Ast.MethodDecl(Ast.M_CONVERSION, kind), startTok);
                md.prefer(startTok.line, startTok.col);
                md.mods = mods;
                md.ret = ret;
                params(md.params, ")");
                methodBody(md);
                cd.members.add(finish(md));
                return;
            }
            if (accept("event")) {
                var tn = type();
                var fd = start(new Ast.FieldDecl(tn), startTok);
                fd.mods = mods;
                fd.isEvent = true;
                if (isIdent() && la(1).isOp("{")) {
                    var dt = t();
                    fd.decls.add(finish(start(new Ast.Declarator(ident()), dt)));
                    skipBraces();
                    cd.members.add(finish(fd));
                    return;
                }
                declarators(fd.decls);
                expectSemi();
                cd.members.add(finish(fd));
                return;
            }
            var isConst = (mods.flags & Sym.CONST) != 0;
            var tn = type();
            if (accept("operator")) {
                var opTok = next();
                var op = opTok.text;
                if (op.equals(">") && isOp("=") && !t().spaceBefore) {
                    next();
                    op = ">=";
                } else if (op.equals(">") && isOp(">") && !t().spaceBefore) {
                    next();
                    op = ">>";
                    if (isOp(">") && !t().spaceBefore) {
                        next();
                        op = ">>>";
                    }
                }
                if (op.equals("true") || op.equals("false")) op = "op_" + op;
                var md = start(new Ast.MethodDecl(Ast.M_OPERATOR, op), startTok);
                md.prefer(opTok.line, opTok.col);
                md.mods = mods;
                md.ret = tn;
                params(md.params, ")");
                methodBody(md);
                cd.members.add(finish(md));
                return;
            }
            if (is("this") && la(1).isOp("[")) {
                var nameTok = next();
                var pd = start(new Ast.PropertyDecl(tn, "this[]"), startTok);
                pd.prefer(nameTok.line, nameTok.col);
                pd.mods = mods;
                pd.isIndexer = true;
                params(pd.params, "]");
                propertyBody(pd);
                cd.members.add(finish(pd));
                return;
            }
            String explicitIface = null;
            var nameTok = t();
            var name = ident();
            while (isOp(".") || isOp("<") && explicitInterfaceAhead()) {
                if (isOp("<")) skipTypeArgs();
                if (!accept(".")) break;
                explicitIface = explicitIface == null ? name : explicitIface + "." + name;
                nameTok = t();
                if (is("this") && la(1).isOp("[")) {
                    next();
                    var pd = start(new Ast.PropertyDecl(tn, "this[]"), startTok);
                    pd.prefer(nameTok.line, nameTok.col);
                    pd.mods = mods;
                    pd.isIndexer = true;
                    pd.explicitInterface = explicitIface;
                    params(pd.params, "]");
                    propertyBody(pd);
                    cd.members.add(finish(pd));
                    return;
                }
                name = ident();
            }
            if (isOp("(") || isOp("<")) {
                var md = start(new Ast.MethodDecl(Ast.M_METHOD, name), startTok);
                md.prefer(nameTok.line, nameTok.col);
                md.mods = mods;
                md.ret = tn;
                md.explicitInterface = explicitIface;
                typeParams(md.typeParams);
                params(md.params, ")");
                constraints(md.typeParams);
                methodBody(md);
                cd.members.add(finish(md));
                return;
            }
            if (isOp("{") || isOp("=>")) {
                var pd = start(new Ast.PropertyDecl(tn, name), startTok);
                pd.prefer(nameTok.line, nameTok.col);
                pd.mods = mods;
                pd.explicitInterface = explicitIface;
                propertyBody(pd);
                cd.members.add(finish(pd));
                return;
            }
            var fd = start(new Ast.FieldDecl(tn), startTok);
            fd.mods = mods;
            fd.isConst = isConst;
            var first = start(new Ast.Declarator(name), nameTok);
            if (accept("=")) first.init = isOp("{") ? arrayInit() : expr();
            fd.decls.add(finish(first));
            while (accept(",")) {
                var dt = t();
                var d = start(new Ast.Declarator(ident()), dt);
                if (accept("=")) d.init = isOp("{") ? arrayInit() : expr();
                fd.decls.add(finish(d));
            }
            expectSemi();
            cd.members.add(finish(fd));
        } finally {
            leave();
        }
    }

    private boolean explicitInterfaceAhead() {
        var save = p;
        try {
            skipTypeArgs();
            return isOp(".");
        } finally {
            p = save;
        }
    }

    private void skipBraces() {
        var d = 0;
        do {
            if (isOp("{")) d++;
            if (isOp("}")) d--;
            next();
        } while (d > 0 && t().kind != Token.EOF);
    }

    private void declarators(List<Ast.Declarator> out) {
        do {
            var dt = t();
            var d = start(new Ast.Declarator(ident()), dt);
            if (accept("=")) d.init = isOp("{") ? arrayInit() : expr();
            out.add(finish(d));
        } while (accept(","));
    }

    private void methodBody(Ast.MethodDecl md) {
        if (isOp("{")) {
            md.body = block();
        } else if (accept("=>")) {
            md.exprBody = expr();
            expectSemi();
        } else if (stubs && isOp("[")) {
            expectSemi();
        } else {
            expectSemi();
        }
    }

    private void propertyBody(Ast.PropertyDecl pd) {
        if (accept("=>")) {
            pd.exprBody = expr();
            expectSemi();
            return;
        }
        expect("{");
        while (!isOp("}")) {
            var amods = modifiers();
            var tok = t();
            String kind;
            if (is("get") || is("set") || is("init") || is("add") || is("remove")) {
                kind = next().text;
            } else {
                throw fail(tok, "error CS1014: A get or set accessor expected");
            }
            var acc = start(new Ast.Accessor(kind), tok);
            acc.mods = amods;
            if (isOp("{")) {
                acc.body = block();
            } else if (accept("=>")) {
                acc.exprBody = expr();
                expectSemi();
            } else {
                expectSemi();
            }
            finish(acc);
            if (kind.equals("get")) {
                pd.getter = acc;
            } else if (kind.equals("set") || kind.equals("init")) {
                pd.setter = acc;
            }
        }
        expect("}");
        if (accept("=")) {
            pd.init = isOp("{") ? arrayInit() : expr();
            expectSemi();
        }
    }

    private void params(List<Ast.Param> out, String close) {
        expect(close.equals(")") ? "(" : "[");
        if (!isOp(close)) {
            do {
                var m = new Ast.Modifiers();
                while (isOp("[")) attributes(m);
                var tok = t();
                var refKind = 0;
                var isThis = false;
                var varargs = false;
                while (true) {
                    if (accept("ref")) {
                        refKind = 1;
                    } else if (accept("out")) {
                        refKind = 2;
                    } else if (accept("in")) {
                        refKind = 3;
                    } else if (accept("this")) {
                        isThis = true;
                    } else if (accept("params")) {
                        varargs = true;
                    } else if (is("scoped") && la(1).kind == Token.IDENT) {
                        next();
                    } else if (is("readonly") && refKind == 1) {
                        next();
                    } else {
                        break;
                    }
                }
                var tn = type();
                var param = start(new Ast.Param(tn, ident()), tok);
                param.mods = m;
                param.refKind = refKind;
                param.isThis = isThis;
                param.varargs = varargs;
                if (accept("=")) param.defaultValue = expr();
                out.add(finish(param));
            } while (accept(","));
        }
        expect(close);
    }

    TypeNode type() {
        enter();
        try {
            var tok = t();
            TypeNode tn;
            if (isOp("(")) {
                tn = tupleType();
            } else if (t().kind == Token.IDENT && PREDEFINED.contains(t().text)) {
                next();
                tn = finish(start(new Ast.PrimTypeNode(tok.text), tok));
            } else if (is("var") && !stubs) {
                next();
                tn = finish(start(new Ast.NamedType(), tok));
                ((Ast.NamedType) tn).names.add("var");
                ((Ast.NamedType) tn).args.add(List.of());
            } else {
                var nt = start(new Ast.NamedType(), tok);
                if (is("global") && la(1).isOp("::")) {
                    next();
                    next();
                }
                nt.names.add(ident());
                nt.args.add(typeArgsOpt());
                while (isOp(".") && la(1).isIdent()) {
                    next();
                    nt.names.add(ident());
                    nt.args.add(typeArgsOpt());
                }
                tn = finish(nt);
            }
            return typeSuffixes(tn, tok);
        } finally {
            leave();
        }
    }

    private TypeNode typeSuffixes(TypeNode tn, Token tok) {
        while (true) {
            if (isOp("?") && !nullableIsConditional()) {
                next();
                tn = finish(start(new Ast.NullableTypeNode(tn), tok));
                continue;
            }
            if (isOp("[") && (la(1).isOp("]") || la(1).isOp(","))) {
                next();
                var rank = 1;
                while (accept(",")) rank++;
                expect("]");
                tn = finish(start(new Ast.ArrayTypeNode(tn, rank), tok));
                continue;
            }
            if (isOp("*")) {
                next();
                continue;
            }
            return tn;
        }
    }

    private boolean nullableIsConditional() {
        var n = la(1);
        if (n.isOp("[") || n.isOp(")") || n.isOp(",") || n.isOp(">") || n.isOp(";") || n.isOp("]") || n.isOp("=") || n.isOp("}") || n.isOp("?")) return false;
        if (n.kind == Token.IDENT && !n.keyword) {
            var k = 2;
            var d = 0;
            while (true) {
                var tok = la(k);
                if (tok.kind == Token.EOF) return false;
                if (d == 0 && (tok.isOp("{") || tok.isOp("=>") || tok.is("where") && !tok.keyword)) return false;
                if (tok.isOp("(") || tok.isOp("[") || tok.isOp("{")) d++;
                if (tok.isOp(")") || tok.isOp("]") || tok.isOp("}")) {
                    if (d == 0) return false;
                    d--;
                }
                if (d == 0 && (tok.isOp(";") || tok.isOp(",") || tok.isOp("="))) return false;
                if (d == 0 && tok.isOp(":")) return true;
                k++;
                if (k > 200) return false;
            }
        }
        return true;
    }

    private List<TypeNode> typeArgsOpt() {
        if (!isOp("<")) return List.of();
        var save = p;
        var list = tryTypeArgs();
        if (list == null) {
            p = save;
            return List.of();
        }
        return list;
    }

    private @Nullable List<TypeNode> tryTypeArgs() {
        if (!isOp("<")) return null;
        var saveDepth = depth;
        var errors = diags.mark();
        var save = p;
        try {
            next();
            var list = new ArrayList<TypeNode>();
            if (isOp(">")) {
                next();
                return list;
            }
            if (isOp(",")) {
                skipAll(",");
                if (!accept(">")) return null;
                return list;
            }
            do {
                if (!startsType()) return null;
                list.add(type());
            } while (accept(","));
            if (isOp(">>")) {
                return null;
            }
            if (!accept(">")) return null;
            return list;
        } catch (ParseError e) {
            return null;
        } finally {
            depth = saveDepth;
            if (diags.mark() != errors) {
                diags.reset(errors);
                p = save;
            }
        }
    }

    private boolean startsType() {
        var tok = t();
        if (tok.isOp("(")) return true;
        if (tok.kind != Token.IDENT) return false;
        return !tok.keyword || PREDEFINED.contains(tok.text);
    }

    private boolean declarationAhead() {
        var save = p;
        var saveDepth = depth;
        var errors = diags.mark();
        try {
            if (!startsType() || is("await") && !t().keyword) return false;
            type();
            if (diags.mark() != errors) return false;
            return isIdent() && (la(1).isOp("=") || la(1).isOp(";") || la(1).isOp(",") || la(1).is("in") || la(1).isOp(")"));
        } catch (ParseError e) {
            return false;
        } finally {
            p = save;
            depth = saveDepth;
            diags.reset(errors);
        }
    }

    Ast.Block block() {
        var tok = t();
        expect("{");
        var b = start(new Ast.Block(), tok);
        while (!isOp("}")) {
            if (t().kind == Token.EOF) throw failAfterPrev("error CS1513: } expected");
            b.stmts.add(statement());
        }
        next();
        return finish(b);
    }

    Stmt statement() {
        enter();
        try {
            return statement0();
        } finally {
            leave();
        }
    }

    private Stmt statement0() {
        var tok = t();
        if (isOp("{")) return block();
        if (isOp(";")) {
            next();
            return finish(start(new Ast.Empty(), tok));
        }
        if (tok.kind == Token.IDENT) {
            switch (tok.text) {
                case "if" -> {
                    if (tok.keyword) return ifStmt();
                }
                case "while" -> {
                    next();
                    expect("(");
                    var cond = expr();
                    expect(")");
                    var body = embedded();
                    return finish(start(new Ast.While(cond, body), tok));
                }
                case "do" -> {
                    next();
                    var body = embedded();
                    expect("while");
                    expect("(");
                    var cond = expr();
                    expect(")");
                    expectSemi();
                    return finish(start(new Ast.DoWhile(body, cond), tok));
                }
                case "for" -> {
                    return forStmt();
                }
                case "foreach" -> {
                    return foreachStmt(false);
                }
                case "return" -> {
                    next();
                    var value = isOp(";") ? null : expr();
                    expectSemi();
                    return finish(start(new Ast.Return(value), tok));
                }
                case "break" -> {
                    next();
                    expectSemi();
                    return finish(start(new Ast.Break(null), tok));
                }
                case "continue" -> {
                    next();
                    expectSemi();
                    return finish(start(new Ast.Continue(null), tok));
                }
                case "throw" -> {
                    next();
                    var value = isOp(";") ? null : expr();
                    expectSemi();
                    return finish(start(new Ast.Throw(value), tok));
                }
                case "try" -> {
                    return tryStmt();
                }
                case "switch" -> {
                    return switchStmt();
                }
                case "using" -> {
                    if (la(1).isOp("(")) return usingStmt();
                    if (la(1).is("var") || la(1).kind == Token.IDENT) {
                        next();
                        var lv = localVar(modifiersNone(), true);
                        lv.isUsing = true;
                        return lv;
                    }
                }
                case "lock" -> {
                    next();
                    expect("(");
                    var lock = expr();
                    expect(")");
                    var body = embedded();
                    var blk = body instanceof Ast.Block b ? b : wrap(body);
                    return finish(start(new Ast.Sync(lock, blk), tok));
                }
                case "checked", "unchecked" -> {
                    if (la(1).isOp("{")) {
                        next();
                        var body = block();
                        return finish(start(new Ast.CheckedStmt(tok.text.equals("checked"), body), tok));
                    }
                }
                case "yield" -> {
                    if (la(1).is("return")) {
                        next();
                        next();
                        var value = expr();
                        expectSemi();
                        return finish(start(new Ast.YieldReturn(value), tok));
                    }
                    if (la(1).is("break")) {
                        next();
                        next();
                        expectSemi();
                        return finish(start(new Ast.YieldReturn(null), tok));
                    }
                }
                case "goto" -> {
                    next();
                    if (accept("case")) {
                        var v = expr();
                        expectSemi();
                        return finish(start(new Ast.Goto(null, v, false), tok));
                    }
                    if (accept("default")) {
                        expectSemi();
                        return finish(start(new Ast.Goto(null, null, true), tok));
                    }
                    var label = ident();
                    expectSemi();
                    return finish(start(new Ast.Goto(label, null, false), tok));
                }
                case "const" -> {
                    next();
                    var lv = localVar(modifiersNone(), true);
                    lv.isConst = true;
                    return lv;
                }
                case "await" -> {
                    if (la(1).is("foreach")) {
                        next();
                        return foreachStmt(true);
                    }
                    if (la(1).is("using")) {
                        next();
                        next();
                        if (isOp("(")) {
                            p--;
                            return usingStmt();
                        }
                        var lv = localVar(modifiersNone(), true);
                        lv.isUsing = true;
                        return lv;
                    }
                }
                default -> {
                }
            }
            if (isIdent() && la(1).isOp(":") && !la(1).isOp("::")) {
                var label = ident();
                next();
                var body = isOp("}") ? finish(start(new Ast.Empty(), t())) : statement();
                return finish(start(new Ast.Labeled(label, body), tok));
            }
        }
        var save = p;
        var lmods = modifiers();
        if (localFunctionAhead()) return localFunction(lmods, tok);
        if (lmods.flags != 0) {
            p = save;
        }
        if (is("var") && la(1).isOp("(")) {
            next();
            var pat = deconstructionPattern(true);
            expect("=");
            var init = expr();
            expectSemi();
            return finish(start(new Ast.Deconstruct(pat, init), tok));
        }
        if (isOp("(") && typedDeconstructionAhead()) {
            var pat = deconstructionPattern(false);
            expect("=");
            var init = expr();
            expectSemi();
            return finish(start(new Ast.Deconstruct(pat, init), tok));
        }
        if (declarationAhead()) return localVar(modifiersNone(), true);
        var e = expr();
        if (!isStatementExpression(e)) {
            diags.error(e.line, e.col, Math.max(e.col + 1, e.endLine == e.line ? e.endCol : e.col + 1),
                "error CS0201: Only assignment, call, increment, decrement, await, and new object expressions can be used as a statement");
        }
        expectSemi();
        return finish(start(new Ast.ExprStmt(e), tok));
    }

    private static boolean isStatementExpression(Expr e) {
        return e instanceof Ast.Assign || e instanceof Ast.Call || e instanceof Ast.Invoke || e instanceof Ast.IncDec || e instanceof Ast.New
            || e instanceof Ast.Await || e instanceof Ast.ThrowExpr;
    }

    private static Ast.Modifiers modifiersNone() {
        return new Ast.Modifiers();
    }

    private Ast.Block wrap(Stmt s) {
        var b = new Ast.Block();
        b.line = s.line;
        b.col = s.col;
        b.endLine = s.endLine;
        b.endCol = s.endCol;
        b.stmts.add(s);
        return b;
    }

    private Stmt embedded() {
        var tok = t();
        if (declarationAhead() && !isOp("(")) {
            var s = localVar(modifiersNone(), true);
            diags.error(tok.line, tok.col, tok.col + 1, "error CS1023: Embedded statement cannot be a declaration or labeled statement");
            return s;
        }
        return statement();
    }

    private Ast.LocalVar localVar(Ast.Modifiers mods, boolean semi) {
        var tok = t();
        var tn = type();
        var lv = start(new Ast.LocalVar(tn), tok);
        lv.mods = mods;
        do {
            var dt = t();
            var d = start(new Ast.Declarator(ident()), dt);
            if (accept("=")) {
                if (isOp("{")) {
                    d.init = arrayInit();
                } else {
                    d.init = expr();
                }
            }
            lv.decls.add(finish(d));
        } while (accept(","));
        if (semi) expectSemi();
        return finish(lv);
    }

    private boolean localFunctionAhead() {
        var save = p;
        var saveDepth = depth;
        var errors = diags.mark();
        try {
            if (!startsType()) return false;
            type();
            if (diags.mark() != errors) return false;
            if (!isIdent()) return false;
            next();
            if (isOp("<")) {
                var ta = tryTypeArgs();
                if (ta == null) return false;
            }
            return isOp("(") && closesThenBody();
        } catch (ParseError e) {
            return false;
        } finally {
            p = save;
            depth = saveDepth;
            diags.reset(errors);
        }
    }

    private boolean closesThenBody() {
        var d = 0;
        while (t().kind != Token.EOF) {
            if (isOp("(")) d++;
            if (isOp(")") && --d == 0) {
                next();
                return isOp("{") || isOp("=>") || is("where");
            }
            next();
        }
        return false;
    }

    private Stmt localFunction(Ast.Modifiers mods, Token tok) {
        var ret = type();
        var nameTok = t();
        var md = start(new Ast.MethodDecl(Ast.M_LOCAL, ident()), tok);
        md.prefer(nameTok.line, nameTok.col);
        md.mods = mods;
        md.ret = ret;
        typeParams(md.typeParams);
        params(md.params, ")");
        constraints(md.typeParams);
        methodBody(md);
        finish(md);
        return finish(start(new Ast.LocalFunc(md), tok));
    }

    private boolean typedDeconstructionAhead() {
        var save = p;
        try {
            next();
            var d = 1;
            while (t().kind != Token.EOF && d > 0) {
                if (isOp("(")) d++;
                if (isOp(")")) d--;
                next();
            }
            if (!isOp("=") || la(1).isOp("=")) return false;
            p = save + 1;
            var errors = diags.mark();
            try {
                return typedDeconstructionList(errors);
            } finally {
                diags.reset(errors);
            }
        } finally {
            p = save;
        }
    }

    private boolean typedDeconstructionList(int errors) {
        {
            try {
                do {
                    if (is("var") && la(1).isIdent()) {
                        next();
                        next();
                        continue;
                    }
                    if (!startsType()) return false;
                    type();
                    if (!isIdent()) return false;
                    next();
                } while (accept(","));
                return diags.mark() == errors && isOp(")");
            } catch (ParseError e) {
                return false;
            }
        }
    }

    private Ast.Pattern deconstructionPattern(boolean implicitVar) {
        var tok = t();
        expect("(");
        var rp = start(new Ast.RecordPat(null), tok);
        do {
            var et = t();
            if (isOp("(")) {
                rp.subs.add(deconstructionPattern(implicitVar));
            } else if (implicitVar || is("var") && la(1).isIdent()) {
                if (!implicitVar) next();
                if (is("_") && !la(1).isIdent()) {
                    next();
                    rp.subs.add(finish(start(new Ast.DiscardPat(), et)));
                } else {
                    rp.subs.add(finish(start(new Ast.VarPat(ident()), et)));
                }
            } else {
                var tn = type();
                var name = ident();
                rp.subs.add(finish(start(new Ast.TypePat(tn, name), et)));
            }
            rp.subNames.add(null);
        } while (accept(","));
        expect(")");
        return finish(rp);
    }

    private Stmt ifStmt() {
        var tok = next();
        expect("(");
        var cond = expr();
        expect(")");
        var then = embedded();
        Stmt els = null;
        if (accept("else")) els = embedded();
        return finish(start(new Ast.If(cond, then, els), tok));
    }

    private Stmt forStmt() {
        var tok = next();
        expect("(");
        var f = start(new Ast.For(), tok);
        if (!isOp(";")) {
            if (declarationAhead()) {
                f.init.add(localVar(modifiersNone(), false));
            } else {
                do {
                    var et = t();
                    var e = expr();
                    f.init.add(finish(start(new Ast.ExprStmt(e), et)));
                } while (accept(","));
            }
        }
        expectSemi();
        if (!isOp(";")) f.cond = expr();
        expectSemi();
        if (!isOp(")")) {
            do {
                f.update.add(expr());
            } while (accept(","));
        }
        expect(")");
        f.body = embedded();
        return finish(f);
    }

    private Stmt foreachStmt(boolean isAwait) {
        var tok = next();
        expect("(");
        TypeNode tn = null;
        String name = "_";
        Ast.Pattern decon = null;
        if (is("var") && la(1).isOp("(")) {
            next();
            decon = deconstructionPattern(true);
        } else if (isOp("(")) {
            decon = deconstructionPattern(false);
        } else {
            tn = type();
            name = ident();
        }
        if (!accept("in")) throw failAfterPrev("error CS1515: 'in' expected");
        var iterable = expr();
        expect(")");
        var fe = start(new Ast.ForEach(tn, name, decon, iterable), tok);
        fe.body = embedded();
        return finish(fe);
    }

    private Stmt tryStmt() {
        var tok = next();
        var tr = start(new Ast.Try(), tok);
        tr.body = block();
        while (is("catch")) {
            var ctok = next();
            var c = start(new Ast.Catch(), ctok);
            if (accept("(")) {
                c.types.add(type());
                if (isIdent()) c.name = ident();
                expect(")");
            }
            if (is("when")) {
                next();
                expect("(");
                c.when = expr();
                expect(")");
            }
            c.body = block();
            tr.catches.add(finish(c));
        }
        if (accept("finally")) tr.fin = block();
        if (tr.catches.isEmpty() && tr.fin == null) throw failAfterPrev("error CS1524: Expected catch or finally");
        return finish(tr);
    }

    private Stmt usingStmt() {
        var tok = next();
        expect("(");
        Ast.LocalVar decl = null;
        Expr e = null;
        if (declarationAhead()) {
            decl = localVar(modifiersNone(), false);
        } else {
            e = expr();
        }
        expect(")");
        var body = embedded();
        return finish(start(new Ast.Using(decl, e, body), tok));
    }

    private Stmt switchStmt() {
        var tok = next();
        expect("(");
        var sel = expr();
        expect(")");
        var sw = start(new Ast.Switch(sel), tok);
        expect("{");
        while (!isOp("}")) {
            var ctok = t();
            var c = start(new Ast.Case(), ctok);
            var labels = 0;
            while (is("case") || is("default") && la(1).isOp(":")) {
                if (accept("default")) {
                    c.isDefault = true;
                } else {
                    var caseTok = next();
                    var pat = pattern();
                    pat.prefer(caseTok.line, caseTok.col);
                    c.labels.add(pat);
                    if (is("when")) {
                        next();
                        c.guard = expr();
                    }
                }
                expect(":");
                labels++;
            }
            if (labels == 0) throw fail(t(), "error CS1525: Invalid expression term '" + t().text + "'");
            while (!is("case") && !(is("default") && la(1).isOp(":")) && !isOp("}")) {
                if (t().kind == Token.EOF) throw failAfterPrev("error CS1513: } expected");
                c.body.add(statement());
            }
            sw.cases.add(finish(c));
        }
        next();
        return finish(sw);
    }

    Expr expr() {
        enter();
        try {
            return assignment();
        } finally {
            leave();
        }
    }

    private Expr assignment() {
        if (lambdaAhead()) return lambda();
        if (queryAhead()) return query();
        var tok = t();
        var lhs = conditional();
        var op = assignOp();
        if (op != null) {
            var optok = next();
            Expr rhs = isOp("{") && op.equals("=") ? arrayInit() : expr();
            var a = finish(start(new Ast.Assign(op, lhs, rhs), tok));
            a.prefer(optok.line, optok.col);
            return a;
        }
        return lhs;
    }

    private @Nullable String assignOp() {
        var tok = t();
        if (tok.kind != Token.OP) return null;
        if (tok.text.equals(">") && la(1).isOp(">") && !la(1).spaceBefore) {
            if (la(2).isOp("=") && !la(2).spaceBefore) {
                next();
                next();
                return ">>=";
            }
            if (la(2).isOp(">") && !la(2).spaceBefore && la(3).isOp("=") && !la(3).spaceBefore) {
                next();
                next();
                next();
                return ">>>=";
            }
        }
        return ASSIGN_OPS.contains(tok.text) ? tok.text : null;
    }

    private Expr conditional() {
        var tok = t();
        var cond = nullCoalescing();
        if (isOp("?")) {
            var qtok = next();
            var a = isOp("throw") || is("throw") ? throwExpr() : expr();
            expect(":");
            var b = is("throw") ? throwExpr() : expr();
            var c = finish(start(new Ast.Cond(cond, a, b), tok));
            c.prefer(qtok.line, qtok.col);
            return c;
        }
        return cond;
    }

    private Expr throwExpr() {
        var tok = next();
        var e = expr();
        return finish(start(new Ast.ThrowExpr(e), tok));
    }

    private Expr nullCoalescing() {
        var tok = t();
        var left = binary(1);
        if (isOp("??")) {
            var optok = next();
            var right = is("throw") ? throwExpr() : nullCoalescing();
            var b = finish(start(new Ast.Binary("??", left, right), tok));
            b.prefer(optok.line, optok.col);
            return b;
        }
        return left;
    }

    private static int prec(String op) {
        return switch (op) {
            case "||" -> 1;
            case "&&" -> 2;
            case "|" -> 3;
            case "^" -> 4;
            case "&" -> 5;
            case "==", "!=" -> 6;
            case "<", ">", "<=", ">=", "is", "as" -> 7;
            case "<<", ">>", ">>>" -> 8;
            case "+", "-" -> 9;
            case "*", "/", "%" -> 10;
            default -> -1;
        };
    }

    private @Nullable String binaryOp() {
        var tok = t();
        if (tok.kind == Token.IDENT && tok.keyword && (tok.text.equals("is") || tok.text.equals("as"))) return tok.text;
        if (tok.kind != Token.OP) return null;
        if (tok.text.equals(">") && la(1).isOp(">") && !la(1).spaceBefore) {
            if (la(2).isOp(">") && !la(2).spaceBefore && !la(3).isOp("=") && !la(3).isOp(">=")) return ">>>";
            if (la(2).isOp("=") || la(2).isOp(">=")) return null;
            return ">>";
        }
        if (tok.text.equals(">") && la(1).isOp(">=") && !la(1).spaceBefore) return null;
        if (tok.text.equals(">") && la(1).isOp("=") && !la(1).spaceBefore) return ">=";
        return prec(tok.text) > 0 ? tok.text : null;
    }

    private void consumeOp(String op) {
        if (op.equals(">=") && isOp(">")) {
            next();
            next();
            return;
        }
        if (op.equals(">>")) {
            next();
            next();
            return;
        }
        if (op.equals(">>>")) {
            next();
            next();
            next();
            return;
        }
        next();
    }

    private Expr binary(int minPrec) {
        var tok = t();
        var left = range();
        while (true) {
            var op = binaryOp();
            if (op == null) break;
            var pr = prec(op);
            if (pr < minPrec) break;
            var optok = t();
            if (op.equals("is")) {
                next();
                var pat = pattern();
                left = finish(start(new Ast.IsPattern(left, pat), tok));
                left.prefer(optok.line, optok.col);
                continue;
            }
            if (op.equals("as")) {
                next();
                var tn = type();
                left = finish(start(new Ast.As(left, tn), tok));
                left.prefer(optok.line, optok.col);
                continue;
            }
            consumeOp(op);
            var right = binary(pr + 1);
            left = finish(start(new Ast.Binary(op, left, right), tok));
            left.prefer(optok.line, optok.col);
        }
        return left;
    }

    private Expr range() {
        var tok = t();
        if (isOp("..")) {
            next();
            Expr to = startsExpression() ? switchOrWith() : null;
            return finish(start(new Ast.Range(null, to), tok));
        }
        var from = switchOrWith();
        if (isOp("..")) {
            next();
            Expr to = startsExpression() ? switchOrWith() : null;
            return finish(start(new Ast.Range(from, to), tok));
        }
        return from;
    }

    private boolean startsExpression() {
        var tok = t();
        if (tok.kind == Token.EOF) return false;
        if (tok.kind == Token.OP) {
            return switch (tok.text) {
                case "(", "-", "+", "!", "~", "^", "++", "--", "[" -> true;
                default -> false;
            };
        }
        return true;
    }

    private Expr switchOrWith() {
        var tok = t();
        var e = unary();
        while (true) {
            if (is("switch") && la(1).isOp("{")) {
                next();
                e = switchExpr(e, tok);
                continue;
            }
            if (is("with") && la(1).isOp("{")) {
                next();
                var init = objInit(false);
                e = finish(start(new Ast.With(e, init), tok));
                continue;
            }
            return e;
        }
    }

    private Expr switchExpr(Expr sel, Token tok) {
        var se = start(new Ast.SwitchExpr(sel), tok);
        expect("{");
        while (!isOp("}")) {
            var ctok = t();
            var c = start(new Ast.Case(), ctok);
            c.isArrow = true;
            var pat = pattern();
            c.labels.add(pat);
            if (is("when")) {
                next();
                c.guard = expr();
            }
            expect("=>");
            c.arrow = is("throw") ? throwExpr() : expr();
            se.cases.add(finish(c));
            if (!accept(",")) break;
        }
        expect("}");
        return finish(se);
    }

    private Expr unary() {
        enter();
        try {
            var tok = t();
            if (tok.kind == Token.OP) {
                switch (tok.text) {
                    case "+", "-", "!", "~", "^" -> {
                        next();
                        var operand = unary();
                        if (tok.text.equals("^")) return finish(start(new Ast.Unary("^", operand), tok));
                        if (tok.text.equals("-") && operand instanceof Ast.Literal lit && !operand.parens && lit.value instanceof Long v) {
                            var unsignedSuffix = prev().text.toLowerCase(java.util.Locale.ROOT).contains("u");
                            var kind = lit.kind;
                            if (kind == Token.UINT && v == 2147483648L && !unsignedSuffix) kind = Token.INT;
                            if (kind == Token.ULONG && v == Long.MIN_VALUE && !unsignedSuffix) kind = Token.LONG;
                            if (kind == Token.INT || kind == Token.LONG) return finish(start(new Ast.Literal(kind, -v), tok));
                        }
                        return finish(start(new Ast.Unary(tok.text, operand), tok));
                    }
                    case "++", "--" -> {
                        next();
                        var operand = unary();
                        return finish(start(new Ast.IncDec(true, tok.text.equals("++"), operand), tok));
                    }
                    case "(" -> {
                        var cast = tryCast();
                        if (cast != null) return cast;
                    }
                    case "&", "*" -> {
                        throw fail(tok, "error CS0214: Pointers and fixed size buffers may only be used in an unsafe context");
                    }
                    default -> {
                    }
                }
            }
            if (tok.is("await") && !tok.keyword && startsAwaitOperand()) {
                next();
                var operand = unary();
                return finish(start(new Ast.Await(operand), tok));
            }
            return postfix(primary(), tok);
        } finally {
            leave();
        }
    }

    private boolean startsAwaitOperand() {
        var n = la(1);
        return n.kind == Token.IDENT || n.isOp("(") || n.kind == Token.STRING;
    }

    private @Nullable Expr tryCast() {
        var save = p;
        var saveDepth = depth;
        var errors = diags.mark();
        var tok = t();
        var done = false;
        try {
            next();
            if (!startsType()) return null;
            var tn = type();
            if (diags.mark() != errors || !isOp(")")) return null;
            next();
            var n = t();
            var predefined = tn instanceof Ast.PrimTypeNode || tn instanceof Ast.NullableTypeNode nt && nt.inner instanceof Ast.PrimTypeNode
                || tn instanceof Ast.ArrayTypeNode;
            var castable = predefined && (n.kind != Token.OP || n.isOp("(") || n.isOp("-") || n.isOp("+") || n.isOp("!") || n.isOp("~") || n.isOp("++") || n.isOp("--"))
                || n.kind == Token.IDENT && !(n.keyword && (n.text.equals("as") || n.text.equals("is"))) || n.kind == Token.INT || n.kind == Token.LONG
                || n.kind == Token.DOUBLE || n.kind == Token.FLOAT || n.kind == Token.STRING || n.kind == Token.CHAR || n.kind == Token.INTERP
                || n.kind == Token.DECIMAL || n.kind == Token.UINT || n.kind == Token.ULONG || n.isOp("(") || n.isOp("!") || n.isOp("~");
            if (n.kind == Token.IDENT && (n.text.equals("switch") || n.text.equals("with")) && !predefined) castable = false;
            if (!castable) {
                p = save;
                depth = saveDepth;
                return null;
            }
            done = true;
            var operand = unary();
            return finish(start(new Ast.Cast(tn, operand), tok));
        } catch (ParseError e) {
            if (done) throw e;
            return null;
        } finally {
            if (!done) {
                p = save;
                depth = saveDepth;
                diags.reset(errors);
            }
        }
    }

    private Expr postfix(Expr e, Token startTok) {
        while (true) {
            var tok = t();
            if (tok.isOp(".") || tok.isOp("?.")) {
                var nullCond = tok.isOp("?.");
                next();
                var nameTok = t();
                var name = ident();
                var typeArgs = genericArgsAhead();
                if (isOp("(")) {
                    var call = start(new Ast.Call(e, name, nullCond), startTok);
                    call.typeArgs.addAll(typeArgs);
                    call.nameLine = nameTok.line;
                    call.nameCol = nameTok.col;
                    call.prefer(nameTok.line, nameTok.col);
                    arguments(call.args);
                    e = finish(call);
                } else {
                    var sel = start(new Ast.Select(e, name, nullCond), startTok);
                    sel.typeArgs.addAll(typeArgs);
                    sel.prefer(nameTok.line, nameTok.col);
                    e = finish(sel);
                }
                continue;
            }
            if (tok.isOp("[") || tok.isOp("?[")) {
                var nullCond = tok.isOp("?[");
                next();
                var ix = start(new Ast.Index(e, nullCond), startTok);
                do {
                    ix.args.add(expr());
                } while (accept(","));
                expect("]");
                e = finish(ix);
                continue;
            }
            if (tok.isOp("(")) {
                var inv = start(new Ast.Invoke(e), startTok);
                arguments(inv.args);
                e = finish(inv);
                continue;
            }
            if (tok.isOp("++") || tok.isOp("--")) {
                next();
                e = finish(start(new Ast.IncDec(false, tok.text.equals("++"), e), startTok));
                continue;
            }
            if (tok.isOp("!") && !la(1).isOp("=") && !startsOperandAfterBang()) {
                next();
                continue;
            }
            if (tok.isOp("->")) throw fail(tok, "error CS0214: Pointers and fixed size buffers may only be used in an unsafe context");
            return e;
        }
    }

    private boolean startsOperandAfterBang() {
        return la(1).kind == Token.INT;
    }

    private List<TypeNode> genericArgsAhead() {
        if (!isOp("<")) return List.of();
        var save = p;
        var list = tryTypeArgs();
        if (list == null || !(AFTER_TYPE_ARGS.contains(t().text) && (t().kind == Token.OP || t().text.equals("is") || t().text.equals("as")))) {
            p = save;
            return List.of();
        }
        return list;
    }

    void arguments(List<Ast.Arg> out) {
        expect("(");
        if (!isOp(")")) {
            do {
                var tok = t();
                String name = null;
                if ((isIdent() || t().kind == Token.IDENT) && la(1).isOp(":") && !la(1).isOp("::")) {
                    name = next().text;
                    next();
                }
                var refKind = 0;
                if (accept("ref")) {
                    refKind = 1;
                } else if (accept("out")) {
                    refKind = 2;
                } else if (accept("in")) {
                    refKind = 3;
                }
                Expr e;
                if (refKind == 2 && (is("var") || startsType() && outDeclarationAhead())) {
                    var dtok = t();
                    TypeNode tn = type();
                    if (is("_") && !la(1).isIdent()) {
                        next();
                        e = finish(start(new Ast.DeclExpr(tn, "_"), dtok));
                    } else {
                        e = finish(start(new Ast.DeclExpr(tn, ident()), dtok));
                    }
                } else {
                    e = expr();
                }
                out.add(finish(start(new Ast.Arg(name, refKind, e), tok)));
            } while (accept(","));
        }
        expect(")");
    }

    private boolean tupleArrayAhead() {
        var d = 0;
        for (var j = 0; j < 400; j++) {
            var x = la(j);
            if (x.kind == Token.EOF) return false;
            if (x.isOp("(")) d++;
            if (x.isOp(")") && --d == 0) return la(j + 1).isOp("[");
        }
        return false;
    }

    private boolean outDeclarationAhead() {
        var save = p;
        var saveDepth = depth;
        var errors = diags.mark();
        try {
            type();
            return diags.mark() == errors && t().kind == Token.IDENT && !t().keyword && (la(1).isOp(")") || la(1).isOp(","));
        } catch (ParseError e) {
            return false;
        } finally {
            p = save;
            depth = saveDepth;
            diags.reset(errors);
        }
    }

    private Expr primary() {
        var tok = t();
        switch (tok.kind) {
            case Token.INT, Token.LONG, Token.UINT, Token.ULONG, Token.FLOAT, Token.DOUBLE, Token.DECIMAL, Token.CHAR, Token.STRING -> {
                next();
                return finish(start(new Ast.Literal(tok.kind, tok.value), tok));
            }
            case Token.INTERP -> {
                next();
                return interpolation(tok);
            }
            case Token.EOF -> throw fail(tok, "error CS1733: Expected expression");
            default -> {
            }
        }
        if (tok.kind == Token.OP) {
            switch (tok.text) {
                case "(" -> {
                    return parenOrTuple();
                }
                case "[" -> {
                    return collectionExpr();
                }
                default -> throw fail(tok, "error CS1525: Invalid expression term '" + tok.text + "'");
            }
        }
        switch (tok.text) {
            case "true", "false" -> {
                if (tok.keyword) {
                    next();
                    return finish(start(new Ast.Literal(Ast.Literal.BOOL, tok.text.equals("true")), tok));
                }
            }
            case "null" -> {
                if (tok.keyword) {
                    next();
                    return finish(start(new Ast.Literal(Ast.Literal.NULL, null), tok));
                }
            }
            case "this" -> {
                if (tok.keyword) {
                    next();
                    return finish(start(new Ast.This(null), tok));
                }
            }
            case "base" -> {
                if (tok.keyword) {
                    next();
                    return finish(start(new Ast.Super(null), tok));
                }
            }
            case "new" -> {
                if (tok.keyword) return newExpr();
            }
            case "typeof" -> {
                if (tok.keyword) {
                    next();
                    expect("(");
                    var tn = type();
                    expect(")");
                    return finish(start(new Ast.ClassLit(tn), tok));
                }
            }
            case "sizeof" -> {
                if (tok.keyword) {
                    next();
                    expect("(");
                    var tn = type();
                    expect(")");
                    return finish(start(new Ast.SizeOf(tn), tok));
                }
            }
            case "default" -> {
                if (tok.keyword) {
                    next();
                    if (accept("(")) {
                        var tn = type();
                        expect(")");
                        return finish(start(new Ast.Default(tn), tok));
                    }
                    return finish(start(new Ast.Default(null), tok));
                }
            }
            case "checked", "unchecked" -> {
                if (tok.keyword && la(1).isOp("(")) {
                    next();
                    next();
                    var e = expr();
                    expect(")");
                    return finish(start(new Ast.CheckedExpr(tok.text.equals("checked"), e), tok));
                }
            }
            case "delegate" -> {
                if (tok.keyword) return anonymousMethod();
            }
            case "throw" -> {
                if (tok.keyword) return throwExpr();
            }
            case "stackalloc" -> throw fail(tok, "error CS0214: Pointers and fixed size buffers may only be used in an unsafe context");
            default -> {
            }
        }
        if (tok.kind == Token.IDENT && tok.keyword && PREDEFINED.contains(tok.text)) {
            next();
            var nt = finish(start(new Ast.Name(tok.text), tok));
            return nt;
        }
        if (tok.kind == Token.IDENT && tok.keyword) throw fail(tok, "error CS1525: Invalid expression term '" + tok.text + "'");
        if (tok.text.equals("nameof") && la(1).isOp("(")) {
            next();
            next();
            var inner = expr();
            expect(")");
            var name = inner instanceof Ast.Name n ? n.name : inner instanceof Ast.Select s ? s.name : inner instanceof Ast.Call c ? c.name : "";
            var lit = finish(start(new Ast.Literal(Token.STRING, name), tok));
            return lit;
        }
        var name = ident();
        var typeArgs = genericArgsAhead();
        if (isOp("(")) {
            var call = start(new Ast.Call(null, name, false), tok);
            call.typeArgs.addAll(typeArgs);
            call.nameLine = tok.line;
            call.nameCol = tok.col;
            arguments(call.args);
            return finish(call);
        }
        if (!typeArgs.isEmpty()) {
            var sel = start(new Ast.Select(finish(start(new Ast.Name(name), tok)), "<>", false), tok);
            sel.typeArgs.addAll(typeArgs);
            return finish(sel);
        }
        return finish(start(new Ast.Name(name), tok));
    }

    private Expr interpolation(Token tok) {
        var in = start(new Ast.Interp(), tok);
        var parts = tok.parts == null ? List.<Token.InterpPart>of() : tok.parts;
        for (var part : parts) {
            if (!part.hole()) {
                if (!part.text().isEmpty()) in.parts.add(part.text());
                continue;
            }
            var e = subExpression(part.text(), part.pos());
            Expr alignment = null;
            if (part.alignment() != null) alignment = subExpression(part.alignment(), part.pos());
            var hole = new Ast.InterpHole(e, alignment, part.format());
            hole.line = e.line;
            hole.col = e.col;
            in.parts.add(hole);
        }
        return finish(in);
    }

    private Expr subExpression(String text, int offset) {
        var sub = new Lexer(text, true, diags);
        var raw = sub.tokenize();
        var list = new ArrayList<Token>(raw.size());
        var line0 = lexer.lineOf(offset);
        var col0 = lexer.colOf(offset);
        for (var tk : raw) {
            var line = line0 + tk.line - 1;
            var col = tk.line == 1 ? col0 + tk.col - 1 : tk.col;
            list.add(new Token(tk.kind, tk.text, tk.value, offset + tk.pos, offset + tk.end, line, col, tk.keyword, tk.spaceBefore, tk.parts));
        }
        var parser = new CsParser(list, lexer, diags, stubs);
        parser.depth = depth;
        var e = parser.expr();
        if (parser.t().kind != Token.EOF) throw parser.fail(parser.t(), "error CS1525: Invalid expression term '" + parser.t().text + "'");
        return e;
    }

    private Expr parenOrTuple() {
        var tok = next();
        var first = expr();
        if (accept(",")) {
            var tuple = start(new Ast.Tuple(), tok);
            tuple.elems.add(first);
            tuple.names.add(null);
            do {
                var et = t();
                if (isIdent() && la(1).isOp(":") && !la(1).isOp("::")) {
                    var nm = ident();
                    next();
                    tuple.elems.add(expr());
                    tuple.names.add(nm);
                    continue;
                }
                tuple.elems.add(expr());
                tuple.names.add(null);
            } while (accept(","));
            expect(")");
            return finish(tuple);
        }
        if (first instanceof Ast.Name n && isOp(":")) {
            next();
            var tuple = start(new Ast.Tuple(), tok);
            tuple.elems.add(expr());
            tuple.names.add(n.name);
            while (accept(",")) {
                if (isIdent() && la(1).isOp(":")) {
                    var nm = ident();
                    next();
                    tuple.elems.add(expr());
                    tuple.names.add(nm);
                } else {
                    tuple.elems.add(expr());
                    tuple.names.add(null);
                }
            }
            expect(")");
            return finish(tuple);
        }
        expect(")");
        first.parens = true;
        return first;
    }

    private Expr collectionExpr() {
        var tok = next();
        var ce = start(new Ast.CollectionExpr(), tok);
        if (!isOp("]")) {
            do {
                if (isOp("]")) break;
                if (accept("..")) {
                    ce.elems.add(expr());
                    ce.spread.add(true);
                } else {
                    ce.elems.add(expr());
                    ce.spread.add(false);
                }
            } while (accept(","));
        }
        expect("]");
        return finish(ce);
    }

    private Expr anonymousMethod() {
        var tok = next();
        var lam = start(new Ast.Lambda(), tok);
        if (isOp("(")) {
            params(lam.params, ")");
            lam.explicitTypes = true;
        }
        lam.blockBody = block();
        return finish(lam);
    }

    private Expr newExpr() {
        var tok = next();
        if (isOp("{")) {
            next();
            var ao = start(new Ast.AnonObj(), tok);
            while (!isOp("}")) {
                var e = expr();
                if (e instanceof Ast.Assign a && a.op.equals("=") && a.targetExpr instanceof Ast.Name n) {
                    ao.names.add(n.name);
                    ao.values.add(a.value);
                } else if (e instanceof Ast.Name n) {
                    ao.names.add(n.name);
                    ao.values.add(e);
                } else if (e instanceof Ast.Select s) {
                    ao.names.add(s.name);
                    ao.values.add(e);
                } else {
                    throw fail(t(), "error CS0746: Invalid anonymous type member declarator. Anonymous type members must be declared with a member assignment, simple name or member access.");
                }
                if (!accept(",")) break;
            }
            expect("}");
            return finish(ao);
        }
        if (isOp("[") && (la(1).isOp("]") || la(1).isOp(","))) {
            next();
            var rank = 1;
            while (accept(",")) rank++;
            expect("]");
            var na = start(new Ast.NewArray(null), tok);
            na.rank = rank;
            na.init = arrayInit();
            return finish(na);
        }
        if (isOp("(") && !tupleArrayAhead()) {
            var n = start(new Ast.New(finish(start(new Ast.VarTypeNode(), tok))), tok);
            arguments(n.args);
            if (isOp("{")) n.init = objInit(true);
            return finish(n);
        }
        var ttok = t();
        TypeNode elem = typeNoArray();
        if (isOp("[")) {
            var na = start(new Ast.NewArray(elem), tok);
            next();
            if (isOp("]") || isOp(",")) {
                var rank = 1;
                while (accept(",")) rank++;
                expect("]");
                na.rank = rank;
                while (isOp("[") && (la(1).isOp("]") || la(1).isOp(","))) {
                    next();
                    var r2 = 1;
                    while (accept(",")) r2++;
                    expect("]");
                    na.extraDims++;
                }
                if (!isOp("{")) throw fail(t(), "error CS1586: Array creation must have array size or array initializer");
                na.init = arrayInit();
                return finish(na);
            }
            do {
                na.dims.add(expr());
            } while (accept(","));
            na.rank = na.dims.size();
            expect("]");
            while (isOp("[")) {
                if (!la(1).isOp("]") && !la(1).isOp(",")) throw fail(la(1), "error CS0178: Invalid rank specifier: expected ',' or ']'");
                next();
                skipAll(",");
                expect("]");
                na.extraDims++;
            }
            if (isOp("{")) na.init = arrayInit();
            return finish(na);
        }
        var n = start(new Ast.New(elem), tok);
        n.prefer(ttok.line, ttok.col);
        if (isOp("(")) {
            arguments(n.args);
        } else {
            n.hasArgs = false;
            if (!isOp("{")) throw failAfterPrev("error CS1526: A new expression requires an argument list or (), [], or {} after type");
        }
        if (isOp("{")) n.init = objInit(true);
        return finish(n);
    }

    private TypeNode tupleType() {
        var tok = next();
        var tt = start(new Ast.TupleTypeNode(), tok);
        do {
            tt.elems.add(type());
            tt.names.add(isIdent() ? ident() : null);
        } while (accept(","));
        expect(")");
        return finish(tt);
    }

    private TypeNode typeNoArray() {
        var tok = t();
        TypeNode tn;
        if (t().kind == Token.IDENT && PREDEFINED.contains(t().text)) {
            next();
            tn = finish(start(new Ast.PrimTypeNode(tok.text), tok));
        } else if (isOp("(")) {
            tn = tupleType();
        } else {
            var nt = start(new Ast.NamedType(), tok);
            nt.names.add(ident());
            nt.args.add(typeArgsOpt());
            while (isOp(".") && la(1).isIdent()) {
                next();
                nt.names.add(ident());
                nt.args.add(typeArgsOpt());
            }
            tn = finish(nt);
        }
        if (isOp("?") && !la(1).isOp("[")) {
            next();
            tn = finish(start(new Ast.NullableTypeNode(tn), tok));
        }
        return tn;
    }

    private Ast.ObjInit objInit(boolean allowCollection) {
        var tok = t();
        expect("{");
        var oi = start(new Ast.ObjInit(), tok);
        while (!isOp("}")) {
            var itok = t();
            if (isIdent() && la(1).isOp("=") && !la(1).isOp("==")) {
                var name = ident();
                next();
                Expr value = isOp("{") ? objInitAsExpr() : expr();
                oi.items.add(finish(start(new Ast.MemberInit(name, value), itok)));
            } else if (isOp("[")) {
                next();
                var idx = new ArrayList<Expr>();
                do {
                    idx.add(expr());
                } while (accept(","));
                expect("]");
                expect("=");
                Expr value = isOp("{") ? objInitAsExpr() : expr();
                var ii = start(new Ast.IndexInit(value), itok);
                ii.index.addAll(idx);
                oi.items.add(finish(ii));
            } else if (isOp("{")) {
                next();
                var ei = start(new Ast.ElemInit(), itok);
                if (!isOp("}")) {
                    do {
                        ei.args.add(expr());
                    } while (accept(","));
                }
                expect("}");
                oi.items.add(finish(ei));
                oi.collection = true;
            } else {
                var ei = start(new Ast.ElemInit(), itok);
                ei.args.add(expr());
                oi.items.add(finish(ei));
                oi.collection = true;
            }
            if (!accept(",")) break;
        }
        expect("}");
        return finish(oi);
    }

    private Expr objInitAsExpr() {
        return objInit(true);
    }

    Ast.ArrayInit arrayInit() {
        var tok = t();
        expect("{");
        var ai = start(new Ast.ArrayInit(), tok);
        while (!isOp("}")) {
            ai.elems.add(isOp("{") ? arrayInit() : expr());
            if (!accept(",")) break;
        }
        expect("}");
        return finish(ai);
    }

    private int queryVars;

    private boolean queryAhead() {
        if (!is("from") || t().keyword) return false;
        if (la(1).kind == Token.IDENT && !la(1).keyword && la(2).is("in")) return true;
        if (la(1).kind != Token.IDENT) return false;
        var save = p;
        var saveDepth = depth;
        var errors = diags.mark();
        try {
            next();
            type();
            return diags.mark() == errors && isIdent() && la(1).is("in");
        } catch (ParseError e) {
            return false;
        } finally {
            p = save;
            depth = saveDepth;
            diags.reset(errors);
        }
    }

    private void expectWord(String word) {
        if (!is(word)) throw fail(t(), "error CS1002: ; expected");
        next();
    }

    private Expr query() {
        var tok = t();
        expectWord("from");
        Ast.TypeNode castType = null;
        if (!(isIdent() && la(1).is("in"))) castType = type();
        var name = ident();
        expectWord("in");
        Expr src = expr();
        if (castType != null) {
            var cast = queryCall(src, "Cast", List.of(), tok);
            cast.typeArgs.add(castType);
            src = cast;
        }
        var vars = new ArrayList<String>();
        vars.add(name);
        return queryBody(src, vars, tok);
    }

    private Expr queryBody(Expr src, List<String> vars, Token start) {
        var clauses = 0;
        while (true) {
            var tok = t();
            if (is("from") && !tok.keyword) {
                next();
                Ast.TypeNode castType = null;
                if (!(isIdent() && la(1).is("in"))) castType = type();
                var y = ident();
                expectWord("in");
                Expr coll = expr();
                if (castType != null) {
                    var cast = queryCall(coll, "Cast", List.of(), tok);
                    cast.typeArgs.add(castType);
                    coll = cast;
                }
                var next = new ArrayList<>(vars);
                next.add(y);
                src = queryCall(src, "SelectMany", List.of(queryLambda(vars, coll, tok), queryLambda2(vars, y, anonOf(next, null, tok), tok)), tok);
                vars = next;
            } else if (is("let")) {
                next();
                var y = ident();
                expect("=");
                var value = expr();
                var next = new ArrayList<>(vars);
                next.add(y);
                src = queryCall(src, "Select", List.of(queryLambda(vars, anonOf(next, value, tok), tok)), tok);
                vars = next;
            } else if (is("where")) {
                next();
                var cond = expr();
                src = queryCall(src, "Where", List.of(queryLambda(vars, cond, tok)), tok);
            } else if (is("join")) {
                next();
                Ast.TypeNode castType = null;
                if (!(isIdent() && la(1).is("in"))) castType = type();
                var y = ident();
                expectWord("in");
                Expr inner = expr();
                if (castType != null) {
                    var cast = queryCall(inner, "Cast", List.of(), tok);
                    cast.typeArgs.add(castType);
                    inner = cast;
                }
                expectWord("on");
                var k1 = expr();
                expectWord("equals");
                var k2 = expr();
                if (is("into")) {
                    next();
                    var g = ident();
                    var next = new ArrayList<>(vars);
                    next.add(g);
                    src = queryCall(src, "GroupJoin", List.of(inner, queryLambda(vars, k1, tok), queryLambda(List.of(y), k2, tok),
                        queryLambda2(vars, g, anonOf(next, null, tok), tok)), tok);
                    vars = next;
                } else {
                    var next = new ArrayList<>(vars);
                    next.add(y);
                    src = queryCall(src, "Join", List.of(inner, queryLambda(vars, k1, tok), queryLambda(List.of(y), k2, tok),
                        queryLambda2(vars, y, anonOf(next, null, tok), tok)), tok);
                    vars = next;
                }
            } else if (is("orderby")) {
                next();
                var first = true;
                do {
                    var ktok = t();
                    var key = expr();
                    var desc = false;
                    if (is("descending")) {
                        next();
                        desc = true;
                    } else if (is("ascending")) {
                        next();
                    }
                    var method = first ? (desc ? "OrderByDescending" : "OrderBy") : (desc ? "ThenByDescending" : "ThenBy");
                    src = queryCall(src, method, List.of(queryLambda(vars, key, ktok)), ktok);
                    first = false;
                } while (accept(","));
            } else {
                break;
            }
            clauses++;
        }
        var tok = t();
        if (is("select")) {
            next();
            var e = expr();
            var degenerate = clauses > 0 && vars.size() == 1 && e instanceof Ast.Name n && n.name.equals(vars.get(0));
            if (!degenerate) src = queryCall(src, "Select", List.of(queryLambda(vars, e, tok)), tok);
        } else if (is("group")) {
            next();
            var e = expr();
            expectWord("by");
            var key = expr();
            var plain = vars.size() == 1 && e instanceof Ast.Name n && n.name.equals(vars.get(0));
            src = plain ? queryCall(src, "GroupBy", List.of(queryLambda(vars, key, tok)), tok)
                : queryCall(src, "GroupBy", List.of(queryLambda(vars, key, tok), queryLambda(vars, e, tok)), tok);
        } else {
            throw fail(tok, "error CS0742: A query body must end with a select clause or a group clause");
        }
        if (is("into")) {
            next();
            var name = ident();
            return queryBody(src, new ArrayList<>(List.of(name)), start);
        }
        return src;
    }

    private Ast.Call queryCall(Expr target, String name, List<Expr> args, Token tok) {
        var call = start(new Ast.Call(target, name, false), tok);
        call.nameLine = tok.line;
        call.nameCol = tok.col;
        for (var a : args) call.args.add(start(new Ast.Arg(null, 0, a), tok));
        return finish(call);
    }

    private Expr anonOf(List<String> vars, @Nullable Expr last, Token tok) {
        var anon = start(new Ast.AnonObj(), tok);
        for (var i = 0; i < vars.size(); i++) {
            anon.names.add(vars.get(i));
            anon.values.add(last != null && i == vars.size() - 1 ? last : finish(start(new Ast.Name(vars.get(i)), tok)));
        }
        return finish(anon);
    }

    private Ast.Lambda queryLambda(List<String> vars, Expr body, Token tok) {
        var lam = start(new Ast.Lambda(), tok);
        if (vars.size() == 1) {
            lam.params.add(finish(start(new Ast.Param(null, vars.get(0)), tok)));
            lam.exprBody = body;
            return finish(lam);
        }
        var h = "__ti" + (++queryVars);
        lam.params.add(finish(start(new Ast.Param(null, h), tok)));
        lam.blockBody = unpackBlock(h, vars, body, tok);
        return finish(lam);
    }

    private Ast.Lambda queryLambda2(List<String> vars, String second, Expr body, Token tok) {
        var lam = start(new Ast.Lambda(), tok);
        if (vars.size() == 1) {
            lam.params.add(finish(start(new Ast.Param(null, vars.get(0)), tok)));
            lam.params.add(finish(start(new Ast.Param(null, second), tok)));
            lam.exprBody = body;
            return finish(lam);
        }
        var h = "__ti" + (++queryVars);
        lam.params.add(finish(start(new Ast.Param(null, h), tok)));
        lam.params.add(finish(start(new Ast.Param(null, second), tok)));
        lam.blockBody = unpackBlock(h, vars, body, tok);
        return finish(lam);
    }

    private Ast.Block unpackBlock(String h, List<String> vars, Expr body, Token tok) {
        var block = start(new Ast.Block(), tok);
        for (var v : vars) {
            var varType = start(new Ast.NamedType(), tok);
            varType.names.add("var");
            varType.args.add(List.of());
            var lv = start(new Ast.LocalVar(finish(varType)), tok);
            var d = start(new Ast.Declarator(v), tok);
            d.init = finish(start(new Ast.Select(finish(start(new Ast.Name(h), tok)), v, false), tok));
            lv.decls.add(finish(d));
            block.stmts.add(finish(lv));
        }
        block.stmts.add(finish(start(new Ast.Return(body), tok)));
        return finish(block);
    }

    private boolean lambdaAhead() {
        var k = 0;
        if (la(k).is("async") && !la(k).keyword && (la(k + 1).isIdent() || la(k + 1).isOp("("))) k++;
        if (la(k).is("static") && (la(k + 1).isIdent() || la(k + 1).isOp("("))) k++;
        var tok = la(k);
        if (tok.kind == Token.IDENT && !tok.keyword && la(k + 1).isOp("=>")) return true;
        if (!tok.isOp("(")) return false;
        var d = 0;
        var j = k;
        while (true) {
            var x = la(j);
            if (x.kind == Token.EOF) return false;
            if (x.isOp("(")) d++;
            if (x.isOp(")") && --d == 0) return la(j + 1).isOp("=>");
            j++;
            if (j - k > 400) return false;
        }
    }

    private Expr lambda() {
        var tok = t();
        var lam = start(new Ast.Lambda(), tok);
        if (is("async") && !t().keyword) {
            next();
            lam.isAsync = true;
        }
        if (accept("static")) lam.isStatic = true;
        if (isIdent()) {
            var ptok = t();
            lam.params.add(finish(start(new Ast.Param(null, ident()), ptok)));
        } else {
            expect("(");
            if (!isOp(")")) {
                do {
                    var ptok = t();
                    var refKind = 0;
                    if (accept("ref")) {
                        refKind = 1;
                    } else if (accept("out")) {
                        refKind = 2;
                    } else if (accept("in")) {
                        refKind = 3;
                    }
                    if (isIdent() && (la(1).isOp(",") || la(1).isOp(")"))) {
                        var param = start(new Ast.Param(null, ident()), ptok);
                        param.refKind = refKind;
                        lam.params.add(finish(param));
                    } else {
                        var tn = type();
                        var param = start(new Ast.Param(tn, ident()), ptok);
                        param.refKind = refKind;
                        if (accept("=")) param.defaultValue = expr();
                        lam.params.add(finish(param));
                        lam.explicitTypes = true;
                    }
                } while (accept(","));
            }
            expect(")");
        }
        var arrow = t();
        expect("=>");
        lam.prefer(arrow.line, arrow.col);
        if (isOp("{")) {
            lam.blockBody = block();
        } else {
            lam.exprBody = is("throw") ? throwExpr() : expr();
        }
        return finish(lam);
    }

    Ast.Pattern pattern() {
        enter();
        try {
            var tok = t();
            var left = conjunctivePattern();
            while (is("or") && !t().keyword) {
                next();
                var right = conjunctivePattern();
                left = finish(start(new Ast.BinPat(false, left, right), tok));
            }
            return left;
        } finally {
            leave();
        }
    }

    private Ast.Pattern conjunctivePattern() {
        var tok = t();
        var left = negatedPattern();
        while (is("and") && !t().keyword) {
            next();
            var right = negatedPattern();
            left = finish(start(new Ast.BinPat(true, left, right), tok));
        }
        return left;
    }

    private Ast.Pattern negatedPattern() {
        var tok = t();
        if (is("not") && !t().keyword) {
            next();
            var inner = negatedPattern();
            return finish(start(new Ast.NotPat(inner), tok));
        }
        return primaryPattern();
    }

    private Ast.Pattern primaryPattern() {
        var tok = t();
        if (isOp("<") || isOp(">") || isOp("<=") || isOp(">=")) {
            var op = next().text;
            if (op.equals(">") && isOp("=") && !t().spaceBefore) {
                next();
                op = ">=";
            }
            var v = binary(prec("+") - 1 > 0 ? 8 : 8);
            return finish(start(new Ast.RelPat(op, v), tok));
        }
        if (isOp("(")) {
            if (parenthesisedPatternAhead()) {
                next();
                var inner = pattern();
                expect(")");
                return inner;
            }
            return positional(null, tok);
        }
        if (isOp("{")) return propertyPattern(null, tok);
        if (isOp("[")) return listPattern(tok);
        if (isOp("..")) {
            next();
            Ast.Pattern inner = isOp(",") || isOp("]") ? null : pattern();
            return finish(start(new Ast.SlicePat(inner), tok));
        }
        if (is("var") && !t().keyword) {
            next();
            if (isOp("(")) {
                var rp = (Ast.RecordPat) deconstructionPattern(true);
                return rp;
            }
            var ntok = t();
            if (is("_") && !la(1).isIdent()) {
                next();
                return finish(start(new Ast.DiscardPat(), ntok));
            }
            return finish(start(new Ast.VarPat(ident()), tok));
        }
        if (is("_") && !t().keyword && !la(1).isOp(".") && !la(1).isOp("(")) {
            next();
            return finish(start(new Ast.DiscardPat(), tok));
        }
        if (is("null") && t().keyword) {
            next();
            return finish(start(new Ast.ConstPat(finish(start(new Ast.Literal(Ast.Literal.NULL, null), tok))), tok));
        }
        if (startsType() && typePatternAhead()) {
            var tn = type();
            if (isOp("(")) return positional(tn, tok);
            if (isOp("{")) return propertyPattern(tn, tok);
            String name = null;
            if (isIdent() && !(is("and") || is("or") || is("when")) || is("_") && !la(1).isIdent()) {
                name = next().text;
                if (name.equals("_")) name = null;
            }
            return finish(start(new Ast.TypePat(tn, name), tok));
        }
        var value = binary(8);
        return finish(start(new Ast.ConstPat(value), tok));
    }

    private boolean typePatternAhead() {
        var save = p;
        var saveDepth = depth;
        var errors = diags.mark();
        try {
            var tok = t();
            var predefined = tok.kind == Token.IDENT && PREDEFINED.contains(tok.text);
            type();
            if (diags.mark() != errors) return false;
            var n = t();
            if (predefined) return true;
            if (n.isOp("(") || n.isOp("{")) return true;
            if (n.kind == Token.IDENT && !n.keyword && !(n.text.equals("and") || n.text.equals("or") || n.text.equals("when"))) return true;
            if (n.kind == Token.IDENT && n.text.equals("_")) return true;
            return false;
        } catch (ParseError e) {
            return false;
        } finally {
            p = save;
            depth = saveDepth;
            diags.reset(errors);
        }
    }

    private boolean parenthesisedPatternAhead() {
        var d = 0;
        var k = 0;
        while (true) {
            var x = la(k);
            if (x.kind == Token.EOF) return false;
            if (x.isOp("(") || x.isOp("[") || x.isOp("{")) d++;
            if (x.isOp(")") || x.isOp("]") || x.isOp("}")) {
                d--;
                if (d == 0) return k > 1 && !la(k + 1).isIdent() && !la(k + 1).isOp("{");
            }
            if (d == 1 && x.isOp(",")) return false;
            k++;
            if (k > 400) return false;
        }
    }

    private Ast.Pattern positional(@Nullable TypeNode tn, Token tok) {
        var rp = start(new Ast.RecordPat(tn), tok);
        expect("(");
        if (!isOp(")")) {
            do {
                String sub = null;
                if (isIdent() && la(1).isOp(":")) {
                    sub = ident();
                    next();
                }
                rp.subs.add(pattern());
                rp.subNames.add(sub);
            } while (accept(","));
        }
        expect(")");
        if (isOp("{")) {
            propertyPattern(null, t());
        }
        if (isIdent() && !(is("and") || is("or") || is("when"))) rp.name = ident();
        return finish(rp);
    }

    private Ast.Pattern propertyPattern(@Nullable TypeNode tn, Token tok) {
        var pp = start(new Ast.PropPat(tn), tok);
        expect("{");
        while (!isOp("}")) {
            var path = new ArrayList<String>();
            path.add(ident());
            while (accept(".")) path.add(ident());
            expect(":");
            pp.paths.add(path);
            pp.subs.add(pattern());
            if (!accept(",")) break;
        }
        expect("}");
        if (isIdent() && !(is("and") || is("or") || is("when"))) pp.name = ident();
        return finish(pp);
    }

    private Ast.Pattern listPattern(Token tok) {
        var lp = start(new Ast.ListPat(), tok);
        expect("[");
        while (!isOp("]")) {
            lp.elems.add(pattern());
            if (!accept(",")) break;
        }
        expect("]");
        if (isIdent() && !(is("and") || is("or") || is("when"))) lp.name = ident();
        return finish(lp);
    }
}
