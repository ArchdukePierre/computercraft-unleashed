// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.golang.Ast.Op;
import dan200.computercraft.core.lang.golang.Info.Mode;
import dan200.computercraft.core.lang.golang.Type.Basic;
import dan200.computercraft.core.lang.golang.Type.Kind;
import dan200.computercraft.core.lang.golang.Type.Named;
import org.jspecify.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

final class FuncGen {
    static final String MAXI = "9007199254740992";

    final Gen gen;
    final Info info;
    final Obj.Pkg pkg;
    final LineMap lines;
    final Predicates.@Nullable Subst subst;

    private final IdentityHashMap<Obj.Var, String> names = new IdentityHashMap<>();
    private final Set<Obj.Var> celled = new HashSet<>();
    private final Set<Obj.Var> smallVars = new HashSet<>();
    private final Set<String> usedNames = new HashSet<>();
    private int tmp;
    private int labelCount;
    private StringBuilder pre = new StringBuilder();

    private static final class Ctl {
        final Ast.Stmt stmt;
        final boolean loop;
        @Nullable String breakLabel;
        @Nullable String contLabel;
        final boolean luaLoop;

        Ctl(Ast.Stmt stmt, boolean loop, boolean luaLoop) {
            this.stmt = stmt;
            this.loop = loop;
            this.luaLoop = luaLoop;
        }
    }

    private final ArrayDeque<Ctl> ctls = new ArrayDeque<>();

    private Type.@Nullable Signature sig;
    private boolean deferring;
    private final List<String> resultNames = new ArrayList<>();
    private boolean namedResults;

    FuncGen(Gen gen, Obj.Pkg pkg, LineMap lines, Predicates.@Nullable Subst subst) {
        this.gen = gen;
        this.info = gen.info;
        this.pkg = pkg;
        this.lines = lines;
        this.subst = subst;
    }

    Type t(Type type) {
        var s = subst;
        if (s == null || s.isEmpty()) return type;
        return Predicates.subst(type, s);
    }

    Type typeOf(Ast.Expr e) {
        return t(info.typeOf(e));
    }

    private String mark(Ast.Node n) {
        return Gen.LINE + Integer.toString(lines.line(n.pos)) + Gen.LINE;
    }

    private String newTmp() {
        return "_V" + ++tmp;
    }

    private String newLabel(String what) {
        return "_" + what.toUpperCase(java.util.Locale.ROOT) + ++labelCount;
    }

    private String hoist(String code) {
        if (isSimple(code)) return code;
        var t = newTmp();
        pre.append("local ").append(t).append(" = ").append(code).append("; ");
        return t;
    }

    private boolean freezing;

    private String hoistOperand(String code) {
        if (!freezing) return hoist(code);
        if (code.equals("nil") || code.equals("true") || code.equals("false") || isNumberLit(code)) return code;
        if (code.startsWith("\"") && isSimple(code)) return code;
        var t = newTmp();
        pre.append("local ").append(t).append(" = ").append(code).append("; ");
        return t;
    }

    private List<@Nullable LValue> tupleTargets(List<Ast.Expr> lhs) {
        var lvs = new ArrayList<@Nullable LValue>();
        var was = freezing;
        freezing = true;
        try {
            for (var l : lhs) lvs.add(isBlank(l) ? null : lvalue(l));
        } finally {
            freezing = was;
        }
        return lvs;
    }

    private static boolean isSimple(String code) {
        if (code.isEmpty()) return false;
        if (code.equals("nil") || code.equals("true") || code.equals("false")) return true;
        var c = code.charAt(0);
        if (c == Gen.TOK) return code.indexOf(Gen.TOK, 1) == code.length() - 1;
        if (c == '"') return code.indexOf('"', 1) == code.length() - 1 && code.indexOf('\\') < 0;
        for (var i = 0; i < code.length(); i++) {
            var ch = code.charAt(i);
            if (!(Character.isLetterOrDigit(ch) || ch == '_' || (ch == '.' && i > 0 && i + 1 < code.length()))) {
                if (i == 0 && ch == '-') continue;
                return false;
            }
        }
        return true;
    }

    private static boolean isNumberLit(String code) {
        if (code.isEmpty()) return false;
        var start = code.charAt(0) == '-' ? 1 : 0;
        if (start >= code.length()) return false;
        for (var i = start; i < code.length(); i++) {
            var ch = code.charAt(i);
            if (!Character.isDigit(ch) && ch != '.' && ch != 'E' && ch != 'e' && ch != '-' && ch != '+') return false;
        }
        return Character.isDigit(code.charAt(start));
    }

    private static String paren(String code) {
        if (isSimple(code) && !code.startsWith("-")) return code;
        return "(" + code + ")";
    }

    enum NK { I64, U64, S8, S16, S32, U8, U16, U32, F64, F32, C128, C64, STR, BOOL, OTHER }

    static NK nk(Type type) {
        if (!(type.under() instanceof Basic b)) return NK.OTHER;
        return switch (b.kind) {
            case INT, INT64, UNTYPED_INT -> NK.I64;
            case UINT, UINT64, UINTPTR -> NK.U64;
            case INT8 -> NK.S8;
            case INT16 -> NK.S16;
            case INT32, UNTYPED_RUNE -> NK.S32;
            case UINT8 -> NK.U8;
            case UINT16 -> NK.U16;
            case UINT32 -> NK.U32;
            case FLOAT64, UNTYPED_FLOAT -> NK.F64;
            case FLOAT32 -> NK.F32;
            case COMPLEX128, UNTYPED_COMPLEX -> NK.C128;
            case COMPLEX64 -> NK.C64;
            case STRING, UNTYPED_STRING -> NK.STR;
            case BOOL, UNTYPED_BOOL -> NK.BOOL;
            default -> NK.OTHER;
        };
    }

    private String tick() {
        var k = gen.tickCounter();
        return k + " = " + k + " - 1; if " + k + " < 0 then " + k + " = 4096; " + gen.rt("tick") + "() end; ";
    }

    private static double toFloat32(double d) {
        return (float) d;
    }

    static boolean isSmallInt(NK k) {
        return k == NK.S8 || k == NK.S16 || k == NK.S32 || k == NK.U8 || k == NK.U16 || k == NK.U32;
    }

    static int bits(NK k) {
        return switch (k) {
            case S8, U8 -> 8;
            case S16, U16 -> 16;
            case S32, U32 -> 32;
            default -> 64;
        };
    }

    static boolean signed(NK k) {
        return k == NK.S8 || k == NK.S16 || k == NK.S32 || k == NK.I64;
    }

    static boolean isIface(Type type) {
        return type.under() instanceof Type.Interface && !(type instanceof Type.TypeParam);
    }

    static String keyKind(Type key) {
        var u = key.under();
        if (u instanceof Basic b) {
            if (b.is(Type.IS_FLOAT)) return "float";
            if (b.is(Type.IS_COMPLEX)) return "complex";
            return "plain";
        }
        if (u instanceof Type.Pointer || u instanceof Type.Chan) return "plain";
        if (u instanceof Type.Interface) return "iface";
        return "struct";
    }

    static String zeroValue(Gen gen, Type type, @Nullable FuncGen fg) {
        var u = type.under();
        if (u instanceof Basic b) {
            if (b.is(Type.IS_BOOLEAN)) return "false";
            if (b.is(Type.IS_STRING)) return "\"\"";
            if (b.is(Type.IS_COMPLEX)) return gen.rt("C0");
            if (b.is(Type.IS_NUMERIC)) return "0";
            return "nil";
        }
        if (u instanceof Type.Slice) return gen.rt("NILS");
        if (u instanceof Type.MapT) return gen.rt("NILM");
        if (u instanceof Type.Struct s) {
            var sb = new StringBuilder("{");
            for (var i = 0; i < s.fields.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(zeroValue(gen, s.fields.get(i).type(), fg));
            }
            return sb.append('}').toString();
        }
        if (u instanceof Type.Array a) {
            if (a.len == 0) return "{}";
            var ez = zeroValue(gen, a.elem, fg);
            if (Gen.isAggregate(a.elem)) {
                return gen.rt("arrayf") + "(" + a.len + ", function() return " + ez + " end)";
            }
            if (a.len <= 16) {
                var sb = new StringBuilder("{");
                for (var i = 0; i < a.len; i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(ez);
                }
                return sb.append('}').toString();
            }
            return gen.rt("array") + "(" + a.len + ", " + ez + ")";
        }
        return "nil";
    }

    static String copyExpr(Gen gen, Type type, String v) {
        var u = type.under();
        if (u instanceof Type.Struct s) {
            var allFlat = true;
            for (var f : s.fields) {
                if (Gen.isAggregate(f.type())) allFlat = false;
            }
            if (allFlat && s.fields.size() <= 12 && isSimple(v)) {
                var sb = new StringBuilder("{");
                for (var i = 0; i < s.fields.size(); i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(v).append('[').append(i + 1).append(']');
                }
                return sb.append('}').toString();
            }
            return gen.descs.ref(type) + ".cp(" + v + ")";
        }
        if (u instanceof Type.Array a) {
            if (Gen.isAggregate(a.elem)) return gen.rt("copyarrf") + "(" + v + ", " + a.len + ", " + gen.descs.ref(a.elem) + ".cp)";
            return gen.rt("copyarr") + "(" + v + ", " + a.len + ")";
        }
        return v;
    }

    static String copyBody(Gen gen, Type type, String v) {
        if (type.under() instanceof Type.Struct s) {
            var sb = new StringBuilder("{");
            for (var i = 0; i < s.fields.size(); i++) {
                if (i > 0) sb.append(", ");
                var f = v + "[" + (i + 1) + "]";
                sb.append(Gen.isAggregate(s.fields.get(i).type()) ? copyExpr(gen, s.fields.get(i).type(), f) : f);
            }
            return sb.append('}').toString();
        }
        return copyExpr(gen, type, v);
    }

    static String eqFunc(Gen gen, Type type) {
        var u = type.under();
        if (u instanceof Type.Struct s) {
            if (!Predicates.comparable(type)) return "nil";
            var sb = new StringBuilder("function(a, b) return true");
            for (var i = 0; i < s.fields.size(); i++) {
                var f = s.fields.get(i);
                if (f.name.equals("_")) continue;
                sb.append(" and ").append(eqExpr(gen, f.type(), "a[" + (i + 1) + "]", "b[" + (i + 1) + "]"));
            }
            return sb.append(" end").toString();
        }
        if (u instanceof Type.Array a) {
            if (!Predicates.comparable(type)) return "nil";
            return "function(a, b) for i = 1, " + a.len + " do if not (" + eqExpr(gen, a.elem, "a[i]", "b[i]") + ") then return false end end return true end";
        }
        return "nil";
    }

    static String eqExpr(Gen gen, Type type, String a, String b) {
        var u = type.under();
        if (u instanceof Type.Interface) return gen.rt("ieq") + "(" + a + ", " + b + ")";
        if (Gen.isAggregate(type)) return gen.descs.ref(type) + ".eq(" + a + ", " + b + ")";
        if (u instanceof Basic bb && bb.is(Type.IS_COMPLEX)) return gen.rt("ceq") + "(" + a + ", " + b + ")";
        return a + " == " + b;
    }

    String constant(Constant c, Type type) {
        var u = type.under();
        if (u instanceof Type.Interface || type == Universe.INVALID) {
            var dt = constType(c);
            return box(constant(c, dt), dt, true);
        }
        switch (c.kind) {
            case BOOL -> {
                return c.bool ? "true" : "false";
            }
            case STRING -> {
                return Gen.luaString(c.str);
            }
            case INT, FLOAT, COMPLEX -> {
                var k = nk(type);
                if (k == NK.C128 || k == NK.C64) {
                    return gen.rt("complex") + "(" + GoFormat.lua(c.real().toDouble()) + ", " + GoFormat.lua(c.imag().toDouble()) + ")";
                }
                if (k == NK.F64 || k == NK.F32) {
                    var d = c.toDouble();
                    if (k == NK.F32) d = toFloat32(d);
                    var s = GoFormat.lua(d);
                    return d < 0 ? "(" + s + ")" : s;
                }
                var v = c.toInt();
                if (v.kind != Constant.Kind.INT) return "0";
                var n = v.num;
                if (n.bitLength() < 53) {
                    var s = n.toString();
                    return n.signum() < 0 ? "(" + s + ")" : s;
                }
                return gen.bigInt(n, k == NK.U64);
            }
            default -> {
                return "nil";
            }
        }
    }

    private static Type constType(Constant c) {
        return switch (c.kind) {
            case BOOL -> Universe.BOOL;
            case STRING -> Universe.STRING;
            case INT -> Universe.INT;
            case FLOAT -> Universe.FLOAT64;
            case COMPLEX -> Universe.COMPLEX128;
            default -> Universe.INVALID;
        };
    }

    String box(String code, Type from, boolean fresh) {
        if (isIface(from)) return code;
        if (from == Universe.UNTYPED_NIL) return "nil";
        if (from instanceof Basic b && from.under() == from) {
            switch (b.kind) {
                case STRING, UNTYPED_STRING, BOOL, UNTYPED_BOOL -> {
                    return code;
                }
                case INT, UNTYPED_INT -> {
                    if (isNumberLit(code) || (code.startsWith("(-") && code.endsWith(")") && isNumberLit(code.substring(2, code.length() - 1)))) return code;
                    return gen.rt("ifi") + "(" + code + ")";
                }
                default -> {
                }
            }
        }
        if (Gen.isAggregate(from) && !fresh) code = copyExpr(gen, from, code);
        return "{d = " + gen.descs.ref(from) + ", v = " + code + "}";
    }

    String convert(String code, Type from, Type to, boolean fresh) {
        if (isIface(to)) return box(code, from, fresh);
        if (Gen.isAggregate(to) && !fresh) return copyExpr(gen, to, code);
        return code;
    }

    String exprTo(Ast.Expr e, Type to) {
        to = t(to);
        if (isNilLit(e)) return zeroValue(gen, to, this);
        var from = typeOf(e);
        var tv = info.types.get(unparen(e));
        if (tv != null && tv.mode() == Mode.CONSTANT && tv.value() != null) {
            if (isIface(to)) {
                var ct = Predicates.isUntyped(from) ? Universe.defaultType(from) : from;
                return box(constant(tv.value(), ct), ct, true);
            }
            return constant(tv.value(), to);
        }
        var code = expr(e);
        return convert(code, from, to, isFresh(e));
    }

    static Ast.Expr unparen(Ast.Expr e) {
        while (e instanceof Ast.ParenExpr p) e = p.x;
        return e;
    }

    private boolean isNilLit(Ast.Expr e) {
        e = unparen(e);
        if (e instanceof Ast.Name n && info.objOf(n) instanceof Obj.Nil) return true;
        var tv = info.types.get(e);
        return tv != null && tv.type() == Universe.UNTYPED_NIL;
    }

    boolean isFresh(Ast.Expr e) {
        e = unparen(e);
        if (e instanceof Ast.CompositeLit || e instanceof Ast.FuncLit || e instanceof Ast.BasicLit) return true;
        if (e instanceof Ast.CallExpr c) {
            var tv = info.types.get(c.fun);
            if (tv != null && tv.mode() == Mode.TYPEXPR) return c.args.size() == 1 && isFresh(c.args.get(0));
            return true;
        }
        if (e instanceof Ast.Operation op) {
            return op.op != Op.MUL || op.y != null;
        }
        return false;
    }

    private String declareVar(Obj.Var v) {
        var base = Gen.luaName(v.name.equals("_") ? "_" : v.name);
        if (v.name.equals("_")) base = newTmp();
        var name = base;
        names.put(v, name);
        usedNames.add(name);
        if (needsCell(v)) celled.add(v);
        return name;
    }

    static boolean needsCell(Obj.Var v) {
        return v.addressed && !Gen.isAggregate(v.type());
    }

    private String varName(Obj.Var v) {
        var n = names.get(v);
        if (n == null) n = declareVar(v);
        return n;
    }

    private String varRef(Obj.Var v) {
        if (v.packageLevel) return needsCell(v) ? gen.ref(v) + "[1]" : gen.ref(v);
        var n = varName(v);
        return celled.contains(v) ? n + "[1]" : n;
    }

    private String initVar(Obj.Var v, String value) {
        return celled.contains(v) ? "{" + value + "}" : value;
    }

    void function(Ast.FuncDecl decl, Type.Signature s, Predicates.@Nullable Subst sub) {
        var body = decl.body;
        if (body == null) return;
        gen.out.w(functionCode(decl, decl.recv, s, body));
    }

    private String functionCode(Object node, Ast.@Nullable Field recvField, Type.Signature s, Ast.BlockStmt body) {
        sig = s;
        deferring = info.hasDefer.containsKey(node);
        findMutated(body, 0);
        for (var v : s.params.vars) {
            if (v.addressed) mutated.add(v);
        }
        var rv = s.recv;
        if (rv != null && rv.addressed) mutated.add(rv);
        var sb = new StringBuilder("function(");
        var params = new ArrayList<String>();
        var entry = new StringBuilder();
        var recv = s.recv;
        if (recvField != null && recv != null) {
            params.add(param(recv, entry));
        }
        for (var v : s.params.vars) params.add(param(v, entry));
        sb.append(String.join(", ", params)).append(") ");
        if (pkg == gen.mainPkg || info.mayRunLong.containsKey(node)) sb.append(tick());
        sb.append(entry);
        resultNames.clear();
        namedResults = !s.results.vars.isEmpty() && !s.results.vars.get(0).name.isEmpty();
        var resultInit = new StringBuilder();
        if (namedResults || deferring) {
            for (var v : s.results.vars) {
                String name;
                if (!v.name.isEmpty() && !v.name.equals("_")) {
                    name = declareVar(v);
                    resultInit.append("local ").append(name).append(" = ").append(initVar(v, zeroValue(gen, t(v.type()), this))).append("; ");
                    resultNames.add(celled.contains(v) ? name + "[1]" : name);
                } else {
                    name = newTmp();
                    resultInit.append("local ").append(name).append(" = ").append(zeroValue(gen, t(v.type()), this)).append("; ");
                    resultNames.add(name);
                }
            }
        }
        sb.append(resultInit);
        var inner = block(body.list);
        if (deferring) {
            sb.append("local _D = {}; ").append(gen.rt("run")).append("(_D, function() ").append(inner).append(" end); ");
            sb.append(Gen.LINE).append(lines.line(body.rbrace)).append(Gen.LINE);
            if (!resultNames.isEmpty()) sb.append("return ").append(String.join(", ", resultNames)).append("; ");
        } else {
            sb.append(inner);
            sb.append(Gen.LINE).append(lines.line(body.rbrace)).append(Gen.LINE);
        }
        sb.append("end");
        return sb.toString();
    }

    private String param(Obj.Var v, StringBuilder entry) {
        if (v.name.isEmpty() || v.name.equals("_")) return newTmp();
        var name = declareVar(v);
        if (celled.contains(v)) {
            entry.append(name).append(" = {").append(name).append("}; ");
        } else if (Gen.isAggregate(t(v.type())) && mutatedParams().contains(v)) {
            entry.append(name).append(" = ").append(copyExpr(gen, t(v.type()), name)).append("; ");
        }
        return name;
    }

    private final Set<Obj.Var> mutated = new HashSet<>();

    private Set<Obj.Var> mutatedParams() {
        return mutated;
    }

    private void findMutated(Ast.@Nullable Node n, int d) {
        if (d > 300 || n == null) return;
        if (n instanceof Ast.AssignStmt a) {
            for (var l : a.lhs) markMutated(l);
            for (var r : a.rhs) findMutated(r, d + 1);
            for (var l : a.lhs) findMutated(l, d + 1);
            return;
        }
        if (n instanceof Ast.RangeClause rc) {
            if (!rc.def) {
                for (var l : rc.lhs) markMutated(l);
            }
            findMutated(rc.x, d + 1);
            return;
        }
        if (n instanceof Ast.Operation op) {
            if (op.op == Op.AND && op.y == null) markMutated(op.x);
            findMutated(op.x, d + 1);
            var y = op.y;
            if (y != null) findMutated(y, d + 1);
            return;
        }
        if (n instanceof Ast.BlockStmt b) {
            for (var s : b.list) findMutated(s, d + 1);
        } else if (n instanceof Ast.ExprStmt es) {
            findMutated(es.x, d + 1);
        } else if (n instanceof Ast.DeclStmt ds) {
            for (var decl : ds.decls) {
                if (decl instanceof Ast.VarDecl vd) {
                    for (var v : vd.values) findMutated(v, d + 1);
                }
            }
        } else if (n instanceof Ast.ReturnStmt r) {
            for (var e : r.results) findMutated(e, d + 1);
        } else if (n instanceof Ast.IfStmt i) {
            findMutated(i.init, d + 1);
            findMutated(i.cond, d + 1);
            findMutated(i.then, d + 1);
            findMutated(i.elseStmt, d + 1);
        } else if (n instanceof Ast.ForStmt f) {
            findMutated(f.init, d + 1);
            findMutated(f.cond, d + 1);
            findMutated(f.post, d + 1);
            findMutated(f.body, d + 1);
        } else if (n instanceof Ast.SwitchStmt sw) {
            findMutated(sw.init, d + 1);
            findMutated(sw.tag, d + 1);
            for (var c : sw.body) {
                for (var st : c.body) findMutated(st, d + 1);
            }
        } else if (n instanceof Ast.SelectStmt sel) {
            for (var c : sel.body) {
                findMutated(c.comm, d + 1);
                for (var st : c.body) findMutated(st, d + 1);
            }
        } else if (n instanceof Ast.LabeledStmt ls) {
            findMutated(ls.stmt, d + 1);
        } else if (n instanceof Ast.CallStmt cs) {
            findMutated(cs.call, d + 1);
        } else if (n instanceof Ast.SendStmt ss) {
            findMutated(ss.chan, d + 1);
            findMutated(ss.value, d + 1);
        } else if (n instanceof Ast.CallExpr c) {
            findMutated(c.fun, d + 1);
            for (var a : c.args) findMutated(a, d + 1);
        } else if (n instanceof Ast.FuncLit fl) {
            findMutated(fl.body, d + 1);
        } else if (n instanceof Ast.CompositeLit cl) {
            for (var e : cl.elems) findMutated(e, d + 1);
        } else if (n instanceof Ast.KeyValueExpr kv) {
            findMutated(kv.value, d + 1);
        } else if (n instanceof Ast.ParenExpr p) {
            findMutated(p.x, d + 1);
        } else if (n instanceof Ast.SelectorExpr sel) {
            findMutated(sel.x, d + 1);
        } else if (n instanceof Ast.IndexExpr ix) {
            findMutated(ix.x, d + 1);
            for (var e : ix.index) findMutated(e, d + 1);
        } else if (n instanceof Ast.SliceExpr se) {
            findMutated(se.x, d + 1);
        }
    }

    private void markMutated(Ast.Expr e) {
        var steps = 0;
        e = unparen(e);
        while (true) {
            if (e instanceof Ast.SelectorExpr sel) {
                var s = info.selections.get(sel);
                if (s == null || s.indirect() || typeOf(sel.x).under() instanceof Type.Pointer) return;
                e = unparen(sel.x);
            } else if (e instanceof Ast.IndexExpr ix) {
                if (!(typeOf(ix.x).under() instanceof Type.Array)) return;
                e = unparen(ix.x);
            } else {
                break;
            }
            steps++;
        }
        if (steps > 0 && e instanceof Ast.Name n && info.objOf(n) instanceof Obj.Var v) mutated.add(v);
        if (steps == 0 && e instanceof Ast.Name n2 && info.objOf(n2) instanceof Obj.Var v2 && v2.addressed) mutated.add(v2);
    }

    void packageVarInit(Ast.VarDecl vd, Checker.DeclInfo d) {
        var sb = new StringBuilder();
        pre = new StringBuilder();
        var vars = new ArrayList<Obj.Var>();
        for (var n : vd.names) {
            var o = info.defs.get(n);
            vars.add(o instanceof Obj.Var v ? v : new Obj.Var("_", Universe.INVALID, n.pos, pkg));
        }
        if (vd.values.size() == 1 && vars.size() > 1) {
            var values = multiValues(vd.values.get(0), vars.size(), types(vars));
            var lhs = new ArrayList<String>();
            for (var v : vars) lhs.add(v.name.equals("_") ? newTmp() : varRef(v));
            sb.append(pre);
            for (var l : lhs) {
                if (l.startsWith("_V")) sb.append("local ").append(l).append("; ");
            }
            sb.append(String.join(", ", lhs)).append(" = ").append(values).append("; ");
        } else {
            for (var i = 0; i < vars.size() && i < vd.values.size(); i++) {
                pre = new StringBuilder();
                var v = vars.get(i);
                var value = exprTo(vd.values.get(i), v.type());
                sb.append(pre);
                if (v.name.equals("_")) {
                    sb.append("local _ = ").append(value).append("; ");
                } else {
                    sb.append(varRef(v)).append(" = ").append(value).append("; ");
                }
            }
        }
        gen.out.w(sb.toString());
    }

    private List<Type> types(List<Obj.Var> vars) {
        var out = new ArrayList<Type>();
        for (var v : vars) out.add(t(v.type()));
        return out;
    }

    String block(List<Ast.Stmt> list) {
        var sb = new StringBuilder();
        for (var i = 0; i < list.size(); i++) {
            var s = list.get(i);
            var last = i == list.size() - 1;
            sb.append(stmt(s, last));
        }
        return sb.toString();
    }

    private String stmt(Ast.Stmt s, boolean last) {
        var savedPre = pre;
        pre = new StringBuilder();
        try {
            var code = stmt0(s, last);
            if (pre.length() == 0) return mark(s) + code;
            return mark(s) + "do " + pre + code + " end; ";
        } finally {
            pre = savedPre;
        }
    }

    private String declStmt(String decls, String assign) {
        if (pre.length() == 0) return decls + assign;
        var p = pre.toString();
        pre = new StringBuilder();
        return decls + "do " + p + assign + " end; ";
    }

    private String stmt0(Ast.Stmt s0, boolean last) {
        if (s0 instanceof Ast.EmptyStmt) return "";
        if (s0 instanceof Ast.ExprStmt s) return exprStmt(s.x);
        if (s0 instanceof Ast.AssignStmt s) return assign(s);
        if (s0 instanceof Ast.DeclStmt s) return declStmt(s);
        if (s0 instanceof Ast.ReturnStmt s) return returnStmt(s, last);
        if (s0 instanceof Ast.BlockStmt s) return "do " + block(s.list) + " end; ";
        if (s0 instanceof Ast.IfStmt s) return ifStmt(s);
        if (s0 instanceof Ast.ForStmt s) return forStmt(s);
        if (s0 instanceof Ast.SwitchStmt s) return switchStmt(s);
        if (s0 instanceof Ast.SelectStmt s) return selectStmt(s);
        if (s0 instanceof Ast.LabeledStmt s) return labeled(s);
        if (s0 instanceof Ast.BranchStmt s) return branch(s);
        if (s0 instanceof Ast.CallStmt s) return s.tok == Tok.GO ? goStmt(s) : deferStmt(s);
        if (s0 instanceof Ast.SendStmt s) {
            var ch = hoist(expr(s.chan));
            var ct = Predicates.coreType(typeOf(s.chan));
            var elem = ct instanceof Type.Chan c ? c.elem : Universe.INVALID;
            var v = exprTo(s.value, elem);
            return gen.rt("send") + "(" + ch + ", " + v + "); ";
        }
        return "";
    }

    private String exprStmt(Ast.Expr e) {
        var ue = unparen(e);
        var code = ue instanceof Ast.CallExpr ? callCode(ue) : expr(e);
        if (code.isEmpty() || isSimple(code)) return "";
        var u = unparen(e);
        if (u instanceof Ast.CallExpr || (u instanceof Ast.Operation op && op.op == Op.RECV)) {
            if (code.startsWith("(")) return "local _ = " + code + "; ";
            return code + "; ";
        }
        return "local _ = " + code + "; ";
    }

    private String labeled(Ast.LabeledStmt s) {
        var inner = s.stmt;
        if (inner instanceof Ast.ForStmt f) return gotoLabel(s) + forStmt(f);
        if (inner instanceof Ast.SwitchStmt sw) return gotoLabel(s) + switchStmt(sw);
        if (inner instanceof Ast.SelectStmt sel) return gotoLabel(s) + selectStmt(sel);
        var savedPre = pre;
        pre = new StringBuilder();
        try {
            var code = stmt0(inner, false);
            return gotoLabel(s) + (pre.length() == 0 ? code : "do " + pre + code + " end; ");
        } finally {
            pre = savedPre;
        }
    }

    private String gotoLabel(Ast.LabeledStmt s) {
        return "::" + labelName(s.label.value) + ":: ";
    }

    private String labelName(String goLabel) {
        return "_L_" + Gen.sanitize(goLabel) + "_" + Integer.toHexString(goLabel.hashCode() & 0xFFFF);
    }

    private @Nullable Ctl findCtl(Ast.Stmt target) {
        for (var c : ctls) {
            if (c.stmt == target) return c;
        }
        return null;
    }

    private String branch(Ast.BranchStmt s) {
        switch (s.tok) {
            case GOTO -> {
                var label = s.label;
                return label == null ? "" : "goto " + labelName(label.value) + "; ";
            }
            case FALLTHROUGH -> {
                return "goto " + fallLabel + "; ";
            }
            case BREAK -> {
                var target = info.branchTargets.get(s);
                if (target == null) return "break; ";
                var c = findCtl(target);
                if (c == null) return "break; ";
                if (c.loop && c.luaLoop && ctls.peekFirst() == c) return "break; ";
                if (c.breakLabel == null) c.breakLabel = newLabel("brk");
                return "goto " + c.breakLabel + "; ";
            }
            case CONTINUE -> {
                var target = info.branchTargets.get(s);
                if (target == null) return "";
                var c = findCtl(target);
                if (c == null) return "";
                if (c.contLabel == null) c.contLabel = newLabel("cont");
                return "goto " + c.contLabel + "; ";
            }
            default -> {
                return "";
            }
        }
    }

    private String fallLabel = "_FALL";

    private String declStmt(Ast.DeclStmt s) {
        var sb = new StringBuilder();
        for (var d : s.decls) {
            if (d instanceof Ast.VarDecl vd) {
                var vars = new ArrayList<Obj.Var>();
                for (var n : vd.names) {
                    var o = info.defs.get(n);
                    vars.add(o instanceof Obj.Var v ? v : new Obj.Var("_", Universe.INVALID, n.pos, pkg));
                }
                if (vd.values.isEmpty()) {
                    for (var v : vars) {
                        var name = declareVar(v);
                        sb.append("local ").append(name).append(" = ").append(initVar(v, zeroValue(gen, t(v.type()), this))).append("; ");
                    }
                } else if (vd.values.size() == 1 && vars.size() > 1) {
                    sb.append(defineMulti(vars, vd.values.get(0)));
                } else {
                    var values = new ArrayList<String>();
                    for (var i = 0; i < vars.size(); i++) values.add(exprTo(vd.values.get(i), vars.get(i).type()));
                    var namesList = new ArrayList<String>();
                    for (var i = 0; i < vars.size(); i++) {
                        var v = vars.get(i);
                        namesList.add(declareVar(v));
                        values.set(i, initVar(v, values.get(i)));
                    }
                    sb.append(declStmt("local " + String.join(", ", namesList) + "; ", String.join(", ", namesList) + " = " + String.join(", ", values) + "; "));
                }
            }
        }
        return sb.toString();
    }

    private String assign(Ast.AssignStmt s) {
        if (s.incDec) {
            var lhs = s.lhs.get(0);
            var type = typeOf(lhs);
            var lv = lvalue(lhs);
            var one = constant(Constant.ofInt(1), type);
            var cur = lv.get();
            var value = arith(s.op == Op.ADD ? Op.ADD : Op.SUB, type, cur, one, false);
            return lv.set(value);
        }
        var op = s.op;
        if (op == Op.DEF) return define(s);
        if (op != null) {
            var lhs = s.lhs.get(0);
            var type = typeOf(lhs);
            var lv = lvalue(lhs);
            var cur = lv.get();
            var rhsType = typeOf(s.rhs.get(0));
            String value;
            if (op == Op.SHL || op == Op.SHR) {
                value = shift(op, type, rhsType, cur, expr(s.rhs.get(0)));
            } else {
                var r = exprTo(s.rhs.get(0), type);
                value = binaryArith(op, type, cur, r);
            }
            return lv.set(value);
        }
        if (s.lhs.size() == 1 && s.rhs.size() == 1) {
            var lhs = s.lhs.get(0);
            if (isBlank(lhs)) {
                var code = expr(s.rhs.get(0));
                return isSimple(code) ? "" : "local _ = " + code + "; ";
            }
            var lv = lvalue(lhs);
            var value = exprTo(s.rhs.get(0), typeOf(lhs));
            return lv.set(value);
        }
        if (s.rhs.size() == 1) {
            var types = new ArrayList<Type>();
            for (var l : s.lhs) types.add(isBlank(l) ? Universe.INVALID : typeOf(l));
            var lvs = tupleTargets(s.lhs);
            var values = multiValues(s.rhs.get(0), s.lhs.size(), types);
            var temps = new ArrayList<String>();
            for (var i = 0; i < s.lhs.size(); i++) temps.add(newTmp());
            var sb = new StringBuilder("local ").append(String.join(", ", temps)).append(" = ").append(values).append("; ");
            for (var i = 0; i < lvs.size(); i++) {
                var lv = lvs.get(i);
                if (lv != null) sb.append(lv.set(temps.get(i)));
            }
            return sb.toString();
        }
        var allLocals = true;
        for (var l : s.lhs) {
            var u = unparen(l);
            if (!(u instanceof Ast.Name n && info.objOf(n) instanceof Obj.Var v && !v.packageLevel && !celled.contains(v)
                && !(Gen.isAggregate(v.type()) && v.addressed))) {
                allLocals = false;
            }
        }
        var lvs = allLocals ? new ArrayList<@Nullable LValue>() : tupleTargets(s.lhs);
        if (allLocals) {
            for (var l : s.lhs) lvs.add(isBlank(l) ? null : lvalue(l));
        }
        var values = new ArrayList<String>();
        for (var i = 0; i < s.rhs.size(); i++) {
            var lt = isBlank(s.lhs.get(i)) ? typeOf(s.rhs.get(i)) : typeOf(s.lhs.get(i));
            values.add(exprTo(s.rhs.get(i), lt));
        }
        if (allLocals) {
            var targets = new ArrayList<String>();
            var vals = new ArrayList<String>();
            for (var i = 0; i < lvs.size(); i++) {
                var lv = lvs.get(i);
                targets.add(lv == null ? newTmp() : lv.get());
                vals.add(values.get(i));
            }
            var sb = new StringBuilder();
            for (var tname : targets) {
                if (tname.startsWith("_V")) sb.append("local ").append(tname).append("; ");
            }
            return sb + String.join(", ", targets) + " = " + String.join(", ", vals) + "; ";
        }
        var temps = new ArrayList<String>();
        for (var i = 0; i < values.size(); i++) temps.add(newTmp());
        var sb = new StringBuilder("local ").append(String.join(", ", temps)).append(" = ").append(String.join(", ", values)).append("; ");
        for (var i = 0; i < lvs.size(); i++) {
            var lv = lvs.get(i);
            if (lv != null) sb.append(lv.set(temps.get(i)));
        }
        return sb.toString();
    }

    private boolean isBlank(Ast.Expr e) {
        return unparen(e) instanceof Ast.Name n && n.value.equals("_");
    }

    private String define(Ast.AssignStmt s) {
        var vars = new ArrayList<Obj.@Nullable Var>();
        var isNew = new ArrayList<Boolean>();
        for (var l : s.lhs) {
            var n = (Ast.Name) unparen(l);
            var def = info.defs.get(n);
            if (def instanceof Obj.Var v && !names.containsKey(v)) {
                vars.add(v);
                isNew.add(true);
            } else {
                var use = info.uses.get(n);
                vars.add(use instanceof Obj.Var v ? v : (def instanceof Obj.Var v2 ? v2 : null));
                isNew.add(false);
            }
        }
        if (s.rhs.size() == 1 && s.lhs.size() > 1) {
            var nonNull = new ArrayList<Obj.Var>();
            for (var i = 0; i < vars.size(); i++) {
                var v = vars.get(i);
                nonNull.add(v == null ? new Obj.Var("_", Universe.INVALID, s.pos, pkg) : v);
            }
            return defineMulti(nonNull, s.rhs.get(0), isNew);
        }
        var values = new ArrayList<String>();
        for (var i = 0; i < s.lhs.size(); i++) {
            var v = vars.get(i);
            values.add(v == null || v.name.equals("_") ? expr(s.rhs.get(i)) : exprTo(s.rhs.get(i), v.type()));
        }
        var decls = new StringBuilder();
        var targets = new ArrayList<String>();
        var allNew = true;
        for (var i = 0; i < vars.size(); i++) {
            var v = vars.get(i);
            if (v == null || v.name.equals("_")) {
                var t = newTmp();
                decls.append("local ").append(t).append("; ");
                targets.add(t);
                continue;
            }
            if (isNew.get(i)) {
                var name = declareVar(v);
                values.set(i, initVar(v, values.get(i)));
                if (vars.size() == 1 && pre.length() == 0) {
                    return "local " + name + " = " + values.get(i) + "; ";
                }
                decls.append("local ").append(name).append("; ");
                targets.add(name);
            } else {
                allNew = false;
                targets.add(varRef(v));
            }
        }
        if (allNew && pre.length() == 0 && vars.size() > 1) {
            return "local " + String.join(", ", targets) + " = " + String.join(", ", values) + "; ";
        }
        return declStmt(decls.toString(), String.join(", ", targets) + " = " + String.join(", ", values) + "; ");
    }

    private String defineMulti(List<Obj.Var> vars, Ast.Expr rhs) {
        var isNew = new ArrayList<Boolean>();
        for (var ignored : vars) isNew.add(true);
        return defineMulti(vars, rhs, isNew);
    }

    private String defineMulti(List<Obj.Var> vars, Ast.Expr rhs, List<Boolean> isNew) {
        var types = new ArrayList<Type>();
        for (var v : vars) types.add(v.name.equals("_") ? Universe.INVALID : t(v.type()));
        var values = multiValues(rhs, vars.size(), types);
        var decls = new StringBuilder();
        var targets = new ArrayList<String>();
        var post = new StringBuilder();
        for (var i = 0; i < vars.size(); i++) {
            var v = vars.get(i);
            if (v.name.equals("_")) {
                var t = newTmp();
                decls.append("local ").append(t).append("; ");
                targets.add(t);
            } else if (isNew.get(i)) {
                var name = declareVar(v);
                decls.append("local ").append(name).append("; ");
                targets.add(name);
                if (celled.contains(v)) post.append(name).append(" = {").append(name).append("}; ");
            } else {
                if (celled.contains(v)) {
                    var t = newTmp();
                    decls.append("local ").append(t).append("; ");
                    targets.add(t);
                    post.append(varRef(v)).append(" = ").append(t).append("; ");
                } else {
                    targets.add(varRef(v));
                }
            }
        }
        return declStmt(decls.toString(), String.join(", ", targets) + " = " + values + "; " + post);
    }

    private String multiValues(Ast.Expr e, int n, List<Type> types) {
        var u = unparen(e);
        if (n == 2) {
            var tv = info.types.get(u);
            if (u instanceof Ast.IndexExpr ix && !(Predicates.coreType(typeOf(ix.x)) instanceof Type.Signature)
                && Predicates.coreType(typeOf(ix.x)) instanceof Type.MapT mt) {
                var m = hoist(expr(ix.x));
                var k = hoist(mapKey(ix.index.get(0), mt.key));
                var v = newTmp();
                pre.append("local ").append(v).append(" = ").append(m).append("[1][").append(k).append("]; ");
                var zero = zeroValue(gen, t(mt.elem), this);
                var vt = types.get(0);
                String val;
                if (nilable(mt.elem)) {
                    val = "(" + v + " ~= " + gen.rt("NILV") + " and " + v + " or nil)";
                } else if (zero.equals("false")) {
                    val = "(" + v + " == true)";
                } else if (Gen.isAggregate(mt.elem)) {
                    val = "(" + v + " and " + copyExpr(gen, t(mt.elem), v) + " or " + zero + ")";
                } else {
                    val = "(" + v + " or " + zero + ")";
                }
                if (vt != Universe.INVALID) val = convert(val, t(mt.elem), vt, true);
                return val + ", " + v + " ~= nil";
            }
            if (u instanceof Ast.AssertExpr as) {
                var x = expr(as.x);
                var target = typeOf(as.type);
                var r = assert2(x, target);
                var vt = types.get(0);
                if (vt != Universe.INVALID && isIface(vt) && !isIface(target)) {
                    var tv1 = newTmp();
                    var tv2 = newTmp();
                    pre.append("local ").append(tv1).append(", ").append(tv2).append(" = ").append(r).append("; ");
                    return box(tv1, target, true) + ", " + tv2;
                }
                return r;
            }
            if (u instanceof Ast.Operation op && op.op == Op.RECV && op.y == null) {
                var ch = expr(op.x);
                var ct = Predicates.coreType(typeOf(op.x));
                var elem = ct instanceof Type.Chan c ? c.elem : Universe.INVALID;
                var r = gen.rt("recv2") + "(" + ch + ", " + zeroValue(gen, t(elem), this) + ")";
                var vt = types.get(0);
                if (vt != Universe.INVALID && isIface(vt) && !isIface(elem)) {
                    var tv1 = newTmp();
                    var tv2 = newTmp();
                    pre.append("local ").append(tv1).append(", ").append(tv2).append(" = ").append(r).append("; ");
                    return box(tv1, t(elem), true) + ", " + tv2;
                }
                return r;
            }
            if (tv != null && tv.mode() == Mode.COMMAOK) {
                // fallthrough to call handling
            }
        }
        var call = callCode(u);
        var rt = typeOf(u);
        if (rt instanceof Type.Tuple tuple) {
            var needConv = false;
            for (var i = 0; i < n && i < tuple.size(); i++) {
                var target = types.get(i);
                if (target != Universe.INVALID && isIface(target) && !isIface(tuple.at(i))) needConv = true;
            }
            if (!needConv) return call;
            var temps = new ArrayList<String>();
            for (var i = 0; i < n; i++) temps.add(newTmp());
            pre.append("local ").append(String.join(", ", temps)).append(" = ").append(call).append("; ");
            var out = new ArrayList<String>();
            for (var i = 0; i < n; i++) {
                var target = types.get(i);
                out.add(target == Universe.INVALID ? temps.get(i) : convert(temps.get(i), tuple.at(i), target, true));
            }
            return String.join(", ", out);
        }
        return call;
    }

    static boolean nilable(Type type) {
        var u = type.under();
        return u instanceof Type.Pointer || u instanceof Type.Interface || u instanceof Type.Signature || u instanceof Type.Chan
            || (u instanceof Basic b && b.kind == Kind.UNSAFE_POINTER);
    }

    interface LValue {
        String get();

        String set(String value);
    }

    private LValue lvalue(Ast.Expr e) {
        e = unparen(e);
        var type = typeOf(e);
        var aggregate = Gen.isAggregate(type);
        if (e instanceof Ast.Name n) {
            var obj = info.objOf(n);
            if (obj instanceof Obj.Var v) {
                var ref = varRef(v);
                var inPlace = aggregate && v.addressed;
                return new LValue() {
                    @Override
                    public String get() {
                        return ref;
                    }

                    @Override
                    public String set(String value) {
                        if (inPlace) return copyInto(type, ref, value);
                        return ref + " = " + value + "; ";
                    }
                };
            }
            return simpleLValue("nil");
        }
        if (e instanceof Ast.SelectorExpr sel) {
            var s = info.selections.get(sel);
            if (s == null) {
                var obj = info.objOf(sel.sel);
                if (obj instanceof Obj.Var v) {
                    var ref = varRef(v);
                    return aggregate ? inPlaceLValue(type, ref) : simpleLValue(ref);
                }
                return simpleLValue("nil");
            }
            var viaPointer = t(typeOf(sel.x)).under() instanceof Type.Pointer;
            var base = viaPointer ? hoistOperand(fieldBase(sel, s)) : hoist(fieldBase(sel, s));
            var idx = s.index()[s.index().length - 1] + 1;
            var ref = base + "[" + idx + "]";
            return aggregate ? inPlaceLValue(type, ref) : simpleLValue(ref);
        }
        if (e instanceof Ast.IndexExpr ix) {
            var xt = typeOf(ix.x);
            var core = Predicates.coreType(xt);
            if (core instanceof Type.MapT mt) {
                var m = hoistOperand(expr(ix.x));
                var kt = t(mt.key);
                String k;
                String orig = null;
                if (keyKind(kt).equals("plain")) {
                    k = hoistOperand(mapKey(ix.index.get(0), mt.key));
                } else {
                    var raw = hoistOperand(exprTo(ix.index.get(0), kt));
                    orig = Gen.isAggregate(kt) ? copyExpr(gen, kt, raw) : raw;
                    k = hoistOperand(keyCode(raw, kt));
                }
                var origKey = orig;
                var nil = nilable(mt.elem);
                var zero = zeroValue(gen, t(mt.elem), this);
                return new LValue() {
                    @Override
                    public String get() {
                        var v = m + "[1][" + k + "]";
                        if (nil) return "(" + gen.rt("unnil") + "(" + v + "))";
                        if (zero.equals("false")) return "(" + v + " == true)";
                        return "(" + v + " or " + zero + ")";
                    }

                    @Override
                    public String set(String value) {
                        var v = nil ? gen.rt("tonilv") + "(" + value + ")" : value;
                        if (origKey != null) return gen.rt("msetk") + "(" + m + ", " + k + ", " + origKey + ", " + v + "); ";
                        return gen.rt("mset") + "(" + m + ", " + k + ", " + v + "); ";
                    }
                };
            }
            var ref = indexRef(ix);
            return aggregate ? inPlaceLValue(type, ref) : simpleLValue(ref);
        }
        if (e instanceof Ast.Operation op && op.op == Op.MUL && op.y == null) {
            var p = hoistOperand(expr(op.x));
            if (aggregate) {
                pre.append("if ").append(p).append(" == nil then ").append(gen.rt("pnil")).append("() end; ");
                return inPlaceLValue(type, p);
            }
            return simpleLValue(p + "[1]");
        }
        return simpleLValue("nil");
    }

    private LValue simpleLValue(String ref) {
        return new LValue() {
            @Override
            public String get() {
                return ref;
            }

            @Override
            public String set(String value) {
                return ref + " = " + value + "; ";
            }
        };
    }

    private LValue inPlaceLValue(Type type, String ref) {
        return new LValue() {
            @Override
            public String get() {
                return ref;
            }

            @Override
            public String set(String value) {
                return copyInto(type, ref, value);
            }
        };
    }

    private String copyInto(Type type, String dst, String src) {
        return gen.descs.ref(type) + ".cpin(" + dst + ", " + src + "); ";
    }

    static String cpinFunc(Gen gen, Type type) {
        var u = type.under();
        if (u instanceof Type.Struct s) {
            var sb = new StringBuilder("function(d, s) if d == nil then ").append(gen.rt("pnil")).append("() end; ");
            for (var i = 0; i < s.fields.size(); i++) {
                var ft = s.fields.get(i).type();
                if (Gen.isAggregate(ft)) {
                    sb.append(gen.descs.ref(ft)).append(".cpin(d[").append(i + 1).append("], s[").append(i + 1).append("]); ");
                } else {
                    sb.append("d[").append(i + 1).append("] = s[").append(i + 1).append("]; ");
                }
            }
            return sb.append("end").toString();
        }
        if (u instanceof Type.Array a) {
            if (Gen.isAggregate(a.elem)) {
                return "function(d, s) local c = " + gen.descs.ref(a.elem) + ".cpin; for i = 1, " + a.len + " do c(d[i], s[i]) end end";
            }
            return "function(d, s) if d == nil then " + gen.rt("pnil") + "() end; for i = 1, " + a.len + " do d[i] = s[i] end end";
        }
        return "nil";
    }

    private String returnStmt(Ast.ReturnStmt s, boolean last) {
        var sg = sig;
        if (sg == null) return "do return end; ";
        var results = s.results;
        String code;
        if (results.isEmpty()) {
            if (deferring) {
                code = "return";
            } else if (!resultNames.isEmpty()) {
                code = "return " + String.join(", ", resultNames);
            } else {
                code = "return";
            }
        } else {
            String values;
            if (results.size() == 1 && sg.results.size() > 1) {
                var types = new ArrayList<Type>();
                for (var v : sg.results.vars) types.add(t(v.type()));
                values = multiValues(results.get(0), sg.results.size(), types);
            } else {
                var list = new ArrayList<String>();
                for (var i = 0; i < results.size(); i++) {
                    var target = t(sg.results.at(i));
                    var r = results.get(i);
                    var code1 = exprTo(r, target);
                    if (Gen.isAggregate(target) && !isFresh(r) && ownedLocal(r)) {
                        code1 = expr(r);
                    }
                    if (i == results.size() - 1 && code1.endsWith(")") && !code1.startsWith("(")) code1 = "(" + code1 + ")";
                    list.add(code1);
                }
                values = String.join(", ", list);
            }
            if (deferring || (namedResults && !resultNames.isEmpty() && hasNamedCells())) {
                code = String.join(", ", resultNames) + " = " + values + "; return";
            } else {
                code = "return " + values;
            }
        }
        return last && pre.length() == 0 && !deferring ? code + "; " : "do " + code + " end; ";
    }

    private boolean hasNamedCells() {
        for (var r : resultNames) {
            if (r.endsWith("[1]")) return true;
        }
        return false;
    }

    private boolean ownedLocal(Ast.Expr e) {
        e = unparen(e);
        if (e instanceof Ast.Name n && info.objOf(n) instanceof Obj.Var v) {
            return !v.packageLevel && !v.isParam && !v.addressed && !v.captured;
        }
        return false;
    }

    private String ifStmt(Ast.IfStmt s) {
        var sb = new StringBuilder();
        var init = s.init;
        var hasInit = init != null;
        if (init != null) sb.append("do ").append(stmtInline(init));
        var cond = s.cond;
        var c = cond == null ? "true" : condExpr(cond);
        sb.append(pre);
        pre = new StringBuilder();
        sb.append("if ").append(c).append(" then ").append(block(s.then.list));
        var e = s.elseStmt;
        if (e instanceof Ast.IfStmt ei && ei.init == null) {
            var savedPre = pre;
            pre = new StringBuilder();
            var ec = ei.cond == null ? "true" : condExpr(ei.cond);
            if (pre.length() == 0) {
                pre = savedPre;
                sb.append(mark(ei)).append("else").append(ifChain(ei, ec));
            } else {
                var p = pre.toString();
                pre = savedPre;
                sb.append("else ").append(mark(ei)).append(p).append("if ").append(ec).append(" then ").append(block(ei.then.list));
                var ee = ei.elseStmt;
                if (ee != null) sb.append("else ").append(elseBody(ee));
                sb.append("end; ");
            }
        } else if (e != null) {
            sb.append("else ").append(elseBody(e));
        }
        if (!(e instanceof Ast.IfStmt ei2 && ei2.init == null)) sb.append("end; ");
        if (hasInit) sb.append("end; ");
        return sb.toString();
    }

    private String ifChain(Ast.IfStmt s, String cond) {
        var sb = new StringBuilder("if ").append(cond).append(" then ").append(block(s.then.list));
        var e = s.elseStmt;
        if (e instanceof Ast.IfStmt ei && ei.init == null) {
            var savedPre = pre;
            pre = new StringBuilder();
            var ec = ei.cond == null ? "true" : condExpr(ei.cond);
            if (pre.length() == 0) {
                pre = savedPre;
                sb.append(mark(ei)).append("else").append(ifChain(ei, ec));
                return sb.toString();
            }
            var p = pre.toString();
            pre = savedPre;
            sb.append("else ").append(mark(ei)).append(p).append("if ").append(ec).append(" then ").append(block(ei.then.list));
            var ee = ei.elseStmt;
            if (ee != null) sb.append("else ").append(elseBody(ee));
            sb.append("end; end; ");
            return sb.toString();
        } else if (e != null) {
            sb.append("else ").append(elseBody(e));
        }
        sb.append("end; ");
        return sb.toString();
    }

    private String elseBody(Ast.Stmt e) {
        if (e instanceof Ast.BlockStmt b) return block(b.list);
        return stmt(e, false);
    }

    private String stmtInline(Ast.Stmt s) {
        var savedPre = pre;
        pre = new StringBuilder();
        try {
            var code = stmt0(s, false);
            return pre + code;
        } finally {
            pre = savedPre;
        }
    }

    private String condExpr(Ast.Expr e) {
        return expr(e);
    }

    private String forStmt(Ast.ForStmt s) {
        if (s.init instanceof Ast.RangeClause rc) return rangeStmt(s, rc);
        var numeric = numericFor(s);
        if (numeric != null) return numeric;
        var ctl = new Ctl(s, true, true);
        ctls.push(ctl);
        try {
            var sb = new StringBuilder("do ");
            var perIter = new ArrayList<Obj.Var>();
            var init = s.init;
            if (init != null) {
                sb.append(stmtInline(init));
                if (init instanceof Ast.AssignStmt as && as.op == Op.DEF) {
                    for (var l : as.lhs) {
                        if (unparen(l) instanceof Ast.Name n && info.defs.get(n) instanceof Obj.Var v && (v.captured || v.addressed) && !v.name.equals("_")) {
                            perIter.add(v);
                        }
                    }
                }
            }
            var outerNames = new ArrayList<String>();
            for (var v : perIter) {
                var outer = varName(v);
                outerNames.add(outer);
            }
            sb.append("while true do ").append(tick());
            var innerNames = new ArrayList<String>();
            for (var i = 0; i < perIter.size(); i++) {
                var v = perIter.get(i);
                var inner = newTmp() + "_" + Gen.luaName(v.name);
                innerNames.add(inner);
                sb.append("local ").append(inner).append(" = ").append(celled.contains(v) ? "{" + outerNames.get(i) + "[1]}" : outerNames.get(i)).append("; ");
                names.put(v, inner);
            }
            var cond = s.cond;
            if (cond != null) {
                var savedPre = pre;
                pre = new StringBuilder();
                var c = condExpr(cond);
                sb.append(pre).append("if not ").append(paren(c)).append(" then break end; ");
                pre = savedPre;
            }
            sb.append("do ").append(block(s.body.list)).append(" end; ");
            if (ctl.contLabel != null) sb.append("::").append(ctl.contLabel).append(":: ");
            for (var i = 0; i < perIter.size(); i++) {
                var v = perIter.get(i);
                if (celled.contains(v)) {
                    sb.append(outerNames.get(i)).append(" = {").append(innerNames.get(i)).append("[1]}; ");
                } else {
                    sb.append(outerNames.get(i)).append(" = ").append(innerNames.get(i)).append("; ");
                }
                names.put(v, outerNames.get(i));
            }
            var post = s.post;
            if (post != null) sb.append(mark(post)).append(stmtInline(post));
            for (var i = 0; i < perIter.size(); i++) names.put(perIter.get(i), innerNames.get(i));
            sb.append("end; ");
            if (ctl.breakLabel != null) sb.append("::").append(ctl.breakLabel).append(":: ");
            sb.append("end; ");
            for (var i = 0; i < perIter.size(); i++) names.put(perIter.get(i), outerNames.get(i));
            return sb.toString();
        } finally {
            ctls.pop();
        }
    }

    private @Nullable String numericFor(Ast.ForStmt s) {
        if (!(s.init instanceof Ast.AssignStmt init) || init.op != Op.DEF || init.lhs.size() != 1 || init.rhs.size() != 1) return null;
        if (!(unparen(init.lhs.get(0)) instanceof Ast.Name n) || !(info.defs.get(n) instanceof Obj.Var v)) return null;
        var vk = nk(t(v.type()));
        if (vk != NK.I64 && vk != NK.U64) return null;
        if (v.addressed || celled.contains(v)) return null;
        var post = s.post;
        if (!(post instanceof Ast.AssignStmt p) || p.lhs.size() != 1) return null;
        if (!(unparen(p.lhs.get(0)) instanceof Ast.Name pn) || info.objOf(pn) != v) return null;
        long step;
        if (p.incDec) {
            step = p.op == Op.ADD ? 1 : -1;
        } else if ((p.op == Op.ADD || p.op == Op.SUB) && p.rhs.size() == 1) {
            var tv = info.types.get(unparen(p.rhs.get(0)));
            if (tv == null || tv.value() == null) return null;
            var c = tv.value().toInt();
            if (c.kind != Constant.Kind.INT || c.num.signum() <= 0 || c.num.bitLength() > 30) return null;
            step = p.op == Op.ADD ? c.num.longValue() : -c.num.longValue();
        } else {
            return null;
        }
        var cond = s.cond;
        if (cond == null || !(unparen(cond) instanceof Ast.Operation op) || op.y == null || !op.op.isComparison()) return null;
        Ast.Expr bound;
        Op cmp;
        if (unparen(op.x) instanceof Ast.Name cn && info.objOf(cn) == v) {
            bound = op.y;
            cmp = op.op;
        } else if (unparen(op.y) instanceof Ast.Name cn2 && info.objOf(cn2) == v) {
            bound = op.x;
            cmp = switch (op.op) {
                case LSS -> Op.GTR;
                case LEQ -> Op.GEQ;
                case GTR -> Op.LSS;
                case GEQ -> Op.LEQ;
                default -> op.op;
            };
        } else {
            return null;
        }
        if (step > 0 && cmp != Op.LSS && cmp != Op.LEQ) return null;
        if (step < 0 && cmp != Op.GTR && cmp != Op.GEQ) return null;
        if (!invariant(bound, s.body, v)) return null;
        if (assigns(s.body, v)) return null;
        if (vk == NK.U64 && step < 0) return null;
        if (!provablySmall(init.rhs.get(0))) return null;
        var ctl = new Ctl(s, true, true);
        ctls.push(ctl);
        try {
            var savedPre = pre;
            pre = new StringBuilder();
            var start = exprTo(init.rhs.get(0), v.type());
            var b = expr(bound);
            var boundTv = info.types.get(unparen(bound));
            var constBound = boundTv != null && boundTv.value() != null;
            if (!constBound && !isLen(bound)) b = gen.rt("lim") + "(" + b + ")";
            var setup = pre.toString();
            pre = savedPre;
            String limit;
            if (cmp == Op.LSS) {
                limit = isNumberLit(b) ? Long.toString(Long.parseLong(b) - 1) : paren(b) + " - 1";
            } else if (cmp == Op.GTR) {
                limit = isNumberLit(b) ? Long.toString(Long.parseLong(b) + 1) : paren(b) + " + 1";
            } else {
                limit = b;
            }
            var name = declareVar(v);
            var sb = new StringBuilder();
            if (!setup.isEmpty()) sb.append("do ").append(setup);
            sb.append("for ").append(name).append(" = ").append(start).append(", ").append(limit);
            if (step != 1) sb.append(", ").append(step);
            smallVars.add(v);
            String body;
            try {
                body = block(s.body.list);
            } finally {
                smallVars.remove(v);
            }
            sb.append(" do ").append(tick());
            if (ctl.contLabel != null) {
                sb.append("do ").append(body).append(" end; ::").append(ctl.contLabel).append(":: ");
            } else {
                sb.append(body);
            }
            sb.append("end; ");
            if (ctl.breakLabel != null) sb.append("::").append(ctl.breakLabel).append(":: ");
            if (!setup.isEmpty()) sb.append("end; ");
            return sb.toString();
        } finally {
            ctls.pop();
        }
    }

    private boolean provablySmall(Ast.Expr e) {
        e = unparen(e);
        var tv = info.types.get(e);
        if (tv == null) return false;
        if (tv.value() != null) {
            var c = tv.value().toInt();
            return c.kind == Constant.Kind.INT && c.num.bitLength() < 53;
        }
        if (isSmallInt(nk(t(tv.type())))) return true;
        if (e instanceof Ast.Name n && info.objOf(n) instanceof Obj.Var v) return smallVars.contains(v);
        if (e instanceof Ast.CallExpr c) {
            if (unparen(c.fun) instanceof Ast.Name fn && info.objOf(fn) instanceof Obj.Builtin b) {
                return b.which == Obj.BuiltinId.LEN || b.which == Obj.BuiltinId.CAP;
            }
            var ftv = info.types.get(unparen(c.fun));
            if (ftv != null && ftv.mode() == Mode.TYPEXPR && c.args.size() == 1) return provablySmall(c.args.get(0));
            return false;
        }
        if (e instanceof Ast.Operation op && op.y != null && (op.op == Op.ADD || op.op == Op.SUB)) {
            return provablySmall(op.x) && provablySmall(op.y);
        }
        return false;
    }

    private boolean isLen(Ast.Expr e) {
        e = unparen(e);
        return e instanceof Ast.CallExpr c && unparen(c.fun) instanceof Ast.Name n && info.objOf(n) instanceof Obj.Builtin b
            && (b.which == Obj.BuiltinId.LEN || b.which == Obj.BuiltinId.CAP)
            && c.args.size() == 1 && invariantSimple(c.args.get(0));
    }

    private boolean invariantSimple(Ast.Expr e) {
        e = unparen(e);
        if (e instanceof Ast.Name n && info.objOf(n) instanceof Obj.Var v) return !v.packageLevel;
        if (e instanceof Ast.SelectorExpr sel && info.selections.get(sel) != null) return invariantSimple(sel.x);
        return e instanceof Ast.BasicLit;
    }

    private boolean invariant(Ast.Expr e, Ast.BlockStmt body, Obj.Var loopVar) {
        e = unparen(e);
        var tv = info.types.get(e);
        if (tv != null && tv.value() != null) return true;
        if (e instanceof Ast.Name n && info.objOf(n) instanceof Obj.Var v) {
            if (v.packageLevel || v == loopVar || v.addressed || v.assignedInClosure) return false;
            return !assigns(body, v);
        }
        if (e instanceof Ast.CallExpr c && unparen(c.fun) instanceof Ast.Name fn && info.objOf(fn) instanceof Obj.Builtin b
            && b.which == Obj.BuiltinId.LEN && c.args.size() == 1) {
            var arg = unparen(c.args.get(0));
            if (arg instanceof Ast.Name an && info.objOf(an) instanceof Obj.Var v) {
                if (v.packageLevel || v.addressed || v.assignedInClosure) return false;
                var at = typeOf(arg).under();
                if (at instanceof Type.MapT || at instanceof Type.Chan) return false;
                return !assigns(body, v);
            }
            return false;
        }
        if (e instanceof Ast.Operation op && op.y != null && (op.op == Op.ADD || op.op == Op.SUB || op.op == Op.MUL || op.op == Op.DIV)) {
            return invariant(op.x, body, loopVar) && invariant(op.y, body, loopVar);
        }
        return false;
    }

    private boolean assigns(Ast.Node n, Obj.Var v) {
        return assigns(n, v, 0);
    }

    private boolean assigns(Ast.Node n, Obj.Var v, int d) {
        if (d > 200) return true;
        if (n instanceof Ast.BlockStmt b) {
            for (var s : b.list) {
                if (assigns(s, v, d + 1)) return true;
            }
            return false;
        }
        if (n instanceof Ast.AssignStmt a) {
            for (var l : a.lhs) {
                if (unparen(l) instanceof Ast.Name ln && info.objOf(ln) == v) return true;
            }
            for (var r : a.rhs) {
                if (assigns(r, v, d + 1)) return true;
            }
            return false;
        }
        if (n instanceof Ast.RangeClause rc) {
            for (var l : rc.lhs) {
                if (unparen(l) instanceof Ast.Name ln && info.objOf(ln) == v && !rc.def) return true;
            }
            return false;
        }
        if (n instanceof Ast.LabeledStmt ls) return assigns(ls.stmt, v, d + 1);
        if (n instanceof Ast.IfStmt i) {
            var init = i.init;
            var e = i.elseStmt;
            return (init != null && assigns(init, v, d + 1)) || assigns(i.then, v, d + 1) || (e != null && assigns(e, v, d + 1));
        }
        if (n instanceof Ast.ForStmt f) {
            var init = f.init;
            var post = f.post;
            return (init != null && assigns(init, v, d + 1)) || (post != null && assigns(post, v, d + 1)) || assigns(f.body, v, d + 1);
        }
        if (n instanceof Ast.SwitchStmt sw) {
            var init = sw.init;
            if (init != null && assigns(init, v, d + 1)) return true;
            for (var c : sw.body) {
                for (var s : c.body) {
                    if (assigns(s, v, d + 1)) return true;
                }
            }
            return false;
        }
        if (n instanceof Ast.SelectStmt sel) {
            for (var c : sel.body) {
                var comm = c.comm;
                if (comm != null && assigns(comm, v, d + 1)) return true;
                for (var s : c.body) {
                    if (assigns(s, v, d + 1)) return true;
                }
            }
            return false;
        }
        if (n instanceof Ast.FuncLit) return v.assignedInClosure;
        if (n instanceof Ast.ExprStmt es) return assigns(es.x, v, d + 1);
        if (n instanceof Ast.CallExpr c) {
            for (var a : c.args) {
                if (assigns(a, v, d + 1)) return true;
            }
            return assigns(c.fun, v, d + 1);
        }
        return false;
    }

    private String rangeStmt(Ast.ForStmt s, Ast.RangeClause rc) {
        var ctl = new Ctl(s, true, true);
        ctls.push(ctl);
        Obj.Var keyVar = null;
        try {
            var xt = typeOf(rc.x);
            var core = Predicates.coreType(xt);
            Ast.Expr keyExpr = rc.lhs.isEmpty() ? null : rc.lhs.get(0);
            Ast.Expr valExpr = rc.lhs.size() > 1 ? rc.lhs.get(1) : null;
            if (keyExpr != null && isBlank(keyExpr)) keyExpr = null;
            if (valExpr != null && isBlank(valExpr)) valExpr = null;
            if (keyExpr != null && unparen(keyExpr) instanceof Ast.Name kn && info.defs.get(kn) instanceof Obj.Var kv && !(Predicates.coreType(xt) instanceof Type.MapT)
                && !(Predicates.coreType(xt) instanceof Type.Chan)) {
                keyVar = kv;
                smallVars.add(kv);
            }
            var sb = new StringBuilder("do ");
            var savedPre = pre;
            pre = new StringBuilder();
            String body;
            if (core instanceof Type.Pointer p && p.elem.under() instanceof Type.Array) core = p.elem.under();
            if (core instanceof Basic b && b.is(Type.IS_INTEGER)) {
                var n = expr(rc.x);
                sb.append(pre);
                pre = new StringBuilder();
                var i = newTmp();
                sb.append("for ").append(i).append(" = 0, ").append(gen.rt("lim")).append("(").append(n).append(") - 1 do ").append(tick());
                sb.append(rangeVar(rc, keyExpr, i, xt));
                body = block(s.body.list);
                sb.append("do ").append(body).append(" end; ");
                if (ctl.contLabel != null) sb.append("::").append(ctl.contLabel).append(":: ");
                sb.append("end; ");
            } else if (core instanceof Type.Slice || core instanceof Type.Array) {
                var isArray = core instanceof Type.Array;
                var elem = core instanceof Type.Slice sl ? sl.elem : ((Type.Array) core).elem;
                String arr;
                String off;
                String n;
                var x = expr(rc.x);
                if (isArray) {
                    var a = newTmp();
                    var copy = valExpr != null && !isFresh(rc.x) && !(typeOf(rc.x).under() instanceof Type.Pointer);
                    sb.append(pre).append("local ").append(a).append(" = ").append(copy ? copyExpr(gen, core, x) : x).append("; ");
                    arr = a;
                    off = "1";
                    n = Long.toString(((Type.Array) core).len);
                } else {
                    var sv = newTmp();
                    sb.append(pre).append("local ").append(sv).append(" = ").append(x).append("; ");
                    arr = newTmp();
                    off = newTmp();
                    sb.append("local ").append(arr).append(", ").append(off).append(" = ").append(sv).append("[1], ").append(sv).append("[2]; ");
                    n = sv + "[3]";
                }
                pre = new StringBuilder();
                var i = newTmp();
                sb.append("for ").append(i).append(" = 0, ").append(n).append(" - 1 do ").append(tick());
                sb.append(rangeVar(rc, keyExpr, i, Universe.INT));
                if (valExpr != null) {
                    var elemCode = arr + "[" + (off.equals("1") ? i + " + 1" : off + " + " + i) + "]";
                    sb.append(rangeVar(rc, valExpr, Gen.isAggregate(t(elem)) ? copyExpr(gen, t(elem), elemCode) : elemCode, t(elem)));
                }
                body = block(s.body.list);
                sb.append("do ").append(body).append(" end; ");
                if (ctl.contLabel != null) sb.append("::").append(ctl.contLabel).append(":: ");
                sb.append("end; ");
            } else if (core instanceof Basic b && b.is(Type.IS_STRING)) {
                var str = newTmp();
                sb.append(pre).append("local ").append(str).append(" = ").append(expr(rc.x)).append("; ");
                pre = new StringBuilder();
                var i = newTmp();
                var r = newTmp();
                var sz = newTmp();
                var n = newTmp();
                sb.append("local ").append(i).append(", ").append(n).append(" = 0, #").append(str).append("; ");
                sb.append("while ").append(i).append(" < ").append(n).append(" do local ").append(r).append(", ").append(sz).append(" = ")
                    .append(gen.rt("byte")).append("(").append(str).append(", ").append(i).append(" + 1), 1; if ").append(r)
                    .append(" >= 128 then ").append(r).append(", ").append(sz).append(" = ").append(gen.rt("decode")).append("(").append(str)
                    .append(", ").append(i).append(" + 1) end; ");
                sb.append("do ").append(tick());
                sb.append(rangeVar(rc, keyExpr, i, Universe.INT));
                if (valExpr != null) sb.append(rangeVar(rc, valExpr, r, Universe.RUNE));
                body = block(s.body.list);
                sb.append(body).append(" end; ");
                if (ctl.contLabel != null) sb.append("::").append(ctl.contLabel).append(":: ");
                sb.append(i).append(" = ").append(i).append(" + ").append(sz).append("; end; ");
            } else if (core instanceof Type.MapT mt) {
                var m = newTmp();
                sb.append(pre).append("local ").append(m).append(" = ").append(expr(rc.x)).append("; ");
                pre = new StringBuilder();
                var ks = newTmp();
                var kn = newTmp();
                var h = newTmp();
                var kmap = newTmp();
                sb.append("local ").append(ks).append(", ").append(kn).append(" = ").append(gen.rt("mkeys")).append("(").append(m).append("); ");
                sb.append("local ").append(h).append(", ").append(kmap).append(" = ").append(m).append("[1], ").append(m).append("[3]; ");
                var j = newTmp();
                var ck = newTmp();
                var raw = newTmp();
                sb.append("for ").append(j).append(" = 1, ").append(kn).append(" do local ").append(ck).append(" = ").append(ks).append("[").append(j)
                    .append("]; local ").append(raw).append(" = ").append(h).append("[").append(ck).append("]; if ").append(raw).append(" ~= nil then ")
                    .append(tick());
                if (keyExpr != null) {
                    var keyCode = keyKind(mt.key).equals("plain") ? ck : "(" + kmap + " and " + kmap + "[" + ck + "] or " + ck + ")";
                    if (keyKind(mt.key).equals("float")) keyCode = "(" + kmap + " and " + kmap + "[" + ck + "] or " + ck + ")";
                    sb.append(rangeVar(rc, keyExpr, keyCode, t(mt.key)));
                }
                if (valExpr != null) {
                    var vcode = nilable(mt.elem) ? "(" + gen.rt("unnil") + "(" + raw + "))" : raw;
                    if (Gen.isAggregate(t(mt.elem))) vcode = copyExpr(gen, t(mt.elem), raw);
                    sb.append(rangeVar(rc, valExpr, vcode, t(mt.elem)));
                }
                body = block(s.body.list);
                sb.append("do ").append(body).append(" end; ");
                if (ctl.contLabel != null) sb.append("::").append(ctl.contLabel).append(":: ");
                sb.append("end; end; ");
            } else if (core instanceof Type.Chan ch) {
                var c = newTmp();
                sb.append(pre).append("local ").append(c).append(" = ").append(expr(rc.x)).append("; ");
                pre = new StringBuilder();
                var v = newTmp();
                var ok = newTmp();
                sb.append("while true do local ").append(v).append(", ").append(ok).append(" = ").append(gen.rt("recv2")).append("(").append(c)
                    .append(", ").append(zeroValue(gen, t(ch.elem), this)).append("); if not ").append(ok).append(" then break end; ");
                sb.append(rangeVar(rc, keyExpr, v, t(ch.elem)));
                body = block(s.body.list);
                sb.append("do ").append(body).append(" end; ");
                if (ctl.contLabel != null) sb.append("::").append(ctl.contLabel).append(":: ");
                sb.append("end; ");
            } else {
                sb.append(pre);
                body = block(s.body.list);
            }
            pre = savedPre;
            if (ctl.breakLabel != null) sb.append("::").append(ctl.breakLabel).append(":: ");
            sb.append("end; ");
            return sb.toString();
        } finally {
            ctls.pop();
            if (keyVar != null) smallVars.remove(keyVar);
        }
    }

    private String rangeVar(Ast.RangeClause rc, Ast.@Nullable Expr target, String value, Type valueType) {
        if (target == null) return "";
        if (rc.def) {
            var n = (Ast.Name) unparen(target);
            var obj = info.defs.get(n);
            if (!(obj instanceof Obj.Var v)) return "";
            var name = declareVar(v);
            return "local " + name + " = " + initVar(v, convert(value, valueType, t(v.type()), true)) + "; ";
        }
        var savedPre = pre;
        pre = new StringBuilder();
        var lv = lvalue(target);
        var code = lv.set(convert(value, valueType, typeOf(target), true));
        var p = pre.toString();
        pre = savedPre;
        return p + code;
    }

    private String switchStmt(Ast.SwitchStmt s) {
        if (s.tag instanceof Ast.TypeSwitchGuard g) return typeSwitch(s, g);
        var ctl = new Ctl(s, false, false);
        ctls.push(ctl);
        try {
            var sb = new StringBuilder("do ");
            var init = s.init;
            if (init != null) sb.append(stmtInline(init));
            var tag = s.tag;
            String tagVar = null;
            Type tagType = Universe.BOOL;
            if (tag != null) {
                var savedPre = pre;
                pre = new StringBuilder();
                tagType = typeOf(tag);
                var code = expr(tag);
                sb.append(pre);
                pre = savedPre;
                tagVar = newTmp();
                sb.append("local ").append(tagVar).append(" = ").append(code).append("; ");
            }
            var hasFall = false;
            for (var c : s.body) {
                for (var st : c.body) {
                    if (st instanceof Ast.BranchStmt b && b.tok == Tok.FALLTHROUGH) hasFall = true;
                }
            }
            if (hasFall) {
                sb.append(switchGoto(s, tagVar, tagType, ctl));
            } else {
                sb.append(switchIf(s, tagVar, tagType));
            }
            if (ctl.breakLabel != null) sb.append("::").append(ctl.breakLabel).append(":: ");
            sb.append("end; ");
            return sb.toString();
        } finally {
            ctls.pop();
        }
    }

    private String caseCond(@Nullable String tagVar, Type tagType, Ast.Expr value) {
        if (tagVar == null) return condExpr(value);
        var vt = typeOf(value);
        if (isIface(tagType) || isIface(vt)) {
            var a = isIface(tagType) ? tagVar : box(tagVar, tagType, true);
            var b = isIface(vt) ? expr(value) : exprTo(value, Universe.EMPTY_INTERFACE);
            return gen.rt("ieq") + "(" + a + ", " + b + ")";
        }
        var v = exprTo(value, tagType);
        return eqExpr(gen, tagType, tagVar, v);
    }

    private static List<Ast.Expr> cases(Ast.CaseClause c) {
        var cs = c.cases;
        if (cs == null) return List.of();
        if (cs instanceof Ast.ListExpr l) return l.list;
        return List.of(cs);
    }

    private String switchIf(Ast.SwitchStmt s, @Nullable String tagVar, Type tagType) {
        var sb = new StringBuilder();
        Ast.CaseClause def = null;
        var first = true;
        var open = 0;
        for (var c : s.body) {
            if (c.cases == null) {
                def = c;
                continue;
            }
            var savedPre = pre;
            pre = new StringBuilder();
            var conds = new ArrayList<String>();
            for (var v : cases(c)) conds.add(paren(caseCond(tagVar, tagType, v)));
            var p = pre.toString();
            pre = savedPre;
            var cond = String.join(" or ", conds);
            if (!p.isEmpty()) {
                sb.append(first ? "" : "else ").append(mark(c)).append(p).append("if ").append(cond).append(" then ");
                open++;
            } else {
                sb.append(mark(c)).append(first ? "" : "else").append("if ").append(cond).append(" then ");
                if (first) open++;
            }
            sb.append(block(c.body));
            first = false;
        }
        if (def != null) {
            if (first) {
                sb.append(mark(def)).append("do ").append(block(def.body)).append(" end; ");
                return sb.toString();
            }
            sb.append("else ").append(mark(def)).append(block(def.body));
        }
        if (!first) {
            for (var i = 0; i < open; i++) sb.append("end; ");
        }
        return sb.toString();
    }

    private String switchGoto(Ast.SwitchStmt s, @Nullable String tagVar, Type tagType, Ctl ctl) {
        var sb = new StringBuilder();
        var labels = new ArrayList<String>();
        for (var ignored : s.body) labels.add(newLabel("case"));
        if (ctl.breakLabel == null) ctl.breakLabel = newLabel("brk");
        String defLabel = null;
        for (var i = 0; i < s.body.size(); i++) {
            var c = s.body.get(i);
            if (c.cases == null) {
                defLabel = labels.get(i);
                continue;
            }
            var savedPre = pre;
            pre = new StringBuilder();
            var conds = new ArrayList<String>();
            for (var v : cases(c)) conds.add(paren(caseCond(tagVar, tagType, v)));
            var p = pre.toString();
            pre = savedPre;
            sb.append(mark(c)).append(p.isEmpty() ? "" : "do " + p).append("if ").append(String.join(" or ", conds)).append(" then goto ").append(labels.get(i)).append(" end; ");
            if (!p.isEmpty()) sb.append("end; ");
        }
        sb.append("goto ").append(defLabel != null ? defLabel : ctl.breakLabel).append("; ");
        var savedFall = fallLabel;
        for (var i = 0; i < s.body.size(); i++) {
            var c = s.body.get(i);
            fallLabel = i + 1 < labels.size() ? labels.get(i + 1) : ctl.breakLabel;
            sb.append("::").append(labels.get(i)).append(":: do ").append(block(c.body)).append(" end; ");
            var lastStmt = c.body.isEmpty() ? null : c.body.get(c.body.size() - 1);
            if (!(lastStmt instanceof Ast.BranchStmt b && b.tok == Tok.FALLTHROUGH)) sb.append("goto ").append(ctl.breakLabel).append("; ");
        }
        fallLabel = savedFall;
        return sb.toString();
    }

    private String typeSwitch(Ast.SwitchStmt s, Ast.TypeSwitchGuard g) {
        var ctl = new Ctl(s, false, false);
        ctls.push(ctl);
        try {
            var sb = new StringBuilder("do ");
            var init = s.init;
            if (init != null) sb.append(stmtInline(init));
            var savedPre = pre;
            pre = new StringBuilder();
            var x = expr(g.x);
            sb.append(pre);
            pre = savedPre;
            var xv = newTmp();
            var tv = newTmp();
            sb.append("local ").append(xv).append(" = ").append(x).append("; local ").append(tv).append(" = ").append(gen.rt("typeof")).append("(").append(xv).append("); ");
            Ast.CaseClause def = null;
            var first = true;
            for (var c : s.body) {
                if (c.cases == null) {
                    def = c;
                    continue;
                }
                var conds = new ArrayList<String>();
                Type single = null;
                var cs = cases(c);
                for (var ce : cs) {
                    if (isNilLit(ce)) {
                        conds.add(xv + " == nil");
                        continue;
                    }
                    var ct = typeOf(ce);
                    single = ct;
                    if (isIface(ct)) {
                        conds.add(gen.rt("implements") + "(" + tv + ", " + gen.descs.ref(ct) + ")");
                    } else {
                        conds.add(tv + " == " + gen.descs.ref(ct));
                    }
                }
                sb.append(mark(c)).append(first ? "" : "else").append("if ").append(String.join(" or ", conds)).append(" then ");
                first = false;
                var cv = info.caseVars.get(c);
                if (cv != null) {
                    var name = declareVar(cv);
                    String value;
                    if (cs.size() == 1 && single != null && !isIface(single)) {
                        value = unboxed(xv, single);
                        if (Gen.isAggregate(single)) value = copyExpr(gen, single, value);
                    } else {
                        value = xv;
                    }
                    sb.append("local ").append(name).append(" = ").append(initVar(cv, value)).append("; ");
                }
                sb.append(block(c.body));
            }
            if (def != null) {
                if (first) {
                    sb.append("do ");
                } else {
                    sb.append("else ");
                }
                sb.append(mark(def));
                var cv = info.caseVars.get(def);
                if (cv != null) {
                    var name = declareVar(cv);
                    sb.append("local ").append(name).append(" = ").append(initVar(cv, xv)).append("; ");
                }
                sb.append(block(def.body)).append("end; ");
            } else if (!first) {
                sb.append("end; ");
            }
            if (ctl.breakLabel != null) sb.append("::").append(ctl.breakLabel).append(":: ");
            sb.append("end; ");
            return sb.toString();
        } finally {
            ctls.pop();
        }
    }

    private String unboxed(String x, Type type) {
        if (type instanceof Basic b && type.under() == type) {
            switch (b.kind) {
                case STRING, BOOL -> {
                    return x;
                }
                case INT -> {
                    return gen.rt("unboxint") + "(" + x + ")";
                }
                default -> {
                }
            }
        }
        return x + ".v";
    }

    private String selectStmt(Ast.SelectStmt s) {
        var ctl = new Ctl(s, false, false);
        ctls.push(ctl);
        try {
            var sb = new StringBuilder("do ");
            var caseList = new ArrayList<String>();
            var hasDefault = false;
            var savedPre = pre;
            pre = new StringBuilder();
            var idx = 0;
            var indexOf = new IdentityHashMap<Ast.CommClause, Integer>();
            for (var c : s.body) {
                var comm = c.comm;
                if (comm == null) {
                    hasDefault = true;
                    continue;
                }
                idx++;
                indexOf.put(c, idx);
                if (comm instanceof Ast.SendStmt send) {
                    var ct = Predicates.coreType(typeOf(send.chan));
                    var elem = ct instanceof Type.Chan ch ? ch.elem : Universe.INVALID;
                    caseList.add("{" + expr(send.chan) + ", true, " + exprTo(send.value, elem) + "}");
                } else {
                    var recv = recvOf(comm);
                    if (recv != null) {
                        var ct = Predicates.coreType(typeOf(recv.x));
                        var elem = ct instanceof Type.Chan ch ? ch.elem : Universe.INVALID;
                        caseList.add("{" + expr(recv.x) + ", false, " + zeroValue(gen, t(elem), this) + "}");
                    } else {
                        caseList.add("{nil, false, nil}");
                    }
                }
            }
            sb.append(pre);
            pre = savedPre;
            var i = newTmp();
            var v = newTmp();
            var ok = newTmp();
            sb.append("local ").append(i).append(", ").append(v).append(", ").append(ok).append(" = ").append(gen.rt("select")).append("({")
                .append(String.join(", ", caseList)).append("}, ").append(hasDefault).append("); ");
            var first = true;
            for (var c : s.body) {
                var comm = c.comm;
                var n = comm == null ? 0 : indexOf.getOrDefault(c, 0);
                sb.append(mark(c)).append(first ? "" : "else").append("if ").append(i).append(" == ").append(n).append(" then ");
                first = false;
                if (comm instanceof Ast.AssignStmt as) {
                    var recv = recvOf(comm);
                    var ct = recv == null ? null : Predicates.coreType(typeOf(recv.x));
                    var elem = ct instanceof Type.Chan ch ? t(ch.elem) : Universe.INVALID;
                    if (as.op == Op.DEF) {
                        for (var j = 0; j < as.lhs.size(); j++) {
                            var l = unparen(as.lhs.get(j));
                            if (l instanceof Ast.Name ln && info.defs.get(ln) instanceof Obj.Var lv) {
                                var name = declareVar(lv);
                                var val = j == 0 ? convert(v, elem, t(lv.type()), true) : ok;
                                sb.append("local ").append(name).append(" = ").append(initVar(lv, val)).append("; ");
                            }
                        }
                    } else {
                        for (var j = 0; j < as.lhs.size(); j++) {
                            var l = as.lhs.get(j);
                            if (isBlank(l)) continue;
                            var saved = pre;
                            pre = new StringBuilder();
                            var lv = lvalue(l);
                            var code = lv.set(j == 0 ? convert(v, elem, typeOf(l), true) : ok);
                            sb.append(pre).append(code);
                            pre = saved;
                        }
                    }
                }
                sb.append(block(c.body));
            }
            if (!first) sb.append("end; ");
            if (ctl.breakLabel != null) sb.append("::").append(ctl.breakLabel).append(":: ");
            sb.append("end; ");
            return sb.toString();
        } finally {
            ctls.pop();
        }
    }

    private Ast.@Nullable Operation recvOf(Ast.Stmt comm) {
        Ast.Expr e = null;
        if (comm instanceof Ast.ExprStmt es) e = es.x;
        if (comm instanceof Ast.AssignStmt as && as.rhs.size() == 1) e = as.rhs.get(0);
        if (e == null) return null;
        e = unparen(e);
        if (e instanceof Ast.Operation op && op.op == Op.RECV && op.y == null) return op;
        return null;
    }

    private String goStmt(Ast.CallStmt s) {
        var call = unparen(s.call);
        if (!(call instanceof Ast.CallExpr c)) return "";
        var parts = deferredCall(c);
        return gen.rt("go") + "(" + parts + "); ";
    }

    private String deferStmt(Ast.CallStmt s) {
        var call = unparen(s.call);
        if (!(call instanceof Ast.CallExpr c)) return "";
        var parts = deferredCall(c);
        var n = parts.isEmpty() ? 0 : parts.split(", ", -1).length - 1;
        return "_D[#_D + 1] = {" + parts + ", n = " + n + "}; ";
    }

    private String deferredCall(Ast.CallExpr c) {
        var fun = unparen(c.fun);
        var funTv = info.types.get(c.fun);
        if (fun instanceof Ast.Name n && info.objOf(n) instanceof Obj.Builtin) {
            var temps = new ArrayList<String>();
            for (var a : c.args) {
                var t = newTmp();
                pre.append("local ").append(t).append(" = ").append(expr(a)).append("; ");
                temps.add(t);
            }
            var tc = new Ast.CallExpr(c.pos, c.fun, c.args, c.hasDots);
            tc.rparen = c.rparen;
            var savedPre = pre;
            pre = new StringBuilder();
            preBound.clear();
            for (var i = 0; i < c.args.size(); i++) preBound.put(c.args.get(i), temps.get(i));
            var body = expr(tc);
            var p = pre.toString();
            pre = savedPre;
            preBound.clear();
            return "function() " + p + (body.isEmpty() || isSimple(body) ? "" : "local _ = " + body + "; ") + "end";
        }
        if (funTv != null && funTv.mode() == Mode.TYPEXPR) {
            return "function() end";
        }
        var callee = calleeAndArgs(c);
        return String.join(", ", callee);
    }

    private final IdentityHashMap<Ast.Expr, String> preBound = new IdentityHashMap<>();

    private List<String> calleeAndArgs(Ast.CallExpr c) {
        var fun = unparen(c.fun);
        var result = new ArrayList<String>();
        var sigType = Predicates.coreType(typeOf(c.fun));
        if (!(sigType instanceof Type.Signature fs)) {
            result.add("nil");
            return result;
        }
        if (fun instanceof Ast.SelectorExpr sel) {
            var s = info.selections.get(sel);
            if (s != null && s.kind() == Info.SelKind.METHOD_VAL) {
                var m = method(sel, s);
                result.add(hoist(m.fn));
                result.add(hoist(m.recv));
                for (var a : args(c, fs)) result.add(hoist(a));
                return result;
            }
        }
        result.add(hoist(expr(c.fun)));
        for (var a : args(c, fs)) result.add(hoist(a));
        return result;
    }

    String expr(Ast.Expr e) {
        var bound = preBound.get(e);
        if (bound != null) return bound;
        var tv = info.types.get(e);
        if (tv != null && tv.mode() == Mode.CONSTANT && tv.value() != null) return constant(tv.value(), typeOf(e));
        if (e instanceof Ast.ParenExpr p) return expr(p.x);
        if (e instanceof Ast.Name n) return name(n);
        if (e instanceof Ast.FuncLit lit) return funcLit(lit);
        if (e instanceof Ast.CompositeLit lit) return compositeLit(lit, typeOf(e));
        if (e instanceof Ast.SelectorExpr sel) return selector(sel);
        if (e instanceof Ast.IndexExpr ix) return index(ix);
        if (e instanceof Ast.SliceExpr s) return sliceExpr(s);
        if (e instanceof Ast.AssertExpr as) return assert1(expr(as.x), typeOf(as.type), typeOf(as.x));
        if (e instanceof Ast.CallExpr c) return call(c);
        if (e instanceof Ast.Operation op) return op.y == null ? unary(op) : binary(op);
        return "nil";
    }

    private String name(Ast.Name n) {
        var obj = info.objOf(n);
        if (obj instanceof Obj.Var v) return varRef(v);
        if (obj instanceof Obj.Func f) {
            var inst = info.instances.get(n);
            if (inst != null) return gen.instance(f, substAll(inst.typeArgs()));
            return gen.ref(f);
        }
        if (obj instanceof Obj.Nil) return "nil";
        return "nil";
    }

    private List<Type> substAll(List<Type> types) {
        var out = new ArrayList<Type>();
        for (var x : types) out.add(t(x));
        return out;
    }

    private String funcLit(Ast.FuncLit lit) {
        var tv = info.types.get(lit);
        var s = tv != null && tv.type() instanceof Type.Signature sg ? sg : new Type.Signature(Type.Tuple.EMPTY, Type.Tuple.EMPTY, false);
        var sub = new FuncGen(gen, pkg, lines, subst);
        sub.names.putAll(names);
        sub.celled.addAll(celled);
        sub.tmp = tmp + 1000;
        sub.labelCount = labelCount + 1000;
        var code = sub.functionCode(lit, null, s, lit.body);
        return Gen.LINE + Integer.toString(lines.line(lit.pos)) + Gen.LINE + code;
    }

    private String fieldBase(Ast.SelectorExpr sel, Info.Selection s) {
        var base = expr(sel.x);
        var path = s.index();
        var cur = typeOf(sel.x);
        for (var i = 0; i < path.length - 1; i++) {
            var st = derefStruct(cur);
            if (st == null) break;
            base = base + "[" + (path[i] + 1) + "]";
            cur = st.fields.get(path[i]).type();
        }
        return base;
    }

    private Type.@Nullable Struct derefStruct(Type type) {
        var u = t(type).under();
        if (u instanceof Type.Pointer p) u = p.elem.under();
        return u instanceof Type.Struct st ? st : null;
    }

    private String selector(Ast.SelectorExpr sel) {
        var s = info.selections.get(sel);
        if (s == null) {
            var obj = info.objOf(sel.sel);
            if (obj instanceof Obj.Func f) {
                var inst = info.instances.get(sel);
                if (inst != null) return gen.instance(f, substAll(inst.typeArgs()));
            }
            if (obj != null) return gen.ref(obj);
            return "nil";
        }
        switch (s.kind()) {
            case FIELD -> {
                var base = fieldBase(sel, s);
                return base + "[" + (s.index()[s.index().length - 1] + 1) + "]";
            }
            case METHOD_VAL -> {
                var m = method(sel, s);
                var recv = m.copyRecv != null ? copyExpr(gen, m.copyRecv, m.recv) : m.recv;
                return gen.rt("bind") + "(" + m.fn + ", " + recv + ")";
            }
            case METHOD_EXPR -> {
                var f = (Obj.Func) s.obj();
                var recvType = t(s.recv());
                if (isIface(recvType)) {
                    return "function(x, ...) return x.d.m." + f.name + "(x.v, ...) end";
                }
                var base = recvType instanceof Type.Pointer p ? p.elem : recvType;
                var target = methodTarget(f, base);
                if (recvType instanceof Type.Pointer && !Gen.isAggregate(base) && !Predicates.ptrRecv(f)) {
                    return "function(p, ...) return " + target + "(p[1], ...) end";
                }
                return target;
            }
            default -> {
                return "nil";
            }
        }
    }

    private record MethodCall(String fn, String recv, boolean iface, @Nullable Type copyRecv) {
        MethodCall(String fn, String recv, boolean iface) {
            this(fn, recv, iface, null);
        }
    }

    private MethodCall method(Ast.SelectorExpr sel, Info.Selection s) {
        var f = (Obj.Func) s.obj();
        var path = s.index();
        var x = expr(sel.x);
        var cur = typeOf(sel.x);
        var addrBase = sel.x;
        for (var i = 0; i < path.length - 1; i++) {
            var st = derefStruct(cur);
            if (st == null) break;
            x = x + "[" + (path[i] + 1) + "]";
            cur = st.fields.get(path[i]).type();
        }
        var recvT = t(cur);
        var isPtr = recvT.under() instanceof Type.Pointer && !(recvT instanceof Named nn && nn.under() instanceof Type.Pointer);
        var base = recvT instanceof Type.Pointer p ? p.elem : recvT;
        if (isIface(base) || f.interfaceMethod) {
            if (isIface(recvT)) {
                var r = hoist(x);
                return new MethodCall(r + ".d.m." + f.name, r + ".v", true);
            }
            var concrete = Predicates.lookup(recvT, null, f.name, false);
            if (concrete.obj instanceof Obj.Func cf) {
                var cbase = recvT instanceof Type.Pointer p2 ? p2.elem : recvT;
                var target = methodTarget(cf, cbase);
                var recv = x;
                if (Predicates.ptrRecv(cf) && !isPtr) {
                    recv = Gen.isAggregate(cbase) ? x : addressOf(sel.x);
                } else if (!Predicates.ptrRecv(cf) && isPtr && !Gen.isAggregate(cbase)) {
                    recv = x + "[1]";
                }
                return new MethodCall(target, recv, false);
            }
            var r = hoist(x);
            return new MethodCall(r + ".d.m." + f.name, r + ".v", true);
        }
        var target = methodTarget(f, base);
        var wantPtr = Predicates.ptrRecv(f);
        String recv;
        if (wantPtr && !isPtr) {
            if (Gen.isAggregate(base)) {
                recv = x;
            } else if (path.length > 1) {
                recv = gen.rt("fieldref") + "(" + expr(sel.x) + ", " + pathList(path) + ")";
            } else {
                recv = addressOf(addrBase);
            }
        } else if (!wantPtr && isPtr && !Gen.isAggregate(base)) {
            recv = x + "[1]";
        } else {
            recv = x;
        }
        return new MethodCall(target, recv, false, !wantPtr && Gen.isAggregate(t(base)) ? t(base) : null);
    }

    private static String pathList(int[] path) {
        var sb = new StringBuilder("{");
        for (var i = 0; i < path.length - 1; i++) {
            if (i > 0) sb.append(", ");
            sb.append(path[i] + 1);
        }
        return sb.append('}').toString();
    }

    private String methodTarget(Obj.Func f, Type recvBase) {
        var r = t(recvBase);
        if (r instanceof Named n && !n.typeArgs.isEmpty()) return gen.instance(f.orig(), n.typeArgs);
        return gen.ref(f.orig());
    }

    private String addressOf(Ast.Expr e) {
        e = unparen(e);
        var type = typeOf(e);
        if (e instanceof Ast.CompositeLit lit) {
            var v = compositeLit(lit, type);
            return Gen.isAggregate(type) ? v : "{" + v + "}";
        }
        if (Gen.isAggregate(type)) {
            return expr(e);
        }
        if (e instanceof Ast.Name n && info.objOf(n) instanceof Obj.Var v) {
            if (v.packageLevel) return gen.ref(v);
            if (celled.contains(v)) return varName(v);
            return "{" + varRef(v) + "}";
        }
        if (e instanceof Ast.SelectorExpr sel) {
            var s = info.selections.get(sel);
            if (s != null && s.kind() == Info.SelKind.FIELD) {
                var base = hoist(fieldBase(sel, s));
                return gen.rt("ref") + "(" + base + ", " + (s.index()[s.index().length - 1] + 1) + ")";
            }
            var obj = info.objOf(sel.sel);
            if (obj instanceof Obj.Var v) return gen.ref(v);
        }
        if (e instanceof Ast.IndexExpr ix) {
            var core = Predicates.coreType(typeOf(ix.x));
            if (core instanceof Type.Pointer p && p.elem.under() instanceof Type.Array) core = p.elem.under();
            if (core instanceof Type.Slice) {
                var sv = hoist(expr(ix.x));
                var i = hoist(intIndex(ix.index.get(0)));
                pre.append("if ").append(i).append(" < 0 or ").append(i).append(" >= ").append(sv).append("[3] then ").append(gen.rt("pidx")).append("(")
                    .append(i).append(", ").append(sv).append("[3]) end; ");
                return gen.rt("ref") + "(" + sv + "[1], " + sv + "[2] + " + i + ")";
            }
            if (core instanceof Type.Array at) {
                var av = hoist(expr(ix.x));
                var i = hoist(intIndex(ix.index.get(0)));
                pre.append("if ").append(i).append(" < 0 or ").append(i).append(" >= ").append(at.len).append(" then ").append(gen.rt("pidx")).append("(")
                    .append(i).append(", ").append(at.len).append(") end; ");
                return gen.rt("ref") + "(" + av + ", " + i + " + 1)";
            }
        }
        if (e instanceof Ast.Operation op && op.op == Op.MUL && op.y == null) {
            return expr(op.x);
        }
        return "{" + expr(e) + "}";
    }

    private String intIndex(Ast.Expr e) {
        var code = expr(e);
        var k = nk(typeOf(e));
        if (k == NK.I64 || k == NK.U64) {
            var tv = info.types.get(unparen(e));
            if (tv != null && tv.value() != null) return code;
            return code;
        }
        return code;
    }

    private String index(Ast.IndexExpr ix) {
        var xt = typeOf(ix.x);
        var funTv = info.types.get(ix.x);
        if (funTv != null && Predicates.coreType(t(funTv.type())) instanceof Type.Signature) {
            var inst = info.instances.get(ix.x);
            var obj = ix.x instanceof Ast.Name n ? info.objOf(n) : ix.x instanceof Ast.SelectorExpr sel ? info.objOf(sel.sel) : null;
            if (inst != null && obj instanceof Obj.Func f) return gen.instance(f, substAll(inst.typeArgs()));
            return expr(ix.x);
        }
        var core = Predicates.coreType(xt);
        if (core instanceof Type.MapT mt) {
            var m = hoist(expr(ix.x));
            var k = mapKey(ix.index.get(0), mt.key);
            var raw = m + "[1][" + k + "]";
            var zero = zeroValue(gen, t(mt.elem), this);
            if (nilable(mt.elem)) return gen.rt("unnil") + "(" + raw + ")";
            if (zero.equals("false")) return "(" + raw + " == true)";
            if (Gen.isAggregate(t(mt.elem))) {
                var v = hoist(raw);
                return "(" + v + " or " + zero + ")";
            }
            return "(" + raw + " or " + zero + ")";
        }
        if (core instanceof Basic b && b.is(Type.IS_STRING)) {
            var s = hoist(expr(ix.x));
            var i = hoist(intIndex(ix.index.get(0)));
            pre.append("if ").append(i).append(" < 0 or ").append(i).append(" >= #").append(s).append(" then ").append(gen.rt("pidx")).append("(")
                .append(i).append(", #").append(s).append(") end; ");
            return gen.rt("byte") + "(" + s + ", " + i + " + 1)";
        }
        return indexRef(ix);
    }

    private String indexRef(Ast.IndexExpr ix) {
        var core = Predicates.coreType(typeOf(ix.x));
        if (core instanceof Type.Pointer p && p.elem.under() instanceof Type.Array) core = p.elem.under();
        var idxTv = info.types.get(unparen(ix.index.get(0)));
        if (core instanceof Type.Array at) {
            var a = typeOf(ix.x).under() instanceof Type.Pointer ? hoistOperand(expr(ix.x)) : hoist(expr(ix.x));
            if (typeOf(ix.x).under() instanceof Type.Pointer) {
                pre.append("if ").append(a).append(" == nil then ").append(gen.rt("pnil")).append("() end; ");
            }
            if (idxTv != null && idxTv.value() != null) {
                var c = idxTv.value().toInt().num.longValue();
                return a + "[" + (c + 1) + "]";
            }
            var i = hoistOperand(intIndex(ix.index.get(0)));
            pre.append("if ").append(i).append(" < 0 or ").append(i).append(" >= ").append(at.len).append(" then ").append(gen.rt("pidx")).append("(")
                .append(i).append(", ").append(at.len).append(") end; ");
            return a + "[" + i + " + 1]";
        }
        var s = hoistOperand(expr(ix.x));
        String i;
        if (idxTv != null && idxTv.value() != null) {
            i = Long.toString(idxTv.value().toInt().num.longValue());
            pre.append("if ").append(i).append(" >= ").append(s).append("[3] then ").append(gen.rt("pidx")).append("(").append(i).append(", ")
                .append(s).append("[3]) end; ");
        } else {
            i = hoistOperand(intIndex(ix.index.get(0)));
            pre.append("if ").append(i).append(" < 0 or ").append(i).append(" >= ").append(s).append("[3] then ").append(gen.rt("pidx")).append("(")
                .append(i).append(", ").append(s).append("[3]) end; ");
        }
        return s + "[1][" + s + "[2] + " + i + "]";
    }

    private String mapKey(Ast.Expr k, Type keyType) {
        var kt = t(keyType);
        var code = exprTo(k, kt);
        return keyCode(code, kt);
    }

    private String keyCode(String code, Type kt) {
        return switch (keyKind(kt)) {
            case "plain" -> code;
            case "float" -> gen.rt("fkey") + "(" + code + ")";
            case "iface" -> gen.rt("ikey") + "(" + code + ")";
            default -> gen.rt("skey") + "(" + code + ", " + gen.descs.ref(kt) + ")";
        };
    }

    private String sliceExpr(Ast.SliceExpr s) {
        var xt = typeOf(s.x);
        var core = Predicates.coreString(xt);
        var lo = s.lo == null ? "nil" : expr(s.lo);
        var hi = s.hi == null ? "nil" : expr(s.hi);
        var max = s.max == null ? "nil" : expr(s.max);
        if (core instanceof Basic b && b.is(Type.IS_STRING)) {
            return gen.rt("substr") + "(" + expr(s.x) + ", " + lo + ", " + hi + ")";
        }
        if (core instanceof Type.Pointer p && p.elem.under() instanceof Type.Array at) {
            return gen.rt("slicea") + "(" + expr(s.x) + ", " + at.len + ", " + lo + ", " + hi + ", " + max + ")";
        }
        if (core instanceof Type.Array at) {
            return gen.rt("slicea") + "(" + addressOf(s.x) + ", " + at.len + ", " + lo + ", " + hi + ", " + max + ")";
        }
        return gen.rt("slice") + "(" + expr(s.x) + ", " + lo + ", " + hi + ", " + max + ")";
    }

    private String assert1(String x, Type target, Type from) {
        if (isIface(target)) return gen.rt("asserti") + "(" + x + ", " + gen.descs.ref(target) + ", " + gen.descs.ref(from) + ")";
        var r = gen.rt("assert") + "(" + x + ", " + gen.descs.ref(target) + ", " + gen.descs.ref(from) + ")";
        if (Gen.isAggregate(target)) return copyExpr(gen, target, hoist(r));
        return r;
    }

    private String assert2(String x, Type target) {
        if (isIface(target)) return gen.rt("asserti2") + "(" + x + ", " + gen.descs.ref(target) + ")";
        var zero = zeroValue(gen, target, this);
        if (Gen.isAggregate(target)) {
            var v = newTmp();
            var ok = newTmp();
            pre.append("local ").append(v).append(", ").append(ok).append(" = ").append(gen.rt("assert2")).append("(").append(x).append(", ")
                .append(gen.descs.ref(target)).append(", nil); ");
            return "(" + ok + " and " + copyExpr(gen, target, v) + " or " + zero + "), " + ok;
        }
        return gen.rt("assert2") + "(" + x + ", " + gen.descs.ref(target) + ", " + zero + ")";
    }

    private String call(Ast.CallExpr c) {
        var code = callCode(c);
        var rt = typeOf(c);
        if (rt instanceof Type.Tuple) {
            return "(" + code + ")";
        }
        return code;
    }

    private String callCode(Ast.Expr e) {
        if (!(e instanceof Ast.CallExpr c)) return expr(e);
        var fun = unparen(c.fun);
        var funTv = info.types.get(c.fun);
        if (funTv != null && funTv.mode() == Mode.TYPEXPR) {
            return conversion(c.args.get(0), typeOf(c.fun));
        }
        if (fun instanceof Ast.Name n && info.objOf(n) instanceof Obj.Builtin b) {
            return builtin(c, b.which);
        }
        var sigType = Predicates.coreType(typeOf(c.fun));
        if (!(sigType instanceof Type.Signature fs)) return "nil";
        if (fun instanceof Ast.SelectorExpr sel) {
            var s = info.selections.get(sel);
            if (s != null && s.kind() == Info.SelKind.METHOD_VAL) {
                var m = method(sel, s);
                var args = args(c, fs);
                var fn = m.fn;
                var recv = m.recv;
                if (!args.isEmpty()) {
                    if (!isSimple(recv) && anyNonSimple(args)) recv = hoist(recv);
                }
                var all = new ArrayList<String>();
                all.add(recv);
                all.addAll(args);
                return fn + "(" + String.join(", ", all) + ")";
            }
        }
        var f = expr(c.fun);
        var args = args(c, fs);
        if (f.startsWith(Gen.LINE + "") || f.startsWith("function") || (!isSimple(f) && !f.endsWith("]") && !f.endsWith(")"))) {
            f = "(" + f + ")";
        }
        return f + "(" + String.join(", ", args) + ")";
    }

    private static boolean anyNonSimple(List<String> codes) {
        for (var c : codes) {
            if (!isSimple(c)) return true;
        }
        return false;
    }

    private boolean hasCall(Ast.@Nullable Expr e) {
        return hasCall(e, 0);
    }

    private boolean hasCall(Ast.@Nullable Expr e, int depth) {
        if (e == null || depth > 100) return false;
        if (e instanceof Ast.CallExpr c) {
            var ftv = info.types.get(unparen(c.fun));
            var conversion = ftv != null && ftv.mode() == Mode.TYPEXPR;
            var pureBuiltin = unparen(c.fun) instanceof Ast.Name n && info.objOf(n) instanceof Obj.Builtin b
                && (b.which == Obj.BuiltinId.LEN || b.which == Obj.BuiltinId.CAP || b.which == Obj.BuiltinId.MIN || b.which == Obj.BuiltinId.MAX);
            if (!conversion && !pureBuiltin) return true;
            for (var a : c.args) {
                if (hasCall(a, depth + 1)) return true;
            }
            return false;
        }
        if (e instanceof Ast.Operation op) return op.op == Op.RECV || hasCall(op.x, depth + 1) || hasCall(op.y, depth + 1);
        if (e instanceof Ast.ParenExpr p) return hasCall(p.x, depth + 1);
        if (e instanceof Ast.SelectorExpr sel) return hasCall(sel.x, depth + 1);
        if (e instanceof Ast.IndexExpr ix) {
            if (hasCall(ix.x, depth + 1)) return true;
            for (var i : ix.index) {
                if (hasCall(i, depth + 1)) return true;
            }
            return false;
        }
        if (e instanceof Ast.SliceExpr sl) {
            return hasCall(sl.x, depth + 1) || hasCall(sl.lo, depth + 1) || hasCall(sl.hi, depth + 1) || hasCall(sl.max, depth + 1);
        }
        if (e instanceof Ast.AssertExpr a) return hasCall(a.x, depth + 1);
        if (e instanceof Ast.KeyValueExpr kv) return hasCall(kv.key, depth + 1) || hasCall(kv.value, depth + 1);
        if (e instanceof Ast.CompositeLit lit) {
            for (var x : lit.elems) {
                if (hasCall(x, depth + 1)) return true;
            }
        }
        return false;
    }

    private List<String> ordered(List<Ast.Expr> exprs, java.util.function.IntFunction<String> generate) {
        var n = exprs.size();
        var codes = new ArrayList<String>(n);
        var pres = new ArrayList<String>(n);
        var savedPre = pre;
        try {
            for (var i = 0; i < n; i++) {
                pre = new StringBuilder();
                codes.add(generate.apply(i));
                pres.add(pre.toString());
            }
        } finally {
            pre = savedPre;
        }
        var last = -1;
        var plainBefore = false;
        var callBeforePre = false;
        var sawCall = false;
        for (var i = 0; i < n; i++) {
            var call = hasCall(exprs.get(i));
            if (!pres.get(i).isEmpty() && sawCall) callBeforePre = true;
            if (call || !pres.get(i).isEmpty()) last = i;
            if (call) sawCall = true;
        }
        for (var i = 0; i < last; i++) {
            var tv = info.types.get(unparen(exprs.get(i)));
            if (!hasCall(exprs.get(i)) && pres.get(i).isEmpty() && (tv == null || tv.value() == null)) plainBefore = true;
        }
        if (!plainBefore && !callBeforePre) {
            for (var p : pres) pre.append(p);
            return codes;
        }
        for (var i = 0; i < n; i++) {
            pre.append(pres.get(i));
            if (i <= last && hasCall(exprs.get(i))) codes.set(i, hoist(codes.get(i)));
        }
        return codes;
    }

    private List<String> args(Ast.CallExpr c, Type.Signature fs) {
        var out = new ArrayList<String>();
        var params = fs.params;
        var n = params.size();
        if (c.args.size() == 1 && n > 1 && typeOf(c.args.get(0)) instanceof Type.Tuple tuple) {
            var types = new ArrayList<Type>();
            for (var i = 0; i < tuple.size(); i++) {
                Type pt;
                if (fs.variadic && i >= n - 1) {
                    var last = t(params.at(n - 1));
                    pt = last instanceof Type.Slice sl ? sl.elem : last;
                } else {
                    pt = t(params.at(Math.min(i, n - 1)));
                }
                types.add(pt);
            }
            var values = multiValues(c.args.get(0), tuple.size(), types);
            if (!fs.variadic) {
                out.add(values);
                return out;
            }
            var temps = new ArrayList<String>();
            for (var i = 0; i < tuple.size(); i++) temps.add(newTmp());
            pre.append("local ").append(String.join(", ", temps)).append(" = ").append(values).append("; ");
            for (var i = 0; i < n - 1; i++) out.add(temps.get(i));
            out.add(sliceOf(temps.subList(n - 1, temps.size())));
            return out;
        }
        if (c.args.size() == 1 && n == 1 && typeOf(c.args.get(0)) instanceof Type.Tuple && fs.variadic) {
            var tuple = (Type.Tuple) typeOf(c.args.get(0));
            var last = t(params.at(0));
            var et = last instanceof Type.Slice sl ? sl.elem : last;
            var types = new ArrayList<Type>();
            for (var i = 0; i < tuple.size(); i++) types.add(et);
            var values = multiValues(c.args.get(0), tuple.size(), types);
            out.add(gen.rt("slicev") + "(" + values + ")");
            return out;
        }
        var lastParam = n > 0 ? t(params.at(n - 1)) : null;
        var elemType = lastParam instanceof Type.Slice sl ? sl.elem : lastParam;
        var codes = ordered(c.args, i -> {
            var a = c.args.get(i);
            if (fs.variadic && i >= n - 1) {
                if (c.hasDots) return exprTo(a, t(params.at(n - 1)));
                return exprTo(a, java.util.Objects.requireNonNull(elemType));
            }
            return exprTo(a, t(params.at(i)));
        });
        for (var i = 0; i < codes.size(); i++) {
            if (fs.variadic && i >= n - 1 && !c.hasDots) {
                out.add(sliceOf(codes.subList(i, codes.size())));
                break;
            }
            out.add(codes.get(i));
        }
        if (fs.variadic && c.args.size() < n && !c.hasDots) out.add(gen.rt("NILS"));
        return out;
    }

    private String sliceOf(List<String> elems) {
        if (elems.isEmpty()) return gen.rt("NILS");
        return gen.rt("mkslice") + "({" + String.join(", ", elems) + "}, " + elems.size() + ")";
    }

    private String conversion(Ast.Expr arg, Type to) {
        to = t(to);
        var from = typeOf(arg);
        var tv = info.types.get(unparen(arg));
        if (isNilLit(arg)) return zeroValue(gen, to, this);
        if (tv != null && tv.mode() == Mode.CONSTANT && tv.value() != null && Predicates.isConstType(to)) {
            return constant(tv.value(), to);
        }
        var code = expr(arg);
        return convertValue(code, from, to, isFresh(arg));
    }

    String convertValue(String code, Type from, Type to, boolean fresh) {
        if (isIface(to)) return box(code, from, fresh);
        var fu = from.under();
        var tu = to.under();
        if (fu instanceof Basic fb && tu instanceof Basic tb) {
            var fk = nk(from);
            var tk = nk(to);
            if (tb.is(Type.IS_STRING)) {
                if (fb.is(Type.IS_STRING)) return code;
                if (fb.is(Type.IS_INTEGER)) return gen.rt("runestr") + "(" + code + ")";
                return code;
            }
            if (fb.is(Type.IS_COMPLEX) || tb.is(Type.IS_COMPLEX)) {
                if (tk == NK.C64) return gen.rt("c64") + "(" + code + ")";
                return code;
            }
            return numConvert(code, fk, tk);
        }
        if (tu instanceof Basic tb && tb.is(Type.IS_STRING)) {
            if (Predicates.isByteSlice(fu)) return gen.rt("bytesstr") + "(" + code + ")";
            if (Predicates.isRuneSlice(fu)) return gen.rt("runesstr") + "(" + code + ")";
        }
        if (fu instanceof Basic fb2 && fb2.is(Type.IS_STRING)) {
            if (Predicates.isByteSlice(tu)) return gen.rt("strbytes") + "(" + code + ")";
            if (Predicates.isRuneSlice(tu)) return gen.rt("strrunes") + "(" + code + ")";
        }
        if (fu instanceof Type.Slice && tu instanceof Type.Array at) {
            return gen.rt("slicearr") + "(" + code + ", " + at.len + ")";
        }
        if (fu instanceof Type.Slice && tu instanceof Type.Pointer p && p.elem.under() instanceof Type.Array at) {
            return gen.rt("slicearrp") + "(" + code + ", " + at.len + ")";
        }
        if (Gen.isAggregate(to) && !fresh) return copyExpr(gen, to, code);
        return code;
    }

    String numConvert(String code, NK from, NK to) {
        if (from == to) return code;
        var fromFloat = from == NK.F64 || from == NK.F32;
        var toFloat = to == NK.F64 || to == NK.F32;
        if (toFloat) {
            String f = code;
            if (from == NK.I64 || from == NK.U64) f = gen.rt("tofloat") + "(" + code + ")";
            if (to == NK.F32) return gen.rt("f32") + "(" + f + ")";
            return f;
        }
        if (fromFloat) {
            return switch (to) {
                case I64 -> gen.rt("ftoi") + "(" + code + ")";
                case U64 -> gen.rt("ftou") + "(" + code + ")";
                default -> gen.rt("ftosmall") + "(" + code + ", " + bits(to) + ", " + signed(to) + ")";
            };
        }
        if (to == NK.I64) {
            if (from == NK.U64) return gen.rt("u2i") + "(" + code + ")";
            return code;
        }
        if (to == NK.U64) {
            if (from == NK.I64 || signed(from)) return gen.rt("i2u") + "(" + code + ")";
            return code;
        }
        var b = bits(to);
        var fromBig = from == NK.I64 || from == NK.U64;
        if (!fromBig && bits(from) < b && (signed(from) == signed(to) || (!signed(from) && signed(to)))) return code;
        if (fromBig) return gen.rt("wrap") + "(" + code + ", " + b + ", " + signed(to) + ")";
        return wrapSmall(code, to);
    }

    private static String wrapSmall(String code, NK k) {
        var b = bits(k);
        var mod = Long.toString(1L << b);
        if (signed(k)) {
            var half = Long.toString(1L << (b - 1));
            return "((" + code + " + " + half + ") % " + mod + " - " + half + ")";
        }
        return "((" + code + ") % " + mod + ")";
    }

    private String builtin(Ast.CallExpr c, Obj.BuiltinId id) {
        var args = c.args;
        switch (id) {
            case LEN -> {
                var a = args.get(0);
                var at = typeOf(a);
                var core = Predicates.coreType(at);
                if (core instanceof Type.Pointer p && p.elem.under() instanceof Type.Array arr) {
                    var x = expr(a);
                    return "(" + x + " and " + arr.len + ")";
                }
                if (core instanceof Basic b && b.is(Type.IS_STRING)) return "#" + paren(expr(a));
                if (core instanceof Type.Slice) return paren(expr(a)) + "[3]";
                if (core instanceof Type.MapT) return paren(expr(a)) + "[2]";
                if (core instanceof Type.Chan) return gen.rt("chlen") + "(" + expr(a) + ")";
                if (core instanceof Type.Array arr) return Long.toString(arr.len);
                return "0";
            }
            case CAP -> {
                var a = args.get(0);
                var core = Predicates.coreType(typeOf(a));
                if (core instanceof Type.Slice) return paren(expr(a)) + "[4]";
                if (core instanceof Type.Chan) return gen.rt("chcap") + "(" + expr(a) + ")";
                if (core instanceof Type.Array arr) return Long.toString(arr.len);
                if (core instanceof Type.Pointer p && p.elem.under() instanceof Type.Array arr) return Long.toString(arr.len);
                return "0";
            }
            case APPEND -> {
                var st = typeOf(c);
                var core = Predicates.coreType(st);
                var elem = core instanceof Type.Slice sl ? t(sl.elem) : Universe.INVALID;
                var s = isNilLit(args.get(0)) ? gen.rt("NILS") : expr(args.get(0));
                var esz = Descs.size(elem);
                if (args.size() == 1) return s;
                if (c.hasDots) {
                    var src = args.get(1);
                    var srcType = typeOf(src);
                    if (Predicates.coreString(srcType) instanceof Basic b && b.is(Type.IS_STRING)) {
                        return gen.rt("appendstr") + "(" + s + ", " + expr(src) + ")";
                    }
                    var sc = isNilLit(src) ? gen.rt("NILS") : expr(src);
                    if (Gen.isAggregate(elem)) return gen.rt("appendsc") + "(" + s + ", " + sc + ", " + esz + ", " + gen.descs.ref(elem) + ".cp)";
                    return gen.rt("appends") + "(" + s + ", " + sc + ", " + esz + ")";
                }
                if (args.size() == 2) {
                    var v = exprTo(args.get(1), elem);
                    return gen.rt("append1") + "(" + s + ", " + v + ", " + esz + ")";
                }
                var vals = new ArrayList<String>();
                for (var i = 1; i < args.size(); i++) vals.add(exprTo(args.get(i), elem));
                return gen.rt("appendn") + "(" + s + ", " + esz + ", {" + String.join(", ", vals) + "}, " + vals.size() + ")";
            }
            case COPY -> {
                var dst = expr(args.get(0));
                var src = args.get(1);
                if (Predicates.coreString(typeOf(src)) instanceof Basic b && b.is(Type.IS_STRING)) {
                    return gen.rt("copystr") + "(" + dst + ", " + expr(src) + ")";
                }
                var core = Predicates.coreType(typeOf(args.get(0)));
                var elem = core instanceof Type.Slice sl ? t(sl.elem) : Universe.INVALID;
                if (Gen.isAggregate(elem)) return gen.rt("copyc") + "(" + dst + ", " + expr(src) + ", " + gen.descs.ref(elem) + ".cp)";
                return gen.rt("copy") + "(" + dst + ", " + expr(src) + ")";
            }
            case DELETE -> {
                var core = Predicates.coreType(typeOf(args.get(0)));
                var kt = core instanceof Type.MapT mt ? mt.key : Universe.INVALID;
                return gen.rt("mdel") + "(" + expr(args.get(0)) + ", " + mapKey(args.get(1), kt) + ")";
            }
            case CLEAR -> {
                var core = Predicates.coreType(typeOf(args.get(0)));
                if (core instanceof Type.MapT) return gen.rt("mclear") + "(" + expr(args.get(0)) + ")";
                var elem = core instanceof Type.Slice sl ? t(sl.elem) : Universe.INVALID;
                if (Gen.isAggregate(elem)) {
                    return gen.rt("sclearf") + "(" + expr(args.get(0)) + ", " + gen.descs.ref(elem) + ".zero)";
                }
                return gen.rt("sclear") + "(" + expr(args.get(0)) + ", " + zeroValue(gen, elem, this) + ")";
            }
            case CLOSE -> {
                return gen.rt("close") + "(" + expr(args.get(0)) + ")";
            }
            case MAKE -> {
                var mt = typeOf(args.get(0));
                var core = Predicates.coreType(mt);
                if (core instanceof Type.Slice sl) {
                    var elem = t(sl.elem);
                    var n = expr(args.get(1));
                    var cap = args.size() > 2 ? expr(args.get(2)) : "nil";
                    if (Gen.isAggregate(elem)) {
                        return gen.rt("makesf") + "(" + n + ", " + cap + ", " + gen.descs.ref(elem) + ".zero)";
                    }
                    return gen.rt("makes") + "(" + n + ", " + cap + ", " + zeroValue(gen, elem, this) + ")";
                }
                if (core instanceof Type.MapT) return gen.rt("makem") + "()";
                if (core instanceof Type.Chan) {
                    var cap = args.size() > 1 ? expr(args.get(1)) : "0";
                    return gen.rt("makech") + "(" + cap + ")";
                }
                return "nil";
            }
            case NEW -> {
                var type = typeOf(args.get(0));
                var z = zeroValue(gen, type, this);
                return Gen.isAggregate(type) ? z : "{" + z + "}";
            }
            case PANIC -> {
                return gen.rt("panic") + "(" + exprTo(args.get(0), Universe.EMPTY_INTERFACE) + ")";
            }
            case RECOVER -> {
                return gen.rt("recover") + "()";
            }
            case PRINT, PRINTLN -> {
                var vals = new ArrayList<String>();
                for (var a : args) vals.add(exprTo(a, Universe.EMPTY_INTERFACE));
                return gen.rt(id == Obj.BuiltinId.PRINT ? "print" : "println") + "(" + String.join(", ", vals) + ")";
            }
            case MIN, MAX -> {
                var type = typeOf(c);
                var vals = new ArrayList<String>();
                for (var a : args) vals.add(exprTo(a, type));
                if (vals.size() == 1) return vals.get(0);
                var k = nk(type);
                var fn = id == Obj.BuiltinId.MIN ? "min" : "max";
                if (k == NK.F64 || k == NK.F32) fn = "f" + fn;
                return gen.rt(fn) + "(" + String.join(", ", vals) + ")";
            }
            case COMPLEX -> {
                return gen.rt("complex") + "(" + expr(args.get(0)) + ", " + expr(args.get(1)) + ")";
            }
            case REAL -> {
                return paren(expr(args.get(0))) + "[1]";
            }
            case IMAG -> {
                return paren(expr(args.get(0))) + "[2]";
            }
            default -> {
                return "nil";
            }
        }
    }

    private String unary(Ast.Operation op) {
        var type = typeOf(op);
        switch (op.op) {
            case AND -> {
                return addressOf(op.x);
            }
            case MUL -> {
                var p = expr(op.x);
                var et = typeOf(op);
                if (Gen.isAggregate(et)) {
                    var pv = hoist(p);
                    pre.append("if ").append(pv).append(" == nil then ").append(gen.rt("pnil")).append("() end; ");
                    return pv;
                }
                return paren(p) + "[1]";
            }
            case RECV -> {
                var ct = Predicates.coreType(typeOf(op.x));
                var elem = ct instanceof Type.Chan c ? t(c.elem) : Universe.INVALID;
                return gen.rt("recv") + "(" + expr(op.x) + ", " + zeroValue(gen, elem, this) + ")";
            }
            case NOT -> {
                return "not " + paren(expr(op.x));
            }
            case ADD -> {
                return expr(op.x);
            }
            case SUB -> {
                var x = expr(op.x);
                var k = nk(type);
                return switch (k) {
                    case U64 -> gen.rt("uneg") + "(" + x + ")";
                    case S8, S16, S32, U8, U16, U32 -> wrapSmall("-" + paren(x), k);
                    case C128, C64 -> gen.rt("cneg") + "(" + x + ")";
                    default -> "(-" + paren(x) + ")";
                };
            }
            case XOR -> {
                var x = expr(op.x);
                var k = nk(type);
                return switch (k) {
                    case U64 -> gen.rt("ubnot") + "(" + x + ")";
                    case U8, U16, U32 -> "(" + ((1L << bits(k)) - 1) + " - " + paren(x) + ")";
                    default -> "(-" + paren(x) + " - 1)";
                };
            }
            default -> {
                return "nil";
            }
        }
    }

    private String binary(Ast.Operation op) {
        var o = op.op;
        var y = op.y;
        if (y == null) return "nil";
        if (o == Op.ANDAND || o == Op.OROR) {
            var l = expr(op.x);
            var savedPre = pre;
            pre = new StringBuilder();
            var r = expr(y);
            var rp = pre.toString();
            pre = savedPre;
            if (rp.isEmpty()) return paren(l) + (o == Op.ANDAND ? " and " : " or ") + paren(r);
            var t = newTmp();
            pre.append("local ").append(t).append(" = ").append(l).append("; if ").append(o == Op.ANDAND ? t : "not " + t).append(" then ")
                .append(rp).append(t).append(" = ").append(r).append(" end; ");
            return t;
        }
        var xt = typeOf(op.x);
        var yt = typeOf(y);
        if (o.isComparison()) return comparison(o, op.x, y, xt, yt);
        var type = typeOf(op);
        if (o == Op.SHL || o == Op.SHR) {
            return shift(o, type, yt, expr(op.x), expr(y));
        }
        var l = exprTo(op.x, type);
        var r = exprTo(y, type);
        return binaryArith(o, type, l, r);
    }

    private String binaryArith(Op o, Type type, String l, String r) {
        var k = nk(type);
        switch (o) {
            case ADD -> {
                if (k == NK.STR) return paren(l) + " .. " + paren(r);
                return arith(Op.ADD, type, l, r, true);
            }
            case SUB, MUL -> {
                return arith(o, type, l, r, true);
            }
            case DIV -> {
                return div(type, l, r);
            }
            case REM -> {
                return rem(type, l, r);
            }
            case AND, OR, XOR, ANDNOT -> {
                return bitwise(o, type, l, r);
            }
            default -> {
                return "nil";
            }
        }
    }

    String arith(Op o, Type type, String l, String r, boolean allowInline) {
        var k = nk(type);
        var sym = switch (o) {
            case ADD -> " + ";
            case SUB -> " - ";
            default -> " * ";
        };
        switch (k) {
            case F64 -> {
                return "(" + paren(l) + sym + paren(r) + ")";
            }
            case F32 -> {
                return gen.rt("f32") + "(" + paren(l) + sym + paren(r) + ")";
            }
            case C128, C64 -> {
                var fn = switch (o) {
                    case ADD -> "cadd";
                    case SUB -> "csub";
                    default -> "cmul";
                };
                var res = gen.rt(fn) + "(" + l + ", " + r + ")";
                return k == NK.C64 ? gen.rt("c64") + "(" + res + ")" : res;
            }
            case S8, S16, U8, U16 -> {
                return wrapSmall(paren(l) + sym + paren(r), k);
            }
            case S32, U32 -> {
                if (o == Op.MUL) return gen.rt("mul32") + "(" + l + ", " + r + ", " + signed(k) + ")";
                return wrapSmall(paren(l) + sym + paren(r), k);
            }
            case I64, U64 -> {
                var fn = (k == NK.U64 ? "u" : "") + switch (o) {
                    case ADD -> "add";
                    case SUB -> "sub";
                    default -> "mul";
                };
                var a = hoist(l);
                var b = hoist(r);
                var res = newTmp();
                pre.append("local ").append(res).append(" = ").append(paren(a)).append(sym).append(paren(b)).append("; ");
                if (k == NK.U64) {
                    pre.append("if ").append(res).append(" >= ").append(MAXI).append(o == Op.SUB ? " or " + res + " < 0" : "").append(" then ")
                        .append(res).append(" = ").append(gen.rt(fn)).append("(").append(a).append(", ").append(b).append(") end; ");
                } else {
                    pre.append("if ").append(res).append(" >= ").append(MAXI).append(" or ").append(res).append(" <= -").append(MAXI).append(" then ")
                        .append(res).append(" = ").append(gen.rt(fn)).append("(").append(a).append(", ").append(b).append(") end; ");
                }
                return res;
            }
            default -> {
                return "(" + paren(l) + sym + paren(r) + ")";
            }
        }
    }

    private String div(Type type, String l, String r) {
        var k = nk(type);
        switch (k) {
            case F64 -> {
                return "(" + paren(l) + " / " + paren(r) + ")";
            }
            case F32 -> {
                return gen.rt("f32") + "(" + paren(l) + " / " + paren(r) + ")";
            }
            case C128, C64 -> {
                return gen.rt("cdiv") + "(" + l + ", " + r + ")";
            }
            case I64 -> {
                return gen.rt("div") + "(" + l + ", " + r + ")";
            }
            case U64 -> {
                return gen.rt("udiv") + "(" + l + ", " + r + ")";
            }
            default -> {
                var q = gen.rt("idiv") + "(" + l + ", " + r + ")";
                return signed(k) ? wrapSmall(q, k) : q;
            }
        }
    }

    private String rem(Type type, String l, String r) {
        var k = nk(type);
        switch (k) {
            case I64 -> {
                if (isNumberLit(r) && !r.startsWith("-") && !r.equals("0") && isSimple(l)) {
                    return "((" + l + " >= 0 or " + l + " % " + r + " == 0) and " + l + " % " + r + " or " + l + " % " + r + " - " + r + ")";
                }
                return gen.rt("mod") + "(" + l + ", " + r + ")";
            }
            case U64 -> {
                return gen.rt("umod") + "(" + l + ", " + r + ")";
            }
            default -> {
                return gen.rt("imod") + "(" + l + ", " + r + ")";
            }
        }
    }

    private String bitwise(Op o, Type type, String l, String r) {
        var k = nk(type);
        var fn = switch (o) {
            case AND -> "band";
            case OR -> "bor";
            case XOR -> "bxor";
            default -> "bandnot";
        };
        if (k == NK.I64) return gen.rt(fn) + "(" + l + ", " + r + ")";
        if (k == NK.U64) return gen.rt("u" + fn) + "(" + l + ", " + r + ")";
        var res = gen.rt(fn + "32") + "(" + l + ", " + r + ")";
        if (signed(k)) return wrapSmall(res, k);
        if (bits(k) < 32) return res;
        return res;
    }

    private String shift(Op o, Type type, Type countType, String l, String r) {
        var k = nk(type);
        var cnt = r;
        if (nk(countType) == NK.U64 || nk(countType) == NK.I64) cnt = gen.rt("shcount") + "(" + r + ")";
        if (isNumberLit(r)) cnt = r;
        switch (k) {
            case I64 -> {
                return gen.rt(o == Op.SHL ? "shl" : "shr") + "(" + l + ", " + cnt + ")";
            }
            case U64 -> {
                return gen.rt(o == Op.SHL ? "ushl" : "ushr") + "(" + l + ", " + cnt + ")";
            }
            default -> {
                return gen.rt(o == Op.SHL ? "shl32" : "shr32") + "(" + l + ", " + cnt + ", " + bits(k) + ", " + signed(k) + ")";
            }
        }
    }

    private String comparison(Op o, Ast.Expr x, Ast.Expr y, Type xt, Type yt) {
        var xnil = isNilLit(x);
        var ynil = isNilLit(y);
        if (xnil || ynil) {
            var other = xnil ? y : x;
            var ot = xnil ? yt : xt;
            var code = expr(other);
            var u = ot.under();
            String nilv = "nil";
            if (u instanceof Type.Slice) nilv = gen.rt("NILS");
            if (u instanceof Type.MapT) nilv = gen.rt("NILM");
            return paren(code) + (o == Op.EQL ? " == " : " ~= ") + nilv;
        }
        if (isIface(xt) || isIface(yt)) {
            var a = isIface(xt) ? expr(x) : exprTo(x, Universe.EMPTY_INTERFACE);
            var b = isIface(yt) ? expr(y) : exprTo(y, Universe.EMPTY_INTERFACE);
            var eq = gen.rt("ieq") + "(" + a + ", " + b + ")";
            return o == Op.EQL ? eq : "not " + eq;
        }
        var type = Predicates.isUntyped(xt) ? (Predicates.isUntyped(yt) ? Universe.defaultType(xt) : yt) : xt;
        var a = exprTo(x, type);
        var b = exprTo(y, type);
        if (Gen.isAggregate(type)) {
            var eq = gen.descs.ref(type) + ".eq(" + a + ", " + b + ")";
            return o == Op.EQL ? eq : "not " + eq;
        }
        var k = nk(type);
        if (k == NK.C128 || k == NK.C64) {
            var eq = gen.rt("ceq") + "(" + a + ", " + b + ")";
            return o == Op.EQL ? eq : "not " + eq;
        }
        var sym = switch (o) {
            case EQL -> " == ";
            case NEQ -> " ~= ";
            case LSS -> " < ";
            case LEQ -> " <= ";
            case GTR -> " > ";
            default -> " >= ";
        };
        return paren(a) + sym + paren(b);
    }

    String compositeLit(Ast.CompositeLit lit, Type type) {
        type = t(type);
        var base = type;
        if (Predicates.coreType(base) instanceof Type.Pointer p) base = p.elem;
        var u = Predicates.coreType(base);
        if (u instanceof Type.Struct st) {
            var values = new String[st.fields.size()];
            if (!lit.elems.isEmpty() && lit.elems.get(0) instanceof Ast.KeyValueExpr) {
                for (var e : lit.elems) {
                    var kv = (Ast.KeyValueExpr) e;
                    var key = (Ast.Name) kv.key;
                    var idx = CheckExpr.fieldIndex(st.fields, key.value, false);
                    if (idx >= 0) values[idx] = elemValue(kv.value, st.fields.get(idx).type());
                }
            } else {
                for (var i = 0; i < lit.elems.size() && i < values.length; i++) values[i] = elemValue(lit.elems.get(i), st.fields.get(i).type());
            }
            var sb = new StringBuilder("{");
            for (var i = 0; i < values.length; i++) {
                if (i > 0) sb.append(", ");
                var v = values[i];
                sb.append(v != null ? v : zeroValue(gen, t(st.fields.get(i).type()), this));
            }
            return sb.append('}').toString();
        }
        if (u instanceof Type.Array at) {
            return arrayElems(lit, t(at.elem), at.len, false);
        }
        if (u instanceof Type.Slice sl) {
            if (lit.elems.isEmpty()) return gen.rt("mkslice") + "({}, 0)";
            var n = literalLength(lit);
            return gen.rt("mkslice") + "(" + arrayElems(lit, t(sl.elem), n, true) + ", " + n + ")";
        }
        if (u instanceof Type.MapT mt) {
            if (lit.elems.isEmpty()) return gen.rt("makem") + "()";
            var kk = keyKind(t(mt.key));
            var nil = nilable(mt.elem);
            var needsDesc = !kk.equals("plain") && !kk.equals("float") && !kk.equals("iface");
            var sb = new StringBuilder(gen.rt("maplit") + "(" + Gen.luaString(kk) + ", " + (needsDesc ? gen.descs.ref(t(mt.key)) : "nil") + ", {");
            var first = true;
            for (var e : lit.elems) {
                if (!(e instanceof Ast.KeyValueExpr kv)) continue;
                if (!first) sb.append(", ");
                first = false;
                var k = elemValue(kv.key, mt.key);
                var v = elemValue(kv.value, mt.elem);
                if (nil) v = gen.rt("tonilv") + "(" + v + ")";
                sb.append(k).append(", ").append(v);
            }
            return sb.append("})").toString();
        }
        return "nil";
    }

    private String elemValue(Ast.Expr e, Type type) {
        type = t(type);
        if (e instanceof Ast.CompositeLit inner && inner.type == null) {
            var v = compositeLit(inner, type);
            if (Predicates.coreType(type) instanceof Type.Pointer p && !Gen.isAggregate(p.elem)) return "{" + v + "}";
            return v;
        }
        return exprTo(e, type);
    }

    private long literalLength(Ast.CompositeLit lit) {
        long index = 0;
        long max = 0;
        for (var e : lit.elems) {
            if (e instanceof Ast.KeyValueExpr kv) {
                var tv = info.types.get(unparen(kv.key));
                if (tv != null && tv.value() != null) index = tv.value().toInt().num.longValue();
            }
            index++;
            max = Math.max(max, index);
        }
        return max;
    }

    private String arrayElems(Ast.CompositeLit lit, Type elem, long len, boolean slice) {
        var keyed = false;
        for (var e : lit.elems) {
            if (e instanceof Ast.KeyValueExpr) keyed = true;
        }
        if (!keyed && (slice || lit.elems.size() == len)) {
            var sb = new StringBuilder("{");
            for (var i = 0; i < lit.elems.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(elemValue(lit.elems.get(i), elem));
            }
            return sb.append('}').toString();
        }
        var values = new HashMap<Long, String>();
        long index = 0;
        for (var e : lit.elems) {
            Ast.Expr value = e;
            if (e instanceof Ast.KeyValueExpr kv) {
                var tv = info.types.get(unparen(kv.key));
                if (tv != null && tv.value() != null) index = tv.value().toInt().num.longValue();
                value = kv.value;
            }
            values.put(index, elemValue(value, elem));
            index++;
        }
        var zero = zeroValue(gen, elem, this);
        if (len <= 64) {
            var sb = new StringBuilder("{");
            for (long i = 0; i < len; i++) {
                if (i > 0) sb.append(", ");
                var v = values.get(i);
                sb.append(v != null ? v : zero);
            }
            return sb.append('}').toString();
        }
        var t = newTmp();
        if (Gen.isAggregate(elem)) {
            pre.append("local ").append(t).append(" = ").append(gen.rt("arrayf")).append("(").append(len).append(", ").append(gen.descs.ref(elem)).append(".zero); ");
        } else {
            pre.append("local ").append(t).append(" = ").append(gen.rt("array")).append("(").append(len).append(", ").append(zero).append("); ");
        }
        for (var entry : values.entrySet()) {
            pre.append(t).append("[").append(entry.getKey() + 1).append("] = ").append(entry.getValue()).append("; ");
        }
        return t;
    }

    static boolean bigConst(BigInteger n) {
        return n.bitLength() >= 53;
    }
}
