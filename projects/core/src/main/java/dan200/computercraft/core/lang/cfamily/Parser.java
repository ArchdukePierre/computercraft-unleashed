// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.cfamily.Ast.Decl;
import dan200.computercraft.core.lang.cfamily.Ast.Expr;
import dan200.computercraft.core.lang.cfamily.Ast.Stmt;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

final class Parser {
    static final int MAX_DEPTH = 400;

    private static final Set<String> C_KEYWORDS = Set.of(
        "auto", "break", "case", "char", "const", "continue", "default", "do", "double", "else", "enum", "extern",
        "float", "for", "goto", "if", "inline", "int", "long", "register", "restrict", "return", "short", "signed",
        "sizeof", "static", "struct", "switch", "typedef", "union", "unsigned", "void", "volatile", "while",
        "_Alignas", "_Alignof", "_Atomic", "_Bool", "_Complex", "_Generic", "_Imaginary", "_Noreturn",
        "_Static_assert", "_Thread_local", "__attribute__", "__attribute", "__typeof__", "__typeof", "typeof",
        "typeof_unqual", "__asm__", "__asm", "asm", "__inline", "__inline__", "__restrict", "__restrict__", "__const",
        "__volatile__", "__volatile", "__signed__", "__signed", "__extension__", "__int128", "__builtin_va_arg",
        "__builtin_offsetof", "__alignof__", "__alignof", "__label__", "__thread", "__declspec", "static_assert",
        "alignof", "alignas", "thread_local", "nullptr", "__auto_type", "__builtin_types_compatible_p", "_Float128",
        "__float128", "constexpr"
    );

    private static final Set<String> CPP_KEYWORDS = Set.of(
        "alignas", "alignof", "asm", "auto", "bool", "break", "case", "catch", "char", "char8_t", "char16_t",
        "char32_t", "class", "concept", "const", "consteval", "constexpr", "constinit", "const_cast", "continue",
        "co_await", "co_return", "co_yield", "decltype", "default", "delete", "do", "double", "dynamic_cast", "else",
        "enum", "explicit", "export", "extern", "false", "float", "for", "friend", "goto", "if", "inline", "int",
        "long", "mutable", "namespace", "new", "noexcept", "nullptr", "operator", "private", "protected", "public",
        "register", "reinterpret_cast", "requires", "return", "short", "signed", "sizeof", "static",
        "static_assert", "static_cast", "struct", "switch", "template", "this", "thread_local", "throw", "true",
        "try", "typedef", "typeid", "typename", "union", "unsigned", "using", "virtual", "void", "volatile",
        "wchar_t", "while", "__attribute__", "__attribute", "__typeof__", "__typeof", "__asm__", "__asm", "__inline",
        "__inline__", "__restrict", "__restrict__", "__const", "__volatile__", "__volatile", "__signed__", "__signed",
        "__extension__", "__int128", "__builtin_va_arg", "__builtin_offsetof", "__alignof__", "__alignof",
        "__thread", "__declspec", "_Alignas", "_Alignof", "_Atomic", "_Bool", "_Complex", "_Noreturn",
        "_Static_assert", "_Thread_local", "__builtin_types_compatible_p", "_Float128", "__float128"
    );

    private static final Set<String> TYPE_KEYWORDS = Set.of(
        "void", "char", "short", "int", "long", "float", "double", "signed", "unsigned", "_Bool", "bool", "_Complex",
        "__int128", "wchar_t", "char8_t", "char16_t", "char32_t", "__signed__", "__signed", "_Float128", "__float128"
    );

    private final List<Token> toks;
    private int p;
    private final Diags diags;
    private final boolean cpp;
    private final Set<String> keywords;
    private final PScope global;
    private PScope scope;
    private int depth;
    private int tentative;
    private boolean pendingGt;
    private boolean noGt;
    private int uids;
    private final ArrayList<DelayedClass> delayed = new ArrayList<>();
    private int classDepth;
    private final ArrayList<String> classNames = new ArrayList<>();
    private final Set<String> knownTemplates = new HashSet<>();
    private final java.util.List<String> injectedTemplates = new ArrayList<>();
    private boolean nextClassIsTemplate;

    private static final class DelayedBody {
        final Ast.FuncDef def;
        final PScope scope;
        final List<String> classNames;

        DelayedBody(Ast.FuncDef def, PScope scope, List<String> classNames) {
            this.def = def;
            this.scope = scope;
            this.classNames = classNames;
        }
    }

    private static final class DelayedInit {
        final Ast.Declarator decl;
        final int start;
        final int end;
        final boolean braces;
        final PScope scope;

        DelayedInit(Ast.Declarator decl, int start, int end, boolean braces, PScope scope) {
            this.decl = decl;
            this.start = start;
            this.end = end;
            this.braces = braces;
            this.scope = scope;
        }
    }

    private static final class DelayedClass {
        final List<DelayedBody> bodies = new ArrayList<>();
        final List<DelayedInit> inits = new ArrayList<>();
    }

    Parser(List<Token> input, Diags diags, boolean cpp) {
        this.diags = diags;
        this.cpp = cpp;
        this.keywords = cpp ? CPP_KEYWORDS : C_KEYWORDS;
        this.toks = new ArrayList<>(input.size());
        for (var t : input) {
            if (t.kind == Token.Kind.IDENT && cpp) {
                var alt = switch (t.text) {
                    case "and" -> "&&";
                    case "or" -> "||";
                    case "not" -> "!";
                    case "bitand" -> "&";
                    case "bitor" -> "|";
                    case "xor" -> "^";
                    case "compl" -> "~";
                    case "and_eq" -> "&=";
                    case "or_eq" -> "|=";
                    case "xor_eq" -> "^=";
                    case "not_eq" -> "!=";
                    default -> null;
                };
                if (alt != null) {
                    toks.add(t.withText(Token.Kind.PUNCT, alt));
                    continue;
                }
            }
            if (t.kind == Token.Kind.IDENT && keywords.contains(t.text)) t.id = 1;
            toks.add(t);
        }
        global = new PScope(null, "", false, true);
        scope = global;
        global.declare("__builtin_va_list", PScope.TYPE);
        global.declare("__int128_t", PScope.TYPE);
        global.declare("__uint128_t", PScope.TYPE);
        if (cpp) {
            global.declare("std", PScope.NAMESPACE);
            global.members.put("std", new PScope(global, "std", false, true));
        }
    }

    private Token peek() {
        if (pendingGt) return gtToken();
        return toks.get(p);
    }

    private Token gtToken() {
        var t = toks.get(p);
        var g = t.withText(Token.Kind.PUNCT, ">");
        g.col = t.col + 1;
        return g;
    }

    private Token peek(int n) {
        if (pendingGt) {
            if (n == 0) return gtToken();
            n--;
            p++;
            var t = peekRaw(n);
            p--;
            return t;
        }
        return peekRaw(n);
    }

    private Token peekRaw(int n) {
        Languages.checkCancelled();
        var i = Math.min(p + n, toks.size() - 1);
        return toks.get(i);
    }

    private Token next() {
        Languages.checkCancelled();
        if (pendingGt) {
            var g = gtToken();
            pendingGt = false;
            p++;
            return g;
        }
        var t = toks.get(p);
        if (t.kind != Token.Kind.EOF) p++;
        return t;
    }

    private Token prev() {
        return toks.get(Math.max(0, p - 1));
    }

    private boolean is(String s) {
        var t = peek();
        return (t.kind == Token.Kind.PUNCT || t.kind == Token.Kind.IDENT) && t.text.equals(s);
    }

    private boolean isAt(int n, String s) {
        var t = peek(n);
        return (t.kind == Token.Kind.PUNCT || t.kind == Token.Kind.IDENT) && t.text.equals(s);
    }

    private boolean isKw(Token t, String kw) {
        return t.id == 1 && t.text.equals(kw);
    }

    private boolean isKw(String kw) {
        return isKw(peek(), kw);
    }

    private boolean accept(String s) {
        if (is(s)) {
            next();
            return true;
        }
        return false;
    }

    private boolean isIdent(Token t) {
        return t.kind == Token.Kind.IDENT && t.id != 1;
    }

    private boolean atEof() {
        return peek().kind == Token.Kind.EOF;
    }

    private void errorAfterPrev(String msg) {
        var t = prev();
        var col = t.col + Math.max(1, t.text.length());
        if (t.kind == Token.Kind.EOF || p == 0) {
            diags.error(peek(), msg);
            return;
        }
        diags.error(t.line, col, col + 1, msg);
    }

    private void expect(String s, String msg) {
        if (accept(s)) return;
        if (s.equals(">") && is(">>")) {
            next();
            p--;
            pendingGt = true;
            p++;
            return;
        }
        errorAfterPrevOrHere(msg);
        throw new SyntaxError();
    }

    private void errorAfterPrevOrHere(String msg) {
        var t = peek();
        if (msg.startsWith("expected ';'") || msg.startsWith("expected ')'") || msg.startsWith("expected ']'")) {
            errorAfterPrev(msg);
        } else {
            diags.error(t, msg);
        }
    }

    static final class SyntaxError extends RuntimeException {
        private static final long serialVersionUID = 1L;

        SyntaxError() {
            super(null, null, false, false);
        }
    }

    private SyntaxError error(Token t, String msg) {
        diags.error(t, msg);
        return new SyntaxError();
    }

    private void enter() {
        if (++depth > MAX_DEPTH) {
            depth = 0;
            diags.fatal(peek(), "too deeply nested");
        }
    }

    private void leave() {
        depth--;
    }

    private int mark() {
        return p;
    }

    private void reset(int m, boolean gt) {
        p = m;
        pendingGt = gt;
    }

    private int uid() {
        return ++uids;
    }

    private void recover(boolean inBlock) {
        var depthParen = 0;
        var depthBrace = 0;
        pendingGt = false;
        while (!atEof()) {
            var t = peek();
            if (t.is("(") || t.is("[")) {
                depthParen++;
            } else if (t.is(")") || t.is("]")) {
                if (depthParen > 0) depthParen--;
            } else if (t.is("{")) {
                depthBrace++;
            } else if (t.is("}")) {
                if (depthBrace == 0) {
                    if (!inBlock) next();
                    return;
                }
                depthBrace--;
                if (depthBrace == 0 && depthParen == 0) {
                    next();
                    if (is(";")) next();
                    return;
                }
            } else if (t.is(";") && depthParen == 0 && depthBrace == 0) {
                next();
                return;
            }
            next();
        }
    }

    private void push(PScope s) {
        scope = s;
    }

    private PScope pushBlock() {
        var s = new PScope(scope, "", false, false);
        scope = s;
        return s;
    }

    private void pop(PScope old) {
        scope = old;
    }

    private void declare(Ast.@Nullable Name name, int kind) {
        if (tentative > 0 || name == null) return;
        if (name.parts.size() != 1) return;
        scope.declare(name.id(), kind);
    }

    private int kindOf(Ast.Name name) {
        if (name.parts.isEmpty()) return 0;
        if (name.decltypeQual != null && name.parts.size() == 1) return PScope.DEPENDENT_TYPE;
        PScope s = name.global ? global : null;
        for (var i = 0; i < name.parts.size() - 1; i++) {
            var part = name.parts.get(i);
            PScope found;
            if (s == null) {
                if (name.decltypeQual != null) return 0;
                var k = scope.lookup(part.id);
                if (k == PScope.DEPENDENT_TYPE || k == PScope.TEMPLATE_TEMPLATE_PARAM) return dependentMember(name, i);
                found = scope.findScope(part.id);
            } else {
                var k = s.lookupHere(part.id, 0);
                if (k == PScope.DEPENDENT_TYPE) return dependentMember(name, i);
                found = s.memberScope(part.id, 0);
            }
            if (found == null) {
                return dependentMember(name, i);
            }
            if (found.dependent && i + 1 < name.parts.size()) {
                var k = found.lookupHere(name.parts.get(i + 1).id, 0);
                if (k != 0 && i + 1 == name.parts.size() - 1) return k;
            }
            s = found;
        }
        var lastId = name.last().id;
        if (s == null) return scope.lookup(lastId);
        var k = s.lookupHere(lastId, 0);
        if (k == 0 && name.parts.size() >= 2 && name.parts.get(name.parts.size() - 2).id.equals(lastId)) {
            return PScope.VALUE;
        }
        return k;
    }

    private int dependentMember(Ast.Name name, int qualIndex) {
        var last = name.last();
        if (last.targs != null) return PScope.CLASS_TEMPLATE;
        return 0;
    }

    private boolean isTypeKind(int k) {
        return k == PScope.TYPE || k == PScope.DEPENDENT_TYPE;
    }

    private boolean isTemplateKind(int k) {
        return k == PScope.CLASS_TEMPLATE || k == PScope.FUNC_TEMPLATE || k == PScope.VAR_TEMPLATE
            || k == PScope.TEMPLATE_TEMPLATE_PARAM || k == PScope.CONCEPT;
    }

    Ast.Unit parseUnit() {
        var unit = new Ast.Unit();
        while (!atEof()) {
            var before = p;
            try {
                var d = parseExternalDecl();
                if (d != null) unit.decls.add(d);
            } catch (SyntaxError e) {
                recover(false);
            }
            if (p == before) next();
        }
        return unit;
    }

    private @Nullable Decl parseExternalDecl() {
        var t = peek();
        if (t.is(";")) {
            next();
            return new Ast.Empty(t);
        }
        if (t.is("}")) {
            next();
            diags.error(t, "extraneous closing brace ('}')");
            return null;
        }
        if (t.kind == Token.Kind.IDENT && t.text.equals("__pragma_pack")) return parsePragmaPack();
        if (cpp) {
            if (isKw("namespace") || isKw("inline") && isKw(peek(1), "namespace")) return parseNamespace();
            if (isKw("template")) return parseTemplate();
            if (isKw("using")) return parseUsing();
            if (isKw("extern") && peek(1).kind == Token.Kind.STRING) return parseLinkage();
            if (isKw("export")) {
                next();
                return parseExternalDecl();
            }
            if (isKw("concept")) return parseConceptTail(t, null);
        } else if (isKw("extern") && peek(1).kind == Token.Kind.STRING) {
            return parseLinkage();
        }
        if (isKw("_Static_assert") || isKw("static_assert")) return parseStaticAssert();
        if (isKw("asm") || isKw("__asm__") || isKw("__asm")) {
            throw error(t, "inline assembly is not supported");
        }
        return parseDeclaration(true, false);
    }

    private Decl parsePragmaPack() {
        var t = next();
        var value = 0;
        var push = false;
        if (accept("(")) {
            while (!is(")") && !atEof() && !is(";")) {
                var x = next();
                if (x.text.equals("push")) {
                    push = true;
                    if (value == 0) value = -2;
                } else if (x.text.equals("pop")) {
                    value = -1;
                } else if (x.kind == Token.Kind.NUMBER) {
                    var lit = Literals.parseInteger(x.text);
                    if (lit != null) value = (int) lit.value;
                }
            }
            accept(")");
        }
        accept(";");
        return new Ast.PragmaPack(t, value, push);
    }

    private Decl parseLinkage() {
        var t = next();
        var lang = next();
        if (accept("{")) {
            var g = new Ast.Group(t);
            while (!is("}") && !atEof()) {
                var before = p;
                try {
                    var d = parseExternalDecl();
                    if (d != null) g.decls.add(d);
                } catch (SyntaxError e) {
                    recover(true);
                }
                if (p == before) next();
            }
            expect("}", "expected '}'");
            return g;
        }
        var g = new Ast.Group(t);
        var d = parseExternalDecl();
        if (d != null) g.decls.add(d);
        if (lang.text.isEmpty()) return g;
        return g;
    }

    private Decl parseStaticAssert() {
        var t = next();
        expect("(", "expected '(' after 'static_assert'");
        var condStart = p;
        var cond = parseAssignExpr();
        var condText = sourceText(condStart, p);
        String msg = null;
        if (accept(",")) {
            var s = parseStringLiteral();
            msg = s == null ? "" : unitsToString(s.units);
        }
        expect(")", "expected ')'");
        expectSemi("expected ';' after static_assert");
        var sa = new Ast.StaticAssert(t, cond, msg);
        sa.condText = condText;
        return sa;
    }

    private String sourceText(int from, int to) {
        var sb = new StringBuilder();
        for (var i = from; i < to && i < toks.size(); i++) {
            var t = toks.get(i);
            if (i > from && t.spaceBefore) sb.append(' ');
            sb.append(t.text);
        }
        return sb.toString();
    }

    private void expectSemi(String msg) {
        if (accept(";")) return;
        errorAfterPrev(msg);
        throw new SyntaxError();
    }

    static String unitsToString(long[] units) {
        var sb = new StringBuilder();
        for (var u : units) sb.append((char) (u & 0xFF));
        return sb.toString();
    }

    private Decl parseNamespace() {
        var t = peek();
        var inline = false;
        if (isKw("inline")) {
            next();
            inline = true;
        }
        next();
        skipAttributes();
        String name = null;
        var nested = new ArrayList<String>();
        if (isIdent(peek())) {
            name = next().text;
            while (is("::")) {
                next();
                accept("inline");
                if (!isIdent(peek())) throw error(peek(), "expected namespace name");
                nested.add(next().text);
            }
        }
        if (name != null && is("=")) {
            next();
            var target = parseName(false);
            expectSemi("expected ';' after namespace name");
            var alias = new Ast.NamespaceAlias(t, name, target);
            var targetScope = scopeOfName(target);
            if (tentative == 0) {
                scope.declare(name, PScope.NAMESPACE);
                if (targetScope != null) scope.members.put(name, targetScope);
            }
            return alias;
        }
        skipAttributes();
        var ns = new Ast.Namespace(t, name);
        ns.inline = inline;
        ns.nested.addAll(nested);
        expect("{", "expected '{'");
        var old = scope;
        var names = new ArrayList<String>();
        if (name != null) names.add(name);
        names.addAll(nested);
        PScope s = scope;
        if (names.isEmpty()) {
            var anon = s.members.get("(anonymous)");
            if (anon == null) {
                anon = new PScope(s, "(anonymous)", false, true);
                s.members.put("(anonymous)", anon);
                s.usings.add(anon);
            }
            s = anon;
        }
        for (var n : names) {
            var inner = s.members.get(n);
            if (inner == null || !inner.isNamespace) {
                inner = new PScope(s, n, false, true);
                s.members.put(n, inner);
            }
            s.declare(n, PScope.NAMESPACE);
            if (inline && !s.usings.contains(inner)) s.usings.add(inner);
            s = inner;
        }
        push(s);
        try {
            while (!is("}") && !atEof()) {
                var before = p;
                try {
                    var d = parseExternalDecl();
                    if (d != null) ns.decls.add(d);
                } catch (SyntaxError e) {
                    recover(true);
                }
                if (p == before) next();
            }
        } finally {
            pop(old);
        }
        expect("}", "expected '}'");
        return ns;
    }

    private @Nullable PScope scopeOfName(Ast.Name name) {
        PScope s = name.global ? global : null;
        for (var part : name.parts) {
            s = s == null ? scope.findScope(part.id) : s.memberScope(part.id, 0);
            if (s == null) return null;
        }
        return s;
    }

    private Decl parseUsing() {
        var t = next();
        if (isKw("namespace")) {
            next();
            var name = parseName(false);
            expectSemi("expected ';' after namespace name");
            var target = scopeOfName(name);
            if (target != null && tentative == 0 && !scope.usings.contains(target)) scope.usings.add(target);
            return new Ast.UsingDirective(t, name);
        }
        if (isIdent(peek()) && (isAt(1, "=") || isAt(1, "[[") || peek(1).is("__attribute__"))) {
            var nameTok = next();
            skipAttributes();
            expect("=", "expected '='");
            var type = parseTypeName();
            expectSemi("expected ';' after alias declaration");
            if (tentative == 0) {
                scope.declare(nameTok.text, PScope.TYPE);
                var target = typeScope(type);
                if (target != null) scope.members.put(nameTok.text, target);
            }
            return new Ast.Alias(nameTok, nameTok.text, type);
        }
        var typename = false;
        if (isKw("typename")) {
            next();
            typename = true;
        }
        if (isKw("enum")) {
            next();
            var name = parseName(false);
            expectSemi("expected ';' after using declaration");
            var u = new Ast.UsingDecl(t, name);
            u.isEnum = true;
            return u;
        }
        var name = parseName(false);
        var pack = accept("...");
        var more = new ArrayList<Ast.Name>();
        while (accept(",")) {
            if (isKw("typename")) next();
            more.add(parseName(false));
            if (accept("...")) pack = true;
        }
        expectSemi("expected ';' after using declaration");
        var u = new Ast.UsingDecl(t, name);
        u.typename = typename;
        u.pack = pack;
        u.more.addAll(more);
        for (var m : more) {
            if (tentative == 0 && (m.parts.size() >= 2 || m.global)) {
                var k = kindOf(m);
                if (k != 0) {
                    scope.declare(m.id(), k);
                } else if (!scope.names.containsKey(m.id())) {
                    scope.declare(m.id(), PScope.VALUE);
                }
            }
        }
        if (tentative == 0 && (name.parts.size() >= 2 || name.global)) {
            var k = kindOf(name);
            if (typename && k == 0) k = PScope.TYPE;
            if (k != 0) {
                scope.declare(name.id(), k);
            } else if (!scope.names.containsKey(name.id())) {
                scope.declare(name.id(), PScope.VALUE);
            }
            var ms = scopeOfName(name);
            if (ms != null) scope.members.put(name.id(), ms);
        }
        return u;
    }

    private @Nullable PScope typeScope(Ast.TypeName type) {
        var spec = type.spec;
        if (spec.typeName != null && type.decl.parts.isEmpty()) return scopeOfName(spec.typeName);
        return null;
    }

    private Decl parseTemplate() {
        var t = next();
        if (!is("<")) {
            var d = parseDeclaration(true, false);
            var td = new Ast.TemplateDecl(t, List.of(), d);
            td.instantiation = true;
            return td;
        }
        next();
        var old = scope;
        var tscope = new PScope(scope, "", false, false);
        tscope.dependent = true;
        tscope.templateParams = true;
        push(tscope);
        try {
            var params = new ArrayList<Ast.TemplateParam>();
            if (!is(">")) {
                do {
                    params.add(parseTemplateParam());
                } while (accept(","));
            }
            expect(">", "expected '>'");
            if (isKw("requires")) skipRequiresClause();
            if (isKw("concept")) return parseConceptTail(t, params);
            Decl d;
            if (isKw("template")) {
                d = parseTemplate();
            } else if (isKw("using")) {
                d = parseUsing();
                if (d instanceof Ast.Alias a && tentative == 0) {
                    old.declare(a.name, PScope.CLASS_TEMPLATE);
                    var target = tscope.members.get(a.name);
                    if (target != null) old.members.put(a.name, target);
                    knownTemplates.add(a.name);
                }
            } else {
                nextClassIsTemplate = !params.isEmpty();
                try {
                    d = parseDeclaration(true, params.isEmpty());
                } finally {
                    nextClassIsTemplate = false;
                }
            }
            var td = new Ast.TemplateDecl(t, params, d);
            td.uid = uid();
            if (tentative == 0) {
                for (var e : tscope.names.entrySet()) {
                    var isParam = false;
                    for (var tp : params) {
                        if (e.getKey().equals(tp.name)) isParam = true;
                    }
                    if (isParam) continue;
                    var k = e.getValue();
                    var prev = old.names.get(e.getKey());
                    if (prev != null && (prev == PScope.CLASS_TEMPLATE || prev == PScope.FUNC_TEMPLATE || prev == PScope.VAR_TEMPLATE) && params.isEmpty()) continue;
                    if (k == PScope.TYPE) k = params.isEmpty() ? PScope.TYPE : PScope.CLASS_TEMPLATE;
                    if (k == PScope.VALUE && !params.isEmpty()) {
                        k = d instanceof Ast.SimpleDecl sd && isVariableTemplate(sd) ? PScope.VAR_TEMPLATE : PScope.FUNC_TEMPLATE;
                    }
                    old.declare(e.getKey(), k);
                    knownTemplates.add(e.getKey());
                }
                for (var e : tscope.members.entrySet()) {
                    var existing = old.members.get(e.getKey());
                    if (existing == null) old.members.put(e.getKey(), e.getValue());
                }
            }
            return td;
        } finally {
            pop(old);
        }
    }

    private boolean isVariableTemplate(Ast.SimpleDecl sd) {
        for (var d : sd.decls) {
            if (d.funcPart() == null) return true;
        }
        return false;
    }

    private void skipRequiresClause() {
        next();
        var save = noGt;
        noGt = true;
        try {
            parseRequiresPrimary();
            while (is("&&") || is("||")) {
                next();
                parseRequiresPrimary();
            }
        } finally {
            noGt = save;
        }
    }

    private void parseRequiresPrimary() {
        if (is("(")) {
            skipBalanced("(", ")");
            return;
        }
        if (isKw("requires")) {
            parsePrimary();
            return;
        }
        parsePostfixExpr();
    }

    private Decl parseConceptTail(Token t, @Nullable List<Ast.TemplateParam> params) {
        if (isKw("concept")) next();
        var name = next();
        expect("=", "expected '='");
        var save = noGt;
        noGt = false;
        try {
            parseConstraintExpr();
        } finally {
            noGt = save;
        }
        expectSemi("expected ';' after concept");
        if (tentative == 0) {
            var s = scope.parent != null && params != null ? scope.parent : scope;
            s.declare(name.text, PScope.CONCEPT);
        }
        return new Ast.Concept(t, name.text);
    }

    private void parseConstraintExpr() {
        parseCondExpr();
    }

    private Ast.TemplateParam parseTemplateParam() {
        var t = peek();
        if (isKw("template")) {
            next();
            expect("<", "expected '<'");
            var inner = new ArrayList<Ast.TemplateParam>();
            var old = scope;
            push(new PScope(scope, "", false, false));
            try {
                if (!is(">")) {
                    do {
                        inner.add(parseTemplateParam());
                    } while (accept(","));
                }
                expect(">", "expected '>'");
            } finally {
                pop(old);
            }
            if (!(isKw("class") || isKw("typename"))) throw error(peek(), "expected 'class' or 'typename'");
            next();
            var pack = accept("...");
            String name = null;
            if (isIdent(peek())) name = next().text;
            var tp = new Ast.TemplateParam(t, 'T', name);
            tp.pack = pack;
            tp.templateParams = inner;
            if (accept("=")) tp.defaultTemplate = parseName(false);
            if (name != null && tentative == 0) scope.declare(name, PScope.TEMPLATE_TEMPLATE_PARAM);
            return tp;
        }
        if (isKw("typename") || isKw("class")) {
            var save = mark();
            next();
            var pack = accept("...");
            if (isIdent(peek()) && (isAt(1, ",") || isAt(1, ">") || isAt(1, "=") || isAt(1, ">>"))
                || !isIdent(peek()) && (is(",") || is(">") || is("=") || is(">>"))) {
                String name = null;
                if (isIdent(peek())) name = next().text;
                var tp = new Ast.TemplateParam(t, 't', name);
                tp.pack = pack;
                if (accept("=")) tp.defaultType = parseTypeName();
                if (name != null && tentative == 0) scope.declare(name, PScope.DEPENDENT_TYPE);
                return tp;
            }
            reset(save, false);
        }
        if (isIdent(peek())) {
            var save = mark();
            var saveGt = pendingGt;
            var n = parseNameNoThrow();
            if (n != null && kindOf(n) == PScope.CONCEPT) {
                var pack = accept("...");
                String name = null;
                if (isIdent(peek())) name = next().text;
                var tp = new Ast.TemplateParam(t, 't', name);
                tp.pack = pack;
                if (accept("=")) tp.defaultType = parseTypeName();
                if (name != null && tentative == 0) scope.declare(name, PScope.DEPENDENT_TYPE);
                return tp;
            }
            reset(save, saveGt);
        }
        var spec = parseDeclSpec(false, false);
        var d = parseDeclarator(false, true);
        var tp = new Ast.TemplateParam(t, 'v', d.name == null ? null : d.name.id());
        tp.pack = d.pack;
        tp.valueType = new Ast.TypeName(spec, d);
        if (accept("=")) {
            var save = noGt;
            noGt = true;
            try {
                tp.defaultValue = parseCondExpr();
            } finally {
                noGt = save;
            }
        }
        if (tp.name != null && tentative == 0) scope.declare(tp.name, PScope.VALUE);
        return tp;
    }

    private Ast.@Nullable Name parseNameNoThrow() {
        diags.muted++;
        tentative++;
        try {
            return parseName(true);
        } catch (SyntaxError e) {
            return null;
        } finally {
            diags.muted--;
            tentative--;
        }
    }

    private boolean isAttributeStart() {
        return isKw("__attribute__") || isKw("__attribute") || is("[") && isAt(1, "[") || isKw("__declspec")
            || isKw("alignas") || isKw("_Alignas");
    }

    private void skipAttributes() {
        while (true) {
            if (isKw("__attribute__") || isKw("__attribute")) {
                next();
                skipBalanced("(", ")");
            } else if (is("[") && isAt(1, "[")) {
                skipBalanced("[", "]");
            } else if (isKw("__declspec")) {
                next();
                skipBalanced("(", ")");
            } else {
                return;
            }
        }
    }

    private void parseAttributes(List<Ast.Attr> out) {
        while (true) {
            if (isKw("__attribute__") || isKw("__attribute")) {
                next();
                expect("(", "expected '('");
                expect("(", "expected '('");
                while (!is(")") && !atEof()) {
                    if (accept(",")) continue;
                    var nameTok = next();
                    var name = nameTok.text.replace("__", "");
                    var args = new ArrayList<Expr>();
                    if (is("(")) {
                        next();
                        while (!is(")") && !atEof()) {
                            if (accept(",")) continue;
                            if (peek().kind == Token.Kind.IDENT && (isAt(1, ",") || isAt(1, ")"))) {
                                var id = next();
                                args.add(new Ast.Ident(Ast.Name.of(id, id.text)));
                                continue;
                            }
                            args.add(parseAssignExpr());
                        }
                        expect(")", "expected ')'");
                    }
                    out.add(new Ast.Attr(name, args));
                }
                expect(")", "expected ')'");
                expect(")", "expected ')'");
            } else if (is("[") && isAt(1, "[")) {
                next();
                next();
                while (!(is("]") && isAt(1, "]")) && !atEof()) {
                    if (accept(",")) continue;
                    var nameTok = next();
                    var name = nameTok.text;
                    if (accept("::")) name = next().text;
                    var args = new ArrayList<Expr>();
                    if (is("(")) skipBalanced("(", ")");
                    out.add(new Ast.Attr(name, args));
                }
                next();
                next();
            } else if (isKw("__declspec")) {
                next();
                skipBalanced("(", ")");
            } else {
                return;
            }
        }
    }

    private void skipBalanced(String open, String close) {
        if (!is(open)) {
            throw error(peek(), "expected '" + open + "'");
        }
        var openTok = next();
        var d = 1;
        while (d > 0) {
            if (atEof()) {
                diags.error(peek(), "expected '" + close + "'");
                diags.note(openTok, "to match this '" + open + "'");
                throw new SyntaxError();
            }
            var t = next();
            if (t.is(open)) {
                d++;
            } else if (t.is(close)) {
                d--;
            }
        }
    }

    private boolean startsDeclaration() {
        var t = peek();
        if (t.id == 1) {
            switch (t.text) {
                case "typedef", "extern", "static", "register", "inline", "__inline", "__inline__", "const", "volatile",
                     "__const", "__volatile__", "__volatile", "restrict", "__restrict", "__restrict__", "_Atomic",
                     "_Thread_local", "thread_local", "__thread", "struct", "union", "enum", "_Noreturn", "_Alignas",
                     "alignas", "__attribute__", "__attribute", "__extension__", "__declspec", "_Static_assert",
                     "static_assert", "__auto_type", "constexpr", "typeof", "typeof_unqual", "__typeof__", "__typeof" -> {
                    return true;
                }
                case "auto" -> {
                    return true;
                }
                case "class", "virtual", "explicit", "friend", "mutable", "consteval", "constinit", "using",
                     "namespace", "template", "concept" -> {
                    return cpp;
                }
                case "typename" -> {
                    return cpp;
                }
                case "decltype" -> {
                    return cpp && looksLikeDeclAfterDecltype();
                }
                default -> {
                    if (TYPE_KEYWORDS.contains(t.text)) {
                        if (cpp && isAt(1, "(")) return looksLikeFunctionalCastDecl();
                        if (cpp && isAt(1, "{")) return false;
                        return true;
                    }
                    return false;
                }
            }
        }
        if (t.is("[") && isAt(1, "[")) return true;
        if (!isIdent(t) && !(cpp && t.is("::"))) return false;
        return looksLikeDeclaration();
    }

    private boolean looksLikeDeclAfterDecltype() {
        var save = mark();
        var saveGt = pendingGt;
        diags.muted++;
        tentative++;
        try {
            next();
            skipBalanced("(", ")");
            if (is("::")) {
                return true;
            }
            var t = peek();
            return isIdent(t) || t.is("*") || t.is("&") || t.is("&&");
        } catch (SyntaxError e) {
            return false;
        } finally {
            diags.muted--;
            tentative--;
            reset(save, saveGt);
        }
    }

    private boolean looksLikeFunctionalCastDecl() {
        var save = mark();
        var saveGt = pendingGt;
        diags.muted++;
        tentative++;
        try {
            parseDeclSpec(false, false);
            var d = parseDeclarator(false, false);
            return d.name != null && (is(";") || is(",") || is("=") || is("{"));
        } catch (SyntaxError e) {
            return false;
        } finally {
            diags.muted--;
            tentative--;
            reset(save, saveGt);
        }
    }

    private boolean looksLikeDeclaration() {
        var save = mark();
        var saveGt = pendingGt;
        diags.muted++;
        tentative++;
        try {
            var name = parseName(true);
            var k = kindOf(name);
            if (!isTypeKind(k) && !(k == PScope.CLASS_TEMPLATE && (name.last().targs != null || isIdent(peek())))) {
                if (k == 0 && cpp && isIdent(peek()) && (isAt(1, ";") || isAt(1, "=") || isAt(1, ",") || isAt(1, "["))) {
                    return true;
                }
                return false;
            }
            if (cpp) {
                var t = peek();
                if (t.is("(") || t.is("[") && !isAt(1, "[")) {
                    return tryDeclaratorAfterSpec(save, saveGt);
                }
                if (t.is("{") || t.is(".") || t.is("->") || t.is("::") || t.is(")") || t.is(";") || t.is(",")
                    || t.is("=") && !isAt(1, "=")) {
                    return false;
                }
            }
            return tryDeclaratorAfterSpec(save, saveGt);
        } catch (SyntaxError e) {
            return false;
        } finally {
            diags.muted--;
            tentative--;
            reset(save, saveGt);
        }
    }

    private boolean tryDeclaratorAfterSpec(int save, boolean saveGt) {
        reset(save, saveGt);
        parseDeclSpec(false, false);
        if (is(";")) return true;
        var d = parseDeclarator(false, false);
        if (d.name == null && d.bindings == null) return false;
        var t = peek();
        return t.is(";") || t.is(",") || t.is("=") || t.is("{") || t.is(":") || t.is("[") || isKw(t, "asm")
            || isKw(t, "__asm__") || isAttributeStart() || d.parenInit != null && (t.is(";") || t.is(","));
    }

    private Ast.DeclSpec parseDeclSpec(boolean member, boolean topLevel) {
        var spec = new Ast.DeclSpec(peek());
        while (true) {
            var t = peek();
            if (isAttributeStart()) {
                if (isKw("alignas") || isKw("_Alignas")) {
                    next();
                    expect("(", "expected '('");
                    if (startsTypeName()) {
                        spec.alignasType = parseTypeName();
                    } else {
                        spec.alignas = parseAssignExpr();
                    }
                    expect(")", "expected ')'");
                    continue;
                }
                parseAttributes(spec.attrs);
                continue;
            }
            if (t.id == 1) {
                var done = true;
                switch (t.text) {
                    case "typedef" -> spec.typedef = true;
                    case "extern" -> {
                        spec.isExtern = true;
                        if (peek(1).kind == Token.Kind.STRING) {
                            next();
                            spec.externLang = peek().text;
                        }
                    }
                    case "static" -> spec.isStatic = true;
                    case "auto" -> {
                        if (cpp) {
                            spec.autoType = true;
                            spec.anyType = true;
                        } else {
                            spec.isAuto = true;
                        }
                    }
                    case "__auto_type" -> {
                        spec.autoType = true;
                        spec.anyType = true;
                    }
                    case "register" -> spec.register = true;
                    case "_Thread_local", "thread_local", "__thread" -> spec.threadLocal = true;
                    case "inline", "__inline", "__inline__" -> spec.inline = true;
                    case "_Noreturn" -> spec.noreturn = true;
                    case "virtual" -> {
                        spec.isVirtual = true;
                        spec.virtualTok = t;
                    }
                    case "explicit" -> {
                        spec.explicit = true;
                        if (isAt(1, "(")) {
                            next();
                            skipBalanced("(", ")");
                            continue;
                        }
                    }
                    case "friend" -> spec.friend = true;
                    case "constexpr" -> {
                        spec.constexpr = true;
                        if (!cpp) spec.isConst = true;
                    }
                    case "consteval", "constinit" -> spec.constexpr = true;
                    case "mutable" -> spec.mutable = true;
                    case "const", "__const" -> spec.isConst = true;
                    case "volatile", "__volatile__", "__volatile" -> spec.isVolatile = true;
                    case "restrict", "__restrict", "__restrict__" -> spec.restrict = true;
                    case "__extension__" -> {
                    }
                    case "_Atomic" -> {
                        if (isAt(1, "(")) {
                            next();
                            next();
                            var inner = parseTypeName();
                            expect(")", "expected ')'");
                            spec.typeofType = inner;
                            spec.anyType = true;
                            spec.atomic = true;
                            continue;
                        }
                        spec.atomic = true;
                    }
                    case "void" -> typeKw(spec, t, () -> spec.nVoid++);
                    case "char" -> typeKw(spec, t, () -> spec.nChar++);
                    case "short" -> typeKw(spec, t, () -> spec.nShort++);
                    case "int" -> typeKw(spec, t, () -> spec.nInt++);
                    case "long" -> typeKw(spec, t, () -> spec.nLong++);
                    case "float" -> typeKw(spec, t, () -> spec.nFloat++);
                    case "double" -> typeKw(spec, t, () -> spec.nDouble++);
                    case "signed", "__signed__", "__signed" -> typeKw(spec, t, () -> spec.nSigned++);
                    case "unsigned" -> typeKw(spec, t, () -> spec.nUnsigned++);
                    case "_Bool", "bool" -> typeKw(spec, t, () -> spec.nBool++);
                    case "_Complex", "_Imaginary" -> typeKw(spec, t, () -> spec.nComplex++);
                    case "__int128" -> typeKw(spec, t, () -> spec.nInt128++);
                    case "_Float128", "__float128" -> typeKw(spec, t, () -> spec.nFloat128++);
                    case "wchar_t" -> typeKw(spec, t, () -> spec.nWchar++);
                    case "char8_t" -> typeKw(spec, t, () -> spec.nChar8++);
                    case "char16_t" -> typeKw(spec, t, () -> spec.nChar16++);
                    case "char32_t" -> typeKw(spec, t, () -> spec.nChar32++);
                    case "struct", "union", "class" -> {
                        if (spec.anyType) {
                            done = false;
                        } else {
                            spec.record = parseRecordSpec();
                            spec.anyType = true;
                            spec.typeTok = t;
                            continue;
                        }
                    }
                    case "enum" -> {
                        if (spec.anyType) {
                            done = false;
                        } else {
                            spec.enumSpec = parseEnumSpec();
                            spec.anyType = true;
                            spec.typeTok = t;
                            continue;
                        }
                    }
                    case "typeof", "__typeof__", "__typeof", "typeof_unqual", "decltype" -> {
                        if (spec.anyType) {
                            done = false;
                        } else {
                            next();
                            expect("(", "expected '(' after '" + t.text + "'");
                            if (t.text.equals("decltype") && isKw("auto")) {
                                next();
                                spec.decltypeAuto = true;
                                spec.autoType = true;
                            } else if (!t.text.equals("decltype") && startsTypeName()) {
                                spec.typeofType = parseTypeName();
                            } else {
                                spec.typeofExpr = parseExpr();
                                spec.isDecltype = t.text.equals("decltype");
                            }
                            expect(")", "expected ')'");
                            spec.anyType = true;
                            spec.typeTok = t;
                            if (cpp && is("::")) {
                                var expr = spec.typeofExpr;
                                spec.typeofExpr = null;
                                next();
                                var n = new Ast.Name(t);
                                n.decltypeQual = expr;
                                parseNameParts(n);
                                spec.typeName = n;
                                spec.isDecltype = false;
                            }
                            continue;
                        }
                    }
                    case "typename" -> {
                        if (spec.anyType) {
                            done = false;
                        } else {
                            next();
                            spec.typeName = parseName(true);
                            spec.typenameKw = true;
                            spec.anyType = true;
                            spec.typeTok = t;
                            continue;
                        }
                    }
                    default -> done = false;
                }
                if (done) {
                    next();
                    continue;
                }
                return spec;
            }
            if (!spec.anyType && (isIdent(t) || cpp && t.is("::"))) {
                if (cpp && member && isConstructorName()) return spec;
                if (cpp && isOutOfClassCtorOrDtor()) return spec;
                if (cpp && !member && isDeductionGuide()) return spec;
                var save = mark();
                var saveGt = pendingGt;
                Ast.Name name;
                diags.muted++;
                tentative++;
                try {
                    name = parseName(true);
                } catch (SyntaxError e) {
                    reset(save, saveGt);
                    return spec;
                } finally {
                    diags.muted--;
                    tentative--;
                }
                var k = kindOf(name);
                if (isTypeKind(k) || k == PScope.CLASS_TEMPLATE && (name.last().targs != null || cpp && isDeductionContext())) {
                    reset(save, saveGt);
                    name = parseName(true);
                    spec.typeName = name;
                    spec.anyType = true;
                    spec.typeTok = t;
                    continue;
                }
                if (k == PScope.CONCEPT && isKw("auto")) {
                    continue;
                }
                if (k == 0 && !spec.anyType && hasOnlyStorage(spec) && isIdent(peek())
                    && !(cpp && name.parts.size() > 1 && peek().is("::"))) {
                    if (!diags.lenient) {
                        diags.error(name.last().tok, "unknown type name '" + name.id() + "'");
                    }
                    spec.typeName = name;
                    spec.anyType = true;
                    spec.typeTok = t;
                    continue;
                }
                if (k == 0 && name.parts.size() > 1 && !spec.anyType && isIdent(peek()) && cpp && !isConstructorName()) {
                    spec.typeName = name;
                    spec.anyType = true;
                    spec.typenameKw = true;
                    spec.typeTok = t;
                    continue;
                }
                reset(save, saveGt);
            }
            return spec;
        }
    }

    private boolean isDeductionContext() {
        return isIdent(peek()) || is("{") || is("(");
    }

    private boolean hasOnlyStorage(Ast.DeclSpec spec) {
        return !spec.anyType;
    }

    private interface Bump {
        void run();
    }

    private void typeKw(Ast.DeclSpec spec, Token t, Bump bump) {
        bump.run();
        spec.anyType = true;
        if (spec.typeTok == null) spec.typeTok = t;
    }

    private boolean isConstructorName() {
        if (classNames.isEmpty()) return false;
        var cls = classNames.get(classNames.size() - 1);
        var t = peek();
        if (!isIdent(t) || !t.text.equals(cls)) return false;
        if (isAt(1, "(")) return true;
        if (isAt(1, "<")) {
            var save = mark();
            var saveGt = pendingGt;
            diags.muted++;
            tentative++;
            try {
                next();
                parseTemplateArgs();
                return is("(");
            } catch (SyntaxError e) {
                return false;
            } finally {
                diags.muted--;
                tentative--;
                reset(save, saveGt);
            }
        }
        return false;
    }

    private boolean isDeductionGuide() {
        var t = peek();
        if (!isIdent(t) || !isAt(1, "(") || scope.lookup(t.text) != PScope.CLASS_TEMPLATE) return false;
        var depth = 0;
        for (var i = 1; i < 4096; i++) {
            var x = peek(i);
            if (x.kind == Token.Kind.EOF) return false;
            if (x.is("(")) depth++;
            if (x.is(")") && --depth == 0) return isAt(i + 1, "->");
        }
        return false;
    }

    private boolean isOutOfClassCtorOrDtor() {
        var save = mark();
        var saveGt = pendingGt;
        diags.muted++;
        tentative++;
        try {
            var n = parseName(true);
            if (n.parts.size() < 2) return false;
            var last = n.last();
            var prevPart = n.parts.get(n.parts.size() - 2);
            var id = last.id.startsWith("~") ? last.id.substring(1) : last.id;
            return id.equals(prevPart.id) && is("(");
        } catch (SyntaxError e) {
            return false;
        } finally {
            diags.muted--;
            tentative--;
            reset(save, saveGt);
        }
    }

    private boolean startsTypeName() {
        var t = peek();
        if (t.id == 1) {
            if (TYPE_KEYWORDS.contains(t.text)) return true;
            return switch (t.text) {
                case "const", "volatile", "__const", "__volatile__", "struct", "union", "enum", "class", "typename",
                     "_Atomic", "restrict", "__restrict", "typeof", "__typeof__", "__typeof", "decltype", "auto",
                     "typeof_unqual", "__attribute__" -> true;
                default -> false;
            };
        }
        if (!isIdent(t) && !(cpp && t.is("::"))) return false;
        var save = mark();
        var saveGt = pendingGt;
        diags.muted++;
        tentative++;
        try {
            var n = parseName(true);
            var k = kindOf(n);
            return isTypeKind(k) || k == PScope.CLASS_TEMPLATE;
        } catch (SyntaxError e) {
            return false;
        } finally {
            diags.muted--;
            tentative--;
            reset(save, saveGt);
        }
    }

    private Ast.Name parseName(boolean allowTemplateArgs) {
        var t = peek();
        var n = new Ast.Name(t);
        if (cpp && is("::")) {
            next();
            n.global = true;
        }
        parseNameParts(n);
        return n;
    }

    private void parseNameParts(Ast.Name n) {
        while (true) {
            var t = peek();
            var templateKw = false;
            if (cpp && isKw("template") && n.parts.size() + (n.global ? 1 : 0) + (n.decltypeQual != null ? 1 : 0) > 0) {
                next();
                templateKw = true;
                t = peek();
            }
            Ast.NamePart part;
            if (cpp && isKw(t, "operator")) {
                part = parseOperatorName();
            } else if (cpp && t.is("~") && (isIdent(peek(1)) || isKw(peek(1), "decltype"))) {
                next();
                var id = next();
                part = new Ast.NamePart(id, "~" + id.text);
                if (is("<") && isTemplateName(n, id.text)) part.targs = parseTemplateArgs();
            } else if (isIdent(t)) {
                next();
                part = new Ast.NamePart(t, t.text);
                part.templateKw = templateKw;
                if (cpp && is("<") && (templateKw || isTemplateName(n, t.text))) {
                    part.targs = parseTemplateArgs();
                }
            } else {
                throw error(t, cpp ? "expected unqualified-id" : "expected identifier");
            }
            n.parts.add(part);
            if (cpp && is("::") && !part.id.startsWith("operator") && !part.id.startsWith("~")) {
                if (isAt(1, "*")) return;
                next();
                continue;
            }
            return;
        }
    }

    private boolean isTemplateName(Ast.Name qual, String id) {
        if (qual.parts.isEmpty() && !qual.global && qual.decltypeQual == null) {
            var k = scope.lookup(id);
            if (isTemplateKind(k)) return true;
            if (k == PScope.TYPE && injectedTemplates.contains(id)) return true;
            if (k == PScope.TYPE && injectedHere(id)) return true;
            if (k == 0 && knownTemplates.contains(id) && !isValueHere(id)) return true;
            return false;
        }
        var q = new Ast.Name(qual.tok);
        q.global = qual.global;
        q.decltypeQual = qual.decltypeQual;
        q.parts.addAll(qual.parts);
        q.parts.add(new Ast.NamePart(qual.tok, id));
        var k = kindOf(q);
        if (isTemplateKind(k)) return true;
        return k == 0 && knownTemplates.contains(id);
    }

    private boolean injectedHere(String id) {
        for (var s = scope; s != null; s = s.parent) {
            var d = declaringScope(s, id, 0);
            if (d != null) return d.isClass && d.name.equals(id) && (d.templateClass || knownTemplates.contains(id));
        }
        return false;
    }

    private static @Nullable PScope declaringScope(PScope s, String id, int depth) {
        if (s.names.containsKey(id)) return s;
        if (depth > 16) return null;
        for (var b : s.bases) {
            var r = declaringScope(b, id, depth + 1);
            if (r != null) return r;
        }
        return null;
    }

    private boolean isValueHere(String id) {
        for (var s = scope; s != null; s = s.parent) {
            var k = s.names.get(id);
            if (k != null) return k == PScope.VALUE;
        }
        return false;
    }

    private Ast.NamePart parseOperatorName() {
        var opTok = next();
        var t = peek();
        String id;
        if (t.is("(") && isAt(1, ")")) {
            next();
            next();
            id = "operator()";
        } else if (t.is("[") && isAt(1, "]")) {
            next();
            next();
            id = "operator[]";
        } else if (isKw(t, "new") || isKw(t, "delete")) {
            next();
            id = "operator " + t.text;
            if (is("[") && isAt(1, "]")) {
                next();
                next();
                id += "[]";
            }
        } else if (t.kind == Token.Kind.STRING && t.text.equals("\"\"")) {
            next();
            var suffix = next();
            id = "operator\"\"" + suffix.text;
        } else if (t.kind == Token.Kind.PUNCT && !t.is("(") && !t.is("[") && !t.is("{") && !t.is(";")) {
            next();
            id = "operator" + t.text;
            if (t.is(">") && is(">") && !peek().spaceBefore) {
                next();
                id = "operator>>";
            }
        } else {
            var spec = parseDeclSpec(false, false);
            var d = new Ast.Declarator(peek());
            parsePtrOperators(d);
            var conv = new Ast.TypeName(spec, d);
            var part = new Ast.NamePart(opTok, "operator conversion");
            part.convType = conv;
            return part;
        }
        var part = new Ast.NamePart(opTok, id);
        if (is("<") && knownTemplates.contains(id)) part.targs = parseTemplateArgs();
        return part;
    }

    private List<Ast.TArg> parseTemplateArgs() {
        var open = next();
        var args = new ArrayList<Ast.TArg>();
        var save = noGt;
        noGt = true;
        try {
            if (is(">") || is(">>")) {
                closeTemplateArgs(open);
                return args;
            }
            enter();
            try {
                do {
                    var arg = new Ast.TArg();
                    if (startsTypeIdForTemplateArg()) {
                        arg.type = parseTypeName();
                        if (arg.type.decl.pack) arg.pack = true;
                    } else {
                        arg.expr = parseCondExprNoGt();
                    }
                    if (accept("...")) arg.pack = true;
                    args.add(arg);
                } while (accept(","));
            } finally {
                leave();
            }
            closeTemplateArgs(open);
            return args;
        } finally {
            noGt = save;
        }
    }

    private void closeTemplateArgs(Token open) {
        if (pendingGt) {
            pendingGt = false;
            p++;
            return;
        }
        if (is(">")) {
            next();
            return;
        }
        if (is(">>")) {
            pendingGt = true;
            return;
        }
        if (is(">=") || is(">>=")) {
            throw error(peek(), "expected '>'");
        }
        diags.error(peek(), "expected '>'");
        diags.note(open, "to match this '<'");
        throw new SyntaxError();
    }

    private Expr parseCondExprNoGt() {
        var save = noGt;
        noGt = true;
        try {
            return parseCondExpr();
        } finally {
            noGt = save;
        }
    }

    private boolean startsTypeIdForTemplateArg() {
        if (!startsTypeName()) return false;
        var save = mark();
        var saveGt = pendingGt;
        diags.muted++;
        tentative++;
        try {
            parseTypeName();
            return is(",") || is(">") || is(">>") || is("...") || pendingGt;
        } catch (SyntaxError e) {
            return false;
        } finally {
            diags.muted--;
            tentative--;
            reset(save, saveGt);
        }
    }

    private Ast.RecordSpec parseRecordSpec() {
        var kwTok = next();
        var rs = new Ast.RecordSpec(kwTok, kwTok.text);
        rs.uid = uid();
        parseAttributes(rs.attrs);
        if (isIdent(peek()) || cpp && is("::")) {
            rs.name = parseName(true);
        }
        if (cpp && is("final") && rs.name != null) {
            next();
            rs.isFinal = true;
        } else if (cpp && peek().text.equals("final") && rs.name != null && (isAt(1, "{") || isAt(1, ":"))) {
            next();
            rs.isFinal = true;
        }
        parseAttributes(rs.attrs);
        var isDef = is("{") || cpp && is(":") && !isAt(1, ":");
        var templateClass = nextClassIsTemplate;
        nextClassIsTemplate = false;
        if (rs.name != null && cpp && tentative == 0 && rs.name.parts.size() == 1 && rs.name.last().targs == null) {
            var id = rs.name.id();
            var existing = scope.names.get(id);
            if (existing == null || existing != PScope.CLASS_TEMPLATE) {
                if (existing == null || existing != PScope.VALUE || isDef) scope.declare(id, PScope.TYPE);
            }
        }
        if (!isDef) return rs;
        if (cpp && accept(":")) {
            do {
                var bt = peek();
                var access = 0;
                var virt = false;
                while (true) {
                    if (isKw("public")) {
                        next();
                        access = 1;
                    } else if (isKw("protected")) {
                        next();
                        access = 2;
                    } else if (isKw("private")) {
                        next();
                        access = 3;
                    } else if (isKw("virtual")) {
                        next();
                        virt = true;
                    } else {
                        break;
                    }
                }
                if (isKw("typename")) next();
                var bname = parseName(true);
                var bs = new Ast.BaseSpec(bt, bname);
                bs.access = access;
                bs.isVirtual = virt;
                if (accept("...")) bs.pack = true;
                rs.bases.add(bs);
            } while (accept(","));
        }
        rs.hasBody = true;
        var open = peek();
        expect("{", "expected '{'");
        var old = scope;
        var cs = new PScope(scope, rs.name == null ? "" : rs.name.id(), true, false);
        cs.dependent = scope.inDependentContext();
        if (rs.name != null && tentative == 0) {
            var target = rs.name.parts.size() == 1 ? scope : scopeOfQualifier(rs.name);
            if (target != null) target.members.put(rs.name.id(), cs);
            cs.declare(rs.name.id(), PScope.TYPE);
        }
        for (var b : rs.bases) {
            var bscope = scopeOfName(b.name);
            if (bscope != null) cs.bases.add(bscope);
            else cs.dependent = true;
        }
        push(cs);
        classNames.add(rs.name == null ? "" : rs.name.id());
        var injected = rs.name != null && (templateClass || rs.name.last().targs != null);
        if (injected) injectedTemplates.add(Objects.requireNonNull(rs.name).id());
        cs.templateClass = injected;
        classDepth++;
        if (classDepth == 1) delayed.add(new DelayedClass());
        var defaultAccess = cpp && rs.kind.equals("class") ? 3 : 1;
        try {
            var access = defaultAccess;
            while (!is("}") && !atEof()) {
                var before = p;
                try {
                    if (cpp && (isKw("public") || isKw("private") || isKw("protected")) && isAt(1, ":")) {
                        var at = next();
                        next();
                        access = at.text.equals("public") ? 1 : at.text.equals("protected") ? 2 : 3;
                        rs.members.add(new Ast.AccessSpec(at, access));
                        continue;
                    }
                    var d = parseMemberDecl(rs);
                    if (d != null) {
                        d.access = access;
                        rs.members.add(d);
                    }
                } catch (SyntaxError e) {
                    recover(true);
                }
                if (p == before) next();
            }
            rs.close = peek();
            if (!accept("}")) {
                diags.error(peek(), "expected '}'");
                diags.note(open, "to match this '{'");
                throw new SyntaxError();
            }
        } finally {
            classDepth--;
            classNames.remove(classNames.size() - 1);
            if (injected) injectedTemplates.remove(Objects.requireNonNull(rs.name).id());
            pop(old);
        }
        if (classDepth == 0) runDelayed();
        parseAttributes(rs.attrs);
        missingSemicolonAfter(rs.close, rs.kind);
        return rs;
    }

    private static final Set<String> NOT_AFTER_BODY = Set.of(
        "void", "char", "short", "int", "long", "float", "double", "signed", "unsigned", "_Bool", "bool", "struct",
        "union", "class", "enum", "namespace", "template", "using", "wchar_t", "char8_t", "char16_t", "char32_t"
    );

    private static final Set<String> SKIP_AFTER_BODY = Set.of(
        "static", "extern", "const", "volatile", "register", "inline", "_Thread_local", "thread_local", "constexpr"
    );

    private void missingSemicolonAfter(Token close, String kind) {
        var n = 0;
        while (SKIP_AFTER_BODY.contains(peek(n).text)) n++;
        var t = peek(n);
        if (!NOT_AFTER_BODY.contains(t.text)) return;
        if (!cpp && (t.text.equals("class") || t.text.equals("namespace") || t.text.equals("template") || t.text.equals("using") || t.text.equals("bool"))) return;
        var col = close.col + close.text.length();
        diags.error(close.line, col, col + 1, "expected ';' after " + kind);
        throw new SyntaxError();
    }

    private @Nullable PScope scopeOfQualifier(Ast.Name name) {
        if (name.parts.size() < 2) return scope;
        var q = new Ast.Name(name.tok);
        q.global = name.global;
        q.parts.addAll(name.parts.subList(0, name.parts.size() - 1));
        return scopeOfName(q);
    }

    private void runDelayed() {
        var dc = delayed.remove(delayed.size() - 1);
        var saveP = p;
        var saveGt = pendingGt;
        var saveScope = scope;
        var saveNames = new ArrayList<>(classNames);
        try {
            for (var init : dc.inits) {
                p = init.start;
                pendingGt = false;
                scope = init.scope;
                try {
                    if (init.braces) {
                        init.decl.init = parseInitList();
                        init.decl.braceInit = true;
                    } else {
                        init.decl.init = parseInitializer();
                    }
                } catch (SyntaxError ignored) {
                }
            }
            for (var body : dc.bodies) {
                p = body.def.bodyStart;
                pendingGt = false;
                scope = body.scope;
                classNames.clear();
                classNames.addAll(body.classNames);
                try {
                    parseFunctionBodyTail(body.def);
                } catch (SyntaxError ignored) {
                }
            }
        } finally {
            p = saveP;
            pendingGt = saveGt;
            scope = saveScope;
            classNames.clear();
            classNames.addAll(saveNames);
        }
    }

    private @Nullable Decl parseMemberDecl(Ast.RecordSpec rs) {
        var t = peek();
        if (t.is(";")) {
            next();
            return null;
        }
        if (t.kind == Token.Kind.IDENT && t.text.equals("__pragma_pack")) return parsePragmaPack();
        if (isKw("_Static_assert") || isKw("static_assert")) return parseStaticAssert();
        if (cpp) {
            if (isKw("template")) return parseTemplate();
            if (isKw("using")) return parseUsing();
        }
        return parseDeclaration(false, false);
    }

    private Ast.EnumSpec parseEnumSpec() {
        var kwTok = next();
        var es = new Ast.EnumSpec(kwTok);
        es.uid = uid();
        if (cpp && (isKw("class") || isKw("struct"))) {
            next();
            es.scoped = true;
        }
        skipAttributes();
        if (isIdent(peek()) || cpp && is("::")) es.name = parseName(false);
        skipAttributes();
        if (cpp && is(":") || !cpp && is(":") && !isAt(1, ":")) {
            next();
            es.underlying = parseTypeNameNoDeclarator();
        }
        if (es.name != null && tentative == 0 && cpp && es.name.parts.size() == 1) scope.declare(es.name.id(), PScope.TYPE);
        if (!is("{")) return es;
        var open = next();
        es.hasBody = true;
        PScope enumScope = null;
        if (cpp && es.name != null && tentative == 0) {
            enumScope = new PScope(scope, es.name.id(), true, false);
            scope.members.put(es.name.id(), enumScope);
        }
        while (!is("}")) {
            if (atEof()) {
                diags.error(peek(), "expected '}'");
                diags.note(open, "to match this '{'");
                throw new SyntaxError();
            }
            var nameTok = peek();
            if (!isIdent(nameTok)) throw error(nameTok, "expected identifier");
            next();
            skipAttributes();
            Expr value = null;
            if (accept("=")) value = parseCondExpr();
            es.items.add(new Ast.Enumerator(nameTok, nameTok.text, value));
            if (tentative == 0) {
                if (es.scoped) {
                    if (enumScope != null) enumScope.declare(nameTok.text, PScope.VALUE);
                } else {
                    scope.declare(nameTok.text, PScope.VALUE);
                    if (enumScope != null) enumScope.declare(nameTok.text, PScope.VALUE);
                }
            }
            if (!accept(",")) break;
        }
        var close = peek();
        expect("}", "expected '}'");
        missingSemicolonAfter(close, "enum");
        return es;
    }

    private Ast.TypeName parseTypeNameNoDeclarator() {
        var spec = parseDeclSpec(false, false);
        return new Ast.TypeName(spec, new Ast.Declarator(peek()));
    }

    private Decl parseDeclaration(boolean topLevel, boolean explicitSpecial) {
        enter();
        try {
            return parseDeclarationInner(topLevel);
        } finally {
            leave();
        }
    }

    private Decl parseDeclarationInner(boolean topLevel) {
        var start = peek();
        var member = !classNames.isEmpty() && (scope.isClass || scope.templateParams && scope.parent != null && scope.parent.isClass);
        var spec = parseDeclSpec(member, topLevel);
        if (spec.externLang != null && is("{")) {
            var g = new Ast.Group(start);
            next();
            while (!is("}") && !atEof()) {
                var before = p;
                try {
                    var d = parseExternalDecl();
                    if (d != null) g.decls.add(d);
                } catch (SyntaxError e) {
                    recover(true);
                }
                if (p == before) next();
            }
            expect("}", "expected '}'");
            return g;
        }
        var sd = new Ast.SimpleDecl(start, spec);
        if (is(";")) {
            next();
            if (!spec.hasTypeSpec() && !spec.friend) {
                if (member && cpp) return sd;
                diags.error(start, cpp ? "expected unqualified-id" : "expected identifier or '('");
            }
            return sd;
        }
        if (!spec.hasTypeSpec() && !cpp && isIdent(peek()) && !spec.typedef) {
            if (!(spec.isStatic || spec.isExtern || spec.isConst || spec.register || spec.isAuto || spec.isVolatile
                || spec.inline || spec.threadLocal)) {
                return parseImplicitInt(sd, start);
            }
            if (!spec.isAuto) {
                diags.error(peek(), "type specifier missing, defaults to 'int'; ISO C99 and later do not support implicit int");
            }
        }
        var first = true;
        while (true) {
            var d = parseDeclarator(false, false);
            if (d.name == null && d.bindings == null) {
                if (first && !is(":")) {
                    throw error(peek(), cpp ? "expected unqualified-id" : "expected identifier or '('");
                }
            }
            parseAttributes(d.attrs);
            if (isKw("asm") || isKw("__asm__") || isKw("__asm")) {
                next();
                if (is("(") && peek(1).kind == Token.Kind.STRING && isAt(2, ")")) {
                    next();
                    d.asmLabel = Literals.parseString(next().text) == null ? null : unitsToString(Objects.requireNonNull(Literals.parseString(prev().text)).units);
                    next();
                } else {
                    skipBalanced("(", ")");
                }
                parseAttributes(d.attrs);
            }
            var fp = d.funcPart();
            if (first && fp != null && !spec.typedef && (is("{") || cpp && (is(":") || isKw("try")))) {
                return parseFunctionDef(spec, d, member);
            }
            if (fp != null && !spec.typedef && !first && is("{")) {
                throw error(peek(), "expected ';' at end of declaration");
            }
            if (is(":") && member) {
                next();
                d.bitWidth = parseCondExpr();
            }
            if (is("=")) {
                next();
                if (cpp && fp != null && isKw("default")) {
                    next();
                    d.isDefault = true;
                } else if (cpp && fp != null && isKw("delete")) {
                    next();
                    d.isDelete = true;
                } else if (cpp && fp != null && peek().kind == Token.Kind.NUMBER && peek().text.equals("0")) {
                    next();
                    fp.pureVirtual = true;
                } else if (member && cpp && !spec.isStatic && !spec.typedef) {
                    delayInit(d, false);
                } else {
                    d.init = parseInitializer();
                }
            } else if (cpp && is("{") && fp == null) {
                if (member && !spec.isStatic) {
                    delayInit(d, true);
                } else {
                    d.init = parseInitList();
                }
                d.braceInit = true;
            }
            if (!first || d.name != null || d.bindings != null) registerDeclarator(spec, d);
            sd.decls.add(d);
            first = false;
            if (accept(",")) continue;
            break;
        }
        if (!accept(";")) {
            var last = sd.decls.isEmpty() ? null : sd.decls.get(sd.decls.size() - 1);
            if (last != null && last.funcPart() != null && !topLevel && !member) {
                errorAfterPrev("expected ';' at end of declaration");
            } else if (spec.record != null && sd.decls.isEmpty()) {
                errorAfterPrev("expected ';' after " + spec.record.kind);
            } else if (topLevel && classNames.isEmpty()) {
                if (last != null && last.funcPart() != null && is("{")) {
                    errorAfterPrev("expected ';' after top level declarator");
                } else {
                    errorAfterPrev(last != null && last.funcPart() == null ? "expected ';' after top level declarator"
                        : "expected ';' after top level declarator");
                }
            } else if (member) {
                errorAfterPrev("expected ';' at end of declaration list");
            } else {
                errorAfterPrev("expected ';' at end of declaration");
            }
            throw new SyntaxError();
        }
        return sd;
    }

    private Decl parseImplicitInt(Ast.SimpleDecl sd, Token start) {
        var t = peek();
        if (isAt(1, "(") && !cpp) {
            diags.error(t, "type specifier missing, defaults to 'int'; ISO C99 and later do not support implicit int");
        } else {
            diags.error(t, "type specifier missing, defaults to 'int'; ISO C99 and later do not support implicit int");
        }
        throw new SyntaxError();
    }

    private void delayInit(Ast.Declarator d, boolean braces) {
        var start = p;
        if (braces) {
            skipBalanced("{", "}");
        } else {
            skipInitializerTokens();
        }
        if (delayed.isEmpty()) {
            var save = p;
            p = start;
            if (braces) d.init = parseInitList();
            else d.init = parseInitializer();
            p = save;
            return;
        }
        delayed.get(delayed.size() - 1).inits.add(new DelayedInit(d, start, p, braces, scope));
    }

    private void skipInitializerTokens() {
        var depthP = 0;
        var depthT = 0;
        while (!atEof()) {
            var t = peek();
            if (t.is("(") || t.is("[") || t.is("{")) {
                depthP++;
            } else if (t.is(")") || t.is("]") || t.is("}")) {
                if (depthP == 0) return;
                depthP--;
            } else if ((t.is(",") || t.is(";")) && depthP == 0 && depthT == 0) {
                return;
            }
            next();
        }
    }

    private void registerDeclarator(Ast.DeclSpec spec, Ast.Declarator d) {
        if (d.bindings != null) {
            if (tentative == 0) {
                for (var b : d.bindings) scope.declare(b.text, PScope.VALUE);
            }
            return;
        }
        if (d.name == null) return;
        if (spec.typedef) {
            declare(d.name, PScope.TYPE);
            if (tentative == 0 && d.name.parts.size() == 1 && spec.typeName != null && d.parts.isEmpty()) {
                var target = scopeOfName(spec.typeName);
                if (target != null) scope.members.put(d.name.id(), target);
            }
            if (tentative == 0 && d.name.parts.size() == 1 && spec.record != null && spec.record.name == null && d.parts.isEmpty()) {
                var target = scope.members.get("");
                if (target != null) scope.members.put(d.name.id(), target);
            }
            return;
        }
        if (spec.friend) return;
        var n = d.name;
        if (cpp && n.parts.size() == 1 && !classNames.isEmpty() && n.id().equals(classNames.get(classNames.size() - 1))) return;
        if (cpp && n.parts.size() >= 2 && n.parts.get(n.parts.size() - 1).id.equals(n.parts.get(n.parts.size() - 2).id)) return;
        if (cpp && scope.templateParams && d.funcPart() != null && n.parts.size() == 1 && scope.lookup(n.id()) != PScope.CLASS_TEMPLATE) {
            declare(d.name, PScope.FUNC_TEMPLATE);
            knownTemplates.add(n.id());
            return;
        }
        declare(d.name, PScope.VALUE);
    }

    private Decl parseFunctionDef(Ast.DeclSpec spec, Ast.Declarator d, boolean member) {
        var fd = new Ast.FuncDef(d.tok, spec, d);
        registerDeclarator(spec, d);
        if (member && cpp && tentative == 0 && !delayed.isEmpty()) {
            fd.delayed = true;
            fd.bodyStart = p;
            skipFunctionBody();
            fd.bodyEnd = p;
            var bodyScope = new PScope(scope, "", false, false);
            declareParams(bodyScope, d);
            delayed.get(delayed.size() - 1).bodies.add(new DelayedBody(fd, bodyScope, new ArrayList<>(classNames)));
            return fd;
        }
        var old = scope;
        var bodyScope = new PScope(scope, "", false, false);
        if (cpp && d.name != null && d.name.parts.size() > 1) {
            var cls = scopeOfQualifier(d.name);
            if (cls != null) {
                var classView = new PScope(scope, cls.name, true, false);
                classView.bases.add(cls);
                classView.dependent = scope.inDependentContext() || cls.dependent;
                bodyScope = new PScope(classView, "", false, false);
                classNames.add(d.name.parts.get(d.name.parts.size() - 2).id);
                try {
                    declareParams(bodyScope, d);
                    push(bodyScope);
                    parseFunctionBodyTail(fd);
                } finally {
                    classNames.remove(classNames.size() - 1);
                    pop(old);
                }
                return fd;
            }
        }
        declareParams(bodyScope, d);
        push(bodyScope);
        try {
            parseFunctionBodyTail(fd);
        } finally {
            pop(old);
        }
        return fd;
    }

    private void declareParams(PScope s, Ast.Declarator d) {
        var fp = d.funcPart();
        if (fp == null) return;
        for (var param : fp.params) {
            if (param.decl.name != null) s.declare(param.decl.name.id(), PScope.VALUE);
        }
    }

    private void skipFunctionBody() {
        if (isKw("try")) next();
        if (accept(":")) {
            var d = 0;
            while (!atEof()) {
                var t = peek();
                if (t.is("(") || t.is("[")) {
                    d++;
                } else if (t.is(")") || t.is("]")) {
                    d--;
                } else if (t.is("{") && d == 0) {
                    var pv = prev();
                    if (isIdent(pv) || pv.is(">")) {
                        skipBalanced("{", "}");
                        continue;
                    }
                    break;
                }
                next();
            }
        }
        if (!is("{")) throw error(peek(), "expected function body after function declarator");
        skipBalanced("{", "}");
        while (isKw("catch")) {
            next();
            skipBalanced("(", ")");
            skipBalanced("{", "}");
        }
    }

    private void parseFunctionBodyTail(Ast.FuncDef fd) {
        var isTry = false;
        if (isKw("try")) {
            next();
            isTry = true;
        }
        if (accept(":")) {
            do {
                var t = peek();
                var name = parseName(true);
                List<Expr> args;
                boolean braces;
                if (is("{")) {
                    var il = parseInitList();
                    args = new ArrayList<>();
                    for (var item : il.items) args.add(item.value);
                    braces = true;
                } else {
                    expect("(", "expected '('");
                    args = parseArgList(")");
                    braces = false;
                }
                var mi = new Ast.MemInit(t, name, args, braces);
                if (accept("...")) mi.pack = true;
                fd.inits.add(mi);
            } while (accept(","));
        }
        if (!is("{")) {
            throw error(peek(), "expected function body after function declarator");
        }
        fd.body = parseCompound(false);
        if (isTry) {
            while (isKw("catch")) fd.handlers.add(parseHandler());
        }
    }

    private void parsePtrOperators(Ast.Declarator d) {
        var ptrs = new ArrayList<Ast.DeclPart>();
        collectPtrOperators(ptrs);
        for (var i = ptrs.size() - 1; i >= 0; i--) d.parts.add(ptrs.get(i));
    }

    private void collectPtrOperators(List<Ast.DeclPart> ptrs) {
        while (true) {
            var t = peek();
            if (t.is("*")) {
                next();
                var part = new Ast.DeclPart(Ast.PartKind.PTR, t);
                parseCvQuals(part);
                ptrs.add(part);
            } else if (cpp && t.is("&")) {
                next();
                ptrs.add(new Ast.DeclPart(Ast.PartKind.REF, t));
                skipAttributes();
            } else if (cpp && t.is("&&")) {
                next();
                ptrs.add(new Ast.DeclPart(Ast.PartKind.RREF, t));
                skipAttributes();
            } else if (cpp && (isIdent(t) || t.is("::")) && looksLikeMemberPointer()) {
                var cls = parseName(true);
                expect("::", "expected '::'");
                expect("*", "expected '*'");
                var part = new Ast.DeclPart(Ast.PartKind.MEMPTR, t);
                part.memptrClass = cls;
                parseCvQuals(part);
                ptrs.add(part);
            } else if (t.is("^")) {
                throw error(t, "blocks are not supported");
            } else {
                return;
            }
        }
    }

    private boolean looksLikeMemberPointer() {
        var save = mark();
        var saveGt = pendingGt;
        diags.muted++;
        tentative++;
        try {
            var n = parseName(true);
            return n != null && is("::") && isAt(1, "*");
        } catch (SyntaxError e) {
            return false;
        } finally {
            diags.muted--;
            tentative--;
            reset(save, saveGt);
        }
    }

    private void parseCvQuals(Ast.DeclPart part) {
        while (true) {
            if (isKw("const") || isKw("__const")) {
                next();
                part.isConst = true;
            } else if (isKw("volatile") || isKw("__volatile__") || isKw("__volatile")) {
                next();
                part.isVolatile = true;
            } else if (isKw("restrict") || isKw("__restrict") || isKw("__restrict__")) {
                next();
                part.restrict = true;
            } else if (isKw("_Atomic")) {
                next();
            } else if (isAttributeStart() && !isKw("alignas") && !isKw("_Alignas")) {
                skipAttributes();
            } else {
                return;
            }
        }
    }

    private Ast.Declarator parseDeclarator(boolean abstractOnly, boolean param) {
        enter();
        try {
            var d = new Ast.Declarator(peek());
            var ptrs = new ArrayList<Ast.DeclPart>();
            collectPtrOperators(ptrs);
            if (cpp && is("...")) {
                next();
                d.pack = true;
            }
            var inner = new ArrayList<Ast.DeclPart>();
            var t = peek();
            if (cpp && !abstractOnly && (t.is("[") && !isAt(1, "[")) && d.name == null && ptrs.stream().allMatch(x -> x.kind != Ast.PartKind.PTR)
                && isStructuredBinding()) {
                next();
                var names = new ArrayList<Token>();
                do {
                    names.add(next());
                } while (accept(","));
                expect("]", "expected ']'");
                d.bindings = names;
                for (var i = ptrs.size() - 1; i >= 0; i--) d.parts.add(ptrs.get(i));
                return d;
            }
            if (t.is("(") && isGroupingParen(abstractOnly || param)) {
                next();
                var innerDecl = parseDeclarator(abstractOnly, param);
                expect(")", "expected ')'");
                d.name = innerDecl.name;
                d.pack |= innerDecl.pack;
                inner.addAll(innerDecl.parts);
                if (innerDecl.bindings != null) d.bindings = innerDecl.bindings;
            } else if (!abstractOnly && (isIdent(t) || cpp && (t.is("::") || t.is("~") || isKw(t, "operator")))) {
                d.name = parseDeclaratorName();
            }
            skipAttributes();
            var suffixes = new ArrayList<Ast.DeclPart>();
            while (true) {
                var s = peek();
                if (s.is("[") && !(isAt(1, "[") && cpp)) {
                    next();
                    var part = new Ast.DeclPart(Ast.PartKind.ARRAY, s);
                    while (isKw("static") || isKw("const") || isKw("restrict") || isKw("volatile") || isKw("__restrict")) {
                        if (isKw("static")) part.staticSize = true;
                        next();
                    }
                    if (is("*") && isAt(1, "]")) {
                        next();
                        part.vlaStar = true;
                    } else if (!is("]")) {
                        part.size = parseAssignExpr();
                    }
                    if (!accept("]")) {
                        errorAfterPrev("expected ']'");
                        throw new SyntaxError();
                    }
                    suffixes.add(part);
                    skipAttributes();
                } else if (s.is("(")) {
                    if (!abstractOnly && d.name != null && cpp && !param && inner.isEmpty() && suffixes.isEmpty()
                        && !looksLikeParams()) {
                        next();
                        d.parenInit = parseArgList(")");
                        break;
                    }
                    suffixes.add(parseFunctionSuffix());
                } else {
                    break;
                }
            }
            d.parts.addAll(inner);
            d.parts.addAll(suffixes);
            for (var i = ptrs.size() - 1; i >= 0; i--) d.parts.add(ptrs.get(i));
            if (cpp && isKw("requires")) {
                skipRequiresClause();
            }
            return d;
        } finally {
            leave();
        }
    }

    private boolean isStructuredBinding() {
        var i = 1;
        while (true) {
            var t = peek(i);
            if (!isIdent(t)) return false;
            i++;
            if (peek(i).is(",")) {
                i++;
                continue;
            }
            if (peek(i).is("]")) {
                var after = peek(i + 1);
                return after.is("=") || after.is(":") || after.is("{") || after.is("(");
            }
            return false;
        }
    }

    private Ast.Name parseDeclaratorName() {
        var t = peek();
        if (cpp && t.is("~") && isIdent(peek(1))) {
            next();
            var id = next();
            var n = new Ast.Name(id);
            n.parts.add(new Ast.NamePart(id, "~" + id.text));
            return n;
        }
        return parseName(true);
    }

    private boolean isGroupingParen(boolean abstractAllowed) {
        var t1 = peek(1);
        if (t1.is("*") || t1.is("^")) return true;
        if (cpp && (t1.is("&") || t1.is("&&"))) return true;
        if (t1.is("(")) {
            return true;
        }
        if (cpp && (isIdent(t1) || t1.is("::")) && looksLikeMemberPointerAt(1)) return true;
        if (t1.is(")")) return false;
        if (t1.is("[")) return abstractAllowed;
        if (isIdent(t1)) {
            var k = scope.lookup(t1.text);
            if (cpp && isAt(2, "::")) {
                var save = mark();
                var saveGt = pendingGt;
                diags.muted++;
                tentative++;
                try {
                    next();
                    var n = parseName(true);
                    return !isTypeKind(kindOf(n)) && kindOf(n) != PScope.CLASS_TEMPLATE;
                } catch (SyntaxError e) {
                    return false;
                } finally {
                    diags.muted--;
                    tentative--;
                    reset(save, saveGt);
                }
            }
            return !isTypeKind(k) && k != PScope.CLASS_TEMPLATE;
        }
        if (cpp && (t1.is("~") || isKw(t1, "operator"))) return true;
        if (cpp && t1.is("...")) return !abstractAllowed;
        return false;
    }

    private boolean looksLikeMemberPointerAt(int offset) {
        var save = mark();
        var saveGt = pendingGt;
        diags.muted++;
        tentative++;
        try {
            for (var i = 0; i < offset; i++) next();
            return looksLikeMemberPointer();
        } finally {
            diags.muted--;
            tentative--;
            reset(save, saveGt);
        }
    }

    private boolean looksLikeParams() {
        var save = mark();
        var saveGt = pendingGt;
        diags.muted++;
        tentative++;
        try {
            next();
            if (is(")")) return true;
            if (is("...")) return true;
            while (true) {
                if (!startsParamDecl()) return false;
                var spec = parseDeclSpec(false, false);
                if (!spec.hasTypeSpec()) return false;
                parseDeclarator(false, true);
                if (accept("=")) parseInitializer();
                if (accept("...")) {
                    return is(")");
                }
                if (accept(",")) {
                    if (is("...")) {
                        next();
                        return is(")");
                    }
                    continue;
                }
                return is(")");
            }
        } catch (SyntaxError e) {
            return false;
        } finally {
            diags.muted--;
            tentative--;
            reset(save, saveGt);
        }
    }

    private boolean startsParamDecl() {
        var t = peek();
        if (t.id == 1) {
            if (TYPE_KEYWORDS.contains(t.text)) return true;
            return switch (t.text) {
                case "const", "volatile", "struct", "union", "enum", "class", "typename", "register", "auto", "decltype",
                     "__const", "_Atomic", "typeof", "__typeof__", "restrict", "__restrict", "__attribute__", "static" -> true;
                default -> false;
            };
        }
        if (isIdent(t) || cpp && t.is("::")) {
            var save = mark();
            var saveGt = pendingGt;
            diags.muted++;
            tentative++;
            try {
                var n = parseName(true);
                var k = kindOf(n);
                return isTypeKind(k) || k == PScope.CLASS_TEMPLATE || k == PScope.CONCEPT;
            } catch (SyntaxError e) {
                return false;
            } finally {
                diags.muted--;
                tentative--;
                reset(save, saveGt);
            }
        }
        return t.is("[") && isAt(1, "[");
    }

    private Ast.DeclPart parseFunctionSuffix() {
        var open = next();
        var part = new Ast.DeclPart(Ast.PartKind.FUNC, open);
        var old = scope;
        push(new PScope(scope, "", false, false));
        try {
            if (is(")")) {
                part.noProto = !cpp;
            } else if (isKw("void") && isAt(1, ")")) {
                next();
            } else {
                while (true) {
                    if (is("...")) {
                        next();
                        part.variadic = true;
                        break;
                    }
                    var pt = peek();
                    if (!startsParamDecl() && !(isIdent(pt) && !cpp)) {
                        throw error(pt, "expected parameter declarator");
                    }
                    var spec = parseDeclSpec(false, false);
                    if (!spec.hasTypeSpec()) {
                        if (isIdent(peek()) && !cpp) {
                            diags.error(peek(), "unknown type name '" + peek().text + "'");
                            spec.anyType = true;
                            spec.nInt = 1;
                            next();
                        } else {
                            throw error(peek(), "expected parameter declarator");
                        }
                    }
                    var d = parseDeclarator(false, true);
                    parseAttributes(d.attrs);
                    var param = new Ast.Param(spec, d);
                    if (accept("=")) param.defaultArg = parseInitializer();
                    part.params.add(param);
                    if (d.name != null && tentative == 0) scope.declare(d.name.id(), PScope.VALUE);
                    if (cpp && is("...")) {
                        next();
                        part.variadic = true;
                        break;
                    }
                    if (accept(",")) continue;
                    break;
                }
            }
        } finally {
            pop(old);
        }
        if (!accept(")")) {
            diags.error(peek(), "expected ')'");
            diags.note(open, "to match this '('");
            throw new SyntaxError();
        }
        if (cpp) {
            while (true) {
                if (isKw("const")) {
                    next();
                    part.isConst = true;
                } else if (isKw("volatile")) {
                    next();
                    part.isVolatile = true;
                } else if (is("&") && !isAt(1, "&")) {
                    next();
                    part.refQual = true;
                } else if (is("&&")) {
                    next();
                    part.rrefQual = true;
                } else if (isKw("noexcept")) {
                    next();
                    part.noexcept = true;
                    if (is("(")) {
                        next();
                        part.noexceptExpr = parseExpr();
                        expect(")", "expected ')'");
                    }
                } else if (isKw("throw") && isAt(1, "(")) {
                    next();
                    skipBalanced("(", ")");
                } else if (isAttributeStart()) {
                    skipAttributes();
                } else {
                    break;
                }
            }
            if (is("->")) {
                next();
                part.trailing = parseTypeName();
            }
            while (true) {
                if (peek().kind == Token.Kind.IDENT && peek().text.equals("override") && peek().id != 1) {
                    part.overrideTok = next();
                    part.isOverride = true;
                } else if (peek().kind == Token.Kind.IDENT && peek().text.equals("final") && peek().id != 1) {
                    next();
                    part.isFinal = true;
                } else {
                    break;
                }
            }
        } else {
            skipAttributes();
        }
        return part;
    }

    Ast.TypeName parseTypeName() {
        var spec = parseDeclSpec(false, false);
        if (!spec.hasTypeSpec()) {
            if (spec.isConst || spec.isVolatile) {
                spec.nInt = 1;
                spec.anyType = true;
                if (!cpp) {
                    diags.error(peek(), "type specifier missing, defaults to 'int'; ISO C99 and later do not support implicit int");
                }
            } else {
                throw error(peek(), "expected a type");
            }
        }
        var d = parseDeclarator(true, false);
        return new Ast.TypeName(spec, d);
    }

    private Expr parseInitializer() {
        if (is("{")) return parseInitList();
        return parseAssignExpr();
    }

    private Ast.InitList parseInitList() {
        var open = next();
        enter();
        try {
            var il = new Ast.InitList(open);
            while (!is("}")) {
                if (atEof()) {
                    diags.error(peek(), "expected '}'");
                    diags.note(open, "to match this '{'");
                    throw new SyntaxError();
                }
                var designators = new ArrayList<Ast.Designator>();
                if (!cpp && isIdent(peek()) && isAt(1, ":") && !isAt(1, "::")) {
                    var ft = next();
                    next();
                    var des = new Ast.Designator(ft);
                    des.field = ft.text;
                    designators.add(des);
                } else {
                    while (is(".") && isIdent(peek(1)) || is("[") && !cpp) {
                        var dt = next();
                        var des = new Ast.Designator(dt.is(".") ? peek() : dt);
                        if (dt.is(".")) {
                            des.field = next().text;
                        } else {
                            des.index = parseCondExpr();
                            if (accept("...")) des.indexHigh = parseCondExpr();
                            if (!accept("]")) {
                                errorAfterPrev("expected ']'");
                                throw new SyntaxError();
                            }
                        }
                        designators.add(des);
                    }
                    if (!designators.isEmpty() && !accept("=") && !(cpp && is("{"))) {
                        throw error(peek(), "expected '=' or another designator");
                    }
                }
                Expr value;
                if (is("{")) {
                    value = parseInitList();
                } else {
                    value = parseAssignExpr();
                }
                var item = new Ast.InitItem(value);
                item.designators.addAll(designators);
                if (cpp && accept("...")) item.pack = true;
                il.items.add(item);
                if (!accept(",")) break;
            }
            il.close = peek();
            if (!accept("}")) {
                diags.error(peek(), "expected '}'");
                diags.note(open, "to match this '{'");
                throw new SyntaxError();
            }
            return il;
        } finally {
            leave();
        }
    }

    private Ast.Compound parseCompound(boolean newScope) {
        var open = peek();
        expect("{", "expected '{'");
        var c = new Ast.Compound(open);
        var old = scope;
        if (newScope) pushBlock();
        enter();
        try {
            while (!is("}")) {
                if (atEof()) {
                    errorAfterPrev("expected '}'");
                    diags.note(open, "to match this '{'");
                    throw new SyntaxError();
                }
                var before = p;
                try {
                    var s = parseStatement();
                    if (s != null) c.stmts.add(s);
                } catch (SyntaxError e) {
                    recover(true);
                }
                if (p == before) next();
            }
            c.close = next();
        } finally {
            leave();
            pop(old);
        }
        return c;
    }

    private @Nullable Stmt parseStatement() {
        enter();
        try {
            return parseStatementInner();
        } finally {
            leave();
        }
    }

    private Stmt parseSubStatement() {
        var old = scope;
        if (cpp) pushBlock();
        try {
            var s = parseStatement();
            return s == null ? new Ast.Null(prev()) : s;
        } finally {
            pop(old);
        }
    }

    private @Nullable Stmt parseStatementInner() {
        var t = peek();
        if (t.is("{")) return parseCompound(true);
        if (t.is(";")) {
            next();
            return new Ast.Null(t);
        }
        if (t.kind == Token.Kind.IDENT && t.text.equals("__pragma_pack")) {
            parsePragmaPack();
            return new Ast.Null(t);
        }
        if (t.id == 1) {
            switch (t.text) {
                case "if" -> {
                    return parseIf();
                }
                case "while" -> {
                    return parseWhile();
                }
                case "do" -> {
                    return parseDo();
                }
                case "for" -> {
                    return parseFor();
                }
                case "switch" -> {
                    return parseSwitch();
                }
                case "case" -> {
                    next();
                    var v = parseCondExpr();
                    Expr high = null;
                    if (accept("...")) high = parseCondExpr();
                    if (!accept(":")) {
                        errorAfterPrev("expected ':' after 'case'");
                        throw new SyntaxError();
                    }
                    var body = is("}") ? new Ast.Null(prev()) : parseStatementOrNull();
                    return new Ast.Case(t, v, high, body);
                }
                case "default" -> {
                    next();
                    if (!accept(":")) {
                        errorAfterPrev("expected ':' after 'default'");
                        throw new SyntaxError();
                    }
                    var body = is("}") ? new Ast.Null(prev()) : parseStatementOrNull();
                    return new Ast.Default(t, body);
                }
                case "break" -> {
                    next();
                    expectSemi("expected ';' after break statement");
                    return new Ast.Break(t);
                }
                case "continue" -> {
                    next();
                    expectSemi("expected ';' after continue statement");
                    return new Ast.Continue(t);
                }
                case "return" -> {
                    next();
                    Expr e = null;
                    if (!is(";")) e = cpp && is("{") ? parseInitList() : parseExpr();
                    expectSemi("expected ';' after return statement");
                    return new Ast.Return(t, e);
                }
                case "goto" -> {
                    next();
                    if (is("*")) {
                        next();
                        var target = parseExpr();
                        expectSemi("expected ';' after goto statement");
                        return new Ast.Goto(t, "", target);
                    }
                    var label = peek();
                    if (!isIdent(label)) throw error(label, "expected identifier");
                    next();
                    expectSemi("expected ';' after goto statement");
                    return new Ast.Goto(label, label.text, null);
                }
                case "try" -> {
                    if (cpp) return parseTry();
                }
                case "asm", "__asm__", "__asm" -> throw error(t, "inline assembly is not supported");
                case "__label__" -> {
                    while (!is(";") && !atEof()) next();
                    next();
                    return new Ast.Null(t);
                }
                case "co_return", "co_yield", "co_await" -> throw error(t, "coroutines are not supported");
                default -> {
                }
            }
        }
        if (isIdent(t) && isAt(1, ":") && !isAt(1, "::")) {
            next();
            next();
            skipAttributes();
            Stmt body;
            if (is("}")) {
                body = new Ast.Null(prev());
            } else {
                var s = parseStatement();
                body = s == null ? new Ast.Null(prev()) : s;
            }
            return new Ast.Label(t, t.text, body);
        }
        if (isKw("_Static_assert") || isKw("static_assert")) {
            var d = parseStaticAssert();
            return new Ast.DeclStmt(t, d);
        }
        if (cpp && (isKw("using") || isKw("namespace") && isAt(2, "="))) {
            var d = isKw("using") ? parseUsing() : parseNamespace();
            return new Ast.DeclStmt(t, d);
        }
        if (cpp && isKw("template")) throw error(t, "templates can only be declared in namespace or class scope");
        if (startsDeclaration()) {
            var d = parseDeclaration(false, false);
            if (d instanceof Ast.FuncDef) {
                diags.error(t, "function definition is not allowed here");
            }
            return new Ast.DeclStmt(t, d);
        }
        var e = parseExpr();
        if (!accept(";")) {
            errorAfterPrev("expected ';' after expression");
            recover(true);
        }
        return new Ast.ExprStmt(t, e);
    }

    private Stmt parseStatementOrNull() {
        var s = parseStatement();
        return s == null ? new Ast.Null(prev()) : s;
    }

    private Expr parseParenCond(String kw) {
        if (!accept("(")) {
            throw error(peek(), "expected '(' after '" + kw + "'");
        }
        var e = parseExpr();
        expectCloseParen();
        return e;
    }

    private void expectCloseParen() {
        if (accept(")")) return;
        errorAfterPrev("expected ')'");
        throw new SyntaxError();
    }

    private void parseCondition(String kw, CondTarget target, boolean allowInit) {
        var open = peek();
        if (!accept("(")) throw error(peek(), "expected '(' after '" + kw + "'");
        if (cpp) {
            if (allowInit && startsDeclaration()) {
                var save = mark();
                var saveGt = pendingGt;
                var d = parseConditionDecl();
                if (accept(";")) {
                    target.init = new Ast.DeclStmt(open, d);
                } else {
                    if (!(d instanceof Ast.SimpleDecl sd) || sd.decls.size() != 1) {
                        reset(save, saveGt);
                        throw error(peek(), "expected expression");
                    }
                    target.condDecl = sd;
                    expectCloseParen();
                    return;
                }
            } else if (allowInit && !is(";")) {
                var e = parseExpr();
                if (accept(";")) {
                    target.init = new Ast.ExprStmt(open, e);
                } else {
                    target.cond = e;
                    expectCloseParen();
                    return;
                }
            } else if (allowInit && accept(";")) {
                target.init = null;
            }
            if (startsDeclaration()) {
                var d = parseConditionDecl();
                if (d instanceof Ast.SimpleDecl sd && sd.decls.size() == 1) {
                    target.condDecl = sd;
                } else {
                    throw error(open, "expected expression");
                }
            } else {
                target.cond = parseExpr();
            }
            expectCloseParen();
            return;
        }
        target.cond = parseExpr();
        expectCloseParen();
    }

    private Decl parseConditionDecl() {
        var start = peek();
        var spec = parseDeclSpec(false, false);
        var sd = new Ast.SimpleDecl(start, spec);
        while (true) {
            var d = parseDeclarator(false, false);
            if (accept("=")) {
                d.init = parseInitializer();
            } else if (is("{")) {
                d.init = parseInitList();
                d.braceInit = true;
            }
            registerDeclarator(spec, d);
            sd.decls.add(d);
            if (!accept(",")) break;
        }
        return sd;
    }

    private static final class CondTarget {
        @Nullable Stmt init;
        @Nullable Expr cond;
        Ast.@Nullable SimpleDecl condDecl;
    }

    private Stmt parseIf() {
        var t = next();
        var isConstexpr = false;
        var negated = false;
        if (cpp && isKw("constexpr")) {
            next();
            isConstexpr = true;
        }
        if (cpp && is("!") && isKw(peek(1), "consteval")) {
            next();
            negated = true;
        }
        if (cpp && isKw("consteval")) {
            next();
            var body = parseCompound(true);
            Stmt otherwise = null;
            if (isKw("else")) {
                next();
                otherwise = parseSubStatement();
            }
            return negated ? body : otherwise == null ? new Ast.Null(t) : otherwise;
        }
        var old = scope;
        pushBlock();
        try {
            var ct = new CondTarget();
            parseCondition("if", ct, true);
            var then = parseSubStatement();
            Stmt otherwise = null;
            if (isKw("else")) {
                next();
                otherwise = parseSubStatement();
            }
            var s = new Ast.If(t, then);
            s.init = ct.init;
            s.cond = ct.cond;
            s.condDecl = ct.condDecl;
            s.otherwise = otherwise;
            s.isConstexpr = isConstexpr;
            return s;
        } finally {
            pop(old);
        }
    }

    private Stmt parseWhile() {
        var t = next();
        var old = scope;
        pushBlock();
        try {
            var ct = new CondTarget();
            parseCondition("while", ct, false);
            var body = parseSubStatement();
            var s = new Ast.While(t, body);
            s.cond = ct.cond;
            s.condDecl = ct.condDecl;
            return s;
        } finally {
            pop(old);
        }
    }

    private Stmt parseDo() {
        var t = next();
        var body = parseSubStatement();
        if (!isKw("while")) {
            throw error(peek(), "expected 'while' in do/while loop");
        }
        next();
        var cond = parseParenCond("while");
        expectSemi("expected ';' after do/while statement");
        return new Ast.DoWhile(t, body, cond);
    }

    private Stmt parseFor() {
        var t = next();
        if (!is("(")) throw error(peek(), "expected '(' after 'for'");
        var open = next();
        var old = scope;
        pushBlock();
        try {
            Stmt init = null;
            if (is(";")) {
                next();
            } else if (startsDeclaration()) {
                var start = peek();
                var spec = parseDeclSpec(false, false);
                var sd = new Ast.SimpleDecl(start, spec);
                var first = true;
                while (true) {
                    var d = parseDeclarator(false, false);
                    if (first && cpp && is(":")) {
                        next();
                        registerDeclarator(spec, d);
                        sd.decls.add(d);
                        var range = is("{") ? parseInitList() : parseExpr();
                        expectCloseParen();
                        var body = parseSubStatement();
                        return new Ast.RangeFor(t, sd, range, body);
                    }
                    first = false;
                    if (accept("=")) {
                        d.init = parseInitializer();
                    } else if (cpp && is("{")) {
                        d.init = parseInitList();
                        d.braceInit = true;
                    }
                    registerDeclarator(spec, d);
                    sd.decls.add(d);
                    if (!accept(",")) break;
                }
                expectSemi("expected ';' in 'for' statement specifier");
                init = new Ast.DeclStmt(start, sd);
            } else {
                var e = parseExpr();
                expectSemi("expected ';' in 'for' statement specifier");
                init = new Ast.ExprStmt(open, e);
            }
            Expr cond = null;
            Ast.SimpleDecl condDecl = null;
            if (!is(";")) {
                if (cpp && startsDeclaration()) {
                    var start = peek();
                    var spec = parseDeclSpec(false, false);
                    var d = parseDeclarator(false, false);
                    var sd = new Ast.SimpleDecl(start, spec);
                    if (is(":")) {
                        next();
                        registerDeclarator(spec, d);
                        sd.decls.add(d);
                        var range = parseExpr();
                        expectCloseParen();
                        var body = parseSubStatement();
                        var rf = new Ast.RangeFor(t, sd, range, body);
                        rf.init = init;
                        return rf;
                    }
                    if (accept("=")) d.init = parseInitializer();
                    else if (is("{")) {
                        d.init = parseInitList();
                        d.braceInit = true;
                    }
                    registerDeclarator(spec, d);
                    sd.decls.add(d);
                    condDecl = sd;
                } else {
                    cond = parseExpr();
                }
            }
            expectSemi("expected ';' in 'for' statement specifier");
            Expr step = null;
            if (!is(")")) step = parseExpr();
            expectCloseParen();
            var body = parseSubStatement();
            var s = new Ast.For(t, body);
            s.init = init;
            s.cond = cond;
            s.condDecl = condDecl;
            s.step = step;
            return s;
        } finally {
            pop(old);
        }
    }

    private Stmt parseSwitch() {
        var t = next();
        var old = scope;
        pushBlock();
        try {
            var ct = new CondTarget();
            parseCondition("switch", ct, true);
            var body = parseSubStatement();
            var s = new Ast.Switch(t, body);
            s.init = ct.init;
            s.cond = ct.cond;
            s.condDecl = ct.condDecl;
            return s;
        } finally {
            pop(old);
        }
    }

    private Stmt parseTry() {
        var t = next();
        var body = parseCompound(true);
        var tr = new Ast.Try(t, body);
        if (!isKw("catch")) throw error(peek(), "expected catch");
        while (isKw("catch")) tr.handlers.add(parseHandler());
        return tr;
    }

    private Ast.Handler parseHandler() {
        var t = next();
        expect("(", "expected '('");
        var old = scope;
        pushBlock();
        try {
            Ast.Param param = null;
            if (is("...")) {
                next();
            } else {
                var spec = parseDeclSpec(false, false);
                var d = parseDeclarator(false, true);
                param = new Ast.Param(spec, d);
                if (d.name != null && tentative == 0) scope.declare(d.name.id(), PScope.VALUE);
            }
            expect(")", "expected ')'");
            var body = parseCompound(false);
            return new Ast.Handler(t, param, body);
        } finally {
            pop(old);
        }
    }

    Expr parseExpr() {
        enter();
        try {
            var e = parseAssignExpr();
            while (is(",")) {
                var t = next();
                var r = parseAssignExpr();
                e = new Ast.Binary(t, ",", e, r);
            }
            return e;
        } finally {
            leave();
        }
    }

    private static boolean isAssignOp(String s) {
        return switch (s) {
            case "=", "+=", "-=", "*=", "/=", "%=", "<<=", ">>=", "&=", "^=", "|=" -> true;
            default -> false;
        };
    }

    Expr parseAssignExpr() {
        enter();
        try {
            if (cpp && isKw("throw")) {
                var t = next();
                Expr e = null;
                if (!is(";") && !is(")") && !is(",") && !is(":") && !is("}")) e = parseAssignExpr();
                return new Ast.Throw(t, e);
            }
            var lhs = parseCondExpr();
            var t = peek();
            if (t.kind == Token.Kind.PUNCT && isAssignOp(t.text) && !(noGt && t.text.equals(">>="))) {
                next();
                Expr rhs = cpp && is("{") ? parseInitList() : parseAssignExpr();
                return new Ast.Binary(t, t.text, lhs, rhs);
            }
            return lhs;
        } finally {
            leave();
        }
    }

    Expr parseCondExpr() {
        var c = parseBinary(1);
        if (is("?")) {
            var t = next();
            Expr a = null;
            if (!is(":")) {
                var save = noGt;
                noGt = false;
                try {
                    a = parseExpr();
                } finally {
                    noGt = save;
                }
            }
            if (!accept(":")) {
                diags.error(peek(), "expected ':'");
                diags.note(t, "to match this '?'");
                throw new SyntaxError();
            }
            enter();
            try {
                var b = parseAssignExprOrThrow();
                return new Ast.Cond(t, c, a, b);
            } finally {
                leave();
            }
        }
        return c;
    }

    private Expr parseAssignExprOrThrow() {
        if (cpp) return parseAssignExpr();
        return parseCondExpr();
    }

    private int binaryPrec(Token t) {
        if (t.kind != Token.Kind.PUNCT) return -1;
        return switch (t.text) {
            case "||" -> 1;
            case "&&" -> 2;
            case "|" -> 3;
            case "^" -> 4;
            case "&" -> 5;
            case "==", "!=" -> 6;
            case "<", "<=", ">=" -> 7;
            case ">" -> noGt ? -1 : 7;
            case "<=>" -> cpp ? 8 : -1;
            case "<<" -> 9;
            case ">>" -> noGt ? -1 : 9;
            case "+", "-" -> 10;
            case "*", "/", "%" -> 11;
            case ".*", "->*" -> cpp ? 12 : -1;
            default -> -1;
        };
    }

    private Expr parseBinary(int minPrec) {
        var lhs = parseCastExpr();
        var chain = 0;
        while (true) {
            var t = peek();
            if (pendingGt) return lhs;
            var prec = binaryPrec(t);
            if (prec < minPrec) return lhs;
            next();
            Expr rhs;
            enter();
            try {
                rhs = prec == 12 ? parseCastExpr() : parseBinary(prec + 1);
            } finally {
                leave();
            }
            lhs = new Ast.Binary(t, t.text, lhs, rhs);
            if (++chain > MAX_DEPTH) {
                diags.fatal(t, "too deeply nested");
            }
        }
    }

    private Expr parseCastExpr() {
        var t = peek();
        if (t.is("(") && isCastStart()) {
            var open = next();
            var type = parseTypeName();
            expect(")", "expected ')'");
            if (is("{")) {
                var init = parseInitList();
                return parsePostfixTail(new Ast.CompoundLit(open, type, init));
            }
            enter();
            try {
                var e = parseCastExpr();
                return new Ast.Cast(open, "c", type, e);
            } finally {
                leave();
            }
        }
        return parseUnaryExpr();
    }

    private boolean isCastStart() {
        var save = mark();
        var saveGt = pendingGt;
        next();
        try {
            if (!startsTypeName()) return false;
            if (cpp) {
                diags.muted++;
                tentative++;
                try {
                    parseTypeName();
                    return is(")");
                } catch (SyntaxError e) {
                    return false;
                } finally {
                    diags.muted--;
                    tentative--;
                }
            }
            return true;
        } finally {
            reset(save, saveGt);
        }
    }

    private Expr parseUnaryExpr() {
        enter();
        try {
            return parseUnaryInner();
        } finally {
            leave();
        }
    }

    private Expr parseUnaryInner() {
        var t = peek();
        if (t.kind == Token.Kind.PUNCT) {
            switch (t.text) {
                case "++", "--" -> {
                    next();
                    var e = parseUnaryExpr();
                    return new Ast.Unary(t, t.text, e, false);
                }
                case "+", "-", "!", "~", "*", "&" -> {
                    next();
                    var e = parseCastExpr();
                    return new Ast.Unary(t, t.text, e, false);
                }
                case "&&" -> {
                    if (!cpp && isIdent(peek(1))) {
                        next();
                        var label = next();
                        return new Ast.Unary(t, "&&", new Ast.Ident(Ast.Name.of(label, label.text)), false);
                    }
                    if (cpp) {
                        throw error(t, "expected expression");
                    }
                }
                case "::" -> {
                    if (cpp && (isKw(peek(1), "new") || isKw(peek(1), "delete"))) {
                        next();
                        var e = parseUnaryInner();
                        if (e instanceof Ast.New n) n.global = true;
                        return e;
                    }
                }
                default -> {
                }
            }
        }
        if (t.id == 1) {
            switch (t.text) {
                case "sizeof" -> {
                    next();
                    if (cpp && is("...")) {
                        next();
                        expect("(", "expected '('");
                        var n = parseName(false);
                        expect(")", "expected ')'");
                        return new Ast.SizeofPack(t, n);
                    }
                    if (is("(") && isCastStart()) {
                        next();
                        var type = parseTypeName();
                        expect(")", "expected ')'");
                        if (is("{")) {
                            var init = parseInitList();
                            return new Ast.SizeOf(t, false, null, parsePostfixTail(new Ast.CompoundLit(t, type, init)));
                        }
                        return new Ast.SizeOf(t, false, type, null);
                    }
                    var e = parseUnaryExpr();
                    return new Ast.SizeOf(t, false, null, e);
                }
                case "_Alignof", "alignof", "__alignof__", "__alignof" -> {
                    next();
                    if (is("(") && isCastStart()) {
                        next();
                        var type = parseTypeName();
                        expect(")", "expected ')'");
                        return new Ast.SizeOf(t, true, type, null);
                    }
                    var e = parseUnaryExpr();
                    return new Ast.SizeOf(t, true, null, e);
                }
                case "new" -> {
                    if (cpp) return parseNew();
                }
                case "delete" -> {
                    if (cpp) {
                        next();
                        var array = false;
                        if (is("[") && isAt(1, "]")) {
                            next();
                            next();
                            array = true;
                        }
                        var e = parseCastExpr();
                        return new Ast.Delete(t, e, array, false);
                    }
                }
                case "noexcept" -> {
                    if (cpp) {
                        next();
                        expect("(", "expected '('");
                        var e = parseExpr();
                        expect(")", "expected ')'");
                        return new Ast.Noexcept(t, e);
                    }
                }
                case "__extension__" -> {
                    next();
                    return parseCastExpr();
                }
                case "co_await" -> throw error(t, "coroutines are not supported");
                default -> {
                }
            }
        }
        return parsePostfixExpr();
    }

    private Expr parseNew() {
        var t = next();
        var n = new Ast.New(t);
        if (is("(")) {
            var save = mark();
            var saveGt = pendingGt;
            next();
            if (startsTypeName()) {
                diags.muted++;
                tentative++;
                var isType = false;
                try {
                    parseTypeName();
                    isType = is(")");
                } catch (SyntaxError e) {
                    isType = false;
                } finally {
                    diags.muted--;
                    tentative--;
                }
                reset(save, saveGt);
                if (isType) {
                    next();
                    n.type = parseTypeName();
                    expect(")", "expected ')'");
                    parseNewInit(n);
                    return n;
                }
            } else {
                reset(save, saveGt);
            }
            next();
            n.placement.addAll(parseArgList(")"));
        }
        var spec = parseDeclSpec(false, false);
        if (!spec.hasTypeSpec()) throw error(peek(), "expected a type");
        var d = new Ast.Declarator(peek());
        var ptrs = new ArrayList<Ast.DeclPart>();
        collectPtrOperators(ptrs);
        var dims = new ArrayList<Ast.DeclPart>();
        while (is("[")) {
            var bt = next();
            var part = new Ast.DeclPart(Ast.PartKind.ARRAY, bt);
            if (!is("]")) part.size = parseExpr();
            expect("]", "expected ']'");
            dims.add(part);
        }
        d.parts.addAll(dims);
        for (var i = ptrs.size() - 1; i >= 0; i--) d.parts.add(ptrs.get(i));
        n.type = new Ast.TypeName(spec, d);
        parseNewInit(n);
        return n;
    }

    private void parseNewInit(Ast.New n) {
        if (is("(")) {
            next();
            n.init = parseArgList(")");
        } else if (is("{")) {
            var il = parseInitList();
            var args = new ArrayList<Expr>();
            args.add(il);
            n.init = args;
            n.braces = true;
        }
    }

    private List<Expr> parseArgList(String close) {
        var args = new ArrayList<Expr>();
        var open = prev();
        var save = noGt;
        noGt = false;
        try {
            if (accept(close)) return args;
            while (true) {
                Expr a = cpp && is("{") ? parseInitList() : parseAssignExpr();
                if (cpp && is("...")) {
                    var dt = next();
                    a = new Ast.PackExpansion(dt, a);
                }
                args.add(a);
                if (accept(",")) continue;
                if (accept(close)) return args;
                if (atEof() || is(";") || is("}")) {
                    errorAfterPrev("expected ')'");
                    diags.note(open, "to match this '('");
                    throw new SyntaxError();
                }
                diags.error(peek(), "expected ')'");
                diags.note(open, "to match this '('");
                throw new SyntaxError();
            }
        } finally {
            noGt = save;
        }
    }

    private Expr parsePostfixExpr() {
        var e = parsePrimary();
        return parsePostfixTail(e);
    }

    private Expr parsePostfixTail(Expr e) {
        var chain = 0;
        while (true) {
            if (pendingGt) return e;
            var t = peek();
            if (++chain > MAX_DEPTH) diags.fatal(t, "too deeply nested");
            if (t.is("[") && !(cpp && isAt(1, "["))) {
                next();
                var save = noGt;
                noGt = false;
                Expr idx;
                try {
                    idx = cpp && is("{") ? parseInitList() : parseExpr();
                } finally {
                    noGt = save;
                }
                if (!accept("]")) {
                    errorAfterPrev("expected ']'");
                    throw new SyntaxError();
                }
                e = new Ast.Index(t, e, idx);
            } else if (t.is("(")) {
                next();
                var args = parseArgList(")");
                e = new Ast.Call(t, e, args, prev());
            } else if (t.is(".") || t.is("->")) {
                next();
                var mt = peek();
                Ast.Name member;
                if (cpp && mt.is("~")) {
                    next();
                    var id = next();
                    member = Ast.Name.of(id, "~" + id.text);
                } else if (cpp && (isIdent(mt) || isKw(mt, "operator") || isKw(mt, "template") || mt.is("::"))) {
                    member = parseMemberName();
                } else if (isIdent(mt)) {
                    next();
                    member = Ast.Name.of(mt, mt.text);
                } else {
                    throw error(mt, "expected member name");
                }
                e = new Ast.Member(t, e, t.is("->"), member);
            } else if (t.is("++") || t.is("--")) {
                next();
                e = new Ast.Unary(t, t.text, e, true);
            } else {
                return e;
            }
        }
    }

    private Ast.Name parseMemberName() {
        var t = peek();
        var n = new Ast.Name(t);
        if (is("::")) {
            next();
            n.global = true;
        }
        while (true) {
            var templateKw = false;
            if (isKw("template")) {
                next();
                templateKw = true;
            }
            var pt = peek();
            Ast.NamePart part;
            if (isKw(pt, "operator")) {
                part = parseOperatorName();
            } else if (pt.is("~") && isIdent(peek(1))) {
                next();
                var id = next();
                part = new Ast.NamePart(id, "~" + id.text);
            } else if (isIdent(pt)) {
                next();
                part = new Ast.NamePart(pt, pt.text);
                if (is("<") && (templateKw || knownTemplates.contains(pt.text) && looksLikeTemplateArgs())) {
                    part.targs = parseTemplateArgs();
                }
            } else {
                throw error(pt, "expected unqualified-id");
            }
            n.parts.add(part);
            if (is("::") && !isAt(1, "*")) {
                next();
                continue;
            }
            return n;
        }
    }

    private boolean looksLikeTemplateArgs() {
        var save = mark();
        var saveGt = pendingGt;
        diags.muted++;
        tentative++;
        try {
            parseTemplateArgs();
            var t = peek();
            return t.is("(") || t.is("::") || t.is(";") || t.is(")") || t.is(",");
        } catch (SyntaxError e) {
            return false;
        } finally {
            diags.muted--;
            tentative--;
            reset(save, saveGt);
        }
    }

    private Ast.@Nullable StrLit parseStringLiteral() {
        var t = peek();
        if (t.kind != Token.Kind.STRING) {
            diags.error(t, "expected string literal");
            return null;
        }
        return (Ast.StrLit) parseStrings();
    }

    private Expr parseStrings() {
        var first = peek();
        var parts = new ArrayList<Literals.Str>();
        char prefix = 0;
        String udSuffix = null;
        while (peek().kind == Token.Kind.STRING) {
            var t = next();
            var s = Literals.parseString(t.text);
            if (s == null) {
                diags.error(t, "invalid string literal");
                continue;
            }
            if (s.prefix != 0 && s.prefix != '8') {
                if (prefix != 0 && prefix != '8' && prefix != s.prefix) {
                    diags.error(t, "unsupported non-standard concatenation of string literals");
                }
                prefix = s.prefix;
            } else if (s.prefix == '8' && prefix == 0) {
                prefix = '8';
            }
            parts.add(s);
            var nt = peek();
            if (cpp && nt.kind == Token.Kind.IDENT && !nt.spaceBefore && nt.text.startsWith("_") || cpp && nt.kind == Token.Kind.IDENT
                && !nt.spaceBefore && (nt.text.equals("s") || nt.text.equals("sv"))) {
                udSuffix = next().text;
            }
        }
        var count = 0;
        for (var s : parts) count += s.units.length;
        var units = new long[count];
        var i = 0;
        for (var s : parts) {
            System.arraycopy(s.units, 0, units, i, s.units.length);
            i += s.units.length;
        }
        var lit = new Ast.StrLit(first, units, prefix);
        lit.udSuffix = udSuffix;
        return lit;
    }

    private Expr parsePrimary() {
        var t = peek();
        switch (t.kind) {
            case NUMBER -> {
                next();
                return parseNumber(t);
            }
            case CHAR -> {
                next();
                var c = Literals.parseChar(t.text, cpp);
                if (c == null) {
                    diags.error(t, t.text.length() <= 2 ? "empty character constant" : "invalid character constant");
                    return new Ast.IntLit(t, new Literals.Int(0, false, 0, true, false, false));
                }
                return new Ast.CharLit(t, c);
            }
            case STRING -> {
                return parseStrings();
            }
            case OTHER -> {
                next();
                throw error(t, "expected expression");
            }
            case EOF -> throw error(t, "expected expression");
            default -> {
            }
        }
        if (t.is("(")) {
            var open = next();
            if (is("{")) {
                var body = parseCompound(true);
                expect(")", "expected ')'");
                return new Ast.StmtExpr(open, body);
            }
            var save = noGt;
            noGt = false;
            try {
                if (cpp && isFoldStart()) return parseFold(open);
                var e = parseExpr();
                if (cpp && is("...")) {
                    throw error(peek(), "expected ')'");
                }
                if (!accept(")")) {
                    diags.error(peek(), "expected ')'");
                    diags.note(open, "to match this '('");
                    throw new SyntaxError();
                }
                e.parens = true;
                e.first = open;
                return e;
            } finally {
                noGt = save;
            }
        }
        if (cpp && t.is("[") && !isAt(1, "[")) return parseLambda();
        if (cpp && t.is("{")) {
            return parseInitList();
        }
        if (t.id == 1) {
            switch (t.text) {
                case "true", "false" -> {
                    next();
                    return new Ast.BoolLit(t, t.text.equals("true"));
                }
                case "nullptr" -> {
                    next();
                    return new Ast.NullptrLit(t);
                }
                case "this" -> {
                    if (cpp) {
                        next();
                        return new Ast.This(t);
                    }
                }
                case "_Generic" -> {
                    return parseGeneric();
                }
                case "__builtin_va_arg" -> {
                    next();
                    expect("(", "expected '('");
                    var b = new Ast.TypeBuiltin(t, "__builtin_va_arg");
                    b.args.add(parseAssignExpr());
                    expect(",", "expected ','");
                    b.types.add(parseTypeName());
                    expect(")", "expected ')'");
                    return b;
                }
                case "__builtin_offsetof" -> {
                    next();
                    expect("(", "expected '('");
                    var b = new Ast.TypeBuiltin(t, "__builtin_offsetof");
                    b.types.add(parseTypeName());
                    expect(",", "expected ','");
                    var ft = next();
                    var d0 = new Ast.Designator(ft);
                    d0.field = ft.text;
                    b.path.add(d0);
                    while (is(".") || is("[")) {
                        var dt = next();
                        var des = new Ast.Designator(dt.is(".") ? peek() : dt);
                        if (dt.is(".")) {
                            des.field = next().text;
                        } else {
                            des.index = parseExpr();
                            expect("]", "expected ']'");
                        }
                        b.path.add(des);
                    }
                    expect(")", "expected ')'");
                    return b;
                }
                case "__builtin_types_compatible_p" -> {
                    next();
                    expect("(", "expected '('");
                    var b = new Ast.TypeBuiltin(t, "__builtin_types_compatible_p");
                    b.types.add(parseTypeName());
                    expect(",", "expected ','");
                    b.types.add(parseTypeName());
                    expect(")", "expected ')'");
                    return b;
                }
                case "static_cast", "dynamic_cast", "const_cast", "reinterpret_cast" -> {
                    if (cpp) {
                        next();
                        expect("<", "expected '<'");
                        var save = noGt;
                        noGt = true;
                        Ast.TypeName type;
                        try {
                            type = parseTypeName();
                        } finally {
                            noGt = save;
                        }
                        closeTemplateArgs(t);
                        expect("(", "expected '('");
                        var save2 = noGt;
                        noGt = false;
                        try {
                            var e = parseExpr();
                            expect(")", "expected ')'");
                            return new Ast.Cast(t, t.text.substring(0, t.text.indexOf('_')), type, e);
                        } finally {
                            noGt = save2;
                        }
                    }
                }
                case "typeid" -> {
                    if (cpp) {
                        next();
                        expect("(", "expected '('");
                        var save = noGt;
                        noGt = false;
                        try {
                            if (startsTypeName() && typeIdEndsAtParen()) {
                                var type = parseTypeName();
                                expect(")", "expected ')'");
                                return new Ast.Typeid(t, type, null);
                            }
                            var e = parseExpr();
                            expect(")", "expected ')'");
                            return new Ast.Typeid(t, null, e);
                        } finally {
                            noGt = save;
                        }
                    }
                }
                case "requires" -> {
                    if (cpp) {
                        next();
                        if (is("(")) skipBalanced("(", ")");
                        skipBalanced("{", "}");
                        return new Ast.Requires(t);
                    }
                }
                default -> {
                    if (cpp && (t.text.equals("typename") || t.text.equals("decltype") || t.text.equals("operator"))) {
                        break;
                    }
                    if (cpp && TYPE_KEYWORDS.contains(t.text)) {
                        var spec = parseDeclSpec(false, false);
                        var type = new Ast.TypeName(spec, new Ast.Declarator(peek()));
                        if (is("(")) {
                            next();
                            var args = parseArgList(")");
                            return new Ast.Construct(t, type, args, false);
                        }
                        if (is("{")) {
                            var il = parseInitList();
                            var args = new ArrayList<Expr>();
                            for (var item : il.items) args.add(item.value);
                            return new Ast.Construct(t, type, args, true);
                        }
                        throw error(peek(), "expected '(' for function-style cast or type construction");
                    } else if (TYPE_KEYWORDS.contains(t.text) || t.text.equals("struct") || t.text.equals("union")
                        || t.text.equals("enum") || t.text.equals("const")) {
                        throw error(t, "expected expression");
                    } else {
                        throw error(t, "expected expression");
                    }
                }
            }
        }
        if (isIdent(t) || cpp && (t.is("::") || isKw(t, "operator") || t.is("~") && isIdent(peek(1)) || isKw(t, "typename")
            || isKw(t, "decltype"))) {
            if (cpp && isKw(t, "typename")) {
                var spec = parseDeclSpec(false, false);
                var type = new Ast.TypeName(spec, new Ast.Declarator(peek()));
                return parseConstructAfterType(t, type);
            }
            if (cpp && isKw(t, "decltype")) {
                var spec = parseDeclSpec(false, false);
                var type = new Ast.TypeName(spec, new Ast.Declarator(peek()));
                if (is("::")) {
                    throw error(peek(), "expected expression");
                }
                return parseConstructAfterType(t, type);
            }
            var name = parseName(true);
            var k = kindOf(name);
            if (cpp && (isTypeKind(k) || k == PScope.CLASS_TEMPLATE) && (is("(") || is("{"))) {
                var spec = new Ast.DeclSpec(t);
                spec.typeName = name;
                spec.anyType = true;
                var type = new Ast.TypeName(spec, new Ast.Declarator(peek()));
                return parseConstructAfterType(t, type);
            }
            if (k == PScope.CONCEPT && name.last().targs != null) {
                return new Ast.BoolLit(t, true);
            }
            return new Ast.Ident(name);
        }
        throw error(t, "expected expression");
    }

    private boolean typeIdEndsAtParen() {
        var save = mark();
        var saveGt = pendingGt;
        diags.muted++;
        tentative++;
        try {
            parseTypeName();
            return is(")");
        } catch (SyntaxError e) {
            return false;
        } finally {
            diags.muted--;
            tentative--;
            reset(save, saveGt);
        }
    }

    private Expr parseConstructAfterType(Token t, Ast.TypeName type) {
        if (is("(")) {
            next();
            var args = parseArgList(")");
            return new Ast.Construct(t, type, args, false);
        }
        if (is("{")) {
            var il = parseInitList();
            var args = new ArrayList<Expr>();
            for (var item : il.items) args.add(item.value);
            var c = new Ast.Construct(t, type, args, true);
            return c;
        }
        throw error(peek(), "expected '(' for function-style cast or type construction");
    }

    private boolean isFoldStart() {
        if (is("...")) return true;
        if (!pendingGt && !ellipsisInsideParens()) return false;
        var save = mark();
        var saveGt = pendingGt;
        diags.muted++;
        tentative++;
        try {
            parseCastExpr();
            var op = peek();
            if (op.kind != Token.Kind.PUNCT) return false;
            if (!isFoldOp(op.text)) return false;
            next();
            return is("...");
        } catch (SyntaxError e) {
            return false;
        } finally {
            diags.muted--;
            tentative--;
            reset(save, saveGt);
        }
    }

    private boolean ellipsisInsideParens() {
        var depth = 0;
        for (var i = p; i < toks.size(); i++) {
            var t = toks.get(i);
            if (t.kind == Token.Kind.EOF) return false;
            if (t.kind != Token.Kind.PUNCT) continue;
            switch (t.text) {
                case "(", "[", "{" -> depth++;
                case ")", "]", "}" -> {
                    if (depth == 0) return false;
                    depth--;
                }
                case ";" -> {
                    if (depth == 0) return false;
                }
                case "..." -> {
                    if (depth == 0) return true;
                }
                default -> {
                }
            }
        }
        return false;
    }

    private static boolean isFoldOp(String s) {
        return switch (s) {
            case "+", "-", "*", "/", "%", "^", "&", "|", "<<", ">>", "+=", "-=", "*=", "/=", "%=", "^=", "&=", "|=", "<<=",
                 ">>=", "=", "==", "!=", "<", ">", "<=", ">=", "&&", "||", ",", ".*", "->*" -> true;
            default -> false;
        };
    }

    private Expr parseFold(Token open) {
        if (is("...")) {
            next();
            var op = next();
            var pack = parseCastExprForFold();
            expect(")", "expected ')'");
            return new Ast.Fold(open, op.text, null, pack, false);
        }
        var lhs = parseCastExprForFold();
        var op = next();
        expect("...", "expected '...'");
        if (is(")")) {
            next();
            return new Ast.Fold(open, op.text, lhs, null, true);
        }
        var op2 = next();
        if (!op2.text.equals(op.text)) diags.error(op2, "operators in a fold expression must be the same");
        var rhs = parseCastExprForFold();
        expect(")", "expected ')'");
        var f = new Ast.Fold(open, op.text, lhs, rhs, true);
        return f;
    }

    private Expr parseCastExprForFold() {
        return parseCastExpr();
    }

    private Expr parseGeneric() {
        var t = next();
        expect("(", "expected '('");
        var control = parseAssignExpr();
        var g = new Ast.Generic(t, control);
        while (accept(",")) {
            Ast.TypeName type = null;
            if (isKw("default")) {
                next();
            } else {
                type = parseTypeName();
            }
            expect(":", "expected ':'");
            var value = parseAssignExpr();
            g.assocs.add(new Ast.GenericAssoc(type, value));
        }
        expect(")", "expected ')'");
        return g;
    }

    private Expr parseNumber(Token t) {
        var text = t.text;
        if (Literals.looksFloat(text) && !(text.startsWith("0x") || text.startsWith("0X")) || (text.startsWith("0x") || text.startsWith("0X"))
            && (text.contains("p") || text.contains("P"))) {
            var f = Literals.parseFloat(text);
            if (f == null) {
                var ud = splitUdSuffix(text);
                if (cpp && ud != null) {
                    var inner = Literals.parseFloat(ud[0]);
                    if (inner != null) return udCall(t, new Ast.FloatLit(t, inner), ud[1]);
                }
                diags.error(t, "invalid floating point literal '" + text + "'");
                return new Ast.FloatLit(t, new Literals.Flt(0, (char) 0));
            }
            return new Ast.FloatLit(t, f);
        }
        var lit = Literals.parseInteger(text);
        if (lit == null) {
            var ud = splitUdSuffix(text);
            if (cpp && ud != null) {
                var inner = Literals.parseInteger(ud[0]);
                if (inner != null) return udCall(t, new Ast.IntLit(t, inner), ud[1]);
                var innerF = Literals.parseFloat(ud[0]);
                if (innerF != null) return udCall(t, new Ast.FloatLit(t, innerF), ud[1]);
            }
            var suffixStart = 0;
            while (suffixStart < text.length() && (Character.isLetterOrDigit(text.charAt(suffixStart)))) {
                if (Character.isLetter(text.charAt(suffixStart)) && suffixStart > 0 && !(text.startsWith("0x") || text.startsWith("0X"))) break;
                suffixStart++;
            }
            if (text.length() > 1 && text.charAt(0) == '0' && Character.isDigit(text.charAt(1))) {
                for (var i = 1; i < text.length(); i++) {
                    var c = text.charAt(i);
                    if (c == '8' || c == '9') {
                        diags.error(t.line, t.col + i, t.col + i + 1, "invalid digit '" + c + "' in octal constant");
                        return new Ast.IntLit(t, new Literals.Int(0, false, 0, true, false, false));
                    }
                }
            }
            diags.error(t, "invalid suffix '" + text.substring(Math.min(suffixStart, text.length())) + "' on integer constant");
            return new Ast.IntLit(t, new Literals.Int(0, false, 0, true, false, false));
        }
        if (lit.tooLarge) {
            diags.error(t, "integer literal is too large to be represented in any integer type");
        }
        return new Ast.IntLit(t, lit);
    }

    private static String @Nullable [] splitUdSuffix(String text) {
        var hex = text.startsWith("0x") || text.startsWith("0X");
        for (var i = text.length() - 1; i >= 0; i--) {
            var c = text.charAt(i);
            if (!(Character.isLetter(c) || c == '_')) {
                var prefix = text.substring(0, i + 1);
                var suffix = text.substring(i + 1);
                if (suffix.isEmpty()) return null;
                if (hex && suffix.matches("[a-fA-F]+")) continue;
                return new String[]{ prefix, suffix };
            }
        }
        return null;
    }

    private Expr udCall(Token t, Expr literal, String suffix) {
        var name = Ast.Name.of(t, "operator\"\"" + suffix);
        var args = new ArrayList<Expr>();
        var spec = new Ast.DeclSpec(t);
        spec.anyType = true;
        spec.nLong = literal instanceof Ast.IntLit ? 2 : 1;
        if (literal instanceof Ast.IntLit) {
            spec.nUnsigned = 1;
        } else {
            spec.nDouble = 1;
        }
        args.add(new Ast.Cast(t, "c", new Ast.TypeName(spec, new Ast.Declarator(t)), literal));
        return new Ast.Call(t, new Ast.Ident(name), args, t);
    }

    private Expr parseLambda() {
        var t = next();
        var lam = new Ast.Lambda(t);
        while (!is("]")) {
            if (atEof()) throw error(peek(), "expected ']'");
            var ct = peek();
            if (ct.is("=") && (isAt(1, ",") || isAt(1, "]"))) {
                next();
                lam.captures.add(new Ast.Capture(ct, "=", false));
            } else if (ct.is("&") && (isAt(1, ",") || isAt(1, "]"))) {
                next();
                lam.captures.add(new Ast.Capture(ct, "&", true));
            } else if (isKw(ct, "this")) {
                next();
                lam.captures.add(new Ast.Capture(ct, "this", false));
            } else if (ct.is("*") && isKw(peek(1), "this")) {
                next();
                next();
                lam.captures.add(new Ast.Capture(ct, "*this", false));
            } else {
                var byRef = accept("&");
                var pack = accept("...");
                var nt = next();
                if (!isIdent(nt)) throw error(nt, "expected variable name or 'this' in lambda capture list");
                var cap = new Ast.Capture(nt, nt.text, byRef);
                cap.pack = pack || accept("...");
                if (is("=")) {
                    next();
                    cap.init = parseAssignExpr();
                } else if (is("{") || is("(")) {
                    if (is("{")) {
                        var il = parseInitList();
                        cap.init = il.items.isEmpty() ? il : il.items.get(0).value;
                    } else {
                        next();
                        var args = parseArgList(")");
                        cap.init = args.isEmpty() ? new Ast.IntLit(nt, new Literals.Int(0, false, 0, true, false, false)) : args.get(0);
                    }
                }
                lam.captures.add(cap);
            }
            if (!accept(",")) break;
        }
        expect("]", "expected ']'");
        var old = scope;
        var ls = pushBlock();
        try {
            if (is("<")) {
                next();
                var tparams = new ArrayList<Ast.TemplateParam>();
                ls.dependent = true;
                do {
                    tparams.add(parseTemplateParam());
                } while (accept(","));
                expect(">", "expected '>'");
                lam.tparams = tparams;
                lam.generic = true;
            }
            for (var cap : lam.captures) {
                if (cap.init != null && tentative == 0) ls.declare(cap.name, PScope.VALUE);
            }
            if (is("(")) {
                var fp = parseFunctionSuffixForLambda();
                lam.params.addAll(fp.params);
                lam.variadic = fp.variadic;
                lam.hasParams = true;
                if (fp.trailing != null) lam.ret = fp.trailing;
            }
            while (true) {
                if (isKw("mutable")) {
                    next();
                    lam.mutable = true;
                } else if (isKw("constexpr") || isKw("consteval") || isKw("static")) {
                    next();
                } else if (isKw("noexcept")) {
                    next();
                    if (is("(")) skipBalanced("(", ")");
                } else if (isAttributeStart()) {
                    skipAttributes();
                } else {
                    break;
                }
            }
            if (is("->")) {
                next();
                lam.ret = parseTypeName();
            }
            if (isKw("requires")) skipRequiresClause();
            for (var param : lam.params) {
                if (param.spec.autoType) lam.generic = true;
                if (param.decl.name != null && tentative == 0) ls.declare(param.decl.name.id(), PScope.VALUE);
            }
            var save = noGt;
            noGt = false;
            var saveClass = new ArrayList<>(classNames);
            try {
                lam.body = parseCompound(false);
            } finally {
                noGt = save;
                classNames.clear();
                classNames.addAll(saveClass);
            }
        } finally {
            pop(old);
        }
        return lam;
    }

    private Ast.DeclPart parseFunctionSuffixForLambda() {
        var part = parseFunctionSuffix();
        return part;
    }

    static Ast.TypeName parseTypeString(String text, Diags diags, boolean cpp) {
        var lexer = new Lexer(text, diags, cpp, 0, false, true, 1, 1);
        var toks = new ArrayList<Token>();
        for (var t : lexer.tokenize()) {
            if (t.kind != Token.Kind.NEWLINE) toks.add(t);
        }
        var parser = new Parser(toks, diags, cpp);
        return parser.parseTypeName();
    }
}
