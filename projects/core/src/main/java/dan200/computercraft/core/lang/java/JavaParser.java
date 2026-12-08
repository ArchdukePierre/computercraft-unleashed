// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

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
import java.util.Set;

final class JavaParser {
    private static final int MAX_DEPTH = 200;
    private static final Set<String> PRIMS = Set.of("int", "long", "short", "byte", "char", "boolean", "float", "double");
    private static final Set<String> ASSIGN_OPS = Set.of("=", "+=", "-=", "*=", "/=", "%=", "&=", "|=", "^=", "<<=", ">>=", ">>>=");

    private static final class ParseError extends RuntimeException {
        private static final long serialVersionUID = 1L;

        ParseError() {
            super(null, null, false, false);
        }
    }

    private final List<Token> toks;
    private final Diags diags;
    private final boolean stubs;
    private int p;
    private int depth;
    private final List<String> classNames = new ArrayList<>();

    JavaParser(List<Token> toks, Diags diags, boolean stubs) {
        this.toks = toks;
        this.diags = diags;
        this.stubs = stubs;
    }

    private Token t() {
        return toks.get(p);
    }

    private Token la(int k) {
        Languages.checkCancelled();
        var i = Math.min(p + k, toks.size() - 1);
        return toks.get(i);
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

    private boolean accept(String s) {
        if (t().is(s)) {
            next();
            return true;
        }
        return false;
    }

    private ParseError fail(Token at, String message) {
        if (at.kind == Token.EOF) {
            var last = p > 0 ? toks.get(Math.min(p, toks.size() - 1) - (toks.get(Math.min(p, toks.size() - 1)).kind == Token.EOF ? 1 : 0)) : at;
            if (last.kind == Token.EOF || p == 0) {
                diags.error(at.line, Math.max(1, at.col), at.col + 1, "reached end of file while parsing");
            } else {
                var col = last.col + (last.end - last.pos);
                diags.error(last.line, col, col + 1, "reached end of file while parsing");
            }
        } else {
            diags.error(at.line, at.col, at.col + Math.max(1, at.end - at.pos), message);
        }
        return new ParseError();
    }

    private ParseError failAfterPrev(String message) {
        if (t().kind == Token.EOF) return fail(t(), message);
        var pr = prev();
        var endCol = pr.col + (pr.end - pr.pos);
        diags.error(pr.line, endCol, endCol + 1, message);
        return new ParseError();
    }

    private void expect(String s) {
        if (!accept(s)) throw failAfterPrev("'" + s + "' expected");
    }

    private String ident() {
        var tok = t();
        if (tok.kind == Token.IDENT && !tok.keyword) {
            next();
            return tok.text;
        }
        if (tok.kind == Token.EOF) throw fail(tok, "");
        if (tok.isKeyword("_")) throw fail(tok, "as of release 9, '_' is a keyword, and may not be used as an identifier");
        throw fail(tok, "<identifier> expected");
    }

    private boolean isIdent() {
        return t().isIdent();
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
        if (++depth > MAX_DEPTH) throw fail(t(), "too deeply nested");
    }

    private void leave() {
        depth--;
    }

    Ast.@Nullable CompilationUnit parseUnit() {
        var unit = start(new Ast.CompilationUnit(), t());
        try {
            var save = p;
            var mods = parseModifiers();
            if (is("package")) {
                next();
                unit.pkg = qualifiedName();
                expect(";");
            } else {
                p = save;
                if (!mods.annotations.isEmpty() || mods.flags != 0) p = save;
            }
            while (is("import")) {
                var importTok = next();
                var isStatic = accept("static");
                var sb = new StringBuilder(ident());
                var wildcard = false;
                while (accept(".")) {
                    if (accept("*")) {
                        wildcard = true;
                        break;
                    }
                    sb.append('.').append(ident());
                }
                expect(";");
                unit.imports.add(finish(start(new Ast.Import(sb.toString(), isStatic, wildcard, null), importTok)));
            }
            while (t().kind != Token.EOF) {
                if (accept(";")) continue;
                var modTok = t();
                var m = parseModifiers();
                if (is("import")) throw fail(t(), "class, interface, enum, or record expected");
                if (!isTypeDeclStart()) {
                    throw fail(t().kind == Token.EOF ? t() : modTok.pos == t().pos ? t() : t(), "class, interface, enum, or record expected");
                }
                unit.types.add(parseTypeDecl(m, modTok));
            }
        } catch (ParseError e) {
            return null;
        }
        return finish(unit);
    }

    private String qualifiedName() {
        var sb = new StringBuilder(ident());
        while (is(".") && la(1).isIdent()) {
            next();
            sb.append('.').append(ident());
        }
        return sb.toString();
    }

    private boolean isTypeDeclStart() {
        if (is("class") || is("interface") || is("enum")) return true;
        if (isOp("@") && la(1).is("interface")) return true;
        return t().is("record") && la(1).isIdent() && (la(2).isOp("(") || la(2).isOp("<"));
    }

    private Ast.Modifiers parseModifiers() {
        var mods = new Ast.Modifiers();
        mods.line = t().line;
        mods.col = t().col;
        while (true) {
            var tok = t();
            if (tok.isOp("@") && !la(1).is("interface")) {
                var atTok = next();
                var name = qualifiedName();
                var ann = start(new Ast.Annotation(name), atTok);
                if (accept("(")) {
                    if (!isOp(")")) {
                        do {
                            if (isIdent() && la(1).isOp("=")) {
                                next();
                                next();
                            }
                            ann.args.add(parseAnnotationValue());
                        } while (accept(","));
                    }
                    expect(")");
                }
                mods.annotations.add(finish(ann));
                continue;
            }
            int flag = 0;
            if (tok.kind == Token.IDENT) {
                switch (tok.text) {
                    case "public" -> flag = Sym.PUBLIC;
                    case "private" -> flag = Sym.PRIVATE;
                    case "protected" -> flag = Sym.PROTECTED;
                    case "static" -> flag = Sym.STATIC;
                    case "final" -> flag = Sym.FINAL;
                    case "abstract" -> flag = Sym.ABSTRACT;
                    case "synchronized" -> flag = la(1).isOp("(") ? 0 : Sym.SYNCHRONIZED;
                    case "native" -> flag = Sym.NATIVE;
                    case "transient" -> flag = Sym.TRANSIENT;
                    case "volatile" -> flag = Sym.VOLATILE;
                    case "strictfp" -> flag = Sym.STRICTFP;
                    case "default" -> flag = la(1).isOp(":") || la(1).isOp("->") ? 0 : Sym.DEFAULT;
                    case "sealed" -> flag = !tok.keyword && isModifierFollow(la(1)) ? Sym.SEALED : 0;
                    case "non" -> {
                        if (la(1).isOp("-") && la(2).is("sealed") && !la(1).spaceBefore && !la(2).spaceBefore) {
                            next();
                            next();
                            flag = Sym.NON_SEALED;
                        }
                    }
                    default -> flag = 0;
                }
            }
            if (flag == 0) break;
            if ((mods.flags & flag) != 0) throw fail(tok, "repeated modifier");
            mods.flags |= flag;
            next();
        }
        return mods;
    }

    private static boolean isModifierFollow(Token tok) {
        return tok.is("class") || tok.is("interface") || tok.is("abstract") || tok.is("public") || tok.is("private")
            || tok.is("protected") || tok.is("static") || tok.is("final") || tok.is("strictfp") || tok.isOp("@");
    }

    private Expr parseAnnotationValue() {
        if (isOp("{")) {
            var init = start(new Ast.ArrayInit(), next());
            if (!isOp("}")) {
                do {
                    if (isOp("}")) break;
                    init.elems.add(parseAnnotationValue());
                } while (accept(","));
            }
            expect("}");
            return finish(init);
        }
        if (isOp("@")) {
            next();
            qualifiedName();
            if (accept("(")) {
                var d = 1;
                while (d > 0 && t().kind != Token.EOF) {
                    if (isOp("(")) d++;
                    if (isOp(")")) d--;
                    next();
                }
            }
            return new Ast.Literal(Ast.Literal.NULL, null);
        }
        return parseTernary();
    }

    Ast.ClassDecl parseTypeDecl(Ast.Modifiers mods, Token startTok) {
        enter();
        try {
            var kw = t();
            var cd = parseTypeDecl0(mods, startTok);
            cd.prefer(kw.line, kw.col);
            return cd;
        } finally {
            leave();
        }
    }

    private Ast.ClassDecl parseTypeDecl0(Ast.Modifiers mods, Token startTok) {
        {
            if (accept("class")) {
                var cd = start(new Ast.ClassDecl(Ast.K_CLASS, ident()), startTok);
                cd.mods = mods;
                classNames.add(cd.name);
                parseTypeParams(cd.typeParams);
                if (accept("extends")) cd.ext = parseType();
                if (accept("implements")) parseTypeList(cd.impls);
                skipPermits();
                parseClassBody(cd);
                classNames.remove(classNames.size() - 1);
                return cd;
            }
            if (accept("interface")) {
                var cd = start(new Ast.ClassDecl(Ast.K_INTERFACE, ident()), startTok);
                cd.mods = mods;
                classNames.add(cd.name);
                parseTypeParams(cd.typeParams);
                if (accept("extends")) parseTypeList(cd.impls);
                skipPermits();
                parseClassBody(cd);
                classNames.remove(classNames.size() - 1);
                return cd;
            }
            if (accept("enum")) {
                var cd = start(new Ast.ClassDecl(Ast.K_ENUM, ident()), startTok);
                cd.mods = mods;
                classNames.add(cd.name);
                if (accept("implements")) parseTypeList(cd.impls);
                parseEnumBody(cd);
                classNames.remove(classNames.size() - 1);
                return cd;
            }
            if (isOp("@") && la(1).is("interface")) {
                next();
                next();
                var cd = start(new Ast.ClassDecl(Ast.K_ANNOTATION, ident()), startTok);
                cd.mods = mods;
                skipBalanced("{", "}");
                return finish(cd);
            }
            if (t().is("record")) {
                next();
                var cd = start(new Ast.ClassDecl(Ast.K_RECORD, ident()), startTok);
                cd.mods = mods;
                classNames.add(cd.name);
                parseTypeParams(cd.typeParams);
                expect("(");
                var comps = new ArrayList<Ast.Param>();
                if (!isOp(")")) {
                    do {
                        var ptok = t();
                        var pm = parseModifiers();
                        var type = parseType();
                        var varargs = false;
                        if (accept("...")) {
                            varargs = true;
                            type = new Ast.ArrayTypeNode(type, 1);
                        }
                        var param = start(new Ast.Param(type, ident()), ptok);
                        param.mods = pm;
                        param.varargs = varargs;
                        comps.add(finish(param));
                    } while (accept(","));
                }
                expect(")");
                cd.components = comps;
                if (accept("implements")) parseTypeList(cd.impls);
                parseClassBody(cd);
                classNames.remove(classNames.size() - 1);
                return cd;
            }
            throw fail(t(), "class, interface, enum, or record expected");
        }
    }

    private void skipPermits() {
        if (t().is("permits") && !t().keyword) {
            next();
            parseType();
            while (accept(",")) parseType();
        }
    }

    private void skipBalanced(String open, String close) {
        expect(open);
        var d = 1;
        while (d > 0) {
            if (t().kind == Token.EOF) throw fail(t(), "");
            if (isOp(open)) d++;
            if (isOp(close)) d--;
            next();
        }
    }

    private void parseTypeList(List<TypeNode> out) {
        do {
            out.add(parseType());
        } while (accept(","));
    }

    private void parseTypeParams(List<Ast.TypeParam> out) {
        if (!isOp("<")) return;
        next();
        do {
            var tok = t();
            parseModifiers();
            var tp = start(new Ast.TypeParam(ident()), tok);
            if (accept("extends")) {
                tp.bounds.add(parseType());
                while (accept("&")) tp.bounds.add(parseType());
            }
            out.add(finish(tp));
        } while (accept(","));
        expectCloseAngle();
    }

    private void expectCloseAngle() {
        if (!isOp(">")) throw failAfterPrev("'>' expected");
        next();
    }

    TypeNode parseType() {
        enter();
        try {
            var tok = t();
            TypeNode base;
            if (tok.kind == Token.IDENT && PRIMS.contains(tok.text)) {
                next();
                base = finish(start(new Ast.PrimTypeNode(tok.text), tok));
            } else if (tok.is("void")) {
                next();
                base = finish(start(new Ast.PrimTypeNode("void"), tok));
            } else if (tok.is("var") && !tok.keyword) {
                next();
                base = finish(start(new Ast.VarTypeNode(), tok));
            } else if (tok.isOp("?")) {
                next();
                if (accept("extends")) return finish(start(new Ast.WildcardNode(1, parseType()), tok));
                if (accept("super")) return finish(start(new Ast.WildcardNode(2, parseType()), tok));
                return finish(start(new Ast.WildcardNode(0, null), tok));
            } else if (tok.isIdent()) {
                var nt = start(new Ast.NamedType(), tok);
                while (true) {
                    while (isOp("@")) {
                        next();
                        qualifiedName();
                    }
                    nt.names.add(ident());
                    var args = new ArrayList<TypeNode>();
                    if (isOp("<")) {
                        next();
                        if (!isOp(">")) {
                            do {
                                args.add(parseType());
                            } while (accept(","));
                        }
                        expectCloseAngle();
                    }
                    nt.args.add(args);
                    if (isOp(".") && (la(1).isIdent() || la(1).isOp("@"))) {
                        next();
                        continue;
                    }
                    break;
                }
                base = finish(nt);
            } else {
                throw fail(tok, tok.kind == Token.EOF ? "" : "illegal start of type");
            }
            while (isOp("[") && la(1).isOp("]")) {
                next();
                next();
                base = at(new Ast.ArrayTypeNode(base, 1), base);
            }
            return base;
        } finally {
            leave();
        }
    }

    private @Nullable TypeNode tryType() {
        var save = p;
        var saveDepth = depth;
        var tok = t();
        if (!(tok.isIdent() || tok.kind == Token.IDENT && (PRIMS.contains(tok.text) || tok.text.equals("var")))) return null;
        try {
            var before = diags.errorCount();
            var type = parseTypeQuiet();
            if (type == null || diags.errorCount() != before) {
                p = save;
                depth = saveDepth;
                return null;
            }
            return type;
        } catch (ParseError e) {
            p = save;
            depth = saveDepth;
            return null;
        }
    }

    private @Nullable TypeNode parseTypeQuiet() {
        var tok = t();
        TypeNode base;
        if (tok.kind == Token.IDENT && PRIMS.contains(tok.text)) {
            next();
            base = finish(start(new Ast.PrimTypeNode(tok.text), tok));
        } else if (tok.is("var") && !tok.keyword) {
            next();
            base = finish(start(new Ast.VarTypeNode(), tok));
        } else if (tok.isIdent()) {
            var nt = start(new Ast.NamedType(), tok);
            while (true) {
                if (!t().isIdent()) return null;
                nt.names.add(next().text);
                var args = new ArrayList<TypeNode>();
                if (isOp("<")) {
                    next();
                    if (!isOp(">")) {
                        while (true) {
                            TypeNode arg;
                            if (isOp("?")) {
                                var q = next();
                                if (accept("extends")) {
                                    var b = parseTypeQuiet();
                                    if (b == null) return null;
                                    arg = finish(start(new Ast.WildcardNode(1, b), q));
                                } else if (accept("super")) {
                                    var b = parseTypeQuiet();
                                    if (b == null) return null;
                                    arg = finish(start(new Ast.WildcardNode(2, b), q));
                                } else {
                                    arg = finish(start(new Ast.WildcardNode(0, null), q));
                                }
                            } else {
                                arg = parseTypeQuiet();
                                if (arg == null) return null;
                            }
                            args.add(arg);
                            if (accept(",")) continue;
                            break;
                        }
                    }
                    if (!isOp(">")) return null;
                    next();
                }
                nt.args.add(args);
                if (isOp(".") && la(1).isIdent()) {
                    next();
                    continue;
                }
                break;
            }
            base = finish(nt);
        } else {
            return null;
        }
        while (isOp("[") && la(1).isOp("]")) {
            next();
            next();
            base = at(new Ast.ArrayTypeNode(base, 1), base);
        }
        return base;
    }

    private void parseClassBody(Ast.ClassDecl cd) {
        expect("{");
        while (!isOp("}")) {
            if (t().kind == Token.EOF) throw fail(t(), "");
            parseMember(cd);
        }
        cd.bodyEndLine = t().line;
        next();
        finish(cd);
    }

    private void parseEnumBody(Ast.ClassDecl cd) {
        expect("{");
        while (!isOp(";") && !isOp("}")) {
            var tok = t();
            parseModifiers();
            var ec = start(new Ast.EnumConstant(ident()), tok);
            if (isOp("(")) {
                ec.hasArgs = true;
                parseArgs(ec.args);
            }
            if (isOp("{")) {
                var body = start(new Ast.ClassDecl(Ast.K_CLASS, ""), t());
                parseClassBody(body);
                ec.body = body;
            }
            cd.constants.add(finish(ec));
            if (!accept(",")) break;
        }
        if (accept(";")) {
            while (!isOp("}")) {
                if (t().kind == Token.EOF) throw fail(t(), "");
                parseMember(cd);
            }
        } else if (!isOp("}")) {
            throw failAfterPrev("',', '}', or ';' expected");
        }
        cd.bodyEndLine = t().line;
        expect("}");
        finish(cd);
    }

    private void parseMember(Ast.ClassDecl cd) {
        enter();
        try {
            if (accept(";")) return;
            var startTok = t();
            if (isOp("{")) {
                var block = parseBlock();
                cd.members.add(at(new Ast.InitBlock(false, block), block));
                return;
            }
            if (is("static") && la(1).isOp("{")) {
                next();
                var block = parseBlock();
                var ib = start(new Ast.InitBlock(true, block), startTok);
                cd.members.add(finish(ib));
                return;
            }
            var mods = parseModifiers();
            if (isTypeDeclStart()) {
                var nested = parseTypeDecl(mods, startTok);
                cd.members.add(nested);
                return;
            }
            var typeParams = new ArrayList<Ast.TypeParam>();
            parseTypeParams(typeParams);
            if (isIdent() && la(1).isOp("(") && t().text.equals(cd.name)) {
                var ctorName = t();
                var md = start(new Ast.MethodDecl(Ast.M_CTOR, next().text), startTok);
                md.prefer(ctorName.line, ctorName.col);
                md.mods = mods;
                md.typeParams.addAll(typeParams);
                parseParams(md.params);
                parseThrows(md);
                if (isOp("{")) {
                    md.body = parseBlock();
                } else if (stubs && accept(";")) {
                    md.body = null;
                } else {
                    throw failAfterPrev("'{' expected");
                }
                cd.members.add(finish(md));
                return;
            }
            if (cd.kind == Ast.K_RECORD && isIdent() && la(1).isOp("{") && t().text.equals(cd.name)) {
                var ctorName = t();
                var md = start(new Ast.MethodDecl(Ast.M_COMPACT_CTOR, next().text), startTok);
                md.prefer(ctorName.line, ctorName.col);
                md.mods = mods;
                md.body = parseBlock();
                cd.members.add(finish(md));
                return;
            }
            if (isIdent() && la(1).isOp("(")) {
                throw fail(t(), "invalid method declaration; return type required");
            }
            var typeTok = t();
            if (!(t().kind == Token.IDENT && (!t().keyword || PRIMS.contains(t().text) || t().text.equals("void")))) {
                if (isOp("}") || t().kind == Token.EOF) throw fail(t(), "");
                throw fail(t(), "illegal start of type");
            }
            var type = parseType();
            if (!isIdent()) {
                if (isOp("(") && type instanceof Ast.NamedType) {
                    throw fail(typeTok, "invalid method declaration; return type required");
                }
                throw fail(t(), "<identifier> expected");
            }
            var nameTok = next();
            if (isOp("(")) {
                var md = start(new Ast.MethodDecl(Ast.M_METHOD, nameTok.text), startTok);
                md.prefer(nameTok.line, nameTok.col);
                md.mods = mods;
                md.typeParams.addAll(typeParams);
                md.ret = type;
                parseParams(md.params);
                var dims = 0;
                while (isOp("[") && la(1).isOp("]")) {
                    next();
                    next();
                    dims++;
                }
                for (var i = 0; i < dims; i++) md.ret = new Ast.ArrayTypeNode(md.ret, 1);
                parseThrows(md);
                if (cd.kind == Ast.K_ANNOTATION && accept("default")) parseAnnotationValue();
                if (isOp("{")) {
                    md.body = parseBlock();
                } else if (accept(";")) {
                    md.body = null;
                } else {
                    throw failAfterPrev("';' expected");
                }
                cd.members.add(finish(md));
                return;
            }
            var fd = start(new Ast.FieldDecl(type), startTok);
            fd.mods = mods;
            var first = true;
            do {
                Token dtok = first ? nameTok : t();
                var name = first ? nameTok.text : ident();
                first = false;
                var d = start(new Ast.Declarator(name), dtok);
                while (isOp("[") && la(1).isOp("]")) {
                    next();
                    next();
                    d.dims++;
                }
                if (accept("=")) d.init = isOp("{") ? parseArrayInit() : parseExpr();
                fd.decls.add(finish(d));
            } while (accept(","));
            if (!accept(";")) {
                if (isOp("(")) throw fail(t(), "';' expected");
                throw failAfterPrev("';' expected");
            }
            cd.members.add(finish(fd));
        } finally {
            leave();
        }
    }

    private void parseThrows(Ast.MethodDecl md) {
        if (accept("throws")) {
            do {
                md.throwsList.add(parseType());
            } while (accept(","));
        }
    }

    private void parseParams(List<Ast.Param> out) {
        expect("(");
        if (!isOp(")")) {
            do {
                var tok = t();
                var mods = parseModifiers();
                var type = parseType();
                var varargs = false;
                if (accept("...")) {
                    varargs = true;
                    type = at(new Ast.ArrayTypeNode(type, 1), type);
                }
                if (is("this")) {
                    next();
                    continue;
                }
                var param = start(new Ast.Param(type, ident()), tok);
                var dims = 0;
                while (isOp("[") && la(1).isOp("]")) {
                    next();
                    next();
                    dims++;
                }
                for (var i = 0; i < dims; i++) param.typeNode = new Ast.ArrayTypeNode(type, 1);
                param.mods = mods;
                param.varargs = varargs;
                out.add(finish(param));
                if (varargs && isOp(",")) throw fail(t(), "')' expected");
            } while (accept(","));
        }
        if (!accept(")")) {
            if (isIdent() || t().kind == Token.IDENT) throw failAfterPrev("',', ')', or '[' expected");
            throw failAfterPrev("')' expected");
        }
    }

    Ast.Block parseBlock() {
        enter();
        try {
            var block = start(new Ast.Block(), t());
            expect("{");
            while (!isOp("}")) {
                if (t().kind == Token.EOF) throw fail(t(), "");
                block.stmts.add(parseBlockStatement());
            }
            next();
            return finish(block);
        } finally {
            leave();
        }
    }

    private Stmt parseBlockStatement() {
        var tok = t();
        if (isTypeDeclStart() || (is("final") || is("abstract") || is("static") || is("strictfp") || isOp("@")) && isLocalTypeAhead()) {
            var mods = parseModifiers();
            var decl = parseTypeDecl(mods, tok);
            return at(new Ast.LocalClass(decl), decl);
        }
        if (is("final") || isOp("@")) {
            var mods = parseModifiers();
            if (isTypeDeclStart()) {
                var decl = parseTypeDecl(mods, tok);
                return at(new Ast.LocalClass(decl), decl);
            }
            var type = parseType();
            var lv = parseLocalVarRest(type, tok);
            lv.mods = mods;
            expectSemi();
            return finish(lv);
        }
        if (isLocalVarDeclAhead()) {
            var type = parseType();
            var lv = parseLocalVarRest(type, tok);
            expectSemi();
            return finish(lv);
        }
        return parseStatement();
    }

    private boolean isLocalTypeAhead() {
        var save = p;
        try {
            parseModifiers();
            return isTypeDeclStart();
        } catch (ParseError e) {
            return false;
        } finally {
            p = save;
        }
    }

    private void expectSemi() {
        if (!accept(";")) throw failAfterPrev("';' expected");
    }

    private boolean isLocalVarDeclAhead() {
        var tok = t();
        if (tok.kind != Token.IDENT) return false;
        if (tok.keyword && !PRIMS.contains(tok.text)) return false;
        if (tok.is("var") && la(1).isIdent()) return true;
        if (tok.is("yield") && !tok.keyword && !(la(1).isOp("=") || la(1).isOp(".") || la(1).isOp("["))) {
            if (!la(1).isIdent()) return false;
        }
        var save = p;
        var saveDepth = depth;
        try {
            var type = parseTypeQuiet();
            if (type == null) return false;
            return isIdent() && (la(1).isOp("=") || la(1).isOp(";") || la(1).isOp(",") || la(1).isOp("[") || la(1).isOp(":"));
        } catch (ParseError e) {
            return false;
        } finally {
            p = save;
            depth = saveDepth;
        }
    }

    private Ast.LocalVar parseLocalVarRest(TypeNode type, Token startTok) {
        var lv = start(new Ast.LocalVar(type), startTok);
        do {
            var dtok = t();
            var d = start(new Ast.Declarator(ident()), dtok);
            while (isOp("[") && la(1).isOp("]")) {
                next();
                next();
                d.dims++;
            }
            if (accept("=")) d.init = isOp("{") ? parseArrayInit() : parseExpr();
            lv.decls.add(finish(d));
        } while (accept(","));
        return lv;
    }

    private Stmt parseStatement() {
        enter();
        try {
            return parseStatementInner();
        } finally {
            leave();
        }
    }

    private Stmt parseStatementInner() {
        var tok = t();
        if (isOp("{")) return parseBlock();
        if (accept(";")) return finish(start(new Ast.Empty(), tok));
        if (tok.kind == Token.IDENT) {
            switch (tok.text) {
                case "if": {
                    next();
                    var cond = parseParExpr();
                    var then = parseSubStatement();
                    Stmt els = null;
                    if (accept("else")) els = parseSubStatement();
                    return finish(start(new Ast.If(cond, then, els), tok));
                }
                case "while": {
                    next();
                    var cond = parseParExpr();
                    var body = parseSubStatement();
                    return finish(start(new Ast.While(cond, body), tok));
                }
                case "do": {
                    next();
                    var body = parseSubStatement();
                    if (!is("while")) throw failAfterPrev("'while' expected");
                    next();
                    var cond = parseParExpr();
                    expectSemi();
                    return finish(start(new Ast.DoWhile(body, cond), tok));
                }
                case "for":
                    return parseFor();
                case "switch": {
                    if (tok.keyword) {
                        next();
                        var sel = parseParExpr();
                        var sw = start(new Ast.Switch(sel), tok);
                        sw.arrow = parseSwitchBody(sw.cases, false);
                        return finish(sw);
                    }
                    break;
                }
                case "return": {
                    next();
                    Expr value = null;
                    if (!isOp(";")) value = parseExpr();
                    expectSemi();
                    return finish(start(new Ast.Return(value), tok));
                }
                case "break": {
                    next();
                    String label = null;
                    if (isIdent()) label = ident();
                    expectSemi();
                    return finish(start(new Ast.Break(label), tok));
                }
                case "continue": {
                    next();
                    String label = null;
                    if (isIdent()) label = ident();
                    expectSemi();
                    return finish(start(new Ast.Continue(label), tok));
                }
                case "throw": {
                    next();
                    var value = parseExpr();
                    expectSemi();
                    return finish(start(new Ast.Throw(value), tok));
                }
                case "try":
                    return parseTry();
                case "synchronized": {
                    next();
                    var lock = parseParExpr();
                    var body = parseBlock();
                    return finish(start(new Ast.Sync(lock, body), tok));
                }
                case "assert": {
                    next();
                    var cond = parseExpr();
                    Expr msg = null;
                    if (accept(":")) msg = parseExpr();
                    expectSemi();
                    return finish(start(new Ast.Assert(cond, msg), tok));
                }
                case "else":
                    throw fail(tok, "'else' without 'if'");
                case "case":
                    throw fail(tok, "orphaned case");
                case "default":
                    if (la(1).isOp(":") || la(1).isOp("->")) throw fail(tok, "orphaned default");
                    break;
                case "catch":
                    throw fail(tok, "'catch' without 'try'");
                case "finally":
                    throw fail(tok, "'finally' without 'try'");
                case "yield":
                    if (!tok.keyword && !la(1).isOp("=") && !la(1).isOp(".") && !la(1).isOp("[") && !la(1).isOp("++") && !la(1).isOp("--") && !la(1).isOp(";")) {
                        next();
                        var value = parseExpr();
                        expectSemi();
                        return finish(start(new Ast.Yield(value), tok));
                    }
                    break;
                case "this":
                case "super":
                    if (la(1).isOp("(")) {
                        next();
                        var cc = start(new Ast.CtorCall(tok.text.equals("super"), null), tok);
                        cc.prefer(t().line, t().col);
                        parseArgs(cc.args);
                        expectSemi();
                        return finish(cc);
                    }
                    break;
                case "int": case "long": case "short": case "byte": case "char": case "boolean": case "float": case "double":
                    if (!la(1).isOp(".") && !la(1).isOp("[")) {
                        var type = parseType();
                        var lv = parseLocalVarRest(type, tok);
                        expectSemi();
                        return finish(lv);
                    }
                    break;
                default:
                    break;
            }
            if (tok.isIdent() && la(1).isOp(":")) {
                next();
                next();
                var body = parseStatement();
                return finish(start(new Ast.Labeled(tok.text, body), tok));
            }
        }
        var expr = parseExpr();
        if (!(expr instanceof Ast.Assign || expr instanceof Ast.IncDec || expr instanceof Ast.Call || expr instanceof Ast.New
            || expr instanceof Ast.Invoke) || expr.parens) {
            diags.error(expr.line, expr.col, expr.endLine == expr.line ? Math.max(expr.endCol, expr.col + 1) : expr.col + 1, "not a statement");
            throw new ParseError();
        }
        if (!accept(";")) throw failAfterPrev("';' expected");
        return finish(start(new Ast.ExprStmt(expr), tok));
    }

    private Stmt parseSubStatement() {
        if (isLocalVarDeclAhead() && !(t().isIdent() && la(1).isOp(":"))) {
            var tok = t();
            var save = p;
            parseType();
            var lv = parseLocalVarRest(new Ast.VarTypeNode(), tok);
            if (isOp(";")) {
                p = save;
                throw fail(tok, "variable declaration not allowed here");
            }
            return lv;
        }
        if (isTypeDeclStart()) throw fail(t(), "class, interface, enum, or record declarations are not allowed here");
        return parseStatement();
    }

    private Expr parseParExpr() {
        expect("(");
        var e = parseExpr();
        expect(")");
        return e;
    }

    private Stmt parseFor() {
        var tok = next();
        expect("(");
        var save = p;
        var saveDepth = depth;
        Ast.Modifiers mods = null;
        try {
            mods = parseModifiers();
            var type = parseTypeQuiet();
            if (type != null && isIdent() && la(1).isOp(":")) {
                var name = ident();
                next();
                var iterable = parseExpr();
                expect(")");
                var fe = start(new Ast.ForEach(type, name, null, iterable), tok);
                fe.mods = mods;
                fe.body = parseSubStatement();
                return finish(fe);
            }
        } catch (ParseError ignored) {
        }
        p = save;
        depth = saveDepth;
        var f = start(new Ast.For(), tok);
        if (!isOp(";")) {
            var itok = t();
            if (is("final") || isOp("@")) {
                var m = parseModifiers();
                var type = parseType();
                var lv = parseLocalVarRest(type, itok);
                lv.mods = m;
                f.init.add(finish(lv));
            } else if (isLocalVarDeclAhead()) {
                var type = parseType();
                f.init.add(finish(parseLocalVarRest(type, itok)));
            } else {
                do {
                    var etok = t();
                    var e = parseExpr();
                    f.init.add(finish(start(new Ast.ExprStmt(e), etok)));
                } while (accept(","));
            }
        }
        expectSemi();
        if (!isOp(";")) f.cond = parseExpr();
        expectSemi();
        if (!isOp(")")) {
            do {
                f.update.add(parseExpr());
            } while (accept(","));
        }
        expect(")");
        f.body = parseSubStatement();
        return finish(f);
    }

    private Stmt parseTry() {
        var tok = next();
        var tr = start(new Ast.Try(), tok);
        if (accept("(")) {
            while (!isOp(")")) {
                var rtok = t();
                if (is("final") || isOp("@") || isLocalVarDeclAhead()) {
                    var mods = parseModifiers();
                    var type = parseType();
                    var lv = start(new Ast.LocalVar(type), rtok);
                    lv.mods = mods;
                    var d = start(new Ast.Declarator(ident()), t());
                    expect("=");
                    d.init = parseExpr();
                    lv.decls.add(finish(d));
                    tr.resources.add(finish(lv));
                } else {
                    var e = parseExpr();
                    tr.resources.add(finish(start(new Ast.ExprStmt(e), rtok)));
                }
                if (!accept(";")) break;
            }
            expect(")");
        }
        tr.body = parseBlock();
        while (is("catch")) {
            var ctok = next();
            var c = start(new Ast.Catch(), ctok);
            expect("(");
            parseModifiers();
            c.types.add(parseType());
            while (accept("|")) c.types.add(parseType());
            c.name = ident();
            expect(")");
            c.body = parseBlock();
            tr.catches.add(finish(c));
        }
        if (accept("finally")) tr.fin = parseBlock();
        if (tr.catches.isEmpty() && tr.fin == null && tr.resources.isEmpty()) {
            diags.error(tok.line, tok.col, tok.col + 3, "'try' without 'catch', 'finally' or resource declarations");
            throw new ParseError();
        }
        return finish(tr);
    }

    private boolean parseSwitchBody(List<Ast.Case> cases, boolean isExpr) {
        expect("{");
        Boolean arrow = null;
        while (!isOp("}")) {
            var tok = t();
            if (tok.kind == Token.EOF) throw fail(tok, "");
            var c = start(new Ast.Case(), tok);
            if (accept("default")) {
                c.isDefault = true;
            } else if (accept("case")) {
                do {
                    if (is("default")) {
                        next();
                        c.isDefault = true;
                        break;
                    }
                    c.labels.add(parseCaseLabel());
                } while (accept(","));
                if (t().is("when") && !t().keyword) {
                    next();
                    c.guard = parseExpr();
                }
            } else {
                throw fail(tok, "orphaned " + tok.text);
            }
            boolean thisArrow;
            if (accept("->")) {
                thisArrow = true;
            } else if (accept(":")) {
                thisArrow = false;
            } else {
                throw failAfterPrev("':' or '->' expected");
            }
            if (arrow == null) {
                arrow = thisArrow;
            } else if (arrow != thisArrow) {
                diags.error(tok.line, tok.col, tok.col + 4, "different case kinds used in the switch");
                throw new ParseError();
            }
            c.isArrow = thisArrow;
            if (thisArrow) {
                var btok = t();
                if (isOp("{")) {
                    c.arrow = parseBlock();
                } else if (is("throw")) {
                    next();
                    var value = parseExpr();
                    expectSemi();
                    c.arrow = finish(start(new Ast.Throw(value), btok));
                } else {
                    var e = parseExpr();
                    if (!isExpr && !(e instanceof Ast.Assign || e instanceof Ast.IncDec || e instanceof Ast.Call || e instanceof Ast.New)) {
                        diags.error(e.line, e.col, Math.max(e.endCol, e.col + 1), "not a statement");
                        throw new ParseError();
                    }
                    expectSemi();
                    c.arrow = isExpr ? e : finish(start(new Ast.ExprStmt(e), btok));
                }
            } else {
                while (!isOp("}") && !is("case") && !(is("default") && (la(1).isOp(":") || la(1).isOp("->")))) {
                    if (t().kind == Token.EOF) throw fail(t(), "");
                    c.body.add(parseBlockStatement());
                }
            }
            cases.add(finish(c));
        }
        next();
        return arrow != null && arrow;
    }

    private Ast.Node parseCaseLabel() {
        var tok = t();
        if (isPatternAhead()) return parsePattern();
        var e = parseTernary();
        if (e instanceof Ast.Literal lit && lit.kind == Ast.Literal.NULL) return e;
        return finish(start(e, tok));
    }

    private boolean isPatternAhead() {
        if (is("final")) return true;
        var save = p;
        var saveDepth = depth;
        try {
            var type = parseTypeQuiet();
            if (type == null) return false;
            if (isIdent() && !(t().is("when") && (la(1).isOp("->") || la(1).isOp(":")))) return true;
            return isOp("(") && type instanceof Ast.NamedType;
        } catch (ParseError e) {
            return false;
        } finally {
            p = save;
            depth = saveDepth;
        }
    }

    private Ast.Pattern parsePattern() {
        enter();
        try {
            var tok = t();
            parseModifiers();
            var type = parseType();
            if (isOp("(")) {
                next();
                var rp = start(new Ast.RecordPat(type), tok);
                if (!isOp(")")) {
                    do {
                        rp.subs.add(parsePattern());
                    } while (accept(","));
                }
                expect(")");
                if (isIdent() && !(t().is("when") && !t().keyword)) {
                    rp.name = ident();
                }
                return finish(rp);
            }
            if (t().isKeyword("_")) {
                next();
                return finish(start(new Ast.TypePat(type, null), tok));
            }
            var name = ident();
            return finish(start(new Ast.TypePat(type, name), tok));
        } finally {
            leave();
        }
    }

    Expr parseExpr() {
        enter();
        try {
            if (isLambdaAhead()) return parseLambda();
            var tok = t();
            var lhs = parseTernary();
            var op = assignOp();
            if (op != null) {
                if (!(lhs instanceof Ast.Name || lhs instanceof Ast.Select || lhs instanceof Ast.Index) || lhs.parens) {
                    if (!(lhs instanceof Ast.Name || lhs instanceof Ast.Select || lhs instanceof Ast.Index)) {
                        diags.error(lhs.line, lhs.col, Math.max(lhs.endCol, lhs.col + 1), "unexpected type\n  required: variable\n  found:    value");
                        throw new ParseError();
                    }
                }
                var optok = t();
                consumeOp(op);
                var rhs = isOp("{") ? parseArrayInitAsError() : parseExpr();
                var assign = finish(start(new Ast.Assign(op, lhs, rhs), tok));
                assign.prefer(optok.line, optok.col);
                return assign;
            }
            return lhs;
        } finally {
            leave();
        }
    }

    private Expr parseArrayInitAsError() {
        throw fail(t(), "illegal start of expression");
    }

    private @Nullable String assignOp() {
        var tok = t();
        if (tok.kind != Token.OP) return null;
        if (tok.text.equals(">")) {
            var a = la(1);
            var b = la(2);
            var c = la(3);
            if (a.isOp(">") && !a.spaceBefore && b.isOp(">") && !b.spaceBefore && c.isOp("=") && !c.spaceBefore) return ">>>=";
            if (a.isOp(">") && !a.spaceBefore && b.isOp("=") && !b.spaceBefore) return ">>=";
            return null;
        }
        return ASSIGN_OPS.contains(tok.text) ? tok.text : null;
    }

    private void consumeOp(String op) {
        if (op.startsWith(">")) {
            var n = op.length();
            for (var i = 0; i < n; i++) {
                if (i > 0 && op.charAt(i) == '=' && t().isOp("==")) break;
                next();
            }
            return;
        }
        next();
    }

    private @Nullable String binaryOp() {
        var tok = t();
        if (tok.kind != Token.OP) return tok.isKeyword("instanceof") ? "instanceof" : null;
        if (tok.text.equals(">")) {
            var a = la(1);
            var b = la(2);
            if (a.isOp(">") && !a.spaceBefore) {
                if (b.isOp(">") && !b.spaceBefore) {
                    if (la(3).isOp("=") && !la(3).spaceBefore) return null;
                    return ">>>";
                }
                if (b.isOp("=") && !b.spaceBefore) return null;
                return ">>";
            }
            if (a.isOp("=") && !a.spaceBefore) return ">=";
            return ">";
        }
        return switch (tok.text) {
            case "||", "&&", "|", "^", "&", "==", "!=", "<", "<=", "<<", "+", "-", "*", "/", "%" -> tok.text;
            default -> null;
        };
    }

    private static int prec(String op) {
        return switch (op) {
            case "||" -> 1;
            case "&&" -> 2;
            case "|" -> 3;
            case "^" -> 4;
            case "&" -> 5;
            case "==", "!=" -> 6;
            case "<", ">", "<=", ">=", "instanceof" -> 7;
            case "<<", ">>", ">>>" -> 8;
            case "+", "-" -> 9;
            case "*", "/", "%" -> 10;
            default -> -1;
        };
    }

    private Expr parseTernary() {
        var tok = t();
        var cond = parseBinary(1);
        if (isOp("?")) {
            var qtok = next();
            var a = isLambdaAhead() ? parseLambda() : parseTernaryOrAssign();
            expect(":");
            var b = isLambdaAhead() ? parseLambda() : parseTernary();
            var c = finish(start(new Ast.Cond(cond, a, b), tok));
            c.prefer(qtok.line, qtok.col);
            return c;
        }
        return cond;
    }

    private Expr parseTernaryOrAssign() {
        return parseExpr();
    }

    private Expr parseBinary(int minPrec) {
        var tok = t();
        var left = parseUnary();
        while (true) {
            var op = binaryOp();
            if (op == null) break;
            var pr = prec(op);
            if (pr < minPrec) break;
            if (op.equals("instanceof")) {
                var itok = next();
                var final1 = accept("final");
                Ast.Pattern pat;
                var ptok = t();
                var ptokIndex = p;
                var type = parseType();
                if (isOp("(")) {
                    p = ptokIndex;
                    pat = parsePattern();
                } else if (isIdent() && !(t().is("when"))) {
                    pat = finish(start(new Ast.TypePat(type, ident()), ptok));
                } else {
                    if (final1) throw fail(t(), "<identifier> expected");
                    pat = finish(start(new Ast.TypePat(type, null), ptok));
                }
                left = finish(start(new Ast.IsPattern(left, pat), tok));
                left.prefer(itok.line, itok.col);
                continue;
            }
            var optok = t();
            consumeOp(op);
            var right = parseBinary(pr + 1);
            left = finish(start(new Ast.Binary(op, left, right), tok));
            left.prefer(optok.line, optok.col);
        }
        return left;
    }

    private Expr parseUnary() {
        enter();
        try {
            var tok = t();
            if (tok.kind == Token.OP) {
                switch (tok.text) {
                    case "+", "-": {
                        next();
                        if (tok.text.equals("-") && (t().kind == Token.INT || t().kind == Token.LONG) && !isPostfixAfterLiteral()) {
                            var lit = next();
                            var v = (Long) lit.value;
                            var value = v == null ? 0L : v;
                            var negated = lit.kind == Token.INT ? (Object) (long) (int) -value : (Object) (-value);
                            if (lit.kind == Token.INT && value == 2147483648L) negated = (long) Integer.MIN_VALUE;
                            var l = finish(start(new Ast.Literal(lit.kind, negated), tok));
                            return parsePostfix(l, tok);
                        }
                        var operand = parseUnary();
                        return finish(start(new Ast.Unary(tok.text, operand), tok));
                    }
                    case "++", "--": {
                        next();
                        var operand = parseUnary();
                        return finish(start(new Ast.IncDec(true, tok.text.equals("++"), operand), tok));
                    }
                    case "!", "~": {
                        next();
                        var operand = parseUnary();
                        return finish(start(new Ast.Unary(tok.text, operand), tok));
                    }
                    case "(": {
                        var cast = tryCast();
                        if (cast != null) return cast;
                        break;
                    }
                    default:
                        break;
                }
            }
            var prim = parsePrimary();
            return parsePostfix(prim, tok);
        } finally {
            leave();
        }
    }

    private boolean isPostfixAfterLiteral() {
        return la(1).isOp(".") || la(1).isOp("[");
    }

    private @Nullable Expr tryCast() {
        var tok = t();
        var save = p;
        var saveDepth = depth;
        next();
        if (t().kind == Token.IDENT && PRIMS.contains(t().text)) {
            var type = parseTypeQuiet();
            if (type != null && isOp(")")) {
                next();
                var operand = parseUnary();
                return finish(start(new Ast.Cast(type, operand), tok));
            }
            p = save;
            depth = saveDepth;
            return null;
        }
        var type = parseTypeQuiet();
        while (type != null && isOp("&")) {
            next();
            if (parseTypeQuiet() == null) type = null;
        }
        if (type != null && isOp(")")) {
            var after = la(1);
            if (canStartCastOperand(after)) {
                next();
                Expr operand = isLambdaAhead() ? parseLambda() : parseUnary();
                return finish(start(new Ast.Cast(type, operand), tok));
            }
        }
        p = save;
        depth = saveDepth;
        return null;
    }

    private static boolean canStartCastOperand(Token tok) {
        if (tok.kind == Token.IDENT) {
            if (!tok.keyword) return !tok.text.equals("instanceof");
            return switch (tok.text) {
                case "this", "super", "new", "true", "false", "null", "switch", "int", "long", "short", "byte", "char",
                     "boolean", "float", "double", "void" -> true;
                default -> false;
            };
        }
        if (tok.kind == Token.OP) return tok.text.equals("(") || tok.text.equals("!") || tok.text.equals("~");
        return tok.kind != Token.EOF;
    }

    private boolean isLambdaAhead() {
        var tok = t();
        if (tok.isIdent() && la(1).isOp("->")) return true;
        if (!tok.isOp("(")) return false;
        var d = 0;
        var i = p;
        while (i < toks.size()) {
            var x = toks.get(i);
            if (x.isOp("(")) d++;
            if (x.isOp(")")) {
                d--;
                if (d == 0) break;
            }
            if (x.kind == Token.EOF || x.isOp(";") || x.isOp("{") || x.isOp("}")) return false;
            i++;
        }
        return i + 1 < toks.size() && toks.get(i + 1).isOp("->");
    }

    private Expr parseLambda() {
        var tok = t();
        var lam = start(new Ast.Lambda(), tok);
        if (isIdent()) {
            var ptok = t();
            lam.params.add(finish(start(new Ast.Param(null, ident()), ptok)));
        } else {
            expect("(");
            if (!isOp(")")) {
                var explicit = !(isIdent() && (la(1).isOp(",") || la(1).isOp(")")));
                lam.explicitTypes = explicit;
                do {
                    var ptok = t();
                    if (explicit) {
                        var mods = parseModifiers();
                        var type = parseType();
                        var varargs = accept("...");
                        if (varargs) type = new Ast.ArrayTypeNode(type, 1);
                        var param = start(new Ast.Param(type instanceof Ast.VarTypeNode ? null : type, ident()), ptok);
                        param.mods = mods;
                        param.varargs = varargs;
                        lam.params.add(finish(param));
                    } else {
                        lam.params.add(finish(start(new Ast.Param(null, ident()), ptok)));
                    }
                } while (accept(","));
                if (lam.params.stream().allMatch(x -> x.typeNode == null)) lam.explicitTypes = false;
            }
            expect(")");
        }
        expect("->");
        if (isOp("{")) {
            lam.blockBody = parseBlock();
        } else {
            lam.exprBody = parseExpr();
        }
        return finish(lam);
    }

    private Expr parsePrimary() {
        var tok = t();
        switch (tok.kind) {
            case Token.INT: {
                next();
                var v = tok.value == null ? 0L : (Long) tok.value;
                if (v == 2147483648L) {
                    diags.error(tok.line, tok.col, tok.col + tok.text.length(), "integer number too large");
                    throw new ParseError();
                }
                return finish(start(new Ast.Literal(Token.INT, v), tok));
            }
            case Token.LONG: {
                next();
                var v = tok.value == null ? 0L : (Long) tok.value;
                if (v == Long.MIN_VALUE && !tok.text.toLowerCase(java.util.Locale.ROOT).startsWith("0")) {
                    diags.error(tok.line, tok.col, tok.col + tok.text.length(), "integer number too large");
                    throw new ParseError();
                }
                return finish(start(new Ast.Literal(Token.LONG, v), tok));
            }
            case Token.FLOAT:
            case Token.DOUBLE:
            case Token.CHAR:
            case Token.STRING:
                next();
                return finish(start(new Ast.Literal(tok.kind, tok.value), tok));
            case Token.OP:
                if (tok.text.equals("(")) {
                    next();
                    var e = parseExpr();
                    expect(")");
                    e.parens = true;
                    return e;
                }
                if (tok.text.equals("{")) throw fail(tok, "illegal start of expression");
                throw fail(tok, "illegal start of expression");
            case Token.IDENT:
                break;
            default:
                throw fail(tok, "illegal start of expression");
        }
        switch (tok.text) {
            case "true", "false":
                if (tok.keyword) {
                    next();
                    return finish(start(new Ast.Literal(Ast.Literal.BOOL, tok.text.equals("true")), tok));
                }
                break;
            case "null":
                next();
                return finish(start(new Ast.Literal(Ast.Literal.NULL, null), tok));
            case "this":
                next();
                if (isOp("(")) throw fail(tok, "call to this must be first statement in constructor");
                return finish(start(new Ast.This(null), tok));
            case "super": {
                next();
                if (isOp("::")) {
                    next();
                    var name = ident();
                    return finish(start(new Ast.MethodRef(finish(start(new Ast.Super(null), tok)), null, name), tok));
                }
                if (!isOp(".")) {
                    if (isOp("(")) throw fail(tok, "call to super must be first statement in constructor");
                    throw failAfterPrev("'.' expected");
                }
                return finish(start(new Ast.Super(null), tok));
            }
            case "new":
                return parseNew(null, tok);
            case "switch": {
                next();
                var sel = parseParExpr();
                var sw = start(new Ast.SwitchExpr(sel), tok);
                parseSwitchBody(sw.cases, true);
                return finish(sw);
            }
            case "int", "long", "short", "byte", "char", "boolean", "float", "double", "void": {
                var type = parseType();
                if (accept("::")) {
                    if (!accept("new")) throw fail(t(), "<identifier> expected");
                    return finish(start(new Ast.MethodRef(null, type, "new"), tok));
                }
                if (isOp(".") && la(1).is("class")) {
                    next();
                    next();
                    return finish(start(new Ast.ClassLit(type), tok));
                }
                throw fail(tok, tok.text.equals("void") ? "illegal start of expression" : "'.class' expected");
            }
            default:
                break;
        }
        if (tok.keyword) {
            if (tok.text.equals("_")) throw fail(tok, "as of release 9, '_' is a keyword, and may not be used as an identifier");
            throw fail(tok, "illegal start of expression");
        }
        if (la(1).isOp("<")) {
            var save = p;
            var saveDepth = depth;
            var type = parseTypeQuiet();
            if (type != null && isOp("::")) {
                next();
                var name = accept("new") ? "new" : ident();
                return finish(start(new Ast.MethodRef(null, type, name), tok));
            }
            p = save;
            depth = saveDepth;
        }
        if (la(1).isOp("[") && la(2).isOp("]")) {
            var save = p;
            var saveDepth = depth;
            var type = parseTypeQuiet();
            if (type != null && isOp("::")) {
                next();
                var name = accept("new") ? "new" : ident();
                return finish(start(new Ast.MethodRef(null, type, name), tok));
            }
            if (type != null && isOp(".") && la(1).is("class")) {
                next();
                next();
                return finish(start(new Ast.ClassLit(type), tok));
            }
            p = save;
            depth = saveDepth;
        }
        var nameTok = t();
        var name = ident();
        if (isOp("(")) {
            var call = start(new Ast.Call(null, name, false), tok);
            call.nameLine = nameTok.line;
            call.nameCol = nameTok.col;
            call.prefer(t().line, t().col);
            parseArgs(call.args);
            return finish(call);
        }
        return finish(start(new Ast.Name(name), tok));
    }

    private Expr parseNew(@Nullable Expr outer, Token tok) {
        next();
        if (isOp("<")) {
            next();
            var d = 1;
            while (d > 0 && t().kind != Token.EOF) {
                if (isOp("<")) d++;
                if (isOp(">")) d--;
                next();
            }
        }
        var ttok = t();
        TypeNode elemType;
        if (ttok.kind == Token.IDENT && PRIMS.contains(ttok.text)) {
            next();
            elemType = finish(start(new Ast.PrimTypeNode(ttok.text), ttok));
        } else {
            var nt = start(new Ast.NamedType(), ttok);
            while (true) {
                while (isOp("@")) {
                    next();
                    qualifiedName();
                }
                nt.names.add(ident());
                var args = new ArrayList<TypeNode>();
                var isDiamond = false;
                if (isOp("<")) {
                    next();
                    if (!isOp(">")) {
                        do {
                            args.add(parseType());
                        } while (accept(","));
                    } else {
                        isDiamond = true;
                    }
                    expectCloseAngle();
                }
                nt.args.add(isDiamond ? diamond() : args);
                if (isOp(".") && la(1).isIdent()) {
                    next();
                    continue;
                }
                break;
            }
            elemType = finish(nt);
        }
        if (isOp("[")) {
            var na = start(new Ast.NewArray(elemType), tok);
            while (isOp("[")) {
                next();
                if (isOp("]")) {
                    next();
                    na.extraDims++;
                    continue;
                }
                if (na.extraDims > 0) throw fail(t(), "']' expected");
                na.dims.add(parseExpr());
                expect("]");
            }
            if (isOp("{")) {
                if (!na.dims.isEmpty()) throw fail(t(), "';' expected");
                na.init = parseArrayInit();
            } else if (na.dims.isEmpty()) {
                throw fail(t(), "array dimension missing");
            }
            return finish(na);
        }
        if (elemType instanceof Ast.PrimTypeNode) throw failAfterPrev("'[' expected");
        var n = start(new Ast.New(elemType), tok);
        n.outer = outer;
        if (!isOp("(")) throw failAfterPrev("'(' or '[' expected");
        parseArgs(n.args);
        if (isOp("{")) {
            var body = start(new Ast.ClassDecl(Ast.K_CLASS, ""), t());
            parseClassBody(body);
            n.anon = body;
        }
        return finish(n);
    }

    private static List<TypeNode> diamond() {
        var list = new ArrayList<TypeNode>();
        list.add(new Ast.WildcardNode(-1, null));
        return list;
    }

    static boolean isDiamond(List<TypeNode> args) {
        return args.size() == 1 && args.get(0) instanceof Ast.WildcardNode w && w.kind == -1;
    }

    Ast.ArrayInit parseArrayInit() {
        enter();
        try {
            var init = start(new Ast.ArrayInit(), t());
            expect("{");
            while (!isOp("}")) {
                init.elems.add(isOp("{") ? parseArrayInit() : parseExpr());
                if (!accept(",")) break;
            }
            expect("}");
            return finish(init);
        } finally {
            leave();
        }
    }

    private void parseArgs(List<Ast.Arg> out) {
        expect("(");
        if (!isOp(")")) {
            do {
                var tok = t();
                var e = parseExpr();
                out.add(finish(start(new Ast.Arg(null, 0, e), tok)));
            } while (accept(","));
        }
        if (!accept(")")) throw failAfterPrev("')' expected");
    }

    private Expr parsePostfix(Expr e, Token startTok) {
        while (true) {
            var tok = t();
            if (tok.isOp(".")) {
                next();
                var n = t();
                if (n.isOp("<")) {
                    var typeArgs = new ArrayList<TypeNode>();
                    next();
                    do {
                        typeArgs.add(parseType());
                    } while (accept(","));
                    expectCloseAngle();
                    var name = ident();
                    var call = start(new Ast.Call(e, name, false), startTok);
                    call.typeArgs.addAll(typeArgs);
                    call.nameLine = tok.line;
                    call.nameCol = tok.col;
                    call.prefer(t().line, t().col);
                    parseArgs(call.args);
                    e = finish(call);
                    continue;
                }
                if (n.is("new")) {
                    e = parseNew(e, startTok);
                    continue;
                }
                if (n.is("this")) {
                    next();
                    e = finish(start(new Ast.This(dotted(e)), startTok));
                    continue;
                }
                if (n.is("class")) {
                    next();
                    e = finish(start(new Ast.ClassLit(toTypeNode(e)), startTok));
                    continue;
                }
                if (n.is("super")) {
                    next();
                    e = finish(start(new Ast.Super(dotted(e)), startTok));
                    continue;
                }
                var name = ident();
                if (isOp("(")) {
                    var call = start(new Ast.Call(e, name, false), startTok);
                    call.nameLine = tok.line;
                    call.nameCol = tok.col;
                    call.prefer(t().line, t().col);
                    parseArgs(call.args);
                    e = finish(call);
                } else {
                    e = finish(start(new Ast.Select(e, name, false), startTok));
                    e.prefer(tok.line, tok.col);
                }
                continue;
            }
            if (tok.isOp("[")) {
                next();
                var ix = start(new Ast.Index(e, false), startTok);
                ix.prefer(tok.line, tok.col);
                ix.args.add(parseExpr());
                expect("]");
                e = finish(ix);
                continue;
            }
            if (tok.isOp("++") || tok.isOp("--")) {
                next();
                e = finish(start(new Ast.IncDec(false, tok.text.equals("++"), e), startTok));
                e.prefer(tok.line, tok.col);
                continue;
            }
            if (tok.isOp("::")) {
                next();
                var name = accept("new") ? "new" : ident();
                e = finish(start(new Ast.MethodRef(e, null, name), startTok));
                continue;
            }
            return e;
        }
    }

    private String dotted(Expr e) {
        if (e instanceof Ast.Name n) return n.name;
        if (e instanceof Ast.Select s) return dotted(s.target) + "." + s.name;
        throw fail(t(), "<identifier> expected");
    }

    private TypeNode toTypeNode(Expr e) {
        var nt = new Ast.NamedType();
        nt.pos = e.pos;
        nt.line = e.line;
        nt.col = e.col;
        for (var part : dotted(e).split("\\.")) {
            nt.names.add(part);
            nt.args.add(new ArrayList<>());
        }
        return finish(nt);
    }

    static Lexer lexer(String src, Diags diags) {
        return new Lexer(src, false, diags);
    }
}
