// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.rust.Ast.*;
import dan200.computercraft.core.lang.rust.RustLexer.Kind;
import dan200.computercraft.core.lang.rust.RustLexer.Token;
import org.jspecify.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class RustParser {
    private static final int MAX_DEPTH = 160;

    private static final Set<String> ITEM_STARTS = Set.of(
        "fn", "struct", "enum", "trait", "impl", "mod", "use", "const", "static", "type", "pub", "extern", "unsafe",
        "union", "macro_rules", "async"
    );

    private static final class TooDeep extends RuntimeException {
        private static final long serialVersionUID = 1L;

        TooDeep() {
            super(null, null, false, false);
        }
    }

    private final List<Token> toks;
    private final Diagnostics diagnostics;
    private int p;
    private int depth;
    private int lastErrorAt = -1;
    private long steps;
    private final long maxSteps;

    RustParser(List<Token> toks, Diagnostics diagnostics) {
        this.toks = new ArrayList<>(toks);
        this.diagnostics = diagnostics;
        maxSteps = 200L * toks.size() + 100_000;
    }

    private Token tok() {
        Languages.checkCancelled();
        if (p >= toks.size()) p = toks.size() - 1;
        if (++steps > maxSteps) {
            diagnostics.error(toks.get(p).start(), toks.get(p).end() + 1, "could not make sense of the code here");
            throw new TooDeep();
        }
        return toks.get(p);
    }

    private Token peekTok(int n) {
        return toks.get(Math.min(p + n, toks.size() - 1));
    }

    private boolean at(String punct) {
        return tok().is(punct);
    }

    private boolean atUnderscore() {
        var t = tok();
        return t.kind() == Kind.IDENT && !t.raw() && t.text().equals("_");
    }

    private boolean atKw(String keyword) {
        return tok().isKeyword(keyword);
    }

    private boolean atEof() {
        return tok().kind() == Kind.EOF;
    }

    private Token next() {
        var t = tok();
        if (t.kind() != Kind.EOF) p++;
        return t;
    }

    private int prevEnd() {
        return p == 0 ? 0 : toks.get(p - 1).end();
    }

    private boolean eat(String punct) {
        if (at(punct)) {
            p++;
            return true;
        }
        return false;
    }

    private boolean eatKw(String keyword) {
        if (atKw(keyword)) {
            p++;
            return true;
        }
        return false;
    }

    private static String describe(Token t) {
        return switch (t.kind()) {
            case EOF -> "<eof>";
            case IDENT -> RustLexer.KEYWORDS.contains(t.text()) && !t.raw() ? "keyword `" + t.text() + "`" : "`" + t.text() + "`";
            case LIFETIME -> "lifetime `'" + t.text() + "`";
            case INT, FLOAT -> "`" + t.text() + "`";
            case STR, BYTE_STR -> "string literal";
            case CHAR, BYTE -> "character literal";
            case PUNCT -> "`" + t.text() + "`";
        };
    }

    private void error(Token at, String message) {
        if (at.start() == lastErrorAt) return;
        lastErrorAt = at.start();
        diagnostics.error(at.start(), Math.max(at.end(), at.start() + 1), message);
    }

    private void errorAfter(int offset, String message) {
        if (tok().start() == lastErrorAt) return;
        lastErrorAt = tok().start();
        diagnostics.error(offset, offset + 1, message);
    }

    private void expect(String text) {
        if (Character.isLetter(text.charAt(0))) {
            if (eatKw(text)) return;
        } else {
            if (eat(text)) return;
            if (splitAt(text)) return;
        }
        error(tok(), "expected `" + text + "`, found " + describe(tok()));
    }

    private boolean splitAt(String punct) {
        var t = tok();
        if (t.kind() != Kind.PUNCT || t.text().length() <= punct.length() || !t.text().startsWith(punct)) return false;
        if (!punct.equals(">") && !punct.equals("<") && !punct.equals("&") && !punct.equals("|") && !punct.equals("=")) return false;
        var rest = t.text().substring(punct.length());
        toks.set(p, new Token(Kind.PUNCT, punct, t.start(), t.start() + punct.length(), BigInteger.ZERO, 0, "", false));
        toks.add(p + 1, new Token(Kind.PUNCT, rest, t.start() + punct.length(), t.end(), BigInteger.ZERO, 0, "", false));
        p++;
        return true;
    }

    private boolean atStart(String punct) {
        var t = tok();
        return t.kind() == Kind.PUNCT && t.text().startsWith(punct);
    }

    private String ident() {
        var t = tok();
        if (t.isIdent()) {
            p++;
            return t.text();
        }
        error(t, "expected identifier, found " + describe(t));
        if (t.kind() == Kind.IDENT) p++;
        return "_error";
    }

    private void enter() {
        if (++depth > MAX_DEPTH) {
            diagnostics.error(tok().start(), tok().end() + 1, "this code is too deeply nested to compile");
            throw new TooDeep();
        }
    }

    private void leave() {
        depth--;
    }

    Crate parseCrate() {
        var attrs = new ArrayList<Attr>();
        var items = new ArrayList<Item>();
        try {
            while (at("#") && peekTok(1).is("!") && peekTok(2).is("[")) {
                p += 2;
                attrs.add(attrBody());
            }
            while (!atEof()) {
                var before = p;
                var item = item(outerAttrs());
                if (item != null) {
                    items.add(item);
                } else {
                    if (at("}")) {
                        error(tok(), "unexpected closing delimiter: `}`");
                    } else {
                        error(tok(), "expected item, found " + describe(tok()));
                    }
                    recoverToItem();
                }
                if (p == before) next();
            }
        } catch (TooDeep ignored) {
        }
        return new Crate(items, attrs);
    }

    private void recoverToItem() {
        var braces = 0;
        while (!atEof()) {
            var t = tok();
            if (t.is("{")) braces++;
            if (t.is("}")) {
                if (braces == 0) {
                    next();
                    return;
                }
                braces--;
                if (braces == 0) {
                    next();
                    return;
                }
            }
            if (braces == 0 && t.is(";")) {
                next();
                return;
            }
            if (braces == 0 && t.kind() == Kind.IDENT && !t.raw() && ITEM_STARTS.contains(t.text()) && t.start() != lastErrorAt) return;
            next();
        }
    }

    private List<Attr> outerAttrs() {
        var attrs = new ArrayList<Attr>();
        while (at("#") && peekTok(1).is("[")) {
            p++;
            attrs.add(attrBody());
        }
        return attrs;
    }

    private Attr attrBody() {
        expect("[");
        var name = new StringBuilder();
        while (tok().kind() == Kind.IDENT) {
            name.append(next().text());
            if (at("::")) {
                next();
                name.append("::");
            } else {
                break;
            }
        }
        var args = new ArrayList<String>();
        if (at("(")) {
            var close = matchingClose(p);
            next();
            var current = new StringBuilder();
            while (p < close) {
                var t = next();
                if (t.is(",")) {
                    if (!current.isEmpty()) args.add(current.toString());
                    current.setLength(0);
                } else if (t.kind() == Kind.STR) {
                    current.append(t.text());
                } else {
                    if (t.is("::")) {
                        current.setLength(0);
                    } else {
                        current.append(t.text());
                    }
                }
            }
            if (!current.isEmpty()) args.add(current.toString());
            expect(")");
        } else if (eat("=")) {
            var t = next();
            args.add(t.text());
        }
        while (!atEof() && !at("]")) next();
        expect("]");
        return new Attr(name.toString(), args);
    }

    private int matchingClose(int open) {
        var depth = 0;
        for (var i = open; i < toks.size(); i++) {
            var t = toks.get(i);
            if (t.kind() != Kind.PUNCT) continue;
            switch (t.text()) {
                case "(", "[", "{" -> depth++;
                case ")", "]", "}" -> {
                    depth--;
                    if (depth == 0) return i;
                }
                default -> {
                }
            }
        }
        return toks.size() - 1;
    }

    private void skipTokenTree() {
        if (!(at("(") || at("[") || at("{"))) return;
        var close = matchingClose(p);
        p = Math.min(close + 1, toks.size() - 1);
    }

    private boolean visibility() {
        if (!atKw("pub")) return false;
        next();
        if (at("(")) {
            var t = peekTok(1);
            if (t.isKeyword("crate") || t.isKeyword("super") || t.isKeyword("self") || t.isKeyword("in")) skipTokenTree();
        }
        return true;
    }

    private @Nullable Item item(List<Attr> attrs) {
        var start = tok().start();
        var pub = visibility();

        if (atKw("use")) {
            next();
            var tree = useTree(new ArrayList<>());
            expect(";");
            return new UseDecl(tree, attrs, pub, start, prevEnd());
        }
        if (atKw("extern") && peekTok(1).isKeyword("crate")) {
            next();
            next();
            ident();
            if (eatKw("as")) ident();
            expect(";");
            return new UseDecl(new UseTree(List.of(), UseKind.GROUP, null, List.of(), start, prevEnd()), attrs, pub, start, prevEnd());
        }
        if (atKw("mod")) {
            next();
            var name = ident();
            if (eat(";")) return new ModDecl(name, null, attrs, pub, start, prevEnd());
            expect("{");
            var items = new ArrayList<Item>();
            while (at("#") && peekTok(1).is("!")) {
                p++;
                attrBody();
            }
            while (!atEof() && !at("}")) {
                var before = p;
                var item = item(outerAttrs());
                if (item != null) {
                    items.add(item);
                } else {
                    error(tok(), "expected item, found " + describe(tok()));
                    recoverToItem();
                }
                if (p == before) next();
            }
            expect("}");
            return new ModDecl(name, items, attrs, pub, start, prevEnd());
        }
        if (atKw("struct")) return structDecl(attrs, pub, start);
        if (atKw("enum")) return enumDecl(attrs, pub, start);
        if (tok().kind() == Kind.IDENT && tok().text().equals("union") && peekTok(1).isIdent()) {
            error(tok(), "unions are not supported");
            next();
            ident();
            generics();
            skipTokenTree();
            return null;
        }
        if (atKw("trait") || (atKw("unsafe") && peekTok(1).isKeyword("trait")) || (atKw("auto") && peekTok(1).isKeyword("trait"))) {
            eatKw("unsafe");
            return traitDecl(attrs, pub, start);
        }
        if (atKw("impl") || (atKw("unsafe") && peekTok(1).isKeyword("impl"))) {
            eatKw("unsafe");
            return implDecl(attrs, pub, start);
        }
        if (atKw("type")) {
            next();
            var name = ident();
            var generics = generics();
            var bounds = eat(":") ? bounds() : List.<Bound>of();
            whereClause(generics);
            TypeExpr type = null;
            if (eat("=")) type = type();
            expect(";");
            return new TypeAliasDecl(name, generics, type, bounds, attrs, pub, start, prevEnd());
        }
        if ((atKw("const") && !peekTok(1).isKeyword("fn") && !peekTok(1).isKeyword("unsafe") && !peekTok(1).is("{")) || atKw("static")) {
            var isStatic = next().text().equals("static");
            var mut = eatKw("mut");
            var nameTok = tok();
            var name = atUnderscore() ? next().text() : ident();
            TypeExpr type = null;
            if (eat(":")) type = type();
            Expr value = null;
            if (eat("=")) value = expr();
            expect(";");
            return new ConstDecl(name, type, value, isStatic, mut, attrs, pub, nameTok.start(), nameTok.end(), start, prevEnd());
        }
        if (tok().kind() == Kind.IDENT && tok().text().equals("macro_rules") && peekTok(1).is("!")) {
            var t = tok();
            next();
            next();
            var name = tok().isIdent() ? next().text() : "_";
            diagnostics.error(t.start(), prevEnd(), "`macro_rules!` is not supported yet: write a function instead");
            skipTokenTree();
            eat(";");
            return new MacroRulesDecl(name, attrs, pub, start, prevEnd());
        }
        if (isFnStart()) return fnDecl(attrs, pub, start, true);
        if (pub) {
            error(tok(), "expected item after visibility, found " + describe(tok()));
        }
        return null;
    }

    private boolean isFnStart() {
        var i = 0;
        while (true) {
            var t = peekTok(i);
            if (t.isKeyword("fn")) return true;
            if (t.isKeyword("const") || t.isKeyword("unsafe") || t.isKeyword("async")) {
                i++;
                continue;
            }
            if (t.isKeyword("extern")) {
                i++;
                if (peekTok(i).kind() == Kind.STR) i++;
                continue;
            }
            return false;
        }
    }

    private UseTree useTree(List<String> prefix) {
        var start = tok().start();
        var path = new ArrayList<>(prefix);
        eat("::");
        while (true) {
            if (at("*")) {
                next();
                return new UseTree(path, UseKind.GLOB, null, List.of(), start, prevEnd());
            }
            if (at("{")) {
                next();
                var children = new ArrayList<UseTree>();
                while (!atEof() && !at("}")) {
                    children.add(useTree(path));
                    if (!eat(",")) break;
                }
                expect("}");
                return new UseTree(path, UseKind.GROUP, null, children, start, prevEnd());
            }
            var t = tok();
            if (t.kind() == Kind.IDENT) {
                next();
                path.add(t.text());
            } else {
                error(t, "expected identifier, found " + describe(t));
                return new UseTree(path, UseKind.SIMPLE, null, List.of(), start, prevEnd());
            }
            if (at("::")) {
                next();
                continue;
            }
            String rename = null;
            if (eatKw("as")) rename = atUnderscore() ? next().text() : ident();
            return new UseTree(path, UseKind.SIMPLE, rename, List.of(), start, prevEnd());
        }
    }

    private FnDecl fnDecl(List<Attr> attrs, boolean pub, int start, boolean requireBody) {
        var isConst = false;
        var isUnsafe = false;
        while (!atKw("fn") && !atEof()) {
            var t = next();
            if (t.isKeyword("const")) isConst = true;
            if (t.isKeyword("unsafe")) isUnsafe = true;
            if (t.isKeyword("async")) diagnostics.error(t.start(), t.end(), "`async fn` is not supported");
            if (t.isKeyword("extern") && tok().kind() == Kind.STR) next();
        }
        expect("fn");
        var nameTok = tok();
        var name = ident();
        var generics = generics();
        expect("(");
        SelfParam self = null;
        var params = new ArrayList<Param>();
        var selfStart = tok().start();
        if (atKw("self") || (atKw("mut") && peekTok(1).isKeyword("self"))) {
            var mut = eatKw("mut");
            next();
            TypeExpr explicit = null;
            if (eat(":")) explicit = type();
            self = new SelfParam(SelfKind.VALUE, mut, explicit, selfStart, prevEnd());
            if (!at(")")) expect(",");
        } else if (at("&") && (peekTok(1).isKeyword("self") || (peekTok(1).isKeyword("mut") && peekTok(2).isKeyword("self"))
            || (peekTok(1).kind() == Kind.LIFETIME && (peekTok(2).isKeyword("self") || (peekTok(2).isKeyword("mut") && peekTok(3).isKeyword("self")))))) {
            next();
            if (tok().kind() == Kind.LIFETIME) next();
            var mut = eatKw("mut");
            next();
            self = new SelfParam(mut ? SelfKind.REF_MUT : SelfKind.REF, false, null, selfStart, prevEnd());
            if (!at(")")) expect(",");
        }
        while (!atEof() && !at(")")) {
            var paramStart = tok().start();
            outerAttrs();
            if (at("...")) {
                error(tok(), "variadic functions are not supported");
                next();
                break;
            }
            var pat = patternNoTopAlt();
            expect(":");
            var type = type();
            params.add(new Param(pat, type, paramStart, prevEnd()));
            if (!eat(",")) break;
        }
        expect(")");
        TypeExpr ret = null;
        if (eat("->")) ret = type();
        whereClause(generics);
        Block body = null;
        if (at("{")) {
            body = block();
        } else if (!eat(";")) {
            error(tok(), "expected one of `->`, `where`, or `{`, found " + describe(tok()));
            recoverToItem();
        }
        return new FnDecl(name, generics, self, params, ret, body, attrs, pub, isConst, isUnsafe, nameTok.start(), nameTok.end(), start, prevEnd());
    }

    private StructDecl structDecl(List<Attr> attrs, boolean pub, int start) {
        next();
        var nameTok = tok();
        var name = ident();
        var generics = generics();
        if (at("(")) {
            var fields = tupleFields();
            whereClause(generics);
            expect(";");
            return new StructDecl(name, generics, StructKind.TUPLE, fields, attrs, pub, nameTok.start(), nameTok.end(), start, prevEnd());
        }
        whereClause(generics);
        if (eat(";")) return new StructDecl(name, generics, StructKind.UNIT, List.of(), attrs, pub, nameTok.start(), nameTok.end(), start, prevEnd());
        var fields = namedFields();
        return new StructDecl(name, generics, StructKind.NAMED, fields, attrs, pub, nameTok.start(), nameTok.end(), start, prevEnd());
    }

    private List<FieldDecl> tupleFields() {
        expect("(");
        var fields = new ArrayList<FieldDecl>();
        while (!atEof() && !at(")")) {
            var fieldStart = tok().start();
            var fieldAttrs = outerAttrs();
            var pub = visibility();
            var type = type();
            fields.add(new FieldDecl(Integer.toString(fields.size()), type, pub, fieldAttrs, fieldStart, prevEnd()));
            if (!eat(",")) break;
        }
        expect(")");
        return fields;
    }

    private List<FieldDecl> namedFields() {
        expect("{");
        var fields = new ArrayList<FieldDecl>();
        while (!atEof() && !at("}")) {
            var fieldStart = tok().start();
            var fieldAttrs = outerAttrs();
            var pub = visibility();
            var name = ident();
            expect(":");
            var type = type();
            fields.add(new FieldDecl(name, type, pub, fieldAttrs, fieldStart, prevEnd()));
            if (!eat(",")) break;
        }
        expect("}");
        return fields;
    }

    private EnumDecl enumDecl(List<Attr> attrs, boolean pub, int start) {
        next();
        var nameTok = tok();
        var name = ident();
        var generics = generics();
        whereClause(generics);
        expect("{");
        var variants = new ArrayList<VariantDecl>();
        while (!atEof() && !at("}")) {
            var variantStart = tok().start();
            var variantAttrs = outerAttrs();
            visibility();
            var variantName = ident();
            var kind = StructKind.UNIT;
            List<FieldDecl> fields = List.of();
            if (at("(")) {
                kind = StructKind.TUPLE;
                fields = tupleFields();
            } else if (at("{")) {
                kind = StructKind.NAMED;
                fields = namedFields();
            }
            Expr discriminant = null;
            if (eat("=")) discriminant = expr();
            variants.add(new VariantDecl(variantName, kind, fields, discriminant, variantAttrs, variantStart, prevEnd()));
            if (!eat(",")) break;
        }
        expect("}");
        return new EnumDecl(name, generics, variants, attrs, pub, nameTok.start(), nameTok.end(), start, prevEnd());
    }

    private TraitDecl traitDecl(List<Attr> attrs, boolean pub, int start) {
        eatKw("auto");
        expect("trait");
        var nameTok = tok();
        var name = ident();
        var generics = generics();
        var supertraits = eat(":") ? bounds() : List.<Bound>of();
        whereClause(generics);
        expect("{");
        var fns = new ArrayList<FnDecl>();
        var types = new ArrayList<AssocTypeDecl>();
        var consts = new ArrayList<ConstDecl>();
        while (!atEof() && !at("}")) {
            var before = p;
            var itemStart = tok().start();
            var itemAttrs = outerAttrs();
            visibility();
            if (atKw("type")) {
                next();
                var typeName = ident();
                var typeGenerics = generics();
                var typeBounds = eat(":") ? bounds() : List.<Bound>of();
                whereClause(typeGenerics);
                TypeExpr deflt = null;
                if (eat("=")) deflt = type();
                expect(";");
                types.add(new AssocTypeDecl(typeName, typeGenerics, typeBounds, deflt, itemStart, prevEnd()));
            } else if (atKw("const") && !peekTok(1).isKeyword("fn")) {
                next();
                var constTok = tok();
                var constName = ident();
                expect(":");
                var type = type();
                Expr value = null;
                if (eat("=")) value = expr();
                expect(";");
                consts.add(new ConstDecl(constName, type, value, false, false, itemAttrs, true, constTok.start(), constTok.end(), itemStart, prevEnd()));
            } else if (isFnStart()) {
                fns.add(fnDecl(itemAttrs, true, itemStart, false));
            } else {
                error(tok(), "expected one of `async`, `const`, `fn`, `type`, or `unsafe`, found " + describe(tok()));
                recoverToItem();
            }
            if (p == before) next();
        }
        expect("}");
        return new TraitDecl(name, generics, supertraits, fns, types, consts, attrs, pub, nameTok.start(), nameTok.end(), start, prevEnd());
    }

    private ImplDecl implDecl(List<Attr> attrs, boolean pub, int start) {
        expect("impl");
        var generics = generics();
        var negative = eat("!");
        var first = type();
        Path trait = null;
        TypeExpr self = first;
        if (eatKw("for")) {
            if (first instanceof PathType pt && pt.qself() == null) {
                trait = pt.path();
            } else {
                diagnostics.error(first.start(), first.end(), "expected a trait, found type");
            }
            self = type();
        }
        whereClause(generics);
        expect("{");
        var fns = new ArrayList<FnDecl>();
        var types = new ArrayList<AssocTypeDecl>();
        var consts = new ArrayList<ConstDecl>();
        while (!atEof() && !at("}")) {
            var before = p;
            var itemStart = tok().start();
            var itemAttrs = outerAttrs();
            var itemPub = visibility();
            if (atKw("type")) {
                next();
                var typeName = ident();
                var typeGenerics = generics();
                expect("=");
                var value = type();
                whereClause(typeGenerics);
                expect(";");
                types.add(new AssocTypeDecl(typeName, typeGenerics, List.of(), value, itemStart, prevEnd()));
            } else if (atKw("const") && !peekTok(1).isKeyword("fn") && !peekTok(1).isKeyword("unsafe")) {
                next();
                var constTok = tok();
                var constName = ident();
                expect(":");
                var type = type();
                expect("=");
                var value = expr();
                expect(";");
                consts.add(new ConstDecl(constName, type, value, false, false, itemAttrs, itemPub, constTok.start(), constTok.end(), itemStart, prevEnd()));
            } else if (isFnStart()) {
                fns.add(fnDecl(itemAttrs, itemPub, itemStart, true));
            } else {
                error(tok(), "expected one of `async`, `const`, `fn`, `type`, or `unsafe`, found " + describe(tok()));
                recoverToItem();
            }
            if (p == before) next();
        }
        expect("}");
        return new ImplDecl(generics, trait, negative, self, fns, types, consts, attrs, pub, start, prevEnd());
    }

    private Generics generics() {
        if (!at("<")) return new Generics(List.of(), new ArrayList<>());
        next();
        var params = new ArrayList<GenericParam>();
        while (!atEof() && !atStart(">")) {
            outerAttrs();
            var paramStart = tok().start();
            if (tok().kind() == Kind.LIFETIME) {
                next();
                if (eat(":")) {
                    while (tok().kind() == Kind.LIFETIME) {
                        next();
                        if (!eat("+")) break;
                    }
                }
            } else if (eatKw("const")) {
                var name = ident();
                expect(":");
                var type = type();
                TypeExpr deflt = null;
                if (eat("=")) {
                    if (at("{")) {
                        skipTokenTree();
                    } else {
                        next();
                    }
                }
                params.add(new GenericParam(name, List.of(), deflt, type, paramStart, prevEnd()));
            } else {
                var name = ident();
                var bounds = eat(":") ? bounds() : List.<Bound>of();
                TypeExpr deflt = null;
                if (eat("=")) deflt = type();
                params.add(new GenericParam(name, bounds, deflt, null, paramStart, prevEnd()));
            }
            if (!eat(",")) break;
        }
        expect(">");
        return new Generics(params, new ArrayList<>());
    }

    private void whereClause(Generics generics) {
        if (!eatKw("where")) return;
        var preds = generics.where();
        while (!atEof() && !at("{") && !at(";") && !at("=")) {
            if (atKw("for")) higherRanked();
            if (tok().kind() == Kind.LIFETIME) {
                next();
                if (eat(":")) {
                    while (tok().kind() == Kind.LIFETIME) {
                        next();
                        if (!eat("+")) break;
                    }
                }
            } else {
                var type = type();
                expect(":");
                var bounds = bounds();
                if (preds instanceof ArrayList<WherePred> list) list.add(new WherePred(type, bounds));
            }
            if (!eat(",")) break;
        }
    }

    private void higherRanked() {
        if (!eatKw("for")) return;
        expect("<");
        while (!atEof() && !atStart(">")) next();
        expect(">");
    }

    private List<Bound> bounds() {
        var bounds = new ArrayList<Bound>();
        while (true) {
            if (tok().kind() == Kind.LIFETIME) {
                next();
            } else if (at("(")) {
                next();
                var inner = bounds();
                expect(")");
                bounds.addAll(inner);
            } else if (at("?") || atKw("for") || at("::") || tok().kind() == Kind.IDENT) {
                var maybe = eat("?");
                if (atKw("for")) higherRanked();
                if (eat("~")) eatKw("const");
                var path = typePath();
                bounds.add(new Bound(path, maybe));
            } else {
                break;
            }
            if (!eat("+")) break;
        }
        return bounds;
    }

    TypeExpr type() {
        enter();
        try {
            return typeInner();
        } finally {
            leave();
        }
    }

    private TypeExpr typeInner() {
        var t = tok();
        var start = t.start();
        if (at("&") || at("&&")) {
            var doubled = at("&&");
            next();
            if (tok().kind() == Kind.LIFETIME) next();
            var mut = eatKw("mut");
            var inner = type();
            TypeExpr ref = new RefType(mut, inner, start, prevEnd());
            if (doubled) ref = new RefType(false, ref, start, prevEnd());
            return ref;
        }
        if (at("*")) {
            next();
            var mut = eatKw("mut");
            if (!mut) eatKw("const");
            var inner = type();
            diagnostics.error(start, prevEnd(), "raw pointers are not supported");
            return new PtrType(mut, inner, start, prevEnd());
        }
        if (at("(")) {
            next();
            var elems = new ArrayList<TypeExpr>();
            var trailingComma = false;
            while (!atEof() && !at(")")) {
                elems.add(type());
                trailingComma = false;
                if (!eat(",")) break;
                trailingComma = true;
            }
            expect(")");
            if (elems.size() == 1 && !trailingComma) return elems.get(0);
            return new TupleType(elems, start, prevEnd());
        }
        if (at("[")) {
            next();
            var elem = type();
            if (eat(";")) {
                var len = expr();
                expect("]");
                return new ArrayType(elem, len, start, prevEnd());
            }
            expect("]");
            return new SliceType(elem, start, prevEnd());
        }
        if (at("!")) {
            next();
            return new NeverType(start, prevEnd());
        }
        if (atUnderscore()) {
            next();
            return new InferType(start, prevEnd());
        }
        if (atKw("impl")) {
            next();
            var implBounds = bounds();
            if (implBounds.isEmpty()) diagnostics.error(start, prevEnd(), "at least one trait must be specified");
            return new ImplTraitType(implBounds, start, prevEnd());
        }
        if (atKw("dyn")) {
            next();
            return new DynTraitType(bounds(), start, prevEnd());
        }
        if (atKw("fn") || atKw("unsafe") || atKw("extern") || atKw("for")) {
            higherRanked();
            eatKw("unsafe");
            if (eatKw("extern") && tok().kind() == Kind.STR) next();
            expect("fn");
            expect("(");
            var params = new ArrayList<TypeExpr>();
            while (!atEof() && !at(")")) {
                if (tok().kind() == Kind.IDENT && peekTok(1).is(":") && !peekTok(1).is("::")) {
                    next();
                    next();
                }
                params.add(type());
                if (!eat(",")) break;
            }
            expect(")");
            TypeExpr ret = null;
            if (eat("->")) ret = type();
            return new FnPtrType(params, ret, start, prevEnd());
        }
        if (at("<")) {
            var qself = qualifiedSelf();
            var path = qualifiedRest(start);
            return new PathType(path, qself, start, prevEnd());
        }
        if (tok().kind() == Kind.IDENT || at("::")) {
            var path = typePath();
            return new PathType(path, null, start, prevEnd());
        }
        error(t, "expected type, found " + describe(t));
        if (!at(")") && !at(">") && !at(",") && !at("{") && !at(";") && !at("=") && !at("]")) next();
        return new InferType(start, prevEnd());
    }

    private QSelf qualifiedSelf() {
        expect("<");
        var self = type();
        Path trait = null;
        if (eatKw("as")) trait = typePath();
        expect(">");
        return new QSelf(self, trait);
    }

    private Path qualifiedRest(int start) {
        var segs = new ArrayList<PathSeg>();
        while (eat("::")) {
            var segStart = tok().start();
            var name = ident();
            List<GenericArg> args = null;
            if (at("<") || (at("::") && peekTok(1).is("<"))) {
                eat("::");
                args = genericArgs();
            }
            segs.add(new PathSeg(name, args, segStart, prevEnd()));
        }
        if (segs.isEmpty()) {
            error(tok(), "expected `::`, found " + describe(tok()));
            segs.add(new PathSeg("{missing}", null, prevEnd(), prevEnd()));
        }
        return new Path(false, segs, start, prevEnd());
    }

    private Path typePath() {
        var start = tok().start();
        var global = eat("::");
        var segs = new ArrayList<PathSeg>();
        while (true) {
            var segStart = tok().start();
            var t = tok();
            String name;
            if (t.kind() == Kind.IDENT) {
                next();
                name = t.text();
            } else {
                error(t, "expected identifier, found " + describe(t));
                name = "_error";
            }
            List<GenericArg> args = null;
            if (at("<") || (at("::") && peekTok(1).is("<"))) {
                eat("::");
                args = genericArgs();
            } else if (at("(") && (name.equals("Fn") || name.equals("FnMut") || name.equals("FnOnce"))) {
                args = fnSugar();
            }
            segs.add(new PathSeg(name, args, segStart, prevEnd()));
            if (at("::") && peekTok(1).kind() == Kind.IDENT) {
                next();
                continue;
            }
            break;
        }
        return new Path(global, segs, start, prevEnd());
    }

    private List<GenericArg> fnSugar() {
        var start = tok().start();
        expect("(");
        var params = new ArrayList<TypeExpr>();
        while (!atEof() && !at(")")) {
            params.add(type());
            if (!eat(",")) break;
        }
        expect(")");
        var args = new ArrayList<GenericArg>();
        args.add(new TypeArg(new TupleType(params, start, prevEnd())));
        var retStart = tok().start();
        TypeExpr ret = eat("->") ? type() : new TupleType(List.of(), retStart, retStart);
        args.add(new AssocArg("Output", ret));
        return args;
    }

    private List<GenericArg> genericArgs() {
        expect("<");
        var args = new ArrayList<GenericArg>();
        while (!atEof() && !atStart(">")) {
            if (tok().kind() == Kind.LIFETIME) {
                next();
            } else if (tok().isIdent() && peekTok(1).is("=") && !peekTok(1).is("==")) {
                var name = next().text();
                next();
                args.add(new AssocArg(name, type()));
            } else if (tok().isIdent() && peekTok(1).is(":") && !peekTok(1).is("::")) {
                next();
                next();
                bounds();
            } else if (tok().kind() == Kind.INT || at("{") || at("-")) {
                args.add(new ConstArg(at("{") ? blockExpr(null) : unary()));
            } else {
                args.add(new TypeArg(type()));
            }
            if (!eat(",")) break;
        }
        expect(">");
        return args;
    }

    Pat pattern() {
        var start = tok().start();
        eat("|");
        var first = patternNoTopAlt();
        if (!at("|")) return first;
        var alts = new ArrayList<Pat>();
        alts.add(first);
        while (eat("|")) alts.add(patternNoTopAlt());
        return new OrPat(alts, start, prevEnd());
    }

    private Pat patternNoTopAlt() {
        enter();
        try {
            var pat = patternAtom();
            if ((at("..=") || at("...") || (at("..") && !peekTok(1).is(")") && !peekTok(1).is("]") && !peekTok(1).is(","))) && isRangeBound(pat)) {
                var inclusive = !next().text().equals("..");
                Expr hi = null;
                if (startsRangeEnd()) hi = rangePatBound();
                var lo = pat instanceof LitPat lp ? lp.lit() : pat instanceof PathPat pp ? new PathExpr(pp.path(), pp.qself(), pp.start(), pp.end())
                    : pat instanceof BindPat bp ? new PathExpr(new Path(false, List.of(new PathSeg(bp.name(), null, bp.start(), bp.end())), bp.start(), bp.end()), null, bp.start(), bp.end())
                    : null;
                return new RangePat(lo, hi, inclusive, pat.start(), prevEnd());
            }
            if (at("..") && isRangeBound(pat) && (peekTok(1).is(")") || peekTok(1).is("]") || peekTok(1).is(","))) {
                next();
                var lo = pat instanceof LitPat lp ? lp.lit() : null;
                return new RangePat(lo, null, false, pat.start(), prevEnd());
            }
            return pat;
        } finally {
            leave();
        }
    }

    private boolean isRangeBound(Pat pat) {
        return pat instanceof LitPat || pat instanceof PathPat || (pat instanceof BindPat bp && bp.isPlain() && Character.isUpperCase(bp.name().charAt(0)));
    }

    private boolean startsRangeEnd() {
        var t = tok();
        return t.kind() == Kind.INT || t.kind() == Kind.FLOAT || t.kind() == Kind.CHAR || t.kind() == Kind.BYTE || t.is("-")
            || (t.kind() == Kind.IDENT && !t.isKeyword("if")) || t.is("::");
    }

    private Expr rangePatBound() {
        var start = tok().start();
        if (at("-") || tok().kind() == Kind.INT || tok().kind() == Kind.FLOAT || tok().kind() == Kind.CHAR || tok().kind() == Kind.BYTE) {
            var neg = eat("-");
            var lit = literal();
            return neg ? new UnaryExpr(UnOp.NEG, lit, start, prevEnd()) : lit;
        }
        var path = exprPath();
        return new PathExpr(path, null, start, prevEnd());
    }

    private Pat patternAtom() {
        var t = tok();
        var start = t.start();
        if (atUnderscore()) {
            next();
            return new WildPat(start, prevEnd());
        }
        if (at("..")) {
            next();
            return new RestPat(start, prevEnd());
        }
        if (at("..=") || at("...")) {
            next();
            var hi = rangePatBound();
            return new RangePat(null, hi, true, start, prevEnd());
        }
        if (at("&") || at("&&")) {
            var doubled = at("&&");
            next();
            var mut = eatKw("mut");
            var inner = patternNoTopAlt();
            Pat ref = new RefPat(mut, inner, start, prevEnd());
            if (doubled) ref = new RefPat(false, ref, start, prevEnd());
            return ref;
        }
        if (at("(")) {
            next();
            var elems = new ArrayList<Pat>();
            var trailingComma = false;
            while (!atEof() && !at(")")) {
                elems.add(pattern());
                trailingComma = false;
                if (!eat(",")) break;
                trailingComma = true;
            }
            expect(")");
            if (elems.size() == 1 && !trailingComma && !(elems.get(0) instanceof RestPat)) return elems.get(0);
            return new TuplePat(elems, start, prevEnd());
        }
        if (at("[")) {
            next();
            var elems = new ArrayList<Pat>();
            while (!atEof() && !at("]")) {
                elems.add(pattern());
                if (!eat(",")) break;
            }
            expect("]");
            return new SlicePat(elems, start, prevEnd());
        }
        if (at("-") || t.kind() == Kind.INT || t.kind() == Kind.FLOAT || t.kind() == Kind.STR || t.kind() == Kind.BYTE_STR
            || t.kind() == Kind.CHAR || t.kind() == Kind.BYTE || t.isKeyword("true") || t.isKeyword("false")) {
            var neg = eat("-");
            var lit = literal();
            Expr e = neg ? new UnaryExpr(UnOp.NEG, lit, start, prevEnd()) : lit;
            return new LitPat(e, start, prevEnd());
        }
        if (atKw("box")) {
            error(t, "box patterns are not supported");
            next();
            return patternNoTopAlt();
        }
        if (atKw("ref") || atKw("mut")) {
            var byRef = eatKw("ref");
            var mut = eatKw("mut");
            var name = ident();
            Pat sub = null;
            if (eat("@")) sub = patternNoTopAlt();
            return new BindPat(name, mut && !byRef, byRef, byRef && mut, sub, start, prevEnd());
        }
        if (at("<")) {
            var qself = qualifiedSelf();
            var path = qualifiedRest(start);
            return pathPatternRest(path, qself, start);
        }
        if (t.kind() == Kind.IDENT || at("::")) {
            if (t.isIdent() && !peekTok(1).is("::") && !peekTok(1).is("(") && !peekTok(1).is("{") && !peekTok(1).is("!")) {
                next();
                Pat sub = null;
                if (eat("@")) sub = patternNoTopAlt();
                return new BindPat(t.text(), false, false, false, sub, start, prevEnd());
            }
            var path = exprPath();
            return pathPatternRest(path, null, start);
        }
        error(t, "expected pattern, found " + describe(t));
        if (!at(")") && !at("]") && !at("}") && !at(",") && !at("=>") && !at("=") && !at("|")) next();
        return new WildPat(start, prevEnd());
    }

    private Pat pathPatternRest(Path path, @Nullable QSelf qself, int start) {
        if (at("(")) {
            next();
            var elems = new ArrayList<Pat>();
            while (!atEof() && !at(")")) {
                elems.add(pattern());
                if (!eat(",")) break;
            }
            expect(")");
            return new TupleStructPat(path, elems, start, prevEnd());
        }
        if (at("{")) {
            next();
            var fields = new ArrayList<FieldPat>();
            var rest = false;
            while (!atEof() && !at("}")) {
                outerAttrs();
                if (at("..")) {
                    next();
                    rest = true;
                    break;
                }
                var fieldStart = tok().start();
                if (atKw("ref") || atKw("mut") || atKw("box")) {
                    var byRef = eatKw("ref");
                    var mut = eatKw("mut");
                    var nameTok = tok();
                    var name = ident();
                    fields.add(new FieldPat(name, new BindPat(name, mut && !byRef, byRef, byRef && mut, null, nameTok.start(), nameTok.end()), true, fieldStart, prevEnd()));
                } else {
                    var nameTok = tok();
                    String name;
                    if (nameTok.kind() == Kind.INT) {
                        name = next().intVal().toString();
                    } else {
                        name = ident();
                    }
                    if (eat(":")) {
                        fields.add(new FieldPat(name, pattern(), false, fieldStart, prevEnd()));
                    } else {
                        fields.add(new FieldPat(name, new BindPat(name, false, false, false, null, nameTok.start(), nameTok.end()), true, fieldStart, prevEnd()));
                    }
                }
                if (!eat(",")) break;
            }
            expect("}");
            return new StructPat(path, fields, rest, start, prevEnd());
        }
        return new PathPat(path, qself, start, prevEnd());
    }

    Block block() {
        enter();
        try {
            var start = tok().start();
            expect("{");
            var stmts = new ArrayList<Stmt>();
            Expr tail = null;
            while (at("#") && peekTok(1).is("!")) {
                p++;
                attrBody();
            }
            while (!atEof() && !at("}")) {
                var before = p;
                if (tail != null) {
                    var prevTail = tail;
                    errorAfter(prevTail.end(), "expected `;`, found " + describe(tok()));
                    stmts.add(new ExprStmt(prevTail, false, prevTail.start(), prevTail.end()));
                    tail = null;
                }
                var stmt = stmt();
                var progressed = p != before;
                if (stmt instanceof ExprStmt es && !es.semi() && (at("}") || !isBlockLike(es.expr()))) {
                    tail = es.expr();
                } else if (stmt != null) {
                    stmts.add(stmt);
                }
                if (!progressed) {
                    error(tok(), "expected statement, found " + describe(tok()));
                    next();
                }
            }
            if (atEof()) {
                diagnostics.error(start, start + 1, "this file contains an unclosed delimiter");
            } else {
                expect("}");
            }
            return new Block(stmts, tail, start, prevEnd());
        } finally {
            leave();
        }
    }

    static boolean isBlockLike(Expr e) {
        return e instanceof BlockExpr || e instanceof IfExpr || e instanceof MatchExpr || e instanceof WhileExpr
            || e instanceof LoopExpr || e instanceof ForExpr;
    }

    private @Nullable Stmt stmt() {
        var start = tok().start();
        if (eat(";")) return new EmptyStmt(start, prevEnd());
        var attrs = outerAttrs();

        if (atKw("let")) {
            next();
            var pat = pattern();
            TypeExpr type = null;
            if (eat(":")) type = type();
            Expr init = null;
            Block els = null;
            if (eat("=")) {
                init = expr();
                if (eatKw("else")) els = block();
            }
            if (!eat(";")) {
                errorAfter(prevEnd(), "expected `;`, found " + describe(tok()));
                if (!at("}") && !atKw("let")) recoverToStmtEnd();
            }
            return new LetStmt(pat, type, init, els, start, prevEnd());
        }

        if (startsItem()) {
            var item = item(attrs);
            if (item != null) return new ItemStmt(item, start, prevEnd());
        }

        var e = statementExpr();
        if (eat(";")) return new ExprStmt(e, true, start, prevEnd());
        return new ExprStmt(e, false, start, prevEnd());
    }

    private void recoverToStmtEnd() {
        var depth = 0;
        while (!atEof()) {
            if (at("{") || at("(") || at("[")) depth++;
            if (at("}") || at(")") || at("]")) {
                if (depth == 0) return;
                depth--;
            }
            if (depth == 0 && at(";")) {
                next();
                return;
            }
            next();
        }
    }

    private boolean startsItem() {
        var t = tok();
        if (t.kind() != Kind.IDENT || t.raw()) return false;
        return switch (t.text()) {
            case "fn", "struct", "enum", "trait", "impl", "mod", "use", "static", "type", "pub", "extern" -> true;
            case "const" -> !peekTok(1).is("{");
            case "unsafe" -> peekTok(1).isKeyword("fn") || peekTok(1).isKeyword("impl") || peekTok(1).isKeyword("trait");
            case "macro_rules" -> peekTok(1).is("!");
            default -> false;
        };
    }

    private Expr statementExpr() {
        if (startsBlockLike()) {
            var e = blockLikeExpr();
            if (at(".") || at("?")) {
                e = postfix(e);
                return binaryRest(e, 0, false);
            }
            return e;
        }
        return expr();
    }

    private boolean startsBlockLike() {
        var t = tok();
        if (t.is("{")) return true;
        if (t.kind() == Kind.LIFETIME && peekTok(1).is(":")) return true;
        return t.isKeyword("if") || t.isKeyword("match") || t.isKeyword("loop") || t.isKeyword("while")
            || t.isKeyword("for") || (t.isKeyword("unsafe") && peekTok(1).is("{")) || (t.isKeyword("const") && peekTok(1).is("{"));
    }

    Expr expr() {
        return assignment(false);
    }

    private Expr exprNoStruct() {
        return assignment(true);
    }

    private Expr assignment(boolean noStruct) {
        enter();
        try {
            var start = tok().start();
            var left = range(noStruct);
            if (at("=")) {
                next();
                var value = assignment(noStruct);
                return new AssignExpr(left, value, start, prevEnd());
            }
            var t = tok();
            if (t.kind() == Kind.PUNCT && t.text().length() >= 2 && t.text().endsWith("=") && !t.text().equals("==")
                && !t.text().equals("!=") && !t.text().equals("<=") && !t.text().equals(">=") && !t.text().equals("..=")) {
                var op = compoundOp(t.text());
                if (op != null) {
                    next();
                    var value = assignment(noStruct);
                    return new CompoundAssignExpr(op, left, value, start, prevEnd());
                }
            }
            return left;
        } finally {
            leave();
        }
    }

    private static @Nullable BinOp compoundOp(String text) {
        return switch (text) {
            case "+=" -> BinOp.ADD;
            case "-=" -> BinOp.SUB;
            case "*=" -> BinOp.MUL;
            case "/=" -> BinOp.DIV;
            case "%=" -> BinOp.REM;
            case "&=" -> BinOp.BIT_AND;
            case "|=" -> BinOp.BIT_OR;
            case "^=" -> BinOp.BIT_XOR;
            case "<<=" -> BinOp.SHL;
            case ">>=" -> BinOp.SHR;
            default -> null;
        };
    }

    private Expr range(boolean noStruct) {
        var start = tok().start();
        if (at("..") || at("..=")) {
            var inclusive = next().text().equals("..=");
            Expr hi = null;
            if (startsExpr(noStruct)) hi = binary(0, noStruct);
            return new RangeExpr(null, hi, inclusive, start, prevEnd());
        }
        var left = binary(0, noStruct);
        if (at("..") || at("..=")) {
            var inclusive = next().text().equals("..=");
            Expr hi = null;
            if (startsExpr(noStruct)) hi = binary(0, noStruct);
            return new RangeExpr(left, hi, inclusive, start, prevEnd());
        }
        return left;
    }

    private boolean startsExpr(boolean noStruct) {
        var t = tok();
        switch (t.kind()) {
            case EOF:
                return false;
            case IDENT:
                return !t.isKeyword("as") && !t.isKeyword("else") && !t.isKeyword("in");
            case PUNCT:
                return switch (t.text()) {
                    case "(", "[", "-", "!", "*", "&", "&&", "|", "||", "::", "<" -> true;
                    case "{" -> !noStruct;
                    default -> false;
                };
            default:
                return true;
        }
    }

    private static int precedence(Token t) {
        if (t.kind() == Kind.IDENT) return t.isKeyword("as") ? 12 : -1;
        if (t.kind() != Kind.PUNCT) return -1;
        return switch (t.text()) {
            case "||" -> 3;
            case "&&" -> 4;
            case "==", "!=", "<", ">", "<=", ">=" -> 5;
            case "|" -> 6;
            case "^" -> 7;
            case "&" -> 8;
            case "<<", ">>" -> 9;
            case "+", "-" -> 10;
            case "*", "/", "%" -> 11;
            default -> -1;
        };
    }

    private static BinOp binOp(String text) {
        return switch (text) {
            case "||" -> BinOp.OR;
            case "&&" -> BinOp.AND;
            case "==" -> BinOp.EQ;
            case "!=" -> BinOp.NE;
            case "<" -> BinOp.LT;
            case ">" -> BinOp.GT;
            case "<=" -> BinOp.LE;
            case ">=" -> BinOp.GE;
            case "|" -> BinOp.BIT_OR;
            case "^" -> BinOp.BIT_XOR;
            case "&" -> BinOp.BIT_AND;
            case "<<" -> BinOp.SHL;
            case ">>" -> BinOp.SHR;
            case "+" -> BinOp.ADD;
            case "-" -> BinOp.SUB;
            case "*" -> BinOp.MUL;
            case "/" -> BinOp.DIV;
            default -> BinOp.REM;
        };
    }

    private Expr binary(int minPrec, boolean noStruct) {
        var left = unaryOrCast(noStruct);
        return binaryRest(left, minPrec, noStruct);
    }

    private Expr binaryRest(Expr leftIn, int minPrec, boolean noStruct) {
        var left = leftIn;
        while (true) {
            var t = tok();
            var prec = precedence(t);
            if (prec < 0 || prec < minPrec) return left;
            if (prec == 12) {
                next();
                var type = typeNoBounds();
                left = new CastExpr(left, type, left.start(), prevEnd());
                continue;
            }
            var opStart = t.start();
            next();
            var op = binOp(t.text());
            var right = binary(prec + 1, noStruct);
            left = new BinaryExpr(op, left, right, opStart, left.start(), prevEnd());
            if (op.isComparison() && precedence(tok()) == 5) {
                error(tok(), "comparison operators cannot be chained");
            }
        }
    }

    private TypeExpr typeNoBounds() {
        return type();
    }

    private Expr unaryOrCast(boolean noStruct) {
        var e = unary(noStruct);
        while (atKw("as")) {
            next();
            var type = typeNoBounds();
            e = new CastExpr(e, type, e.start(), prevEnd());
        }
        return e;
    }

    private Expr unary() {
        return unary(false);
    }

    private Expr unary(boolean noStruct) {
        enter();
        try {
            var t = tok();
            var start = t.start();
            if (at("-")) {
                next();
                return new UnaryExpr(UnOp.NEG, unary(noStruct), start, prevEnd());
            }
            if (at("!")) {
                next();
                return new UnaryExpr(UnOp.NOT, unary(noStruct), start, prevEnd());
            }
            if (at("*")) {
                next();
                return new UnaryExpr(UnOp.DEREF, unary(noStruct), start, prevEnd());
            }
            if (at("&") || at("&&")) {
                var doubled = at("&&");
                next();
                if (atKw("raw") && (peekTok(1).isKeyword("const") || peekTok(1).isKeyword("mut"))) {
                    error(tok(), "raw references are not supported");
                    next();
                    next();
                }
                var mut = eatKw("mut");
                var inner = unary(noStruct);
                Expr ref = new RefExpr(mut, inner, start, prevEnd());
                if (doubled) ref = new RefExpr(false, ref, start, prevEnd());
                return ref;
            }
            var e = primary(noStruct);
            return postfix(e);
        } finally {
            leave();
        }
    }

    private Expr postfix(Expr eIn) {
        var e = eIn;
        while (true) {
            if (at("?")) {
                next();
                e = new TryExpr(e, e.start(), prevEnd());
            } else if (at("(")) {
                var args = callArgs();
                e = new CallExpr(e, args, e.start(), prevEnd());
            } else if (at("[")) {
                next();
                var index = expr();
                expect("]");
                e = new IndexExpr(e, index, e.start(), prevEnd());
            } else if (at(".")) {
                next();
                var t = tok();
                if (t.kind() == Kind.INT) {
                    next();
                    e = new FieldExpr(e, t.intVal().toString(), t.start(), t.end(), e.start(), prevEnd());
                } else if (t.kind() == Kind.FLOAT && t.text().matches("\\d+\\.\\d+")) {
                    next();
                    var text = t.text();
                    var dotIndex = text.indexOf('.');
                    var dot = t.start() + dotIndex;
                    e = new FieldExpr(e, text.substring(0, dotIndex), t.start(), dot, e.start(), dot);
                    e = new FieldExpr(e, text.substring(dotIndex + 1), dot + 1, t.end(), e.start(), t.end());
                } else if (t.isKeyword("await")) {
                    error(t, "`.await` is not supported");
                    next();
                } else {
                    var name = ident();
                    List<GenericArg> turbofish = null;
                    if (at("::") && peekTok(1).is("<")) {
                        next();
                        turbofish = genericArgs();
                    }
                    if (at("(")) {
                        var args = callArgs();
                        e = new MethodCallExpr(e, name, turbofish, args, t.start(), t.end(), e.start(), prevEnd());
                    } else {
                        if (turbofish != null) error(tok(), "field expressions cannot have generic arguments");
                        e = new FieldExpr(e, name, t.start(), t.end(), e.start(), prevEnd());
                    }
                }
            } else {
                return e;
            }
        }
    }

    private List<Expr> callArgs() {
        expect("(");
        var args = new ArrayList<Expr>();
        while (!atEof() && !at(")")) {
            args.add(expr());
            if (!eat(",")) break;
        }
        expect(")");
        return args;
    }

    private LitExpr literal() {
        var t = next();
        return switch (t.kind()) {
            case INT -> new LitExpr(LitKind.INT, t.intVal(), 0, "", false, t.suffix(), t.start(), t.end());
            case FLOAT -> new LitExpr(LitKind.FLOAT, BigInteger.ZERO, t.numVal(), "", false, t.suffix(), t.start(), t.end());
            case STR -> new LitExpr(LitKind.STR, BigInteger.ZERO, 0, t.text(), false, "", t.start(), t.end());
            case BYTE_STR -> new LitExpr(LitKind.BYTE_STR, BigInteger.ZERO, 0, t.text(), false, "", t.start(), t.end());
            case CHAR -> new LitExpr(LitKind.CHAR, t.intVal(), 0, t.text(), false, "", t.start(), t.end());
            case BYTE -> new LitExpr(LitKind.BYTE, t.intVal(), 0, "", false, "", t.start(), t.end());
            case IDENT -> new LitExpr(LitKind.BOOL, BigInteger.ZERO, 0, "", t.text().equals("true"), "", t.start(), t.end());
            default -> {
                error(t, "expected literal, found " + describe(t));
                yield new LitExpr(LitKind.INT, BigInteger.ZERO, 0, "", false, "", t.start(), t.end());
            }
        };
    }

    private @Nullable String label() {
        if (tok().kind() == Kind.LIFETIME && peekTok(1).is(":")) {
            var name = next().text();
            next();
            return name;
        }
        return null;
    }

    private Expr blockLikeExpr() {
        var start = tok().start();
        var label = label();
        if (atKw("if")) {
            if (label != null) error(tok(), "labeled `if` is not supported");
            return ifExpr();
        }
        if (atKw("match")) return matchExpr();
        if (atKw("loop")) {
            next();
            var body = block();
            return new LoopExpr(body, label, start, prevEnd());
        }
        if (atKw("while")) {
            next();
            var cond = condition();
            var body = block();
            return new WhileExpr(cond, body, label, start, prevEnd());
        }
        if (atKw("for")) {
            next();
            var pat = pattern();
            if (!eatKw("in")) error(tok(), "missing `in` in `for` loop");
            var iter = exprNoStruct();
            var body = block();
            return new ForExpr(pat, iter, body, label, start, prevEnd());
        }
        if (atKw("unsafe") || atKw("const")) {
            next();
            var block = block();
            return new BlockExpr(block, label, true, start, prevEnd());
        }
        return blockExpr(label);
    }

    private Expr blockExpr(@Nullable String label) {
        var start = tok().start();
        var block = block();
        return new BlockExpr(block, label, false, start, prevEnd());
    }

    private Expr ifExpr() {
        var start = tok().start();
        expect("if");
        var cond = condition();
        var then = block();
        Expr els = null;
        if (eatKw("else")) {
            if (atKw("if")) {
                els = ifExpr();
            } else if (at("{")) {
                els = blockExpr(null);
            } else {
                error(tok(), "expected `{`, found " + describe(tok()));
            }
        }
        return new IfExpr(cond, then, els, start, prevEnd());
    }

    private Expr condition() {
        var start = tok().start();
        var left = conditionPart();
        while (at("&&")) {
            var opStart = tok().start();
            next();
            var right = conditionPart();
            left = new BinaryExpr(BinOp.AND, left, right, opStart, start, prevEnd());
        }
        if (at("||")) {
            var opStart = tok().start();
            next();
            var right = binary(3, true);
            left = new BinaryExpr(BinOp.OR, left, right, opStart, start, prevEnd());
        }
        return left;
    }

    private Expr conditionPart() {
        var start = tok().start();
        if (atKw("let")) {
            next();
            var pat = pattern();
            expect("=");
            var value = binary(5, true);
            return new LetExpr(pat, value, start, prevEnd());
        }
        return binary(5, true);
    }

    private Expr matchExpr() {
        var start = tok().start();
        expect("match");
        var scrutinee = exprNoStruct();
        expect("{");
        var arms = new ArrayList<Arm>();
        while (!atEof() && !at("}")) {
            var before = p;
            var armStart = tok().start();
            outerAttrs();
            var pat = pattern();
            Expr guard = null;
            if (eatKw("if")) guard = expr();
            if (!eat("=>")) {
                error(tok(), "expected one of `=>`, `if`, or `|`, found " + describe(tok()));
                recoverToStmtEnd();
                if (at(",") || p == before) next();
                continue;
            }
            Expr body;
            if (startsBlockLike()) {
                body = blockLikeExpr();
                if (at(".") || at("?")) {
                    body = binaryRest(postfix(body), 0, false);
                }
                eat(",");
            } else {
                body = expr();
                if (!eat(",") && !at("}")) {
                    error(tok(), "expected one of `,`, `.`, `?`, `}`, or an operator, found " + describe(tok()));
                }
            }
            arms.add(new Arm(pat, guard, body, armStart, prevEnd()));
        }
        expect("}");
        return new MatchExpr(scrutinee, arms, start, prevEnd());
    }

    private Expr primary(boolean noStruct) {
        var t = tok();
        var start = t.start();
        switch (t.kind()) {
            case INT, FLOAT, STR, BYTE_STR, CHAR, BYTE:
                return literal();
            case LIFETIME:
                if (peekTok(1).is(":")) return blockLikeExpr();
                error(t, "expected expression, found " + describe(t));
                next();
                return new ErrorExpr(start, prevEnd());
            case EOF:
                error(t, "expected expression, found end of file");
                return new ErrorExpr(start, start);
            default:
                break;
        }
        if (t.isKeyword("true") || t.isKeyword("false")) return literal();
        if (at("(")) {
            next();
            var elems = new ArrayList<Expr>();
            var trailingComma = false;
            while (!atEof() && !at(")")) {
                elems.add(expr());
                trailingComma = false;
                if (!eat(",")) break;
                trailingComma = true;
            }
            expect(")");
            if (elems.size() == 1 && !trailingComma) return new ParenExpr(elems.get(0), start, prevEnd());
            return new TupleExpr(elems, start, prevEnd());
        }
        if (at("[")) {
            next();
            if (at("]")) {
                next();
                return new ArrayExpr(List.of(), start, prevEnd());
            }
            var first = expr();
            if (eat(";")) {
                var count = expr();
                expect("]");
                return new ArrayRepeatExpr(first, count, start, prevEnd());
            }
            var elems = new ArrayList<Expr>();
            elems.add(first);
            while (eat(",")) {
                if (at("]")) break;
                elems.add(expr());
            }
            expect("]");
            return new ArrayExpr(elems, start, prevEnd());
        }
        if (startsBlockLike()) return blockLikeExpr();
        if (at("|") || at("||") || atKw("move") || (atKw("async") && (peekTok(1).is("|") || peekTok(1).isKeyword("move")))) {
            return closure();
        }
        if (atKw("return")) {
            next();
            Expr value = null;
            if (startsExpr(noStruct) && !at(";") && !at("}")) value = expr();
            return new ReturnExpr(value, start, prevEnd());
        }
        if (atKw("break")) {
            next();
            String label = null;
            if (tok().kind() == Kind.LIFETIME) label = next().text();
            Expr value = null;
            if (startsExpr(noStruct) && !at(";") && !at("}") && !at(",")) value = expr();
            return new BreakExpr(label, value, start, prevEnd());
        }
        if (atKw("continue")) {
            next();
            String label = null;
            if (tok().kind() == Kind.LIFETIME) label = next().text();
            return new ContinueExpr(label, start, prevEnd());
        }
        if (atKw("let")) {
            error(t, "expected expression, found `let` statement");
            next();
            var pat = pattern();
            expect("=");
            var value = expr();
            return new LetExpr(pat, value, start, prevEnd());
        }
        if (atKw("yield") || atKw("async") || atKw("await")) {
            error(t, "`" + t.text() + "` is not supported");
            next();
            return new ErrorExpr(start, prevEnd());
        }
        if (at("<")) {
            var qself = qualifiedSelf();
            var path = qualifiedRest(start);
            return new PathExpr(path, qself, start, prevEnd());
        }
        if (t.kind() == Kind.IDENT || at("::")) {
            if (t.kind() == Kind.IDENT && !t.raw() && RustLexer.KEYWORDS.contains(t.text()) && !t.text().equals("self")
                && !t.text().equals("Self") && !t.text().equals("crate") && !t.text().equals("super")) {
                error(t, "expected expression, found keyword `" + t.text() + "`");
                next();
                return new ErrorExpr(start, prevEnd());
            }
            var path = exprPath();
            if (at("!") && !peekTok(1).is("=") && path.segs().size() >= 1) {
                return macroCall(path, start);
            }
            if (at("{") && !noStruct && looksLikeStructLiteral()) return structLiteral(path, start);
            return new PathExpr(path, null, start, prevEnd());
        }
        error(t, "expected expression, found " + describe(t));
        if (!at(")") && !at("]") && !at("}") && !at(";") && !at(",")) next();
        return new ErrorExpr(start, prevEnd());
    }

    private boolean looksLikeStructLiteral() {
        var a = peekTok(1);
        var b = peekTok(2);
        if (a.is("}")) return true;
        if (a.is("..")) return true;
        if ((a.isIdent() || a.kind() == Kind.INT) && (b.is(":") || b.is(",") || b.is("}"))) return true;
        return false;
    }

    private Path exprPath() {
        var start = tok().start();
        var global = eat("::");
        var segs = new ArrayList<PathSeg>();
        while (true) {
            var segStart = tok().start();
            var t = tok();
            String name;
            if (t.kind() == Kind.IDENT) {
                next();
                name = t.text();
            } else {
                error(t, "expected identifier, found " + describe(t));
                name = "_error";
            }
            List<GenericArg> args = null;
            if (at("::") && peekTok(1).is("<")) {
                next();
                args = genericArgs();
            }
            segs.add(new PathSeg(name, args, segStart, prevEnd()));
            if (at("::") && peekTok(1).kind() == Kind.IDENT) {
                next();
                continue;
            }
            break;
        }
        return new Path(global, segs, start, prevEnd());
    }

    private Expr structLiteral(Path path, int start) {
        expect("{");
        var fields = new ArrayList<FieldInit>();
        Expr base = null;
        while (!atEof() && !at("}")) {
            outerAttrs();
            if (at("..")) {
                next();
                if (!at("}")) base = expr();
                break;
            }
            var fieldStart = tok().start();
            var nameTok = tok();
            String name;
            if (nameTok.kind() == Kind.INT) {
                name = next().intVal().toString();
            } else {
                name = ident();
            }
            if (eat(":")) {
                fields.add(new FieldInit(name, expr(), false, fieldStart, prevEnd()));
            } else {
                var path1 = new Path(false, List.of(new PathSeg(name, null, nameTok.start(), nameTok.end())), nameTok.start(), nameTok.end());
                fields.add(new FieldInit(name, new PathExpr(path1, null, nameTok.start(), nameTok.end()), true, fieldStart, prevEnd()));
            }
            if (!eat(",")) break;
        }
        expect("}");
        return new StructExpr(path, fields, base, start, prevEnd());
    }

    private Expr closure() {
        var start = tok().start();
        var move = false;
        if (eatKw("async")) error(toks.get(p - 1), "async closures are not supported");
        if (eatKw("move")) move = true;
        var params = new ArrayList<ClosureParam>();
        if (!eat("||")) {
            expect("|");
            while (!atEof() && !at("|")) {
                outerAttrs();
                var pat = patternNoTopAlt();
                TypeExpr type = null;
                if (eat(":")) type = type();
                params.add(new ClosureParam(pat, type));
                if (!eat(",")) break;
            }
            expect("|");
        }
        TypeExpr ret = null;
        Expr body;
        if (eat("->")) {
            ret = type();
            body = blockExpr(null);
        } else {
            body = expr();
        }
        return new ClosureExpr(params, ret, body, move, start, prevEnd());
    }

    private Expr macroCall(Path path, int start) {
        var nameTok = toks.get(p - 1);
        expect("!");
        var name = path.last();
        var open = tok();
        if (!(open.is("(") || open.is("[") || open.is("{"))) {
            error(open, "expected one of `(`, `[`, or `{`, found " + describe(open));
            return new ErrorExpr(start, prevEnd());
        }
        var close = matchingClose(p);
        var closeText = open.is("(") ? ")" : open.is("[") ? "]" : "}";
        try {
            return switch (name) {
                case "println", "print", "eprintln", "eprint", "format", "panic", "format_args", "unreachable", "todo", "unimplemented" ->
                    formatMacro(name, nameTok.start(), start, null, closeText);
                case "write", "writeln" -> {
                    next();
                    var target = expr();
                    if (!eat(",") && !at(closeText)) error(tok(), "expected `,`, found " + describe(tok()));
                    yield formatMacroRest(name, nameTok.start(), start, target, closeText);
                }
                case "vec" -> vecMacro(start, closeText);
                case "assert", "debug_assert" -> assertMacro(AssertKind.ASSERT, 1, start, closeText);
                case "assert_eq", "debug_assert_eq" -> assertMacro(AssertKind.ASSERT_EQ, 2, start, closeText);
                case "assert_ne", "debug_assert_ne" -> assertMacro(AssertKind.ASSERT_NE, 2, start, closeText);
                case "matches" -> {
                    next();
                    var e = expr();
                    expect(",");
                    var pat = pattern();
                    Expr guard = null;
                    if (eatKw("if")) guard = expr();
                    eat(",");
                    expect(closeText);
                    yield new MatchesMacro(e, pat, guard, start, prevEnd());
                }
                case "dbg" -> {
                    next();
                    var args = new ArrayList<Expr>();
                    while (!atEof() && !at(closeText)) {
                        args.add(expr());
                        if (!eat(",")) break;
                    }
                    expect(closeText);
                    yield new DbgMacro(args, start, prevEnd());
                }
                case "line" -> {
                    p = Math.min(close + 1, toks.size() - 1);
                    var line = diagnostics.line(start);
                    yield new LitExpr(LitKind.INT, BigInteger.valueOf(line), 0, "", false, "u32", start, prevEnd());
                }
                case "column" -> {
                    p = Math.min(close + 1, toks.size() - 1);
                    yield new LitExpr(LitKind.INT, BigInteger.valueOf(diagnostics.column(start)), 0, "", false, "u32", start, prevEnd());
                }
                case "file" -> {
                    p = Math.min(close + 1, toks.size() - 1);
                    yield new LitExpr(LitKind.STR, BigInteger.ZERO, 0, "main.rs", false, "", start, prevEnd());
                }
                case "stringify" -> {
                    var text = new StringBuilder();
                    for (var i = p + 1; i < close; i++) {
                        var tk = toks.get(i);
                        if (!text.isEmpty() && needsSpace(toks.get(i - 1), tk)) text.append(' ');
                        text.append(tk.kind() == Kind.STR ? "\"" + tk.text() + "\"" : diagnostics.source().substring(tk.start(), tk.end()));
                    }
                    p = Math.min(close + 1, toks.size() - 1);
                    yield new LitExpr(LitKind.STR, BigInteger.ZERO, 0, text.toString(), false, "", start, prevEnd());
                }
                case "concat" -> {
                    next();
                    var text = new StringBuilder();
                    while (!atEof() && !at(closeText)) {
                        var neg = eat("-");
                        var lit = literal();
                        if (neg) text.append('-');
                        switch (lit.kind()) {
                            case STR -> text.append(lit.strVal());
                            case INT -> text.append(lit.intVal());
                            case FLOAT -> text.append(diagnostics.source(), lit.start(), lit.end());
                            case CHAR -> text.append(lit.strVal());
                            case BOOL -> text.append(lit.boolVal());
                            default -> error(toks.get(p - 1), "cannot concatenate a byte string literal");
                        }
                        if (!eat(",")) break;
                    }
                    expect(closeText);
                    yield new LitExpr(LitKind.STR, BigInteger.ZERO, 0, text.toString(), false, "", start, prevEnd());
                }
                default -> {
                    diagnostics.error(path.start(), nameTok.end() + 1, "cannot find macro `" + name + "` in this scope");
                    p = Math.min(close + 1, toks.size() - 1);
                    yield new ErrorExpr(start, prevEnd());
                }
            };
        } finally {
            if (p <= close) p = Math.min(close + 1, toks.size() - 1);
        }
    }

    private static boolean needsSpace(Token prev, Token t) {
        if (t.kind() == Kind.PUNCT && (t.is(",") || t.is(";") || t.is(")") || t.is("]") || t.is(".") || t.is("("))) return false;
        if (prev.kind() == Kind.PUNCT && (prev.is("(") || prev.is("[") || prev.is(".") || prev.is("!") || prev.is("&"))) return false;
        return true;
    }

    private Expr formatMacro(String name, int nameStart, int start, @Nullable Expr target, String closeText) {
        next();
        return formatMacroRest(name, nameStart, start, target, closeText);
    }

    private FormatMacro formatMacroRest(String name, int nameStart, int start, @Nullable Expr target, String closeText) {
        var kind = switch (name) {
            case "println" -> FormatKind.PRINTLN;
            case "print" -> FormatKind.PRINT;
            case "eprintln" -> FormatKind.EPRINTLN;
            case "eprint" -> FormatKind.EPRINT;
            case "format" -> FormatKind.FORMAT;
            case "panic" -> FormatKind.PANIC;
            case "write" -> FormatKind.WRITE;
            case "writeln" -> FormatKind.WRITELN;
            case "unreachable" -> FormatKind.UNREACHABLE;
            case "todo" -> FormatKind.TODO;
            case "unimplemented" -> FormatKind.UNIMPLEMENTED;
            default -> FormatKind.FORMAT_ARGS;
        };
        LitExpr format = null;
        var args = new ArrayList<Expr>();
        var names = new ArrayList<@Nullable String>();
        if (!at(closeText)) {
            if (tok().kind() == Kind.STR) {
                format = literal();
            } else {
                var e = expr();
                diagnostics.error(e.start(), e.end(), "format argument must be a string literal");
            }
            while (eat(",")) {
                if (at(closeText)) break;
                if (tok().isIdent() && peekTok(1).is("=") && !peekTok(1).is("==")) {
                    names.add(next().text());
                    next();
                } else {
                    names.add(null);
                }
                args.add(expr());
            }
        }
        expect(closeText);
        return new FormatMacro(kind, target, format, args, names, nameStart, start, prevEnd());
    }

    private Expr vecMacro(int start, String closeText) {
        next();
        if (at(closeText)) {
            next();
            return new VecMacro(List.of(), null, null, start, prevEnd());
        }
        var first = expr();
        if (eat(";")) {
            var count = expr();
            expect(closeText);
            return new VecMacro(List.of(), first, count, start, prevEnd());
        }
        var elems = new ArrayList<Expr>();
        elems.add(first);
        while (eat(",")) {
            if (at(closeText)) break;
            elems.add(expr());
        }
        expect(closeText);
        return new VecMacro(elems, null, null, start, prevEnd());
    }

    private Expr assertMacro(AssertKind kind, int operands, int start, String closeText) {
        next();
        var args = new ArrayList<Expr>();
        for (var i = 0; i < operands; i++) {
            if (i > 0) expect(",");
            args.add(expr());
        }
        FormatMacro message = null;
        if (eat(",") && !at(closeText)) {
            var msgStart = tok().start();
            var format = tok().kind() == Kind.STR ? literal() : null;
            if (format == null) {
                var e = expr();
                diagnostics.error(e.start(), e.end(), "format argument must be a string literal");
            }
            var margs = new ArrayList<Expr>();
            var names = new ArrayList<@Nullable String>();
            while (eat(",")) {
                if (at(closeText)) break;
                if (tok().isIdent() && peekTok(1).is("=") && !peekTok(1).is("==")) {
                    names.add(next().text());
                    next();
                } else {
                    names.add(null);
                }
                margs.add(expr());
            }
            message = new FormatMacro(FormatKind.FORMAT, null, format, margs, names, msgStart, msgStart, prevEnd());
        }
        expect(closeText);
        return new AssertMacro(kind, args, message, start, prevEnd());
    }
}
