// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import org.jspecify.annotations.Nullable;

import java.math.BigInteger;
import java.util.List;

final class Ast {
    private Ast() {
    }

    record Path(boolean global, List<PathSeg> segs, int start, int end) {
        String last() {
            return segs.get(segs.size() - 1).name();
        }

        boolean isSingle() {
            return !global && segs.size() == 1 && segs.get(0).args() == null;
        }

        String text() {
            var out = new StringBuilder();
            if (global) out.append("::");
            for (var i = 0; i < segs.size(); i++) {
                if (i > 0) out.append("::");
                out.append(segs.get(i).name());
            }
            return out.toString();
        }
    }

    record PathSeg(String name, @Nullable List<GenericArg> args, int start, int end) {
    }

    sealed interface GenericArg permits TypeArg, AssocArg, ConstArg {
    }

    record TypeArg(TypeExpr type) implements GenericArg {
    }

    record AssocArg(String name, TypeExpr type) implements GenericArg {
    }

    record ConstArg(Expr value) implements GenericArg {
    }

    record QSelf(TypeExpr self, @Nullable Path trait) {
    }

    sealed interface TypeExpr permits PathType, RefType, PtrType, TupleType, ArrayType, SliceType, FnPtrType, ImplTraitType, DynTraitType, NeverType, InferType {
        int start();

        int end();
    }

    record PathType(Path path, @Nullable QSelf qself, int start, int end) implements TypeExpr {
    }

    record RefType(boolean mut, TypeExpr inner, int start, int end) implements TypeExpr {
    }

    record PtrType(boolean mut, TypeExpr inner, int start, int end) implements TypeExpr {
    }

    record TupleType(List<TypeExpr> elems, int start, int end) implements TypeExpr {
    }

    record ArrayType(TypeExpr elem, Expr len, int start, int end) implements TypeExpr {
    }

    record SliceType(TypeExpr elem, int start, int end) implements TypeExpr {
    }

    record FnPtrType(List<TypeExpr> params, @Nullable TypeExpr ret, int start, int end) implements TypeExpr {
    }

    record ImplTraitType(List<Bound> bounds, int start, int end) implements TypeExpr {
    }

    record DynTraitType(List<Bound> bounds, int start, int end) implements TypeExpr {
    }

    record NeverType(int start, int end) implements TypeExpr {
    }

    record InferType(int start, int end) implements TypeExpr {
    }

    record Bound(Path trait, boolean maybe) {
    }

    record Generics(List<GenericParam> params, List<WherePred> where) {
        static final Generics EMPTY = new Generics(List.of(), List.of());

        boolean isEmpty() {
            return params.isEmpty() && where.isEmpty();
        }
    }

    record GenericParam(String name, List<Bound> bounds, @Nullable TypeExpr deflt, @Nullable TypeExpr constType, int start, int end) {
        boolean isConst() {
            return constType != null;
        }
    }

    record WherePred(TypeExpr type, List<Bound> bounds) {
    }

    record Attr(String name, List<String> args) {
    }

    sealed interface Item permits FnDecl, StructDecl, EnumDecl, TraitDecl, ImplDecl, ModDecl, UseDecl, ConstDecl, TypeAliasDecl, MacroRulesDecl {
        List<Attr> attrs();

        boolean pub();

        int start();

        int end();
    }

    enum SelfKind { VALUE, REF, REF_MUT }

    record SelfParam(SelfKind kind, boolean mut, @Nullable TypeExpr explicitType, int start, int end) {
    }

    record Param(Pat pat, TypeExpr type, int start, int end) {
    }

    record FnDecl(
        String name, Generics generics, @Nullable SelfParam self, List<Param> params, @Nullable TypeExpr ret,
        @Nullable Block body, List<Attr> attrs, boolean pub, boolean isConst, boolean isUnsafe,
        int nameStart, int nameEnd, int start, int end
    ) implements Item {
    }

    enum StructKind { NAMED, TUPLE, UNIT }

    record FieldDecl(String name, TypeExpr type, boolean pub, List<Attr> attrs, int start, int end) {
    }

    record StructDecl(String name, Generics generics, StructKind kind, List<FieldDecl> fields, List<Attr> attrs, boolean pub, int nameStart, int nameEnd, int start, int end) implements Item {
    }

    record VariantDecl(String name, StructKind kind, List<FieldDecl> fields, @Nullable Expr discriminant, List<Attr> attrs, int start, int end) {
    }

    record EnumDecl(String name, Generics generics, List<VariantDecl> variants, List<Attr> attrs, boolean pub, int nameStart, int nameEnd, int start, int end) implements Item {
    }

    record AssocTypeDecl(String name, Generics generics, List<Bound> bounds, @Nullable TypeExpr value, int start, int end) {
    }

    record TraitDecl(
        String name, Generics generics, List<Bound> supertraits, List<FnDecl> fns, List<AssocTypeDecl> types,
        List<ConstDecl> consts, List<Attr> attrs, boolean pub, int nameStart, int nameEnd, int start, int end
    ) implements Item {
    }

    record ImplDecl(
        Generics generics, @Nullable Path trait, boolean negative, TypeExpr selfType, List<FnDecl> fns,
        List<AssocTypeDecl> types, List<ConstDecl> consts, List<Attr> attrs, boolean pub, int start, int end
    ) implements Item {
    }

    record ModDecl(String name, @Nullable List<Item> items, List<Attr> attrs, boolean pub, int start, int end) implements Item {
    }

    enum UseKind { SIMPLE, GLOB, GROUP }

    record UseTree(List<String> path, UseKind kind, @Nullable String rename, List<UseTree> children, int start, int end) {
    }

    record UseDecl(UseTree tree, List<Attr> attrs, boolean pub, int start, int end) implements Item {
    }

    record ConstDecl(String name, @Nullable TypeExpr type, @Nullable Expr value, boolean isStatic, boolean mut, List<Attr> attrs, boolean pub, int nameStart, int nameEnd, int start, int end) implements Item {
    }

    record TypeAliasDecl(String name, Generics generics, @Nullable TypeExpr type, List<Bound> bounds, List<Attr> attrs, boolean pub, int start, int end) implements Item {
    }

    record MacroRulesDecl(String name, List<Attr> attrs, boolean pub, int start, int end) implements Item {
    }

    sealed interface Pat permits WildPat, RestPat, BindPat, LitPat, RangePat, TuplePat, PathPat, TupleStructPat, StructPat, RefPat, SlicePat, OrPat {
        int start();

        int end();
    }

    record WildPat(int start, int end) implements Pat {
    }

    record RestPat(int start, int end) implements Pat {
    }

    record BindPat(String name, boolean mut, boolean byRef, boolean refMut, @Nullable Pat sub, int start, int end) implements Pat {
        boolean isPlain() {
            return !mut && !byRef && sub == null;
        }
    }

    record LitPat(Expr lit, int start, int end) implements Pat {
    }

    record RangePat(@Nullable Expr lo, @Nullable Expr hi, boolean inclusive, int start, int end) implements Pat {
    }

    record TuplePat(List<Pat> elems, int start, int end) implements Pat {
    }

    record PathPat(Path path, @Nullable QSelf qself, int start, int end) implements Pat {
    }

    record TupleStructPat(Path path, List<Pat> elems, int start, int end) implements Pat {
    }

    record FieldPat(String name, Pat pat, boolean shorthand, int start, int end) {
    }

    record StructPat(Path path, List<FieldPat> fields, boolean rest, int start, int end) implements Pat {
    }

    record RefPat(boolean mut, Pat inner, int start, int end) implements Pat {
    }

    record SlicePat(List<Pat> elems, int start, int end) implements Pat {
    }

    record OrPat(List<Pat> alts, int start, int end) implements Pat {
    }

    sealed interface Expr permits LitExpr, PathExpr, UnaryExpr, RefExpr, BinaryExpr, AssignExpr, CompoundAssignExpr,
        CastExpr, CallExpr, MethodCallExpr, FieldExpr, IndexExpr, BlockExpr, IfExpr, LetExpr, MatchExpr, WhileExpr,
        LoopExpr, ForExpr, BreakExpr, ContinueExpr, ReturnExpr, ClosureExpr, TupleExpr, ArrayExpr, ArrayRepeatExpr,
        StructExpr, RangeExpr, TryExpr, ParenExpr, FormatMacro, VecMacro, AssertMacro, MatchesMacro, DbgMacro,
        ErrorExpr {
        int start();

        int end();
    }

    enum LitKind { INT, FLOAT, STR, BYTE_STR, CHAR, BYTE, BOOL }

    record LitExpr(LitKind kind, BigInteger intVal, double floatVal, String strVal, boolean boolVal, String suffix, int start, int end) implements Expr {
    }

    record PathExpr(Path path, @Nullable QSelf qself, int start, int end) implements Expr {
    }

    enum UnOp { NEG, NOT, DEREF }

    record UnaryExpr(UnOp op, Expr expr, int start, int end) implements Expr {
    }

    record RefExpr(boolean mut, Expr expr, int start, int end) implements Expr {
    }

    enum BinOp {
        ADD("+", "add", "Add"), SUB("-", "sub", "Sub"), MUL("*", "mul", "Mul"), DIV("/", "div", "Div"),
        REM("%", "rem", "Rem"), AND("&&", "", ""), OR("||", "", ""), BIT_AND("&", "bitand", "BitAnd"),
        BIT_OR("|", "bitor", "BitOr"), BIT_XOR("^", "bitxor", "BitXor"), SHL("<<", "shl", "Shl"),
        SHR(">>", "shr", "Shr"), EQ("==", "eq", "PartialEq"), NE("!=", "ne", "PartialEq"),
        LT("<", "lt", "PartialOrd"), LE("<=", "le", "PartialOrd"), GT(">", "gt", "PartialOrd"),
        GE(">=", "ge", "PartialOrd");

        final String symbol;
        final String method;
        final String trait;

        BinOp(String symbol, String method, String trait) {
            this.symbol = symbol;
            this.method = method;
            this.trait = trait;
        }

        boolean isComparison() {
            return this == EQ || this == NE || this == LT || this == LE || this == GT || this == GE;
        }

        boolean isArithmetic() {
            return this == ADD || this == SUB || this == MUL || this == DIV || this == REM;
        }

        boolean isBitwise() {
            return this == BIT_AND || this == BIT_OR || this == BIT_XOR || this == SHL || this == SHR;
        }
    }

    record BinaryExpr(BinOp op, Expr left, Expr right, int opStart, int start, int end) implements Expr {
    }

    record AssignExpr(Expr target, Expr value, int start, int end) implements Expr {
    }

    record CompoundAssignExpr(BinOp op, Expr target, Expr value, int start, int end) implements Expr {
    }

    record CastExpr(Expr expr, TypeExpr type, int start, int end) implements Expr {
    }

    record CallExpr(Expr callee, List<Expr> args, int start, int end) implements Expr {
    }

    record MethodCallExpr(Expr receiver, String name, @Nullable List<GenericArg> turbofish, List<Expr> args, int nameStart, int nameEnd, int start, int end) implements Expr {
    }

    record FieldExpr(Expr expr, String name, int nameStart, int nameEnd, int start, int end) implements Expr {
    }

    record IndexExpr(Expr expr, Expr index, int start, int end) implements Expr {
    }

    record Block(List<Stmt> stmts, @Nullable Expr tail, int start, int end) {
    }

    record BlockExpr(Block block, @Nullable String label, boolean unsafe, int start, int end) implements Expr {
    }

    record IfExpr(Expr cond, Block then, @Nullable Expr els, int start, int end) implements Expr {
    }

    record LetExpr(Pat pat, Expr expr, int start, int end) implements Expr {
    }

    record Arm(Pat pat, @Nullable Expr guard, Expr body, int start, int end) {
    }

    record MatchExpr(Expr scrutinee, List<Arm> arms, int start, int end) implements Expr {
    }

    record WhileExpr(Expr cond, Block body, @Nullable String label, int start, int end) implements Expr {
    }

    record LoopExpr(Block body, @Nullable String label, int start, int end) implements Expr {
    }

    record ForExpr(Pat pat, Expr iter, Block body, @Nullable String label, int start, int end) implements Expr {
    }

    record BreakExpr(@Nullable String label, @Nullable Expr value, int start, int end) implements Expr {
    }

    record ContinueExpr(@Nullable String label, int start, int end) implements Expr {
    }

    record ReturnExpr(@Nullable Expr value, int start, int end) implements Expr {
    }

    record ClosureParam(Pat pat, @Nullable TypeExpr type) {
    }

    record ClosureExpr(List<ClosureParam> params, @Nullable TypeExpr ret, Expr body, boolean move, int start, int end) implements Expr {
    }

    record TupleExpr(List<Expr> elems, int start, int end) implements Expr {
    }

    record ArrayExpr(List<Expr> elems, int start, int end) implements Expr {
    }

    record ArrayRepeatExpr(Expr elem, Expr count, int start, int end) implements Expr {
    }

    record FieldInit(String name, Expr value, boolean shorthand, int start, int end) {
    }

    record StructExpr(Path path, List<FieldInit> fields, @Nullable Expr base, int start, int end) implements Expr {
    }

    record RangeExpr(@Nullable Expr lo, @Nullable Expr hi, boolean inclusive, int start, int end) implements Expr {
    }

    record TryExpr(Expr expr, int start, int end) implements Expr {
    }

    record ParenExpr(Expr expr, int start, int end) implements Expr {
    }

    enum FormatKind { PRINT, PRINTLN, EPRINT, EPRINTLN, FORMAT, PANIC, WRITE, WRITELN, FORMAT_ARGS, UNREACHABLE, TODO, UNIMPLEMENTED }

    record FormatMacro(FormatKind kind, @Nullable Expr target, @Nullable LitExpr format, List<Expr> args, List<@Nullable String> names, int nameStart, int start, int end) implements Expr {
    }

    record VecMacro(List<Expr> elems, @Nullable Expr repeatElem, @Nullable Expr repeatCount, int start, int end) implements Expr {
    }

    enum AssertKind { ASSERT, ASSERT_EQ, ASSERT_NE }

    record AssertMacro(AssertKind kind, List<Expr> operands, @Nullable FormatMacro message, int start, int end) implements Expr {
    }

    record MatchesMacro(Expr expr, Pat pat, @Nullable Expr guard, int start, int end) implements Expr {
    }

    record DbgMacro(List<Expr> args, int start, int end) implements Expr {
    }

    record ErrorExpr(int start, int end) implements Expr {
    }

    sealed interface Stmt permits LetStmt, ExprStmt, ItemStmt, EmptyStmt {
        int start();

        int end();
    }

    record LetStmt(Pat pat, @Nullable TypeExpr type, @Nullable Expr init, @Nullable Block els, int start, int end) implements Stmt {
    }

    record ExprStmt(Expr expr, boolean semi, int start, int end) implements Stmt {
    }

    record ItemStmt(Item item, int start, int end) implements Stmt {
    }

    record EmptyStmt(int start, int end) implements Stmt {
    }

    record Crate(List<Item> items, List<Attr> attrs) {
    }
}
