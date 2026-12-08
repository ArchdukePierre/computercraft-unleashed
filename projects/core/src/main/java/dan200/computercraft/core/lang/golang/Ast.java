// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class Ast {
    private Ast() {
    }

    enum LitKind { INT, FLOAT, IMAG, RUNE, STRING }

    enum Op {
        DEF(":", 0), NOT("!", 0), RECV("<-", 0), TILDE("~", 0),
        OROR("||", 1), ANDAND("&&", 2),
        EQL("==", 3), NEQ("!=", 3), LSS("<", 3), LEQ("<=", 3), GTR(">", 3), GEQ(">=", 3),
        ADD("+", 4), SUB("-", 4), OR("|", 4), XOR("^", 4),
        MUL("*", 5), DIV("/", 5), REM("%", 5), AND("&", 5), ANDNOT("&^", 5), SHL("<<", 5), SHR(">>", 5);

        final String text;
        final int prec;

        Op(String text, int prec) {
            this.text = text;
            this.prec = prec;
        }

        boolean isComparison() {
            return prec == 3;
        }
    }

    abstract static class Node {
        int pos;
    }

    abstract static class Expr extends Node {
    }

    static final class Name extends Expr {
        final String value;

        Name(int pos, String value) {
            this.pos = pos;
            this.value = value;
        }
    }

    static final class BasicLit extends Expr {
        final String value;
        final LitKind kind;
        final boolean bad;

        BasicLit(int pos, String value, LitKind kind, boolean bad) {
            this.pos = pos;
            this.value = value;
            this.kind = kind;
            this.bad = bad;
        }
    }

    static final class CompositeLit extends Expr {
        @Nullable Expr type;
        final List<Expr> elems = new ArrayList<>();
        int nkeys;
        int rbrace;
    }

    static final class KeyValueExpr extends Expr {
        final Expr key;
        final Expr value;

        KeyValueExpr(int pos, Expr key, Expr value) {
            this.pos = pos;
            this.key = key;
            this.value = value;
        }
    }

    static final class FuncLit extends Expr {
        final FuncType type;
        final BlockStmt body;

        FuncLit(int pos, FuncType type, BlockStmt body) {
            this.pos = pos;
            this.type = type;
            this.body = body;
        }
    }

    static final class ParenExpr extends Expr {
        final Expr x;
        int rparen;

        ParenExpr(int pos, Expr x) {
            this.pos = pos;
            this.x = x;
        }
    }

    static final class SelectorExpr extends Expr {
        final Expr x;
        final Name sel;

        SelectorExpr(int pos, Expr x, Name sel) {
            this.pos = pos;
            this.x = x;
            this.sel = sel;
        }
    }

    static final class IndexExpr extends Expr {
        final Expr x;
        final List<Expr> index;
        int rbrack;

        IndexExpr(int pos, Expr x, List<Expr> index) {
            this.pos = pos;
            this.x = x;
            this.index = index;
        }
    }

    static final class SliceExpr extends Expr {
        final Expr x;
        @Nullable Expr lo;
        @Nullable Expr hi;
        @Nullable Expr max;
        boolean full;
        int rbrack;

        SliceExpr(int pos, Expr x) {
            this.pos = pos;
            this.x = x;
        }
    }

    static final class AssertExpr extends Expr {
        final Expr x;
        final Expr type;
        int rparen;

        AssertExpr(int pos, Expr x, Expr type) {
            this.pos = pos;
            this.x = x;
            this.type = type;
        }
    }

    static final class TypeSwitchGuard extends Expr {
        @Nullable Name lhs;
        final Expr x;
        int rparen;

        TypeSwitchGuard(int pos, Expr x) {
            this.pos = pos;
            this.x = x;
        }
    }

    static final class Operation extends Expr {
        final Op op;
        final Expr x;
        final @Nullable Expr y;

        Operation(int pos, Op op, Expr x, @Nullable Expr y) {
            this.pos = pos;
            this.op = op;
            this.x = x;
            this.y = y;
        }
    }

    static final class CallExpr extends Expr {
        final Expr fun;
        final List<Expr> args;
        final boolean hasDots;
        int rparen;

        CallExpr(int pos, Expr fun, List<Expr> args, boolean hasDots) {
            this.pos = pos;
            this.fun = fun;
            this.args = args;
            this.hasDots = hasDots;
        }
    }

    static final class ListExpr extends Expr {
        final List<Expr> list;

        ListExpr(int pos, List<Expr> list) {
            this.pos = pos;
            this.list = list;
        }
    }

    static final class ArrayType extends Expr {
        final @Nullable Expr len;
        final Expr elem;

        ArrayType(int pos, @Nullable Expr len, Expr elem) {
            this.pos = pos;
            this.len = len;
            this.elem = elem;
        }
    }

    static final class SliceType extends Expr {
        final Expr elem;

        SliceType(int pos, Expr elem) {
            this.pos = pos;
            this.elem = elem;
        }
    }

    static final class DotsType extends Expr {
        final @Nullable Expr elem;

        DotsType(int pos, @Nullable Expr elem) {
            this.pos = pos;
            this.elem = elem;
        }
    }

    static final class Field extends Node {
        final @Nullable Name name;
        final Expr type;

        Field(int pos, @Nullable Name name, Expr type) {
            this.pos = pos;
            this.name = name;
            this.type = type;
        }
    }

    static final class StructType extends Expr {
        final List<Field> fields = new ArrayList<>();
        final List<@Nullable BasicLit> tags = new ArrayList<>();
        int rbrace;
    }

    static final class InterfaceType extends Expr {
        final List<Field> methods = new ArrayList<>();
        int rbrace;
    }

    static final class FuncType extends Expr {
        final List<Field> params = new ArrayList<>();
        final List<Field> results = new ArrayList<>();
        int end;
    }

    static final class MapType extends Expr {
        final Expr key;
        final Expr value;

        MapType(int pos, Expr key, Expr value) {
            this.pos = pos;
            this.key = key;
            this.value = value;
        }
    }

    static final int CHAN_BOTH = 0;
    static final int CHAN_SEND = 1;
    static final int CHAN_RECV = 2;

    static final class ChanType extends Expr {
        int dir;
        final Expr elem;

        ChanType(int pos, int dir, Expr elem) {
            this.pos = pos;
            this.dir = dir;
            this.elem = elem;
        }
    }

    static final class BadExpr extends Expr {
        BadExpr(int pos) {
            this.pos = pos;
        }
    }

    abstract static class Stmt extends Node {
    }

    static final class EmptyStmt extends Stmt {
        EmptyStmt(int pos) {
            this.pos = pos;
        }
    }

    static final class LabeledStmt extends Stmt {
        final Name label;
        final Stmt stmt;

        LabeledStmt(int pos, Name label, Stmt stmt) {
            this.pos = pos;
            this.label = label;
            this.stmt = stmt;
        }
    }

    static final class BlockStmt extends Stmt {
        final List<Stmt> list = new ArrayList<>();
        int rbrace;
    }

    static final class ExprStmt extends Stmt {
        final Expr x;

        ExprStmt(int pos, Expr x) {
            this.pos = pos;
            this.x = x;
        }
    }

    static final class SendStmt extends Stmt {
        final Expr chan;
        final Expr value;

        SendStmt(int pos, Expr chan, Expr value) {
            this.pos = pos;
            this.chan = chan;
            this.value = value;
        }
    }

    static final class DeclStmt extends Stmt {
        final List<Decl> decls;

        DeclStmt(int pos, List<Decl> decls) {
            this.pos = pos;
            this.decls = decls;
        }
    }

    static final class AssignStmt extends Stmt {
        final @Nullable Op op;
        final List<Expr> lhs;
        final List<Expr> rhs;
        final boolean incDec;

        AssignStmt(int pos, @Nullable Op op, List<Expr> lhs, List<Expr> rhs, boolean incDec) {
            this.pos = pos;
            this.op = op;
            this.lhs = lhs;
            this.rhs = rhs;
            this.incDec = incDec;
        }
    }

    static final class BranchStmt extends Stmt {
        final Tok tok;
        final @Nullable Name label;

        BranchStmt(int pos, Tok tok, @Nullable Name label) {
            this.pos = pos;
            this.tok = tok;
            this.label = label;
        }
    }

    static final class CallStmt extends Stmt {
        final Tok tok;
        final Expr call;

        CallStmt(int pos, Tok tok, Expr call) {
            this.pos = pos;
            this.tok = tok;
            this.call = call;
        }
    }

    static final class ReturnStmt extends Stmt {
        final List<Expr> results;

        ReturnStmt(int pos, List<Expr> results) {
            this.pos = pos;
            this.results = results;
        }
    }

    static final class IfStmt extends Stmt {
        @Nullable Stmt init;
        @Nullable Expr cond;
        BlockStmt then = new BlockStmt();
        @Nullable Stmt elseStmt;
    }

    static final class RangeClause extends Stmt {
        final List<Expr> lhs;
        final boolean def;
        final Expr x;

        RangeClause(int pos, List<Expr> lhs, boolean def, Expr x) {
            this.pos = pos;
            this.lhs = lhs;
            this.def = def;
            this.x = x;
        }
    }

    static final class ForStmt extends Stmt {
        @Nullable Stmt init;
        @Nullable Expr cond;
        @Nullable Stmt post;
        BlockStmt body = new BlockStmt();
    }

    static final class CaseClause extends Node {
        final @Nullable Expr cases;
        final List<Stmt> body = new ArrayList<>();
        int colon;

        CaseClause(int pos, @Nullable Expr cases) {
            this.pos = pos;
            this.cases = cases;
        }
    }

    static final class SwitchStmt extends Stmt {
        @Nullable Stmt init;
        @Nullable Expr tag;
        final List<CaseClause> body = new ArrayList<>();
        int rbrace;
    }

    static final class CommClause extends Node {
        final @Nullable Stmt comm;
        final List<Stmt> body = new ArrayList<>();
        int colon;

        CommClause(int pos, @Nullable Stmt comm) {
            this.pos = pos;
            this.comm = comm;
        }
    }

    static final class SelectStmt extends Stmt {
        final List<CommClause> body = new ArrayList<>();
        int rbrace;
    }

    abstract static class Decl extends Node {
    }

    static final class ImportDecl extends Decl {
        final @Nullable Name localName;
        final BasicLit path;

        ImportDecl(int pos, @Nullable Name localName, BasicLit path) {
            this.pos = pos;
            this.localName = localName;
            this.path = path;
        }
    }

    static final class Group {
    }

    static final class ConstDecl extends Decl {
        final List<Name> names;
        final @Nullable Expr type;
        final List<Expr> values;
        final @Nullable Group group;
        int iota;
        List<Expr> inheritedValues = new ArrayList<>();
        @Nullable Expr inheritedType;
        boolean inherited;

        ConstDecl(int pos, List<Name> names, @Nullable Expr type, List<Expr> values, @Nullable Group group) {
            this.pos = pos;
            this.names = names;
            this.type = type;
            this.values = values;
            this.group = group;
        }
    }

    static final class TypeDecl extends Decl {
        final Name name;
        final List<Field> typeParams;
        final boolean alias;
        final Expr type;

        TypeDecl(int pos, Name name, List<Field> typeParams, boolean alias, Expr type) {
            this.pos = pos;
            this.name = name;
            this.typeParams = typeParams;
            this.alias = alias;
            this.type = type;
        }
    }

    static final class VarDecl extends Decl {
        final List<Name> names;
        final @Nullable Expr type;
        final List<Expr> values;

        VarDecl(int pos, List<Name> names, @Nullable Expr type, List<Expr> values) {
            this.pos = pos;
            this.names = names;
            this.type = type;
            this.values = values;
        }
    }

    static final class FuncDecl extends Decl {
        final @Nullable Field recv;
        final Name name;
        final List<Field> typeParams;
        final FuncType type;
        final @Nullable BlockStmt body;

        FuncDecl(int pos, @Nullable Field recv, Name name, List<Field> typeParams, FuncType type, @Nullable BlockStmt body) {
            this.pos = pos;
            this.recv = recv;
            this.name = name;
            this.typeParams = typeParams;
            this.type = type;
            this.body = body;
        }
    }

    static final class File {
        @Nullable Name pkgName;
        final List<Decl> decls = new ArrayList<>();
    }

    static int startPos(Node e) {
        for (var depth = 0; depth < 1000; depth++) {
            if (e instanceof Operation op) {
                if (op.y != null) {
                    e = op.x;
                    continue;
                }
                return op.pos;
            } else if (e instanceof CallExpr call) {
                e = call.fun;
            } else if (e instanceof SelectorExpr sel) {
                e = sel.x;
            } else if (e instanceof IndexExpr index) {
                e = index.x;
            } else if (e instanceof SliceExpr slice) {
                e = slice.x;
            } else if (e instanceof AssertExpr as) {
                e = as.x;
            } else if (e instanceof TypeSwitchGuard guard) {
                if (guard.lhs != null) return guard.lhs.pos;
                e = guard.x;
            } else if (e instanceof KeyValueExpr kv) {
                e = kv.key;
            } else if (e instanceof CompositeLit lit) {
                if (lit.type == null) return lit.pos;
                e = lit.type;
            } else if (e instanceof ListExpr list) {
                if (list.list.isEmpty()) return list.pos;
                e = list.list.get(0);
            } else {
                return e.pos;
            }
        }
        return e.pos;
    }

    static int endPos(Node e, String src) {
        for (var depth = 0; depth < 1000; depth++) {
            if (e instanceof Name name) {
                return name.pos + name.value.length();
            } else if (e instanceof BasicLit lit) {
                return lit.pos + lit.value.length();
            } else if (e instanceof Operation op) {
                e = op.y != null ? op.y : op.x;
            } else if (e instanceof CallExpr call) {
                return call.rparen + 1;
            } else if (e instanceof SelectorExpr sel) {
                e = sel.sel;
            } else if (e instanceof IndexExpr index) {
                return index.rbrack + 1;
            } else if (e instanceof SliceExpr slice) {
                return slice.rbrack + 1;
            } else if (e instanceof AssertExpr as) {
                return as.rparen + 1;
            } else if (e instanceof TypeSwitchGuard guard) {
                return guard.rparen + 1;
            } else if (e instanceof KeyValueExpr kv) {
                e = kv.value;
            } else if (e instanceof CompositeLit lit) {
                return lit.rbrace + 1;
            } else if (e instanceof ParenExpr paren) {
                return paren.rparen + 1;
            } else if (e instanceof FuncLit lit) {
                return lit.body.rbrace + 1;
            } else if (e instanceof StructType st) {
                return st.rbrace + 1;
            } else if (e instanceof InterfaceType it) {
                return it.rbrace + 1;
            } else if (e instanceof ArrayType at) {
                e = at.elem;
            } else if (e instanceof SliceType st) {
                e = st.elem;
            } else if (e instanceof MapType mt) {
                e = mt.value;
            } else if (e instanceof ChanType ct) {
                e = ct.elem;
            } else if (e instanceof DotsType dt) {
                if (dt.elem == null) return dt.pos + 3;
                e = dt.elem;
            } else if (e instanceof FuncType ft) {
                return Math.max(ft.end, ft.pos + 4);
            } else if (e instanceof ListExpr list) {
                if (list.list.isEmpty()) return list.pos + 1;
                e = list.list.get(list.list.size() - 1);
            } else {
                var end = e.pos;
                while (end < src.length() && Character.isLetterOrDigit(src.charAt(end))) end++;
                return Math.max(end, e.pos + 1);
            }
        }
        return e.pos + 1;
    }
}
