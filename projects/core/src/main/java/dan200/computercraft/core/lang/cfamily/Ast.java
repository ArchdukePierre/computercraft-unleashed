// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class Ast {
    private Ast() {
    }

    static final class NamePart {
        final Token tok;
        String id;
        @Nullable List<TArg> targs;
        @Nullable TypeName convType;
        boolean templateKw;

        NamePart(Token tok, String id) {
            this.tok = tok;
            this.id = id;
        }

        @Override
        public String toString() {
            if (targs == null) return id;
            var sb = new StringBuilder(id).append('<');
            for (var i = 0; i < targs.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(targs.get(i));
            }
            return sb.append('>').toString();
        }
    }

    static final class Name {
        final Token tok;
        boolean global;
        final List<NamePart> parts = new ArrayList<>();
        @Nullable Expr decltypeQual;

        Name(Token tok) {
            this.tok = tok;
        }

        NamePart last() {
            return parts.get(parts.size() - 1);
        }

        boolean simple() {
            return !global && parts.size() == 1 && parts.get(0).targs == null && decltypeQual == null;
        }

        String id() {
            return last().id;
        }

        static Name of(Token tok, String id) {
            var n = new Name(tok);
            n.parts.add(new NamePart(tok, id));
            return n;
        }

        @Override
        public String toString() {
            var sb = new StringBuilder();
            if (global) sb.append("::");
            for (var i = 0; i < parts.size(); i++) {
                if (i > 0) sb.append("::");
                sb.append(parts.get(i));
            }
            return sb.toString();
        }
    }

    static final class TArg {
        @Nullable TypeName type;
        @Nullable Expr expr;
        boolean pack;

        @Override
        public String toString() {
            return type != null ? "type" : "expr";
        }
    }

    abstract static class Expr {
        final Token tok;
        boolean parens;
        @Nullable Token first;

        Expr(Token tok) {
            this.tok = tok;
        }

        Token start() {
            if (first != null) return first;
            if (this instanceof Binary b) return b.l.start();
            if (this instanceof Cond c) return c.c.start();
            if (this instanceof Call c) return c.fn.start();
            if (this instanceof Index i) return i.a.start();
            if (this instanceof Member m) return m.base.start();
            if (this instanceof Unary u && u.postfix) return u.e.start();
            return tok;
        }
    }

    static final class Ident extends Expr {
        final Name name;

        Ident(Name name) {
            super(name.tok);
            this.name = name;
        }
    }

    static final class IntLit extends Expr {
        final Literals.Int lit;

        IntLit(Token tok, Literals.Int lit) {
            super(tok);
            this.lit = lit;
        }
    }

    static final class FloatLit extends Expr {
        final Literals.Flt lit;

        FloatLit(Token tok, Literals.Flt lit) {
            super(tok);
            this.lit = lit;
        }
    }

    static final class CharLit extends Expr {
        final Literals.Chr lit;

        CharLit(Token tok, Literals.Chr lit) {
            super(tok);
            this.lit = lit;
        }
    }

    static final class StrLit extends Expr {
        final long[] units;
        final char prefix;
        @Nullable String udSuffix;

        StrLit(Token tok, long[] units, char prefix) {
            super(tok);
            this.units = units;
            this.prefix = prefix;
        }
    }

    static final class BoolLit extends Expr {
        final boolean value;

        BoolLit(Token tok, boolean value) {
            super(tok);
            this.value = value;
        }
    }

    static final class NullptrLit extends Expr {
        NullptrLit(Token tok) {
            super(tok);
        }
    }

    static final class This extends Expr {
        This(Token tok) {
            super(tok);
        }
    }

    static final class Unary extends Expr {
        final String op;
        final Expr e;
        final boolean postfix;

        Unary(Token tok, String op, Expr e, boolean postfix) {
            super(tok);
            this.op = op;
            this.e = e;
            this.postfix = postfix;
        }
    }

    static final class Binary extends Expr {
        final String op;
        final Expr l;
        final Expr r;

        Binary(Token tok, String op, Expr l, Expr r) {
            super(tok);
            this.op = op;
            this.l = l;
            this.r = r;
        }
    }

    static final class Cond extends Expr {
        final Expr c;
        final @Nullable Expr a;
        final Expr b;

        Cond(Token tok, Expr c, @Nullable Expr a, Expr b) {
            super(tok);
            this.c = c;
            this.a = a;
            this.b = b;
        }
    }

    static final class Call extends Expr {
        final Expr fn;
        final List<Expr> args;
        final Token close;

        Call(Token tok, Expr fn, List<Expr> args, Token close) {
            super(tok);
            this.fn = fn;
            this.args = args;
            this.close = close;
        }
    }

    static final class Index extends Expr {
        final Expr a;
        final Expr i;

        Index(Token tok, Expr a, Expr i) {
            super(tok);
            this.a = a;
            this.i = i;
        }
    }

    static final class Member extends Expr {
        final Expr base;
        final boolean arrow;
        final Name member;

        Member(Token tok, Expr base, boolean arrow, Name member) {
            super(tok);
            this.base = base;
            this.arrow = arrow;
            this.member = member;
        }
    }

    static final class Cast extends Expr {
        final String kind;
        final TypeName type;
        final Expr e;

        Cast(Token tok, String kind, TypeName type, Expr e) {
            super(tok);
            this.kind = kind;
            this.type = type;
            this.e = e;
        }
    }

    static final class SizeOf extends Expr {
        final boolean align;
        final @Nullable TypeName type;
        final @Nullable Expr e;

        SizeOf(Token tok, boolean align, @Nullable TypeName type, @Nullable Expr e) {
            super(tok);
            this.align = align;
            this.type = type;
            this.e = e;
        }
    }

    static final class SizeofPack extends Expr {
        final Name name;

        SizeofPack(Token tok, Name name) {
            super(tok);
            this.name = name;
        }
    }

    static final class CompoundLit extends Expr {
        final TypeName type;
        final InitList init;

        CompoundLit(Token tok, TypeName type, InitList init) {
            super(tok);
            this.type = type;
            this.init = init;
        }
    }

    static final class Designator {
        final Token tok;
        @Nullable String field;
        @Nullable Expr index;
        @Nullable Expr indexHigh;

        Designator(Token tok) {
            this.tok = tok;
        }
    }

    static final class InitItem {
        final List<Designator> designators = new ArrayList<>();
        final Expr value;
        boolean pack;

        InitItem(Expr value) {
            this.value = value;
        }
    }

    static final class InitList extends Expr {
        final List<InitItem> items = new ArrayList<>();
        Token close;

        InitList(Token tok) {
            super(tok);
            this.close = tok;
        }
    }

    static final class Construct extends Expr {
        final TypeName type;
        final List<Expr> args;
        final boolean braces;

        Construct(Token tok, TypeName type, List<Expr> args, boolean braces) {
            super(tok);
            this.type = type;
            this.args = args;
            this.braces = braces;
        }
    }

    static final class New extends Expr {
        boolean global;
        final List<Expr> placement = new ArrayList<>();
        @Nullable TypeName type;
        @Nullable List<Expr> init;
        boolean braces;

        New(Token tok) {
            super(tok);
        }
    }

    static final class Delete extends Expr {
        final Expr e;
        final boolean array;
        final boolean global;

        Delete(Token tok, Expr e, boolean array, boolean global) {
            super(tok);
            this.e = e;
            this.array = array;
            this.global = global;
        }
    }

    static final class Throw extends Expr {
        final @Nullable Expr e;

        Throw(Token tok, @Nullable Expr e) {
            super(tok);
            this.e = e;
        }
    }

    static final class Capture {
        final Token tok;
        final String name;
        final boolean byRef;
        @Nullable Expr init;
        boolean pack;

        Capture(Token tok, String name, boolean byRef) {
            this.tok = tok;
            this.name = name;
            this.byRef = byRef;
        }
    }

    static final class Lambda extends Expr {
        final List<Capture> captures = new ArrayList<>();
        @Nullable List<TemplateParam> tparams;
        final List<Param> params = new ArrayList<>();
        boolean variadic;
        boolean hasParams;
        boolean mutable;
        @Nullable TypeName ret;
        @Nullable Compound body;
        boolean generic;

        Lambda(Token tok) {
            super(tok);
        }
    }

    static final class Typeid extends Expr {
        final @Nullable TypeName type;
        final @Nullable Expr e;

        Typeid(Token tok, @Nullable TypeName type, @Nullable Expr e) {
            super(tok);
            this.type = type;
            this.e = e;
        }
    }

    static final class Noexcept extends Expr {
        final Expr e;

        Noexcept(Token tok, Expr e) {
            super(tok);
            this.e = e;
        }
    }

    static final class PackExpansion extends Expr {
        final Expr e;

        PackExpansion(Token tok, Expr e) {
            super(tok);
            this.e = e;
        }
    }

    static final class Fold extends Expr {
        final String op;
        final @Nullable Expr lhs;
        final @Nullable Expr rhs;
        final boolean right;

        Fold(Token tok, String op, @Nullable Expr lhs, @Nullable Expr rhs, boolean right) {
            super(tok);
            this.op = op;
            this.lhs = lhs;
            this.rhs = rhs;
            this.right = right;
        }
    }

    static final class GenericAssoc {
        final @Nullable TypeName type;
        final Expr value;

        GenericAssoc(@Nullable TypeName type, Expr value) {
            this.type = type;
            this.value = value;
        }
    }

    static final class Generic extends Expr {
        final Expr control;
        final List<GenericAssoc> assocs = new ArrayList<>();

        Generic(Token tok, Expr control) {
            super(tok);
            this.control = control;
        }
    }

    static final class StmtExpr extends Expr {
        final Compound body;

        StmtExpr(Token tok, Compound body) {
            super(tok);
            this.body = body;
        }
    }

    static final class TypeBuiltin extends Expr {
        final String name;
        final List<TypeName> types = new ArrayList<>();
        final List<Expr> args = new ArrayList<>();
        final List<Designator> path = new ArrayList<>();

        TypeBuiltin(Token tok, String name) {
            super(tok);
            this.name = name;
        }
    }

    static final class Requires extends Expr {
        Requires(Token tok) {
            super(tok);
        }
    }

    static final class Attr {
        final String name;
        final List<Expr> args;

        Attr(String name, List<Expr> args) {
            this.name = name;
            this.args = args;
        }
    }

    static final class DeclSpec {
        final Token tok;
        boolean typedef;
        boolean isExtern;
        boolean isStatic;
        boolean isAuto;
        boolean register;
        boolean threadLocal;
        boolean inline;
        boolean isVirtual;
        @Nullable Token virtualTok;
        boolean explicit;
        boolean friend;
        boolean constexpr;
        boolean consteval;
        boolean mutable;
        boolean noreturn;
        @Nullable String externLang;
        boolean isConst;
        boolean isVolatile;
        boolean restrict;
        boolean atomic;
        int nShort;
        int nLong;
        int nSigned;
        int nUnsigned;
        int nInt;
        int nChar;
        int nVoid;
        int nBool;
        int nFloat;
        int nDouble;
        int nComplex;
        int nInt128;
        int nWchar;
        int nChar8;
        int nChar16;
        int nChar32;
        int nFloat128;
        boolean autoType;
        boolean decltypeAuto;
        @Nullable Name typeName;
        boolean typenameKw;
        @Nullable RecordSpec record;
        @Nullable EnumSpec enumSpec;
        @Nullable Expr typeofExpr;
        @Nullable TypeName typeofType;
        boolean isDecltype;
        @Nullable Expr alignas;
        @Nullable TypeName alignasType;
        final List<Attr> attrs = new ArrayList<>();
        boolean anyType;
        @Nullable Token typeTok;

        DeclSpec(Token tok) {
            this.tok = tok;
        }

        boolean hasTypeSpec() {
            return anyType;
        }
    }

    enum PartKind { PTR, REF, RREF, ARRAY, FUNC, MEMPTR }

    static final class DeclPart {
        final PartKind kind;
        final Token tok;
        boolean isConst;
        boolean isVolatile;
        boolean restrict;
        @Nullable Expr size;
        boolean vlaStar;
        boolean staticSize;
        final List<Param> params = new ArrayList<>();
        boolean variadic;
        boolean noProto;
        boolean refQual;
        boolean rrefQual;
        boolean noexcept;
        @Nullable Expr noexceptExpr;
        @Nullable TypeName trailing;
        boolean isOverride;
        @Nullable Token overrideTok;
        boolean isFinal;
        boolean pureVirtual;
        @Nullable Name memptrClass;

        DeclPart(PartKind kind, Token tok) {
            this.kind = kind;
            this.tok = tok;
        }
    }

    static final class Declarator {
        final Token tok;
        @Nullable Name name;
        final List<DeclPart> parts = new ArrayList<>();
        @Nullable Expr bitWidth;
        @Nullable Expr init;
        @Nullable List<Expr> parenInit;
        boolean braceInit;
        boolean isDefault;
        boolean isDelete;
        boolean pack;
        final List<Attr> attrs = new ArrayList<>();
        @Nullable List<Token> bindings;
        @Nullable String asmLabel;
        @Nullable Expr requiresClause;

        Declarator(Token tok) {
            this.tok = tok;
        }

        @Nullable DeclPart funcPart() {
            if (!parts.isEmpty() && parts.get(0).kind == PartKind.FUNC) return parts.get(0);
            return null;
        }
    }

    static final class Param {
        final DeclSpec spec;
        final Declarator decl;
        @Nullable Expr defaultArg;

        Param(DeclSpec spec, Declarator decl) {
            this.spec = spec;
            this.decl = decl;
        }
    }

    static final class TypeName {
        final DeclSpec spec;
        final Declarator decl;

        TypeName(DeclSpec spec, Declarator decl) {
            this.spec = spec;
            this.decl = decl;
        }
    }

    static final class BaseSpec {
        final Token tok;
        final Name name;
        int access;
        boolean isVirtual;
        boolean pack;

        BaseSpec(Token tok, Name name) {
            this.tok = tok;
            this.name = name;
        }
    }

    static final class RecordSpec {
        final Token tok;
        final String kind;
        @Nullable Name name;
        boolean hasBody;
        boolean isFinal;
        final List<BaseSpec> bases = new ArrayList<>();
        final List<Decl> members = new ArrayList<>();
        final List<Attr> attrs = new ArrayList<>();
        int pack;
        int uid;
        Token close;

        RecordSpec(Token tok, String kind) {
            this.tok = tok;
            this.kind = kind;
            this.close = tok;
        }
    }

    static final class Enumerator {
        final Token tok;
        final String name;
        final @Nullable Expr value;

        Enumerator(Token tok, String name, @Nullable Expr value) {
            this.tok = tok;
            this.name = name;
            this.value = value;
        }
    }

    static final class EnumSpec {
        final Token tok;
        @Nullable Name name;
        boolean scoped;
        @Nullable TypeName underlying;
        boolean hasBody;
        final List<Enumerator> items = new ArrayList<>();
        int uid;

        EnumSpec(Token tok) {
            this.tok = tok;
        }
    }

    abstract static class Stmt {
        final Token tok;

        Stmt(Token tok) {
            this.tok = tok;
        }
    }

    static final class Compound extends Stmt {
        final List<Stmt> stmts = new ArrayList<>();
        Token close;

        Compound(Token tok) {
            super(tok);
            this.close = tok;
        }
    }

    static final class ExprStmt extends Stmt {
        final Expr e;

        ExprStmt(Token tok, Expr e) {
            super(tok);
            this.e = e;
        }
    }

    static final class DeclStmt extends Stmt {
        final Decl decl;

        DeclStmt(Token tok, Decl decl) {
            super(tok);
            this.decl = decl;
        }
    }

    static final class If extends Stmt {
        @Nullable Stmt init;
        @Nullable Expr cond;
        @Nullable SimpleDecl condDecl;
        Stmt then;
        @Nullable Stmt otherwise;
        boolean isConstexpr;
        boolean negated;

        If(Token tok, Stmt then) {
            super(tok);
            this.then = then;
        }
    }

    static final class While extends Stmt {
        @Nullable Expr cond;
        @Nullable SimpleDecl condDecl;
        Stmt body;

        While(Token tok, Stmt body) {
            super(tok);
            this.body = body;
        }
    }

    static final class DoWhile extends Stmt {
        final Stmt body;
        final Expr cond;

        DoWhile(Token tok, Stmt body, Expr cond) {
            super(tok);
            this.body = body;
            this.cond = cond;
        }
    }

    static final class For extends Stmt {
        @Nullable Stmt init;
        @Nullable Expr cond;
        @Nullable SimpleDecl condDecl;
        @Nullable Expr step;
        Stmt body;

        For(Token tok, Stmt body) {
            super(tok);
            this.body = body;
        }
    }

    static final class RangeFor extends Stmt {
        @Nullable Stmt init;
        final SimpleDecl decl;
        final Expr range;
        Stmt body;

        RangeFor(Token tok, SimpleDecl decl, Expr range, Stmt body) {
            super(tok);
            this.decl = decl;
            this.range = range;
            this.body = body;
        }
    }

    static final class Switch extends Stmt {
        @Nullable Stmt init;
        @Nullable Expr cond;
        @Nullable SimpleDecl condDecl;
        Stmt body;

        Switch(Token tok, Stmt body) {
            super(tok);
            this.body = body;
        }
    }

    static final class Case extends Stmt {
        final Expr value;
        final @Nullable Expr high;
        final Stmt body;

        Case(Token tok, Expr value, @Nullable Expr high, Stmt body) {
            super(tok);
            this.value = value;
            this.high = high;
            this.body = body;
        }
    }

    static final class Default extends Stmt {
        final Stmt body;

        Default(Token tok, Stmt body) {
            super(tok);
            this.body = body;
        }
    }

    static final class Break extends Stmt {
        Break(Token tok) {
            super(tok);
        }
    }

    static final class Continue extends Stmt {
        Continue(Token tok) {
            super(tok);
        }
    }

    static final class Return extends Stmt {
        final @Nullable Expr e;

        Return(Token tok, @Nullable Expr e) {
            super(tok);
            this.e = e;
        }
    }

    static final class Goto extends Stmt {
        final String label;
        final @Nullable Expr target;

        Goto(Token tok, String label, @Nullable Expr target) {
            super(tok);
            this.label = label;
            this.target = target;
        }
    }

    static final class Label extends Stmt {
        final String name;
        final Stmt body;

        Label(Token tok, String name, Stmt body) {
            super(tok);
            this.name = name;
            this.body = body;
        }
    }

    static final class Null extends Stmt {
        Null(Token tok) {
            super(tok);
        }
    }

    static final class Handler {
        final Token tok;
        final @Nullable Param param;
        final Compound body;

        Handler(Token tok, @Nullable Param param, Compound body) {
            this.tok = tok;
            this.param = param;
            this.body = body;
        }
    }

    static final class Try extends Stmt {
        final Compound body;
        final List<Handler> handlers = new ArrayList<>();

        Try(Token tok, Compound body) {
            super(tok);
            this.body = body;
        }
    }

    abstract static class Decl {
        final Token tok;
        int access;

        Decl(Token tok) {
            this.tok = tok;
        }
    }

    static final class SimpleDecl extends Decl {
        final DeclSpec spec;
        final List<Declarator> decls = new ArrayList<>();

        SimpleDecl(Token tok, DeclSpec spec) {
            super(tok);
            this.spec = spec;
        }
    }

    static final class MemInit {
        final Token tok;
        final Name name;
        final List<Expr> args;
        final boolean braces;
        boolean pack;

        MemInit(Token tok, Name name, List<Expr> args, boolean braces) {
            this.tok = tok;
            this.name = name;
            this.args = args;
            this.braces = braces;
        }
    }

    static final class FuncDef extends Decl {
        final DeclSpec spec;
        final Declarator decl;
        @Nullable Compound body;
        final List<MemInit> inits = new ArrayList<>();
        final List<Handler> handlers = new ArrayList<>();
        boolean delayed;
        int bodyStart;
        int bodyEnd;

        FuncDef(Token tok, DeclSpec spec, Declarator decl) {
            super(tok);
            this.spec = spec;
            this.decl = decl;
        }
    }

    static final class Namespace extends Decl {
        final @Nullable String name;
        final List<String> nested = new ArrayList<>();
        boolean inline;
        final List<Decl> decls = new ArrayList<>();

        Namespace(Token tok, @Nullable String name) {
            super(tok);
            this.name = name;
        }
    }

    static final class UsingDirective extends Decl {
        final Name ns;

        UsingDirective(Token tok, Name ns) {
            super(tok);
            this.ns = ns;
        }
    }

    static final class UsingDecl extends Decl {
        final Name name;
        boolean typename;
        boolean pack;
        boolean isEnum;
        final List<Name> more = new ArrayList<>();

        UsingDecl(Token tok, Name name) {
            super(tok);
            this.name = name;
        }
    }

    static final class Alias extends Decl {
        final String name;
        final TypeName type;

        Alias(Token tok, String name, TypeName type) {
            super(tok);
            this.name = name;
            this.type = type;
        }
    }

    static final class NamespaceAlias extends Decl {
        final String name;
        final Name target;

        NamespaceAlias(Token tok, String name, Name target) {
            super(tok);
            this.name = name;
            this.target = target;
        }
    }

    static final class TemplateParam {
        final Token tok;
        final char kind;
        final @Nullable String name;
        boolean pack;
        @Nullable TypeName valueType;
        @Nullable TypeName defaultType;
        @Nullable Expr defaultValue;
        @Nullable Name defaultTemplate;
        @Nullable List<TemplateParam> templateParams;

        TemplateParam(Token tok, char kind, @Nullable String name) {
            this.tok = tok;
            this.kind = kind;
            this.name = name;
        }
    }

    static final class TemplateDecl extends Decl {
        final List<TemplateParam> params;
        final Decl decl;
        boolean instantiation;
        int uid;

        TemplateDecl(Token tok, List<TemplateParam> params, Decl decl) {
            super(tok);
            this.params = params;
            this.decl = decl;
        }
    }

    static final class StaticAssert extends Decl {
        final Expr cond;
        final @Nullable String message;
        String condText = "";

        StaticAssert(Token tok, Expr cond, @Nullable String message) {
            super(tok);
            this.cond = cond;
            this.message = message;
        }
    }

    static final class AccessSpec extends Decl {
        final int level;

        AccessSpec(Token tok, int level) {
            super(tok);
            this.level = level;
        }
    }

    static final class Group extends Decl {
        final List<Decl> decls = new ArrayList<>();

        Group(Token tok) {
            super(tok);
        }
    }

    static final class Empty extends Decl {
        Empty(Token tok) {
            super(tok);
        }
    }

    static final class PragmaPack extends Decl {
        final int value;
        final boolean push;

        PragmaPack(Token tok, int value, boolean push) {
            super(tok);
            this.value = value;
            this.push = push;
        }
    }

    static final class Concept extends Decl {
        final String name;

        Concept(Token tok, String name) {
            super(tok);
            this.name = name;
        }
    }

    static final class Unit {
        final List<Decl> decls = new ArrayList<>();
    }
}
