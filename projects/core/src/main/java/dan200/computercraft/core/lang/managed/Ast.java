// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.managed;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class Ast {
    private Ast() {
    }

    public abstract static class Node {
        public int pos;
        public int end;
        public int line;
        public int col;
        public int endLine;
        public int endCol;
        public int pline;
        public int pcol;

        public void prefer(int line, int col) {
            pline = line;
            pcol = col;
        }
    }

    public abstract static class TypeNode extends Node {
        public Type resolved = Type.UNKNOWN;
    }

    public static final class NamedType extends TypeNode {
        public final List<String> names = new ArrayList<>();
        public final List<List<TypeNode>> args = new ArrayList<>();

        public String simpleName() {
            return names.get(names.size() - 1);
        }

        public String dotted() {
            return String.join(".", names);
        }
    }

    public static final class PrimTypeNode extends TypeNode {
        public final String name;

        public PrimTypeNode(String name) {
            this.name = name;
        }
    }

    public static final class ArrayTypeNode extends TypeNode {
        public final TypeNode elem;
        public final int rank;

        public ArrayTypeNode(TypeNode elem, int rank) {
            this.elem = elem;
            this.rank = rank;
        }
    }

    public static final class WildcardNode extends TypeNode {
        public final int kind;
        public final @Nullable TypeNode bound;

        public WildcardNode(int kind, @Nullable TypeNode bound) {
            this.kind = kind;
            this.bound = bound;
        }
    }

    public static final class NullableTypeNode extends TypeNode {
        public final TypeNode inner;

        public NullableTypeNode(TypeNode inner) {
            this.inner = inner;
        }
    }

    public static final class TupleTypeNode extends TypeNode {
        public final List<TypeNode> elems = new ArrayList<>();
        public final List<@Nullable String> names = new ArrayList<>();
    }

    public static final class VarTypeNode extends TypeNode {
    }

    public abstract static class Expr extends Node {
        public Type type = Type.UNKNOWN;
        public @Nullable Type target;
        public boolean parens;
        public @Nullable Object constant;
    }

    public static final class Literal extends Expr {
        public final int kind;
        public final @Nullable Object value;

        public Literal(int kind, @Nullable Object value) {
            this.kind = kind;
            this.value = value;
        }

        public static final int BOOL = 100;
        public static final int NULL = 101;
    }

    public static final class Name extends Expr {
        public final String name;
        public @Nullable Object sym;
        public int outerLevels;

        public Name(String name) {
            this.name = name;
        }
    }

    public static final class Select extends Expr {
        public final Expr target;
        public final String name;
        public final boolean nullCond;
        public final List<TypeNode> typeArgs = new ArrayList<>();
        public @Nullable Object sym;

        public Select(Expr target, String name, boolean nullCond) {
            this.target = target;
            this.name = name;
            this.nullCond = nullCond;
        }
    }

    public static final class Arg extends Node {
        public final @Nullable String name;
        public final int refKind;
        public final Expr expr;

        public Arg(@Nullable String name, int refKind, Expr expr) {
            this.name = name;
            this.refKind = refKind;
            this.expr = expr;
        }
    }

    public static final class Call extends Expr {
        public @Nullable Expr target;
        public final String name;
        public final List<TypeNode> typeArgs = new ArrayList<>();
        public final List<Arg> args = new ArrayList<>();
        public final boolean nullCond;
        public Sym.@Nullable MethodSym method;
        public @Nullable Object calleeSym;
        public boolean varargsCall;
        public boolean extensionCall;
        public @Nullable List<@Nullable Expr> ordered;
        public int outerLevels;
        public int nameLine;
        public int nameCol;

        public Call(@Nullable Expr target, String name, boolean nullCond) {
            this.target = target;
            this.name = name;
            this.nullCond = nullCond;
        }
    }

    public static final class Invoke extends Expr {
        public final Expr callee;
        public final List<Arg> args = new ArrayList<>();
        public Sym.@Nullable MethodSym method;
        public @Nullable List<@Nullable Expr> ordered;

        public Invoke(Expr callee) {
            this.callee = callee;
        }
    }

    public static final class DeclExpr extends Expr {
        public final TypeNode declType;
        public final String name;
        public Sym.@Nullable LocalSym sym;

        public DeclExpr(TypeNode declType, String name) {
            this.declType = declType;
            this.name = name;
        }
    }

    public abstract static class InitItem extends Node {
    }

    public static final class MemberInit extends InitItem {
        public final String name;
        public final Expr value;
        public @Nullable Object sym;

        public MemberInit(String name, Expr value) {
            this.name = name;
            this.value = value;
        }
    }

    public static final class ElemInit extends InitItem {
        public final List<Expr> args = new ArrayList<>();
        public Sym.@Nullable MethodSym add;
    }

    public static final class IndexInit extends InitItem {
        public final List<Expr> index = new ArrayList<>();
        public final Expr value;
        public @Nullable Object sym;

        public IndexInit(Expr value) {
            this.value = value;
        }
    }

    public static final class ObjInit extends Expr {
        public final List<InitItem> items = new ArrayList<>();
        public boolean collection;
    }

    public static final class New extends Expr {
        public final TypeNode typeNode;
        public final List<Arg> args = new ArrayList<>();
        public @Nullable ClassDecl anon;
        public @Nullable Expr outer;
        public @Nullable ObjInit init;
        public boolean hasArgs = true;
        public Sym.@Nullable MethodSym ctor;
        public @Nullable List<@Nullable Expr> ordered;
        public boolean varargsCall;

        public New(TypeNode typeNode) {
            this.typeNode = typeNode;
        }
    }

    public static final class NewArray extends Expr {
        public final @Nullable TypeNode elem;
        public final List<Expr> dims = new ArrayList<>();
        public int extraDims;
        public @Nullable ArrayInit init;
        public int rank = 1;

        public NewArray(@Nullable TypeNode elem) {
            this.elem = elem;
        }
    }

    public static final class ArrayInit extends Expr {
        public final List<Expr> elems = new ArrayList<>();
    }

    public static final class CollectionExpr extends Expr {
        public final List<Expr> elems = new ArrayList<>();
        public final List<Boolean> spread = new ArrayList<>();
    }

    public static final class Index extends Expr {
        public final Expr target;
        public final List<Expr> args = new ArrayList<>();
        public final boolean nullCond;
        public @Nullable Object sym;

        public Index(Expr target, boolean nullCond) {
            this.target = target;
            this.nullCond = nullCond;
        }
    }

    public static final class Unary extends Expr {
        public final String op;
        public final Expr operand;
        public Sym.@Nullable MethodSym operator;

        public Unary(String op, Expr operand) {
            this.op = op;
            this.operand = operand;
        }
    }

    public static final class IncDec extends Expr {
        public final boolean prefix;
        public final boolean inc;
        public final Expr target;
        public Sym.@Nullable MethodSym operator;

        public IncDec(boolean prefix, boolean inc, Expr target) {
            this.prefix = prefix;
            this.inc = inc;
            this.target = target;
        }
    }

    public static final class Binary extends Expr {
        public final String op;
        public final Expr left;
        public final Expr right;
        public Type opType = Type.UNKNOWN;
        public Sym.@Nullable MethodSym operator;
        public boolean lifted;

        public Binary(String op, Expr left, Expr right) {
            this.op = op;
            this.left = left;
            this.right = right;
        }
    }

    public static final class Assign extends Expr {
        public final String op;
        public final Expr targetExpr;
        public final Expr value;
        public Type opType = Type.UNKNOWN;
        public Sym.@Nullable MethodSym operator;

        public Assign(String op, Expr targetExpr, Expr value) {
            this.op = op;
            this.targetExpr = targetExpr;
            this.value = value;
        }
    }

    public static final class Cond extends Expr {
        public final Expr cond;
        public final Expr a;
        public final Expr b;

        public Cond(Expr cond, Expr a, Expr b) {
            this.cond = cond;
            this.a = a;
            this.b = b;
        }
    }

    public static final class Cast extends Expr {
        public final TypeNode typeNode;
        public final Expr expr;
        public Sym.@Nullable MethodSym operator;

        public Cast(TypeNode typeNode, Expr expr) {
            this.typeNode = typeNode;
            this.expr = expr;
        }
    }

    public static final class As extends Expr {
        public final Expr expr;
        public final TypeNode typeNode;

        public As(Expr expr, TypeNode typeNode) {
            this.expr = expr;
            this.typeNode = typeNode;
        }
    }

    public static final class IsPattern extends Expr {
        public final Expr expr;
        public final Pattern pattern;

        public IsPattern(Expr expr, Pattern pattern) {
            this.expr = expr;
            this.pattern = pattern;
        }
    }

    public static final class Param extends Node {
        public Modifiers mods = new Modifiers();
        public @Nullable TypeNode typeNode;
        public final String name;
        public boolean varargs;
        public @Nullable Expr defaultValue;
        public int refKind;
        public boolean isThis;
        public Sym.@Nullable LocalSym sym;

        public Param(@Nullable TypeNode typeNode, String name) {
            this.typeNode = typeNode;
            this.name = name;
        }
    }

    public static final class Lambda extends Expr {
        public final List<Param> params = new ArrayList<>();
        public boolean explicitTypes;
        public @Nullable Expr exprBody;
        public @Nullable Block blockBody;
        public boolean isAsync;
        public boolean isStatic;
        public Sym.@Nullable MethodSym sam;
        public Type returnType = Type.UNKNOWN;
        public @Nullable FuncInfo info;
    }

    public static final class MethodRef extends Expr {
        public final @Nullable Expr targetExpr;
        public final @Nullable TypeNode typeTarget;
        public final String name;
        public Sym.@Nullable MethodSym sam;
        public Sym.@Nullable MethodSym method;
        public int refKind;
        public boolean varargsCall;

        public MethodRef(@Nullable Expr targetExpr, @Nullable TypeNode typeTarget, String name) {
            this.targetExpr = targetExpr;
            this.typeTarget = typeTarget;
            this.name = name;
        }
    }

    public static final class This extends Expr {
        public final @Nullable String qualifier;
        public int outerLevels;

        public This(@Nullable String qualifier) {
            this.qualifier = qualifier;
        }
    }

    public static final class Super extends Expr {
        public final @Nullable String qualifier;

        public Super(@Nullable String qualifier) {
            this.qualifier = qualifier;
        }
    }

    public static final class ClassLit extends Expr {
        public final TypeNode typeNode;

        public ClassLit(TypeNode typeNode) {
            this.typeNode = typeNode;
        }
    }

    public static final class SwitchExpr extends Expr {
        public final Expr selector;
        public final List<Case> cases = new ArrayList<>();
        public boolean exhaustive;

        public SwitchExpr(Expr selector) {
            this.selector = selector;
        }
    }

    public static final class InterpHole extends Node {
        public final Expr expr;
        public final @Nullable Expr alignment;
        public final @Nullable String format;

        public InterpHole(Expr expr, @Nullable Expr alignment, @Nullable String format) {
            this.expr = expr;
            this.alignment = alignment;
            this.format = format;
        }
    }

    public static final class Interp extends Expr {
        public final List<Object> parts = new ArrayList<>();
    }

    public static final class Tuple extends Expr {
        public final List<Expr> elems = new ArrayList<>();
        public final List<@Nullable String> names = new ArrayList<>();
    }

    public static final class Default extends Expr {
        public final @Nullable TypeNode typeNode;

        public Default(@Nullable TypeNode typeNode) {
            this.typeNode = typeNode;
        }
    }

    public static final class Await extends Expr {
        public final Expr expr;

        public Await(Expr expr) {
            this.expr = expr;
        }
    }

    public static final class ThrowExpr extends Expr {
        public final Expr expr;

        public ThrowExpr(Expr expr) {
            this.expr = expr;
        }
    }

    public static final class With extends Expr {
        public final Expr expr;
        public final ObjInit init;

        public With(Expr expr, ObjInit init) {
            this.expr = expr;
            this.init = init;
        }
    }

    public static final class Range extends Expr {
        public final @Nullable Expr from;
        public final @Nullable Expr to;

        public Range(@Nullable Expr from, @Nullable Expr to) {
            this.from = from;
            this.to = to;
        }
    }

    public static final class CheckedExpr extends Expr {
        public final boolean checked;
        public final Expr expr;

        public CheckedExpr(boolean checked, Expr expr) {
            this.checked = checked;
            this.expr = expr;
        }
    }

    public static final class AnonObj extends Expr {
        public final List<String> names = new ArrayList<>();
        public final List<Expr> values = new ArrayList<>();
        public Sym.@Nullable ClassSym cls;
    }

    public static final class SizeOf extends Expr {
        public final TypeNode typeNode;

        public SizeOf(TypeNode typeNode) {
            this.typeNode = typeNode;
        }
    }

    public abstract static class Pattern extends Node {
        public Type type = Type.UNKNOWN;
    }

    public static final class TypePat extends Pattern {
        public final TypeNode typeNode;
        public final @Nullable String name;
        public Sym.@Nullable LocalSym sym;

        public TypePat(TypeNode typeNode, @Nullable String name) {
            this.typeNode = typeNode;
            this.name = name;
        }
    }

    public static final class RecordPat extends Pattern {
        public final @Nullable TypeNode typeNode;
        public final List<Pattern> subs = new ArrayList<>();
        public final List<@Nullable String> subNames = new ArrayList<>();
        public @Nullable String name;
        public Sym.@Nullable LocalSym sym;
        public final List<Object> accessors = new ArrayList<>();
        public Sym.@Nullable MethodSym deconstruct;

        public RecordPat(@Nullable TypeNode typeNode) {
            this.typeNode = typeNode;
        }
    }

    public static final class ConstPat extends Pattern {
        public final Expr value;

        public ConstPat(Expr value) {
            this.value = value;
        }
    }

    public static final class RelPat extends Pattern {
        public final String op;
        public final Expr value;

        public RelPat(String op, Expr value) {
            this.op = op;
            this.value = value;
        }
    }

    public static final class BinPat extends Pattern {
        public final boolean and;
        public final Pattern left;
        public final Pattern right;

        public BinPat(boolean and, Pattern left, Pattern right) {
            this.and = and;
            this.left = left;
            this.right = right;
        }
    }

    public static final class NotPat extends Pattern {
        public final Pattern inner;

        public NotPat(Pattern inner) {
            this.inner = inner;
        }
    }

    public static final class PropPat extends Pattern {
        public final @Nullable TypeNode typeNode;
        public final List<List<String>> paths = new ArrayList<>();
        public final List<Pattern> subs = new ArrayList<>();
        public @Nullable String name;
        public Sym.@Nullable LocalSym sym;
        public final List<List<Object>> members = new ArrayList<>();

        public PropPat(@Nullable TypeNode typeNode) {
            this.typeNode = typeNode;
        }
    }

    public static final class ListPat extends Pattern {
        public final List<Pattern> elems = new ArrayList<>();
        public @Nullable String name;
        public Sym.@Nullable LocalSym sym;
        public Type elemType = Type.UNKNOWN;
    }

    public static final class SlicePat extends Pattern {
        public final @Nullable Pattern inner;

        public SlicePat(@Nullable Pattern inner) {
            this.inner = inner;
        }
    }

    public static final class VarPat extends Pattern {
        public final String name;
        public Sym.@Nullable LocalSym sym;

        public VarPat(String name) {
            this.name = name;
        }
    }

    public static final class DiscardPat extends Pattern {
    }

    public abstract static class Stmt extends Node {
    }

    public static final class Block extends Stmt {
        public final List<Stmt> stmts = new ArrayList<>();
    }

    public static final class Declarator extends Node {
        public final String name;
        public int dims;
        public @Nullable Expr init;
        public Sym.@Nullable LocalSym sym;
        public Sym.@Nullable FieldSym field;

        public Declarator(String name) {
            this.name = name;
        }
    }

    public static final class LocalVar extends Stmt {
        public Modifiers mods = new Modifiers();
        public final TypeNode typeNode;
        public final List<Declarator> decls = new ArrayList<>();
        public boolean isConst;
        public boolean isUsing;

        public LocalVar(TypeNode typeNode) {
            this.typeNode = typeNode;
        }
    }

    public static final class Deconstruct extends Stmt {
        public final Pattern pattern;
        public final Expr init;

        public Deconstruct(Pattern pattern, Expr init) {
            this.pattern = pattern;
            this.init = init;
        }
    }

    public static final class LocalClass extends Stmt {
        public final ClassDecl decl;

        public LocalClass(ClassDecl decl) {
            this.decl = decl;
        }
    }

    public static final class LocalFunc extends Stmt {
        public final MethodDecl decl;

        public LocalFunc(MethodDecl decl) {
            this.decl = decl;
        }
    }

    public static final class ExprStmt extends Stmt {
        public final Expr expr;

        public ExprStmt(Expr expr) {
            this.expr = expr;
        }
    }

    public static final class If extends Stmt {
        public final Expr cond;
        public final Stmt then;
        public final @Nullable Stmt els;

        public If(Expr cond, Stmt then, @Nullable Stmt els) {
            this.cond = cond;
            this.then = then;
            this.els = els;
        }
    }

    public static final class While extends Stmt {
        public final Expr cond;
        public final Stmt body;

        public While(Expr cond, Stmt body) {
            this.cond = cond;
            this.body = body;
        }
    }

    public static final class DoWhile extends Stmt {
        public final Stmt body;
        public final Expr cond;

        public DoWhile(Stmt body, Expr cond) {
            this.body = body;
            this.cond = cond;
        }
    }

    public static final class For extends Stmt {
        public final List<Stmt> init = new ArrayList<>();
        public @Nullable Expr cond;
        public final List<Expr> update = new ArrayList<>();
        public Stmt body = new Empty();
    }

    public static final class ForEach extends Stmt {
        public Modifiers mods = new Modifiers();
        public final @Nullable TypeNode typeNode;
        public final String name;
        public final @Nullable Pattern deconstruct;
        public final Expr iterable;
        public Stmt body = new Empty();
        public Sym.@Nullable LocalSym sym;
        public Type elemType = Type.UNKNOWN;
        public int iterKind;

        public ForEach(@Nullable TypeNode typeNode, String name, @Nullable Pattern deconstruct, Expr iterable) {
            this.typeNode = typeNode;
            this.name = name;
            this.deconstruct = deconstruct;
            this.iterable = iterable;
        }
    }

    public static final class Return extends Stmt {
        public final @Nullable Expr value;

        public Return(@Nullable Expr value) {
            this.value = value;
        }
    }

    public static final class Break extends Stmt {
        public final @Nullable String label;

        public Break(@Nullable String label) {
            this.label = label;
        }
    }

    public static final class Continue extends Stmt {
        public final @Nullable String label;

        public Continue(@Nullable String label) {
            this.label = label;
        }
    }

    public static final class Throw extends Stmt {
        public final @Nullable Expr value;

        public Throw(@Nullable Expr value) {
            this.value = value;
        }
    }

    public static final class Catch extends Node {
        public final List<TypeNode> types = new ArrayList<>();
        public @Nullable String name;
        public Block body = new Block();
        public @Nullable Expr when;
        public Sym.@Nullable LocalSym sym;
    }

    public static final class Try extends Stmt {
        public final List<Stmt> resources = new ArrayList<>();
        public Block body = new Block();
        public final List<Catch> catches = new ArrayList<>();
        public @Nullable Block fin;
    }

    public static final class Case extends Node {
        public final List<Node> labels = new ArrayList<>();
        public boolean isDefault;
        public @Nullable Expr guard;
        public final List<Stmt> body = new ArrayList<>();
        public @Nullable Node arrow;
        public boolean isArrow;
    }

    public static final class Switch extends Stmt {
        public final Expr selector;
        public final List<Case> cases = new ArrayList<>();
        public boolean arrow;

        public Switch(Expr selector) {
            this.selector = selector;
        }
    }

    public static final class Labeled extends Stmt {
        public final String label;
        public final Stmt body;

        public Labeled(String label, Stmt body) {
            this.label = label;
            this.body = body;
        }
    }

    public static final class Yield extends Stmt {
        public final Expr value;

        public Yield(Expr value) {
            this.value = value;
        }
    }

    public static final class YieldReturn extends Stmt {
        public final @Nullable Expr value;

        public YieldReturn(@Nullable Expr value) {
            this.value = value;
        }
    }

    public static final class Sync extends Stmt {
        public final Expr lock;
        public final Block body;

        public Sync(Expr lock, Block body) {
            this.lock = lock;
            this.body = body;
        }
    }

    public static final class Assert extends Stmt {
        public final Expr cond;
        public final @Nullable Expr message;

        public Assert(Expr cond, @Nullable Expr message) {
            this.cond = cond;
            this.message = message;
        }
    }

    public static final class Using extends Stmt {
        public final @Nullable LocalVar decl;
        public final @Nullable Expr expr;
        public final Stmt body;

        public Using(@Nullable LocalVar decl, @Nullable Expr expr, Stmt body) {
            this.decl = decl;
            this.expr = expr;
            this.body = body;
        }
    }

    public static final class Empty extends Stmt {
    }

    public static final class CtorCall extends Stmt {
        public final boolean isSuper;
        public final @Nullable Expr outer;
        public final List<Arg> args = new ArrayList<>();
        public Sym.@Nullable MethodSym ctor;
        public @Nullable List<@Nullable Expr> ordered;
        public boolean varargsCall;

        public CtorCall(boolean isSuper, @Nullable Expr outer) {
            this.isSuper = isSuper;
            this.outer = outer;
        }
    }

    public static final class CheckedStmt extends Stmt {
        public final boolean checked;
        public final Block body;

        public CheckedStmt(boolean checked, Block body) {
            this.checked = checked;
            this.body = body;
        }
    }

    public static final class Goto extends Stmt {
        public final @Nullable String label;
        public final @Nullable Expr caseValue;
        public final boolean isDefault;

        public Goto(@Nullable String label, @Nullable Expr caseValue, boolean isDefault) {
            this.label = label;
            this.caseValue = caseValue;
            this.isDefault = isDefault;
        }
    }

    public static final class Annotation extends Node {
        public final String name;
        public final List<Expr> args = new ArrayList<>();

        public Annotation(String name) {
            this.name = name;
        }
    }

    public static final class Modifiers {
        public int flags;
        public final List<Annotation> annotations = new ArrayList<>();
        public int line;
        public int col;

        public boolean has(int flag) {
            return (flags & flag) != 0;
        }

        public @Nullable Annotation annotation(String name) {
            for (var a : annotations) {
                if (a.name.equals(name)) return a;
            }
            return null;
        }
    }

    public static final class Import extends Node {
        public final String name;
        public final boolean isStatic;
        public final boolean wildcard;
        public final @Nullable String alias;
        public boolean global;

        public Import(String name, boolean isStatic, boolean wildcard, @Nullable String alias) {
            this.name = name;
            this.isStatic = isStatic;
            this.wildcard = wildcard;
            this.alias = alias;
        }
    }

    public static final class CompilationUnit extends Node {
        public @Nullable String pkg;
        public final List<Import> imports = new ArrayList<>();
        public final List<ClassDecl> types = new ArrayList<>();
        public final List<Stmt> topLevel = new ArrayList<>();
        public final List<@Nullable String> namespaces = new ArrayList<>();
    }

    public static final class TypeParam extends Node {
        public final String name;
        public final List<TypeNode> bounds = new ArrayList<>();
        public boolean classConstraint;
        public boolean structConstraint;
        public boolean newConstraint;
        public Type.@Nullable TypeVar sym;

        public TypeParam(String name) {
            this.name = name;
        }
    }

    public abstract static class Member extends Node {
        public Modifiers mods = new Modifiers();
    }

    public static final int K_CLASS = 0;
    public static final int K_INTERFACE = 1;
    public static final int K_ENUM = 2;
    public static final int K_RECORD = 3;
    public static final int K_STRUCT = 4;
    public static final int K_ANNOTATION = 5;
    public static final int K_DELEGATE = 6;

    public static final class ClassDecl extends Member {
        public final int kind;
        public final String name;
        public final List<TypeParam> typeParams = new ArrayList<>();
        public @Nullable TypeNode ext;
        public final List<TypeNode> impls = new ArrayList<>();
        public final List<Member> members = new ArrayList<>();
        public @Nullable List<Param> components;
        public final List<EnumConstant> constants = new ArrayList<>();
        public @Nullable TypeNode delegateReturn;
        public final List<Param> delegateParams = new ArrayList<>();
        public Sym.@Nullable ClassSym sym;
        public boolean isRecordStruct;
        public int bodyEndLine;
        public @Nullable String namespace;
        public @Nullable List<Arg> baseArgs;

        public ClassDecl(int kind, String name) {
            this.kind = kind;
            this.name = name;
        }
    }

    public static final int M_METHOD = 0;
    public static final int M_CTOR = 1;
    public static final int M_OPERATOR = 2;
    public static final int M_CONVERSION = 3;
    public static final int M_LOCAL = 4;
    public static final int M_COMPACT_CTOR = 5;
    public static final int M_STATIC_CTOR = 6;

    public static final class MethodDecl extends Member {
        public final int kind;
        public final List<TypeParam> typeParams = new ArrayList<>();
        public @Nullable TypeNode ret;
        public final String name;
        public final List<Param> params = new ArrayList<>();
        public final List<TypeNode> throwsList = new ArrayList<>();
        public @Nullable Block body;
        public @Nullable Expr exprBody;
        public @Nullable CtorCall ctorInit;
        public Sym.@Nullable MethodSym sym;
        public @Nullable String explicitInterface;
        public @Nullable FuncInfo info;

        public MethodDecl(int kind, String name) {
            this.kind = kind;
            this.name = name;
        }
    }

    public static final class FieldDecl extends Member {
        public final TypeNode typeNode;
        public final List<Declarator> decls = new ArrayList<>();
        public boolean isConst;
        public boolean isEvent;

        public FieldDecl(TypeNode typeNode) {
            this.typeNode = typeNode;
        }
    }

    public static final class Accessor extends Node {
        public final String kind;
        public Modifiers mods = new Modifiers();
        public @Nullable Block body;
        public @Nullable Expr exprBody;
        public @Nullable FuncInfo info;

        public Accessor(String kind) {
            this.kind = kind;
        }
    }

    public static final class PropertyDecl extends Member {
        public final TypeNode typeNode;
        public final String name;
        public final List<Param> params = new ArrayList<>();
        public boolean isIndexer;
        public @Nullable Accessor getter;
        public @Nullable Accessor setter;
        public @Nullable Expr init;
        public @Nullable Expr exprBody;
        public Sym.@Nullable PropSym sym;
        public @Nullable FuncInfo info;
        public @Nullable String explicitInterface;

        public PropertyDecl(TypeNode typeNode, String name) {
            this.typeNode = typeNode;
            this.name = name;
        }
    }

    public static final class InitBlock extends Member {
        public final boolean isStatic;
        public final Block body;
        public @Nullable FuncInfo info;

        public InitBlock(boolean isStatic, Block body) {
            this.isStatic = isStatic;
            this.body = body;
        }
    }

    public static final class EnumConstant extends Node {
        public final String name;
        public final List<Arg> args = new ArrayList<>();
        public @Nullable ClassDecl body;
        public @Nullable Expr value;
        public Sym.@Nullable MethodSym ctor;
        public @Nullable List<@Nullable Expr> ordered;
        public boolean varargsCall;
        public boolean hasArgs;

        public EnumConstant(String name) {
            this.name = name;
        }
    }

    public static final class FuncInfo {
        public final List<Sym.LocalSym> locals = new ArrayList<>();
        public int spilled;
        public boolean usesThis;
        public boolean isIterator;
        public boolean isAsync;
        public boolean hasTry;
        public Type returnType = Type.VOID;
        public Sym.@Nullable ClassSym owner;
        public boolean isStatic;
        public String javaName = "";
    }
}
