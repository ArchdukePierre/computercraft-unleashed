// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.cfamily.Ir.E;
import dan200.computercraft.core.lang.cfamily.Ir.Op;
import dan200.computercraft.core.lang.cfamily.Ir.S;
import dan200.computercraft.core.lang.cfamily.Ir.SOp;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

final class Sema {
    final Diags diags;
    final boolean cpp;
    final Set<Integer> systemFiles;
    final List<String> fileNames;
    final Scope global;
    Scope scope;
    final List<Ir.Var> globals = new ArrayList<>();
    final List<Ir.Func> funcs = new ArrayList<>();
    final List<Ir.StrLit> strings = new ArrayList<>();
    private final Map<String, Ir.StrLit> stringPool = new HashMap<>();
    final List<Record> records = new ArrayList<>();
    Ir.@Nullable Func fn;
    int recordIds;
    private int tempIds;
    private final ArrayList<Integer> packStack = new ArrayList<>();
    int pack;
    final ArrayList<SwitchCtx> switches = new ArrayList<>();
    int loops;
    int unevaluated;
    @Nullable Cxx cxx;
    final Map<Ir.Func, Token> undefinedUses = new LinkedHashMap<>();
    @Nullable E hintSource;
    boolean checkOnly;
    private Map<String, Ir.Label> labels = new HashMap<>();

    static final Map<String, String> LIBRARY_TYPES = Map.ofEntries(
        Map.entry("printf", "int (const char *, ...)"), Map.entry("scanf", "int (const char *restrict, ...)"),
        Map.entry("sprintf", "int (char *, const char *, ...)"), Map.entry("snprintf", "int (char *, unsigned long, const char *, ...)"),
        Map.entry("puts", "int (const char *)"), Map.entry("putchar", "int (int)"), Map.entry("getchar", "int (void)"),
        Map.entry("malloc", "void *(unsigned long)"), Map.entry("calloc", "void *(unsigned long, unsigned long)"),
        Map.entry("realloc", "void *(void *, unsigned long)"), Map.entry("free", "void (void *)"),
        Map.entry("exit", "void (int) __attribute__((noreturn))"), Map.entry("abort", "void (void) __attribute__((noreturn))"),
        Map.entry("strlen", "unsigned long (const char *)"), Map.entry("strcpy", "char *(char *, const char *)"),
        Map.entry("strncpy", "char *(char *, const char *, unsigned long)"), Map.entry("strcat", "char *(char *, const char *)"),
        Map.entry("strcmp", "int (const char *, const char *)"), Map.entry("strncmp", "int (const char *, const char *, unsigned long)"),
        Map.entry("strchr", "char *(const char *, int)"), Map.entry("strstr", "char *(const char *, const char *)"),
        Map.entry("strdup", "char *(const char *)"),
        Map.entry("memcpy", "void *(void *, const void *, unsigned long)"), Map.entry("memmove", "void *(void *, const void *, unsigned long)"),
        Map.entry("memset", "void *(void *, int, unsigned long)"), Map.entry("memcmp", "int (const void *, const void *, unsigned long)"),
        Map.entry("abs", "int (int)"), Map.entry("labs", "long (long)"), Map.entry("atoi", "int (const char *)"),
        Map.entry("atof", "double (const char *)"), Map.entry("atol", "long (const char *)"),
        Map.entry("strtol", "long (const char *, char **, int)"), Map.entry("strtod", "double (const char *, char **)"),
        Map.entry("qsort", "void (void *, unsigned long, unsigned long, int (*)(const void *, const void *))"),
        Map.entry("rand", "int (void)"), Map.entry("srand", "void (unsigned int)"),
        Map.entry("sqrt", "double (double)"), Map.entry("pow", "double (double, double)"), Map.entry("fabs", "double (double)"),
        Map.entry("floor", "double (double)"), Map.entry("ceil", "double (double)"), Map.entry("sin", "double (double)"),
        Map.entry("cos", "double (double)"), Map.entry("tan", "double (double)"), Map.entry("exp", "double (double)"),
        Map.entry("log", "double (double)"), Map.entry("log10", "double (double)"), Map.entry("round", "double (double)"),
        Map.entry("fmod", "double (double, double)"), Map.entry("atan2", "double (double, double)"),
        Map.entry("isdigit", "int (int)"), Map.entry("isalpha", "int (int)"), Map.entry("isspace", "int (int)"),
        Map.entry("isupper", "int (int)"), Map.entry("islower", "int (int)"), Map.entry("isalnum", "int (int)"),
        Map.entry("toupper", "int (int)"), Map.entry("tolower", "int (int)")
    );

    static final class SwitchCtx {
        final CType type;
        final List<S> cases = new ArrayList<>();
        final Set<Long> values = new HashSet<>();
        boolean hasDefault;

        SwitchCtx(CType type) {
            this.type = type;
        }
    }

    Sema(Diags diags, boolean cpp, Set<Integer> systemFiles, List<String> fileNames) {
        this.diags = diags;
        this.cpp = cpp;
        this.systemFiles = systemFiles;
        diags.quietFiles = systemFiles;
        this.fileNames = fileNames;
        this.global = new Scope(null, Scope.FILE);
        this.scope = global;
        global.names.put("__builtin_va_list", new Scope.Typedef("__builtin_va_list", vaListType(), null));
        global.names.put("__int128_t", new Scope.Typedef("__int128_t", CType.INT128, null));
        global.names.put("__uint128_t", new Scope.Typedef("__uint128_t", CType.UINT128, null));
    }

    static CType vaListType() {
        return CType.ULONG.withAlias("__builtin_va_list");
    }

    boolean isSystem(@Nullable Token t) {
        return t != null && systemFiles.contains(t.file);
    }

    String typeStr(CType t) {
        return t.describe(cpp);
    }

    void run(Ast.Unit unit) {
        for (var d : unit.decls) {
            try {
                topDecl(d);
            } catch (Parser.SyntaxError ignored) {
            }
        }
        if (cxx != null) cxx.finish();
        for (var v : globals) {
            if (!v.defined && !v.isExtern && v.runtime == null) v.defined = true;
            if (v.type.isArray() && v.type.len < 0 && v.defined && v.runtime == null && !v.isExtern) {
                v.type = v.type.withLen(1);
            }
        }
        for (var e : undefinedUses.entrySet()) {
            if (checkOnly) break;
            var f = e.getKey();
            if (!f.defined && f.runtime == null && f.used) {
                diags.error(e.getValue(), "undefined reference to `" + f.name + "'");
            }
        }
    }

    void topDecl(Ast.Decl d) {
        if (d instanceof Ast.SimpleDecl sd) {
            simpleDecl(sd, true);
        } else if (d instanceof Ast.FuncDef fd) {
            if (cxx != null) {
                cxx.funcDef(fd);
            } else {
                funcDef(fd);
            }
        } else if (d instanceof Ast.StaticAssert sa) {
            staticAssert(sa);
        } else if (d instanceof Ast.Group g) {
            for (var x : g.decls) topDecl(x);
        } else if (d instanceof Ast.PragmaPack pp) {
            pragmaPack(pp);
        } else if (d instanceof Ast.Empty) {
            return;
        } else if (cxx != null) {
            cxx.decl(d);
        } else {
            diags.error(d.tok, "unsupported declaration");
        }
    }

    void pragmaPack(Ast.PragmaPack pp) {
        if (pp.value == -1) {
            pack = packStack.isEmpty() ? 0 : packStack.remove(packStack.size() - 1);
        } else if (pp.push) {
            packStack.add(pack);
            if (pp.value > 0) pack = pp.value;
        } else {
            pack = Math.max(0, pp.value);
        }
    }

    void staticAssert(Ast.StaticAssert sa) {
        var e = rv(expr(sa.cond));
        var v = constInt(e);
        if (v == null) {
            if (!cpp || e.op == Op.VAR && e.ref instanceof Ir.Var var && !var.type.cnst) {
                diags.error(sa.cond.tok, "static assertion expression is not an integral constant expression");
            }
            return;
        }
        if (v == 0) {
            var req = sa.condText.isEmpty() ? "" : " due to requirement '" + sa.condText + "'";
            diags.error(sa.cond.start(), "static assertion failed" + req + (sa.message == null ? "" : ": " + sa.message));
        }
    }

    static final class Storage {
        boolean typedef;
        boolean isExtern;
        boolean isStatic;
        boolean threadLocal;
        boolean inline;
        boolean constexpr;
    }

    Storage storage(Ast.DeclSpec s) {
        var st = new Storage();
        st.typedef = s.typedef;
        st.isExtern = s.isExtern;
        st.isStatic = s.isStatic;
        st.threadLocal = s.threadLocal;
        st.inline = s.inline;
        st.constexpr = s.constexpr;
        var count = (s.typedef ? 1 : 0) + (s.isExtern ? 1 : 0) + (s.isStatic ? 1 : 0) + (s.register ? 1 : 0) + (s.isAuto ? 1 : 0);
        if (count > 1) diags.error(s.tok, "cannot combine with previous declaration specifier");
        return st;
    }

    void simpleDecl(Ast.SimpleDecl sd, boolean fileScope) {
        if (cxx != null) {
            cxx.simpleDecl(sd, null);
            return;
        }
        var spec = sd.spec;
        var base = baseType(spec, sd.decls.isEmpty());
        var st = storage(spec);
        if (sd.decls.isEmpty()) {
            if (spec.record == null && spec.enumSpec == null && !spec.friend && !base.isError()) {
                diags.warning(sd.tok, "declaration does not declare anything");
            }
            return;
        }
        for (var d : sd.decls) {
            try {
                declarator(spec, st, base, d, fileScope, null);
            } catch (Parser.SyntaxError ignored) {
            }
        }
    }

    @Nullable S declarator(Ast.DeclSpec spec, Storage st, CType base, Ast.Declarator d, boolean fileScope, @Nullable List<S> out) {
        if (d.name == null) {
            diags.error(d.tok, "declaration does not declare anything");
            return null;
        }
        var name = d.name.id();
        var type = applyDeclarator(base, d, fileScope);
        var tok = d.name.tok;
        if (st.typedef) {
            declareTypedef(name, type, tok);
            return null;
        }
        if (type.isFunc()) {
            var f = declareFunc(name, type, tok, st, d, spec);
            if (d.init != null) diags.error(d.init.tok, "illegal initializer (only variables can be initialized)");
            return f == null ? null : null;
        }
        if (type.isVoid()) {
            diags.error(tok, "variable has incomplete type 'void'");
            return null;
        }
        if (fileScope) {
            globalVar(name, type, tok, st, d);
            return null;
        }
        return localVar(name, type, tok, st, d, out);
    }

    void declareTypedef(String name, CType type, Token tok) {
        var existing = scope.names.get(name);
        var aliased = type.withAlias(name);
        if (existing instanceof Scope.Typedef td) {
            if (!td.type.noAlias().equals(type.noAlias())) {
                diags.error(tok, "typedef redefinition with different types (" + typeStr(type) + " vs " + typeStr(td.type.noAlias()) + ")");
            }
            return;
        }
        if (cpp && existing instanceof EnumInfo en && type.k == CType.K.ENUM && type.en == en) return;
        if (existing != null && !(existing instanceof Record)) {
            diags.error(tok, "redefinition of '" + name + "' as different kind of symbol");
            return;
        }
        scope.names.put(name, new Scope.Typedef(name, aliased, tok));
    }

    Ir.@Nullable Func declareFunc(String name, CType type, Token tok, Storage st, Ast.Declarator d, Ast.DeclSpec spec) {
        var target = scope.kind == Scope.FILE ? scope : global;
        var existing = lookupFuncForRedecl(name, scope);
        if (existing instanceof Ir.Func f) {
            if (!compatibleFunc(f.type, type)) {
                diags.error(tok, "conflicting types for '" + name + "'");
            } else if (f.type.noProto && !type.noProto) {
                f.type = type;
            }
            if (scope != global && scope.names.get(name) == null) scope.names.put(name, f);
            return f;
        }
        if (existing != null && !(existing instanceof Ir.Func)) {
            diags.error(tok, "redefinition of '" + name + "' as different kind of symbol");
            return null;
        }
        var f = new Ir.Func(name, type, tok);
        f.internal = st.isStatic;
        f.inline = st.inline;
        f.system = isSystem(tok);
        if (f.system && d.asmLabel != null) f.runtime = d.asmLabel;
        f.noreturn = spec.noreturn || hasAttr(spec.attrs, "noreturn") || hasAttr(d.attrs, "noreturn");
        var fp = d.funcPart();
        if (fp != null) {
            var types = type.params == null ? new CType[0] : type.params;
            var i = 0;
            for (var param : fp.params) {
                var pn = param.decl.name;
                if (i >= types.length) break;
                var pt = types[i++];
                var pv = new Ir.Var(pn == null ? "" : pn.id(), pt, pn == null ? param.decl.tok : pn.tok, Ir.Var.PARAM);
                f.params.add(pv);
            }
        }
        target.names.put(name, f);
        if (scope != target) scope.names.put(name, f);
        funcs.add(f);
        return f;
    }

    private @Nullable Object lookupFuncForRedecl(String name, Scope from) {
        var here = from.names.get(name);
        if (here != null) return here;
        if (from != global) {
            var g = global.names.get(name);
            if (g instanceof Ir.Func) return g;
        }
        return null;
    }

    boolean compatibleFunc(CType a, CType b) {
        if (!compatible(a.elem(), b.elem())) return false;
        if (a.noProto || b.noProto) return true;
        var pa = Objects.requireNonNull(a.params);
        var pb = Objects.requireNonNull(b.params);
        if (pa.length != pb.length || a.variadic != b.variadic) return false;
        for (var i = 0; i < pa.length; i++) {
            if (!compatible(pa[i].unqual(), pb[i].unqual())) return false;
        }
        return true;
    }

    boolean compatible(CType a, CType b) {
        a = a.noAlias();
        b = b.noAlias();
        if (a.isError() || b.isError()) return true;
        if (a.cnst != b.cnst || a.vol != b.vol) return false;
        if (a.k == CType.K.ENUM && b.isInteger() && b.k != CType.K.ENUM) return a.arith().sameUnqual(b) && !cpp;
        if (b.k == CType.K.ENUM && a.isInteger() && a.k != CType.K.ENUM) return b.arith().sameUnqual(a) && !cpp;
        if (a.k != b.k) return false;
        switch (a.k) {
            case PTR -> {
                return compatible(a.elem(), b.elem());
            }
            case ARRAY -> {
                if (a.len >= 0 && b.len >= 0 && a.len != b.len) return false;
                return compatible(a.elem(), b.elem());
            }
            case FUNC -> {
                return compatibleFunc(a, b);
            }
            case RECORD -> {
                return a.rec == b.rec;
            }
            case ENUM -> {
                return a.en == b.en;
            }
            default -> {
                return true;
            }
        }
    }

    CType paramType(Ast.Param p) {
        var base = baseType(p.spec, false);
        var t = applyDeclarator(base, p.decl, false);
        return adjustParam(t);
    }

    CType adjustParam(CType t) {
        if (t.isArray()) {
            var pt = CType.ptr(t.elem());
            return t.cnst ? pt.withConst() : pt;
        }
        if (t.isFunc()) return CType.ptr(t);
        return t;
    }

    static boolean hasAttr(List<Ast.Attr> attrs, String name) {
        for (var a : attrs) {
            if (a.name.equals(name)) return true;
        }
        return false;
    }

    void globalVar(String name, CType type, Token tok, Storage st, Ast.Declarator d) {
        var existing = global.names.get(name);
        Ir.Var v;
        if (existing instanceof Ir.Var old) {
            v = old;
            if (!compatible(old.type.unqual(), type.unqual()) && !(old.type.isArray() && type.isArray() && compatible(old.type.elem(), type.elem()))) {
                diags.error(tok, "redefinition of '" + name + "' with a different type: " + typeStr(type) + " vs " + typeStr(old.type));
                return;
            }
            if (old.type.isArray() && old.type.len < 0 && type.len >= 0) old.type = type;
            if (d.init != null && old.init != null) {
                diags.error(tok, "redefinition of '" + name + "'");
                return;
            }
            if (!st.isExtern) old.isExtern = false;
        } else {
            if (existing != null) {
                diags.error(tok, "redefinition of '" + name + "' as different kind of symbol");
                return;
            }
            v = new Ir.Var(name, type, tok, Ir.Var.GLOBAL);
            v.isExtern = st.isExtern;
            v.internal = st.isStatic;
            v.isThreadLocal = st.threadLocal;
            if (isSystem(tok) && st.isExtern) v.runtime = name;
            global.names.put(name, v);
            globals.add(v);
        }
        if (d.init != null) {
            if (st.isExtern && scope != global) diags.error(tok, "declaration of block scope identifier with linkage cannot have an initializer");
            v.init = initializer(v.type, d.init, true, tok);
            v.defined = true;
            v.isExtern = false;
            fixArrayLength(v);
        } else if (!st.isExtern) {
            v.isExtern = false;
        }
        v.isConst = v.type.cnst;
        recordConstValue(v);
    }

    void recordConstValue(Ir.Var v) {
        if (v.init == null || v.init.expr == null) return;
        if (!v.type.cnst || !v.type.isScalar()) return;
        var c = v.init.expr;
        if (c.op == Op.ICONST) v.constValue = c.i;
        if (c.op == Op.FCONST) v.constFloat = c.f;
    }

    void fixArrayLength(Ir.Var v) {
        if (v.type.isArray() && v.type.len < 0 && v.init != null) {
            v.type = v.type.withLen(initArrayLength(v.init, v.type));
        }
    }

    long initArrayLength(Ir.Init init, CType t) {
        long max = 0;
        var es = t.elem().size();
        for (var e : init.elems) {
            if (es == 0) break;
            long end;
            if (e.units != null) {
                var unit = e.type.isArray() ? Math.max(1, e.type.elem().size()) : es;
                end = e.offset + (e.type.isArray() && e.type.len >= 0 ? e.type.size() : e.units.length * unit);
            } else {
                end = e.offset + Math.max(1, e.type.size());
            }
            max = Math.max(max, (end + es - 1) / es);
        }
        if (init.expr != null && init.expr.op == Op.STR && init.expr.ref instanceof Ir.StrLit sl) {
            max = Math.max(max, sl.units.length + 1L);
        }
        return max;
    }

    @Nullable S localVar(String name, CType type, Token tok, Storage st, Ast.Declarator d, @Nullable List<S> out) {
        var f = Objects.requireNonNull(fn);
        if (st.isExtern) {
            var g = global.names.get(name);
            if (g instanceof Ir.Var gv) {
                scope.names.put(name, gv);
                return null;
            }
            var v = new Ir.Var(name, type, tok, Ir.Var.GLOBAL);
            v.isExtern = true;
            global.names.put(name, v);
            globals.add(v);
            scope.names.put(name, v);
            if (d.init != null) diags.error(tok, "declaration of block scope identifier with linkage cannot have an initializer");
            return null;
        }
        var existing = scope.names.get(name);
        if (existing != null && scope.kind != Scope.FILE) {
            if (existing instanceof Ir.Var ev && ev.kind == Ir.Var.PARAM && scope.kind == Scope.FUNC) {
                diags.error(tok, "redefinition of '" + name + "'");
            } else {
                diags.error(tok, "redefinition of '" + name + "'");
            }
            return null;
        }
        if (st.isStatic || st.threadLocal) {
            var v = new Ir.Var(name, type, tok, Ir.Var.STATIC_LOCAL);
            v.owner = f;
            v.isThreadLocal = st.threadLocal;
            scope.names.put(name, v);
            globals.add(v);
            if (d.init != null) {
                v.init = initializer(type, d.init, true, tok);
                fixArrayLength(v);
            }
            v.defined = true;
            v.isConst = v.type.cnst;
            recordConstValue(v);
            return null;
        }
        if (!type.isComplete() && !(type.isArray() && type.len < 0 && d.init != null) && !(type.isArray() && type.len == -2)
            && !type.isError() && type.k != CType.K.AUTO) {
            diags.error(tok, "variable has incomplete type " + typeStr(type));
            return null;
        }
        var v = new Ir.Var(name, type, tok, Ir.Var.LOCAL);
        v.owner = f;
        f.locals.add(v);
        var s = new S(SOp.DECL, tok);
        s.var = v;
        scope.names.put(name, v);
        if (d.init != null) {
            if (type.isArray() && type.len == -2) {
                diags.error(d.init.tok, "variable-sized object may not be initialized");
            } else {
                v.init = initializer(type, d.init, false, tok);
                fixArrayLength(v);
            }
        }
        v.isConst = v.type.cnst;
        recordConstValue(v);
        if (type.isArray() && type.len == -2) f.hasVla = true;
        if (out != null) out.add(s);
        return s;
    }

    CType baseType(Ast.DeclSpec s, boolean standalone) {
        CType t;
        if (s.typeName != null) {
            t = namedType(s.typeName, s);
        } else if (s.record != null) {
            t = recordType(s.record, standalone);
        } else if (s.enumSpec != null) {
            t = enumType(s.enumSpec, standalone);
        } else if (s.typeofExpr != null) {
            unevaluated++;
            try {
                var e = expr(s.typeofExpr);
                if (s.isDecltype && cxx != null) {
                    t = cxx.decltype(s.typeofExpr, e);
                } else {
                    t = e.type.isArray() || e.type.isFunc() ? e.type : e.type;
                }
            } finally {
                unevaluated--;
            }
        } else if (s.typeofType != null) {
            t = typeName(s.typeofType);
        } else if (s.autoType) {
            t = s.decltypeAuto ? CType.DECLTYPE_AUTO : CType.AUTO;
        } else {
            t = keywordType(s);
        }
        if (s.isConst || s.isVolatile) t = t.withQuals(s.isConst || t.cnst, s.isVolatile || t.vol);
        return t;
    }

    CType namedType(Ast.Name name, Ast.DeclSpec s) {
        if (cxx != null) return cxx.namedType(name, s);
        var id = name.id();
        var o = lookup(id);
        if (o instanceof Scope.Typedef td) return td.type;
        if (o == null && diags.lenient) return CType.ERROR;
        return CType.ERROR;
    }

    private CType keywordType(Ast.DeclSpec s) {
        var tok = s.typeTok != null ? s.typeTok : s.tok;
        var signedness = s.nSigned > 0 ? 1 : s.nUnsigned > 0 ? 2 : 0;
        if (s.nSigned > 0 && s.nUnsigned > 0) {
            diags.error(tok, "'unsigned' cannot be signed or unsigned");
            return CType.ERROR;
        }
        if (s.nComplex > 0) {
            diags.error(tok, "complex numbers are not supported");
            return CType.DOUBLE;
        }
        if (s.nVoid > 0) return combine(tok, s, CType.VOID, s.nVoid == 1 && s.nInt + s.nChar + s.nShort + s.nLong + s.nFloat + s.nDouble + s.nBool + s.nSigned + s.nUnsigned == 0);
        if (s.nBool > 0) return combine(tok, s, CType.BOOL, s.nInt + s.nChar + s.nShort + s.nLong + s.nFloat + s.nDouble + s.nSigned + s.nUnsigned == 0);
        if (s.nFloat128 > 0) return CType.LDOUBLE;
        if (s.nWchar > 0) return cpp ? CType.WCHAR : CType.INT;
        if (s.nChar8 > 0) return cpp ? CType.CHAR8 : CType.UCHAR;
        if (s.nChar16 > 0) return cpp ? CType.CHAR16 : CType.USHORT;
        if (s.nChar32 > 0) return cpp ? CType.CHAR32 : CType.UINT;
        if (s.nChar > 0) {
            var ok = s.nChar == 1 && s.nInt + s.nShort + s.nLong + s.nFloat + s.nDouble == 0;
            var t = signedness == 1 ? CType.SCHAR : signedness == 2 ? CType.UCHAR : CType.CHAR;
            return combine(tok, s, t, ok);
        }
        if (s.nFloat > 0) return combine(tok, s, CType.FLOAT, s.nFloat == 1 && s.nInt + s.nShort + s.nLong + s.nDouble + s.nSigned + s.nUnsigned == 0);
        if (s.nDouble > 0) {
            var ok = s.nDouble == 1 && s.nInt + s.nShort + s.nSigned + s.nUnsigned == 0 && s.nLong <= 1;
            return combine(tok, s, s.nLong == 1 ? CType.LDOUBLE : CType.DOUBLE, ok);
        }
        if (s.nInt128 > 0) return signedness == 2 ? CType.UINT128 : CType.INT128;
        if (s.nShort > 0) {
            var ok = s.nShort == 1 && s.nLong == 0 && s.nInt <= 1;
            return combine(tok, s, signedness == 2 ? CType.USHORT : CType.SHORT, ok);
        }
        if (s.nLong > 0) {
            var ok = s.nLong <= 2 && s.nInt <= 1;
            if (s.nLong > 2) {
                diags.error(tok, "'long long long' is invalid");
                return CType.LLONG;
            }
            if (s.nLong == 2) return combine(tok, s, signedness == 2 ? CType.ULLONG : CType.LLONG, ok);
            return combine(tok, s, signedness == 2 ? CType.ULONG : CType.LONG, ok);
        }
        if (s.nInt > 0 || signedness != 0) {
            return combine(tok, s, signedness == 2 ? CType.UINT : CType.INT, s.nInt <= 1);
        }
        return CType.INT;
    }

    private CType combine(Token tok, Ast.DeclSpec s, CType t, boolean ok) {
        if (!ok) diags.error(tok, "cannot combine with previous '" + t + "' declaration specifier");
        return t;
    }

    CType typeName(Ast.TypeName tn) {
        var base = baseType(tn.spec, false);
        return applyDeclarator(base, tn.decl, false);
    }

    CType applyDeclarator(CType base, Ast.Declarator d, boolean fileScope) {
        var t = base;
        for (var i = d.parts.size() - 1; i >= 0; i--) {
            var part = d.parts.get(i);
            switch (part.kind) {
                case PTR -> {
                    if (t.isRef()) {
                        diags.error(part.tok, "'" + (d.name == null ? "type name" : d.name.id()) + "' declared as a pointer to a reference of type " + typeStr(t));
                        t = CType.ERROR;
                        break;
                    }
                    t = CType.ptr(t).withQuals(part.isConst, part.isVolatile);
                }
                case REF, RREF -> {
                    if (t.isRef()) {
                        if (part.kind == Ast.PartKind.REF || t.k == CType.K.REF) t = CType.ref(t.elem(), false);
                    } else if (t.isVoid()) {
                        diags.error(part.tok, "cannot form a reference to 'void'");
                        t = CType.ERROR;
                    } else {
                        t = CType.ref(t, part.kind == Ast.PartKind.RREF);
                    }
                }
                case MEMPTR -> {
                    var cls = cxx != null && part.memptrClass != null ? cxx.classOfName(part.memptrClass) : null;
                    if (cls == null) {
                        diags.error(part.tok, "member pointers need a class");
                        t = CType.ERROR;
                    } else {
                        t = CType.memptr(cls, t);
                    }
                }
                case ARRAY -> t = arrayType(t, part, d, fileScope);
                case FUNC -> t = funcType(t, part);
            }
        }
        return t;
    }

    private CType arrayType(CType elem, Ast.DeclPart part, Ast.Declarator d, boolean fileScope) {
        if (elem.isFunc()) {
            diags.error(part.tok, "'" + (d.name == null ? "type name" : d.name.id()) + "' declared as array of functions of type " + typeStr(elem));
            return CType.ERROR;
        }
        if (!elem.isComplete() && !elem.isError() && elem.k != CType.K.AUTO) {
            diags.error(part.tok, "array has incomplete element type " + typeStr(elem));
            return CType.ERROR;
        }
        if (part.size == null) return CType.array(elem, -1);
        E size;
        if (cxx != null) {
            size = rv(expr(part.size));
        } else {
            size = rv(expr(part.size));
        }
        if (!size.type.isInteger() && !size.type.isError()) {
            if (size.type.isFloat() && cpp) {
                diags.error(part.size.tok, "array size is not an integer constant expression");
                return CType.ERROR;
            }
            diags.error(part.size.tok, "size of array has non-integer type " + typeStr(size.type));
            return CType.ERROR;
        }
        var n = constInt(size);
        if (n == null) {
            if ((fileScope || fn == null) && !inPrototype()) {
                diags.error(d.name != null ? d.name.tok : part.size.tok, "variable length array declaration not allowed at file scope");
                return CType.ERROR;
            }
            return CType.vlaArray(elem, convert(size, CType.ULONG, null, part.size.tok));
        }
        if (cpp && n <= CxxTmpl.PH && n > CxxTmpl.PH - 10000) return CType.array(elem, n);
        if (n < 0 && size.type.isSigned()) {
            diags.error(part.size.tok, "'" + (d.name == null ? "type name" : d.name.id()) + "' declared as an array with a negative size");
            return CType.ERROR;
        }
        return CType.array(elem, n);
    }

    private boolean inPrototype() {
        for (var s = scope; s != null; s = s.parent) {
            if (s.kind == Scope.PROTO) return true;
            if (s.kind != Scope.BLOCK) return false;
        }
        return false;
    }

    private CType funcType(CType ret, Ast.DeclPart part) {
        if (cxx != null) return cxx.funcType(ret, part);
        if (ret.isArray()) {
            diags.error(part.tok, "function cannot return array type " + typeStr(ret));
            ret = CType.ERROR;
        } else if (ret.isFunc()) {
            diags.error(part.tok, "function cannot return function type " + typeStr(ret));
            ret = CType.ERROR;
        }
        var params = new ArrayList<CType>();
        var old = scope;
        scope = new Scope(scope, Scope.PROTO);
        try {
            for (var p : part.params) {
                var pt = paramType(p);
                if (pt.isVoid()) {
                    diags.error(p.decl.tok, "'void' must be the first and only parameter if specified");
                    continue;
                }
                params.add(pt);
                if (p.decl.name != null) {
                    scope.names.put(p.decl.name.id(), new Ir.Var(p.decl.name.id(), pt, p.decl.name.tok, Ir.Var.PARAM));
                }
            }
        } finally {
            scope = old;
        }
        if (cpp && part.trailing != null && ret.k == CType.K.AUTO) {
            ret = typeName(part.trailing);
        }
        if (cxx != null) {
            return CType.method(ret, params, part.variadic, part.isConst, part.refQual ? 1 : part.rrefQual ? 2 : 0, part.noexcept);
        }
        return CType.func(ret, params, part.variadic, part.noProto);
    }

    Record newRecord(String kind, String name, @Nullable Token tok) {
        var r = new Record(kind, name, tok, ++recordIds);
        records.add(r);
        return r;
    }

    CType recordType(Ast.RecordSpec rs, boolean standalone) {
        if (cxx != null) return cxx.recordType(rs, standalone);
        var name = rs.name == null ? "" : rs.name.id();
        Record r = null;
        if (!name.isEmpty()) {
            if (rs.hasBody || standalone) {
                var here = scope.tags.get(name);
                if (here instanceof Record hr) r = hr;
                else if (here != null) {
                    diags.error(rs.tok, "use of '" + name + "' with tag type that does not match previous declaration");
                    return CType.ERROR;
                }
            } else {
                var found = lookupTag(name);
                if (found instanceof Record fr) r = fr;
                else if (found != null) {
                    diags.error(rs.tok, "use of '" + name + "' with tag type that does not match previous declaration");
                    return CType.ERROR;
                }
            }
            if (r != null && !r.kind.equals(rs.kind)) {
                diags.error(rs.tok, "use of '" + name + "' with tag type that does not match previous declaration");
                return CType.ERROR;
            }
        }
        if (r == null) {
            r = newRecord(rs.kind, name, rs.name == null ? rs.tok : rs.name.tok);
            if (!name.isEmpty()) scope.tags.put(name, r);
        }
        if (rs.hasBody) {
            if (r.complete || r.beingDefined) {
                diags.error(rs.name == null ? rs.tok : rs.name.tok, "redefinition of '" + name + "'");
                return CType.record(r);
            }
            defineFields(r, rs);
        }
        return CType.record(r);
    }

    void defineFields(Record r, Ast.RecordSpec rs) {
        r.beingDefined = true;
        var packed = hasAttr(rs.attrs, "packed");
        r.pack = packed ? 1 : pack;
        for (var m : rs.members) {
            if (m instanceof Ast.SimpleDecl sd) {
                var base = baseType(sd.spec, sd.decls.isEmpty());
                if (sd.decls.isEmpty()) {
                    if (base.isRecord() && sd.spec.record != null && sd.spec.record.name == null) {
                        var f = new Record.Field("", base, sd.tok, r);
                        f.anonymous = true;
                        r.fields.add(f);
                    } else if (!base.isError()) {
                        diags.warning(sd.tok, "declaration does not declare anything");
                    }
                    continue;
                }
                for (var d : sd.decls) {
                    var t = applyDeclarator(base, d, false);
                    var fname = d.name == null ? "" : d.name.id();
                    if (sd.spec.typedef) {
                        if (d.name != null) declareTypedef(fname, t, d.name.tok);
                        continue;
                    }
                    if (t.isFunc()) {
                        diags.error(d.tok, "field '" + fname + "' declared as a function");
                        continue;
                    }
                    var f = new Record.Field(fname, t, d.name == null ? d.tok : d.name.tok, r);
                    if (d.bitWidth != null) {
                        var w = constInt(rv(expr(d.bitWidth)));
                        if (w == null) {
                            diags.error(d.bitWidth.tok, "expression is not an integer constant expression");
                            w = 1L;
                        }
                        if (!t.isInteger()) {
                            diags.error(d.tok, "bit-field '" + fname + "' has non-integral type " + typeStr(t));
                            w = 1L;
                        } else if (w > t.bits()) {
                            diags.error(d.bitWidth.tok, "width of bit-field '" + fname + "' (" + w + " bits) exceeds the width of its type (" + t.bits() + " bits)");
                            w = (long) t.bits();
                        } else if (w < 0) {
                            diags.error(d.bitWidth.tok, "bit-field '" + fname + "' has negative width (" + w + ")");
                            w = 1L;
                        } else if (w == 0 && d.name != null) {
                            diags.error(d.bitWidth.tok, "named bit-field '" + fname + "' has zero width");
                        }
                        f.bitWidth = (int) (long) w;
                    } else if (!t.isComplete() && !(t.isArray() && t.len < 0)) {
                        if (!t.isError()) diags.error(d.tok, "field has incomplete type " + typeStr(t));
                        continue;
                    }
                    if (d.name != null && r.findField(fname) != null) {
                        diags.error(d.name.tok, "duplicate member '" + fname + "'");
                        continue;
                    }
                    r.fields.add(f);
                }
            } else if (m instanceof Ast.StaticAssert sa) {
                staticAssert(sa);
            } else if (m instanceof Ast.PragmaPack pp) {
                pragmaPack(pp);
            }
        }
        for (var i = 0; i < r.fields.size(); i++) {
            var f = r.fields.get(i);
            if (f.type.isArray() && f.type.len < 0 && i != r.fields.size() - 1) {
                diags.error(f.tok, "flexible array member '" + f.name + "' with type " + typeStr(f.type) + " is not at the end of struct");
            }
        }
        var align = attrAlign(rs.attrs);
        layout(r, align);
        r.beingDefined = false;
        r.complete = true;
    }

    int attrAlign(List<Ast.Attr> attrs) {
        var a = 0;
        for (var at : attrs) {
            if (at.name.equals("aligned")) {
                if (at.args.isEmpty()) {
                    a = Math.max(a, 16);
                } else {
                    var v = constInt(rv(expr(at.args.get(0))));
                    if (v != null && v > 0) a = Math.max(a, (int) (long) v);
                }
            }
        }
        return a;
    }

    static long alignUp(long v, long a) {
        if (a <= 1) return v;
        return (v + a - 1) / a * a;
    }

    void layout(Record r, int minAlign) {
        long bit = 0;
        var align = 1;
        long size = 0;
        var packLimit = r.pack;
        for (var f : r.fields) {
            var t = f.type;
            var fa = t.align();
            if (packLimit > 0) fa = Math.min(fa, packLimit);
            if (r.isUnion) {
                f.offset = 0;
                if (f.bitWidth >= 0) {
                    f.bitOffset = 0;
                    if (f.bitWidth > 0) align = Math.max(align, fa);
                    size = Math.max(size, (f.bitWidth + 7) / 8);
                } else {
                    align = Math.max(align, fa);
                    size = Math.max(size, t.size());
                }
                continue;
            }
            if (f.bitWidth >= 0) {
                var unitBits = (long) t.size() * 8;
                if (f.bitWidth == 0) {
                    bit = alignUp(bit, unitBits);
                    continue;
                }
                if (packLimit != 1) {
                    var unitStart = bit / (fa * 8L) * (fa * 8L);
                    if (bit + f.bitWidth > unitStart + unitBits) bit = alignUp(bit, fa * 8L);
                }
                f.offset = bit / 8;
                f.bitOffset = (int) (bit % 8);
                bit += f.bitWidth;
                align = Math.max(align, packLimit == 1 ? 1 : fa);
                continue;
            }
            var off = alignUp((bit + 7) / 8, fa);
            f.offset = off;
            if (t.isArray() && t.len < 0) {
                bit = off * 8;
            } else {
                bit = (off + t.size()) * 8;
            }
            align = Math.max(align, fa);
        }
        if (!r.isUnion) size = (bit + 7) / 8;
        if (minAlign > 0) align = Math.max(align, minAlign);
        r.align = align;
        r.size = alignUp(size, align);
        if (r.size == 0 && cpp) r.size = 1;
    }

    CType enumType(Ast.EnumSpec es, boolean standalone) {
        if (cxx != null) return cxx.enumType(es, standalone);
        var name = es.name == null ? "" : es.name.id();
        EnumInfo en = null;
        if (!name.isEmpty()) {
            var found = es.hasBody ? scope.tags.get(name) : lookupTag(name);
            if (found instanceof EnumInfo fe) en = fe;
            else if (found != null) {
                diags.error(es.tok, "use of '" + name + "' with tag type that does not match previous declaration");
                return CType.ERROR;
            }
        }
        if (en == null) {
            en = new EnumInfo(name, es.name == null ? es.tok : es.name.tok);
            if (!name.isEmpty()) scope.tags.put(name, en);
        }
        if (es.underlying != null) {
            en.underlying = typeName(es.underlying).unqual();
            en.fixed = true;
        }
        if (es.hasBody) {
            if (en.complete && !en.items.isEmpty()) {
                diags.error(es.name == null ? es.tok : es.name.tok, "redefinition of '" + name + "'");
                return CType.enumType(en);
            }
            defineEnumerators(en, es, CType.INT);
        } else if (!en.complete && !en.fixed && !standalone) {
            en.complete = false;
        }
        return CType.enumType(en);
    }

    void defineEnumerators(EnumInfo en, Ast.EnumSpec es, CType constType) {
        long next = 0;
        long min = 0;
        long max = 0;
        var first = true;
        var anyUnsignedBig = false;
        for (var item : es.items) {
            long value = next;
            if (item.value != null) {
                var e = rv(expr(item.value));
                var c = constInt(e);
                if (c == null) {
                    diags.error(item.value.tok, "expression is not an integer constant expression");
                } else {
                    value = c;
                    if (Fold.isUnsigned64(e.type) && c < 0) anyUnsignedBig = true;
                }
            }
            if (first) {
                min = value;
                max = value;
                first = false;
            } else {
                min = Math.min(min, value);
                max = Math.max(max, value);
            }
            var k = new EnumInfo.Const(item.name, value, en, constType, item.tok);
            en.items.add(k);
            var existing = scope.names.get(item.name);
            if (existing != null && !(existing instanceof Record)) {
                diags.error(item.tok, "redefinition of enumerator '" + item.name + "'");
            } else {
                scope.names.put(item.name, k);
            }
            next = value + 1;
        }
        if (!en.fixed) {
            if (anyUnsignedBig) {
                en.underlying = CType.ULONG;
            } else if (min >= Integer.MIN_VALUE && max <= Integer.MAX_VALUE) {
                en.underlying = min < 0 ? CType.INT : CType.UINT;
                if (!cpp || min < 0 || max <= Integer.MAX_VALUE) en.underlying = min < 0 || max <= Integer.MAX_VALUE ? (min < 0 ? CType.INT : CType.UINT) : CType.UINT;
            } else if (min >= 0 && max <= 0xFFFFFFFFL) {
                en.underlying = CType.UINT;
            } else {
                en.underlying = CType.LONG;
            }
        }
        if (!cpp) {
            for (var k : en.items) {
                k.type = k.value >= Integer.MIN_VALUE && k.value <= Integer.MAX_VALUE ? CType.INT : en.underlying;
            }
        }
        en.complete = true;
    }

    @Nullable Object lookup(String name) {
        if (cxx != null) return cxx.lookup(name);
        for (var s = scope; s != null; s = s.parent) {
            var o = s.names.get(name);
            if (o != null) return o;
        }
        return null;
    }

    @Nullable Object lookupTag(String name) {
        for (var s = scope; s != null; s = s.parent) {
            var o = s.tags.get(name);
            if (o != null) return o;
        }
        return null;
    }

    void funcDef(Ast.FuncDef fd) {
        var spec = fd.spec;
        var base = baseType(spec, false);
        var st = storage(spec);
        var d = fd.decl;
        if (d.name == null) {
            diags.error(d.tok, "expected identifier or '('");
            return;
        }
        var type = applyDeclarator(base, d, true);
        if (!type.isFunc()) {
            diags.error(d.tok, "expected ';' after top level declarator");
            return;
        }
        var name = d.name.id();
        var f = declareFunc(name, type, d.name.tok, st, d, spec);
        if (f == null) return;
        if (f.defined) {
            diags.error(d.name.tok, "redefinition of '" + name + "'");
            return;
        }
        f.type = type;
        f.params.clear();
        var fp = Objects.requireNonNull(d.funcPart());
        var paramScope = new Scope(scope, Scope.PROTO);
        var oldScope = scope;
        scope = paramScope;
        try {
            for (var param : fp.params) {
                var pn = param.decl.name;
                var pt = paramType(param);
                var pv = new Ir.Var(pn == null ? "" : pn.id(), pt, pn == null ? param.decl.tok : pn.tok, Ir.Var.PARAM);
                pv.owner = f;
                f.params.add(pv);
                if (pn != null) paramScope.names.put(pn.id(), pv);
                if (pn == null && !cpp && !pt.isVoid()) {
                    diags.error(param.decl.tok, "parameter name omitted");
                }
            }
        } finally {
            scope = oldScope;
        }
        f.defined = true;
        f.system = isSystem(d.name.tok);
        f.runtime = null;
        analyzeBody(f, fd);
    }

    void analyzeBody(Ir.Func f, Ast.FuncDef fd) {
        analyzeBodyWith(f, fd.tok, () -> {
            var body = new S(SOp.BLOCK, fd.tok);
            if (fd.body != null) {
                for (var st : fd.body.stmts) {
                    var s = stmt(st);
                    if (s != null) body.body.add(s);
                }
            }
            return body;
        });
    }

    void analyzeBodyWith(Ir.Func f, Token tok, java.util.function.Supplier<S> builder) {
        var oldFn = fn;
        var oldScope = scope;
        var oldLabels = labels;
        var oldLoops = loops;
        var oldSwitches = new ArrayList<>(switches);
        fn = f;
        labels = new HashMap<>();
        loops = 0;
        switches.clear();
        scope = new Scope(scope, Scope.FUNC);
        try {
            for (var p : f.params) {
                if (!p.name.isEmpty()) {
                    if (scope.names.containsKey(p.name)) {
                        diags.error(p.tok, "redefinition of parameter '" + p.name + "'");
                    }
                    scope.names.put(p.name, p);
                }
                if (!p.type.isComplete() && !p.type.isError() && !p.type.isRef()) {
                    diags.error(p.tok, "variable has incomplete type " + typeStr(p.type));
                }
            }
            f.body = builder.get();
            for (var l : labels.values()) {
                if (l.used && !l.defined) diags.error(l.tok, "use of undeclared label '" + l.name + "'");
            }
            f.labels.addAll(labels.values());
            f.usesGoto = !labels.isEmpty();
        } finally {
            fn = oldFn;
            scope = oldScope;
            labels = oldLabels;
            loops = oldLoops;
            switches.clear();
            switches.addAll(oldSwitches);
        }
    }

    @Nullable S stmt(Ast.Stmt st) {
        try {
            return stmtInner(st);
        } catch (Parser.SyntaxError e) {
            return null;
        }
    }

    S block(Ast.Compound c, boolean newScope) {
        var s = new S(SOp.BLOCK, c.tok);
        var old = scope;
        if (newScope) scope = new Scope(scope, Scope.BLOCK);
        try {
            for (var x : c.stmts) {
                var r = stmt(x);
                if (r != null) s.body.add(r);
            }
        } finally {
            scope = old;
        }
        return s;
    }

    S subStmt(Ast.Stmt st) {
        var old = scope;
        scope = new Scope(scope, Scope.BLOCK);
        try {
            var s = stmt(st);
            return s == null ? new S(SOp.NOP, st.tok) : s;
        } finally {
            scope = old;
        }
    }

    @Nullable S stmtInner(Ast.Stmt st) {
        if (cxx != null) {
            var r = cxx.stmt(st);
            if (r != null) return r;
        }
        if (st instanceof Ast.Compound c) return block(c, true);
        if (st instanceof Ast.ExprStmt es) {
            var s = new S(SOp.EXPR, es.tok);
            s.e = fullExpr(expr(es.e));
            return s;
        }
        if (st instanceof Ast.DeclStmt ds) return declStmt(ds);
        if (st instanceof Ast.If is) {
            var s = new S(SOp.IF, is.tok);
            var old = scope;
            scope = new Scope(scope, Scope.BLOCK);
            try {
                s.e = condition(Objects.requireNonNull(is.cond), is.tok);
                s.s1 = subStmt(is.then);
                if (is.otherwise != null) s.s2 = subStmt(is.otherwise);
            } finally {
                scope = old;
            }
            return s;
        }
        if (st instanceof Ast.While ws) {
            var s = new S(SOp.WHILE, ws.tok);
            s.e = condition(Objects.requireNonNull(ws.cond), ws.tok);
            loops++;
            try {
                s.s1 = subStmt(ws.body);
            } finally {
                loops--;
            }
            return s;
        }
        if (st instanceof Ast.DoWhile dw) {
            var s = new S(SOp.DO, dw.tok);
            loops++;
            try {
                s.s1 = subStmt(dw.body);
            } finally {
                loops--;
            }
            s.e = condition(dw.cond, dw.tok);
            return s;
        }
        if (st instanceof Ast.For fs) {
            var s = new S(SOp.FOR, fs.tok);
            var old = scope;
            scope = new Scope(scope, Scope.BLOCK);
            try {
                if (fs.init != null) s.s1 = stmt(fs.init);
                if (fs.cond != null) s.e = condition(fs.cond, fs.tok);
                if (fs.step != null) s.e2 = fullExpr(expr(fs.step));
                loops++;
                try {
                    s.s2 = subStmt(fs.body);
                } finally {
                    loops--;
                }
            } finally {
                scope = old;
            }
            return s;
        }
        if (st instanceof Ast.Switch sw) return switchStmt(sw);
        if (st instanceof Ast.Case cs) return caseStmt(cs);
        if (st instanceof Ast.Default df) {
            if (switches.isEmpty()) {
                diags.error(df.tok, "'default' statement not in switch statement");
                return stmt(df.body);
            }
            var ctx = switches.get(switches.size() - 1);
            if (ctx.hasDefault) diags.error(df.tok, "multiple default labels in one switch");
            ctx.hasDefault = true;
            var s = new S(SOp.DEFAULT, df.tok);
            ctx.cases.add(s);
            var blk = new S(SOp.BLOCK, df.tok);
            blk.lo = 1;
            blk.body.add(s);
            var body = stmt(df.body);
            if (body != null) blk.body.add(body);
            return blk;
        }
        if (st instanceof Ast.Break b) {
            if (loops == 0 && switches.isEmpty()) {
                diags.error(b.tok, "'break' statement not in loop or switch statement");
                return null;
            }
            return new S(SOp.BREAK, b.tok);
        }
        if (st instanceof Ast.Continue c) {
            if (loops == 0) {
                diags.error(c.tok, "'continue' statement not in loop statement");
                return null;
            }
            return new S(SOp.CONTINUE, c.tok);
        }
        if (st instanceof Ast.Return r) return returnStmt(r);
        if (st instanceof Ast.Goto g) {
            if (g.target != null) {
                diags.error(g.tok, "computed goto is not supported");
                return null;
            }
            var l = label(g.label, g.tok);
            l.used = true;
            var s = new S(SOp.GOTO, g.tok);
            s.label = g.label;
            Objects.requireNonNull(fn).usesGoto = true;
            return s;
        }
        if (st instanceof Ast.Label l) {
            var lab = label(l.name, l.tok);
            if (lab.defined) {
                diags.error(l.tok, "redefinition of label '" + l.name + "'");
            }
            lab.defined = true;
            var blk = new S(SOp.BLOCK, l.tok);
            blk.lo = 1;
            var s = new S(SOp.LABEL, l.tok);
            s.label = l.name;
            blk.body.add(s);
            var body = stmt(l.body);
            if (body != null) blk.body.add(body);
            return blk;
        }
        if (st instanceof Ast.Null) return null;
        diags.error(st.tok, "unsupported statement");
        return null;
    }

    private Ir.Label label(String name, Token tok) {
        var l = labels.get(name);
        if (l == null) {
            l = new Ir.Label(name, tok);
            labels.put(name, l);
        }
        return l;
    }

    @Nullable S declStmt(Ast.DeclStmt ds) {
        var d = ds.decl;
        if (cxx != null && d instanceof Ast.SimpleDecl sd) return cxx.declStmt(sd, ds.tok);
        if (d instanceof Ast.SimpleDecl sd) {
            var spec = sd.spec;
            var base = baseType(spec, sd.decls.isEmpty());
            var st = storage(spec);
            var blk = new S(SOp.BLOCK, ds.tok);
            for (var dd : sd.decls) {
                try {
                    declarator(spec, st, base, dd, false, blk.body);
                } catch (Parser.SyntaxError ignored) {
                }
            }
            if (blk.body.isEmpty()) return null;
            if (blk.body.size() == 1) return blk.body.get(0);
            blk.lo = 1;
            return blk;
        }
        if (d instanceof Ast.StaticAssert sa) {
            staticAssert(sa);
            return null;
        }
        if (d instanceof Ast.FuncDef) {
            diags.error(d.tok, "function definition is not allowed here");
            return null;
        }
        if (d instanceof Ast.PragmaPack pp) {
            pragmaPack(pp);
            return null;
        }
        if (cxx != null) {
            cxx.decl(d);
            return null;
        }
        return null;
    }

    private S switchStmt(Ast.Switch sw) {
        var s = new S(SOp.SWITCH, sw.tok);
        var cond = rv(expr(Objects.requireNonNull(sw.cond)));
        if (!cond.type.isInteger() && !cond.type.isError()) {
            diags.error(sw.cond.tok, "statement requires expression of integer type (" + typeStr(cond.type) + " invalid)");
            cond = iconst(0, CType.INT, sw.cond.tok);
        }
        cond = promote(cond);
        s.e = cond;
        var ctx = new SwitchCtx(cond.type);
        switches.add(ctx);
        try {
            s.s1 = subStmt(sw.body);
        } finally {
            switches.remove(switches.size() - 1);
        }
        s.cases = ctx.cases;
        return s;
    }

    private @Nullable S caseStmt(Ast.Case cs) {
        if (switches.isEmpty()) {
            diags.error(cs.tok, "'case' statement not in switch statement");
            return stmt(cs.body);
        }
        var ctx = switches.get(switches.size() - 1);
        var v = rv(expr(cs.value));
        var c = constInt(v);
        if (c == null) {
            diags.error(cs.value.tok, "expression is not an integer constant expression");
            c = 0L;
        }
        var value = Fold.normalize(c, ctx.type);
        long high = value;
        if (cs.high != null) {
            var h = constInt(rv(expr(cs.high)));
            high = h == null ? value : Fold.normalize(h, ctx.type);
        }
        var s = new S(SOp.CASE, cs.tok);
        s.lo = value;
        s.hi = high;
        if (cs.high == null && !ctx.values.add(value)) {
            diags.error(cs.value.tok, "duplicate case value '" + Fold.text(value, ctx.type) + "'");
        }
        ctx.cases.add(s);
        var blk = new S(SOp.BLOCK, cs.tok);
        blk.lo = 1;
        blk.body.add(s);
        var body = stmt(cs.body);
        if (body != null) blk.body.add(body);
        return blk;
    }

    private @Nullable S returnStmt(Ast.Return r) {
        var f = Objects.requireNonNull(fn);
        var ret = f.ret();
        var s = new S(SOp.RETURN, r.tok);
        if (r.e == null) {
            if (!ret.isVoid() && !ret.isError() && !(f.isCtor || f.isDtor)) {
                if (cpp) {
                    diags.error(r.tok, "non-void function '" + f.name + "' should return a value");
                } else {
                    diags.error(r.tok, "non-void function '" + f.name + "' should return a value");
                }
            }
            return s;
        }
        if (cxx != null) {
            s.e = cxx.returnValue(f, r.e, r.tok);
            return s;
        }
        var e = expr(r.e);
        if (ret.isVoid()) {
            if (!rv(e).type.isVoid()) {
                diags.error(r.tok, "void function '" + f.name + "' should not return a value");
            }
            s.e = fullExpr(rv(e));
            return s;
        }
        s.e = fullExpr(convert(rv(e), ret, "returning", r.e.tok));
        return s;
    }

    E condition(Ast.Expr e, Token stmtTok) {
        return fullExpr(toCondition(rv(expr(e)), stmtTok));
    }

    E toCondition(E e, Token tok) {
        if (e.type.isError()) return e;
        if (cxx != null && e.type.isRecord()) {
            if (!e.lvalue && (e.op == Op.VAR || e.op == Op.DEREF || e.op == Op.MEMBER)) {
                var l = new E(e.op, e.type, e.tok);
                copyInto(e, l);
                l.lvalue = true;
                e = l;
            }
            return cxx.contextualBool(e, tok);
        }
        if (!e.type.isScalar()) {
            diags.error(tok, "statement requires expression of scalar type (" + typeStr(e.type) + " invalid)");
            return iconst(0, CType.INT, tok);
        }
        return e;
    }

    E fullExpr(E e) {
        if (cxx != null) return cxx.fullExpr(e);
        return e;
    }

    Ir.Init initializer(CType t, Ast.Expr init, boolean isStatic, Token tok) {
        var plan = new Ir.Init();
        if (cxx != null) {
            var r = cxx.initializer(t, init, isStatic, tok);
            if (r != null) return r;
        }
        if (init instanceof Ast.InitList il) {
            if (t.isScalar()) {
                if (il.items.isEmpty()) {
                    plan.expr = convert(iconst(0, CType.INT, il.tok), t, "initializing", il.tok);
                } else {
                    if (il.items.size() > 1) diags.warning(il.items.get(1).value.tok, "excess elements in scalar initializer");
                    var first = il.items.get(0).value;
                    if (first instanceof Ast.InitList) {
                        diags.warning(first.tok, "too many braces around scalar initializer");
                        return initializer(t, first, isStatic, tok);
                    }
                    plan.expr = convert(rv(expr(first)), t, "initializing", first.tok);
                }
                checkStaticInit(plan, isStatic);
                return plan;
            }
            plan.zero = true;
            var cursor = new InitCursor(il.items);
            aggregateInit(plan, t, 0, cursor, true, isStatic);
            if (cursor.i < il.items.size()) {
                var extra = il.items.get(cursor.i);
                diags.warning(extra.value.tok, t.isArray() ? "excess elements in array initializer" : "excess elements in " + (t.isUnion() ? "union" : "struct") + " initializer");
            }
            return plan;
        }
        if (t.isArray()) {
            var e = expr(init);
            if (e.op == Op.STR && isCharArray(t)) {
                stringInit(plan, t, 0, e, init.tok);
                return plan;
            }
            if (t.elem().isArith() || t.elem().isPointer()) {
                diags.error(init.tok, "array initializer must be an initializer list" + (isCharArray(t) ? " or string literal" : ""));
            } else {
                diags.error(init.tok, "array initializer must be an initializer list");
            }
            return plan;
        }
        var raw = expr(init);
        var e = rv(raw);
        if (t.isRecord() && e.type.isRecord() && e.type.rec == t.rec) {
            plan.expr = e;
            checkStaticInit(plan, isStatic);
            return plan;
        }
        hintSource = raw;
        try {
            plan.expr = convert(e, t, "initializing", tok);
        } finally {
            hintSource = null;
        }
        checkStaticInit(plan, isStatic);
        return plan;
    }

    boolean isCharArray(CType t) {
        if (!t.isArray()) return false;
        var e = t.elem().arith();
        return e.k == CType.K.CHAR || e.k == CType.K.SCHAR || e.k == CType.K.UCHAR || e.k == CType.K.CHAR8
            || e.k == CType.K.WCHAR || e.k == CType.K.CHAR16 || e.k == CType.K.CHAR32
            || !cpp && (e.k == CType.K.INT || e.k == CType.K.USHORT || e.k == CType.K.UINT);
    }

    private void stringInit(Ir.Init plan, CType t, long offset, E str, Token tok) {
        var sl = (Ir.StrLit) Objects.requireNonNull(str.ref);
        var units = sl.units;
        var es = t.elem().size();
        if (es != sl.elemSize) {
            diags.error(tok, "initializing wide char array with non-wide string literal");
            return;
        }
        if (t.len >= 0 && units.length > t.len) {
            if (cpp) {
                diags.error(tok, "initializer-string for char array is too long, array size is " + t.len + " but initializer has size " + (units.length + 1) + " (including the null terminating character)");
            } else if (units.length > t.len) {
                diags.warning(tok, "initializer-string for char array is too long");
            }
            units = java.util.Arrays.copyOf(units, (int) t.len);
        }
        var withNul = t.len < 0 || units.length < t.len ? java.util.Arrays.copyOf(units, units.length + 1) : units;
        plan.elems.add(new Ir.Elem(offset, t, null, withNul));
        plan.zero = true;
    }

    private static final class InitCursor {
        final List<Ast.InitItem> items;
        int i;

        InitCursor(List<Ast.InitItem> items) {
            this.items = items;
        }

        boolean done() {
            return i >= items.size();
        }

        Ast.InitItem peek() {
            return items.get(i);
        }
    }

    void aggregateInit(Ir.Init plan, CType t, long offset, InitCursor cur, boolean braced, boolean isStatic) {
        if (t.isArray()) {
            var elem = t.elem();
            var es = elem.size();
            long index = 0;
            long maxIndex = 0;
            while (!cur.done()) {
                var item = cur.peek();
                if (!item.designators.isEmpty()) {
                    if (!braced) return;
                    var des = item.designators.get(0);
                    if (des.index == null) {
                        diags.error(des.tok, "field designator cannot initialize a non-struct, non-union type " + typeStr(t));
                        cur.i++;
                        continue;
                    }
                    var iv = constInt(rv(expr(des.index)));
                    if (iv == null) {
                        diags.error(des.index.tok, "expression is not an integer constant expression");
                        cur.i++;
                        continue;
                    }
                    long hi = iv;
                    if (des.indexHigh != null) {
                        var hv = constInt(rv(expr(des.indexHigh)));
                        if (hv != null) hi = hv;
                    }
                    if (iv < 0 || t.len >= 0 && hi >= t.len) {
                        diags.error(des.index.tok, "array designator index (" + (iv < 0 ? iv : hi) + ") exceeds array bounds (" + t.len + ")");
                        cur.i++;
                        continue;
                    }
                    for (var k = iv; k <= hi; k++) {
                        designatedElement(plan, elem, offset + k * es, item, cur, isStatic, k == hi);
                    }
                    index = hi + 1;
                    maxIndex = Math.max(maxIndex, index);
                    continue;
                }
                if (t.len >= 0 && index >= t.len) {
                    if (!braced) return;
                    return;
                }
                elementInit(plan, elem, offset + index * es, cur, isStatic);
                index++;
                maxIndex = Math.max(maxIndex, index);
            }
            if (t.len < 0) {
                plan.elems.add(new Ir.Elem(offset + Math.max(0, maxIndex - 1) * es, elem, null, null));
                if (maxIndex == 0) plan.elems.remove(plan.elems.size() - 1);
            }
            return;
        }
        if (t.isRecord()) {
            var r = Objects.requireNonNull(t.rec);
            if (!r.complete) {
                diags.error(cur.done() ? null : cur.peek().value.tok, "variable has incomplete type " + typeStr(t));
                cur.i = cur.items.size();
                return;
            }
            var fieldIndex = 0;
            var fields = initFields(r);
            while (!cur.done()) {
                var item = cur.peek();
                if (!item.designators.isEmpty()) {
                    if (!braced) return;
                    var des = item.designators.get(0);
                    if (des.field == null) {
                        diags.error(des.tok, "array designator cannot initialize non-array type " + typeStr(t));
                        cur.i++;
                        continue;
                    }
                    var path = r.findField(des.field);
                    if (path == null) {
                        diags.error(des.tok, "field designator '" + des.field + "' does not refer to any field in type " + typeStr(t));
                        cur.i++;
                        continue;
                    }
                    var f0 = path.get(0);
                    var idx = fields.indexOf(f0);
                    if (path.size() > 1) {
                        var inner = new Ast.InitItem(item.value);
                        var innerDes = new Ast.Designator(des.tok);
                        innerDes.field = des.field;
                        inner.designators.add(innerDes);
                        inner.designators.addAll(item.designators.subList(1, item.designators.size()));
                        var sub = new InitCursor(List.of(inner));
                        aggregateInit(plan, f0.type, offset + f0.offset, sub, true, isStatic);
                        cur.i++;
                    } else {
                        designatedElement(plan, f0.type, offset + f0.offset, item, cur, isStatic, true, f0);
                    }
                    fieldIndex = idx + 1;
                    if (r.isUnion) return;
                    continue;
                }
                if (fieldIndex >= fields.size()) return;
                var f = fields.get(fieldIndex);
                if (f.bitWidth >= 0) {
                    bitfieldInit(plan, f, offset, cur, isStatic);
                } else {
                    elementInit(plan, f.type, offset + f.offset, cur, isStatic);
                }
                fieldIndex++;
                if (r.isUnion) return;
            }
            return;
        }
        if (cur.done()) return;
        elementInit(plan, t, offset, cur, isStatic);
    }

    List<Record.Field> initFields(Record r) {
        var out = new ArrayList<Record.Field>();
        for (var f : r.fields) {
            if (f.bitWidth >= 0 && f.name.isEmpty()) continue;
            out.add(f);
        }
        return out;
    }

    private void designatedElement(Ir.Init plan, CType t, long offset, Ast.InitItem item, InitCursor cur, boolean isStatic, boolean consume) {
        designatedElement(plan, t, offset, item, cur, isStatic, consume, null);
    }

    private void designatedElement(Ir.Init plan, CType t, long offset, Ast.InitItem item, InitCursor cur, boolean isStatic,
                                   boolean consume, Record.@Nullable Field field) {
        if (item.designators.size() > 1) {
            var inner = new Ast.InitItem(item.value);
            inner.designators.addAll(item.designators.subList(1, item.designators.size()));
            var sub = new InitCursor(List.of(inner));
            aggregateInit(plan, t, offset, sub, true, isStatic);
            if (consume) cur.i++;
            return;
        }
        var plain = new Ast.InitItem(item.value);
        var sub = new InitCursor(List.of(plain));
        if (field != null && field.bitWidth >= 0) {
            bitfieldInit(plan, field, offset - field.offset, sub, isStatic);
        } else {
            elementInit(plan, t, offset, sub, isStatic);
        }
        if (consume) cur.i++;
    }

    private void bitfieldInit(Ir.Init plan, Record.Field f, long recordOffset, InitCursor cur, boolean isStatic) {
        var item = cur.peek();
        cur.i++;
        Ast.Expr valueSyntax = item.value;
        if (valueSyntax instanceof Ast.InitList il) {
            if (il.items.isEmpty()) return;
            valueSyntax = il.items.get(0).value;
        }
        var e = convert(rv(expr(valueSyntax)), f.type, "initializing", valueSyntax.tok);
        if (isStatic && !isConstantInit(e)) {
            diags.error(valueSyntax.tok, "initializer element is not a compile-time constant");
        }
        var el = new Ir.Elem(recordOffset + f.offset, f.type, e, null);
        el.bitWidth = f.bitWidth;
        el.bitOffset = f.bitOffset;
        plan.elems.add(el);
    }

    private void elementInit(Ir.Init plan, CType t, long offset, InitCursor cur, boolean isStatic) {
        var item = cur.peek();
        var v = item.value;
        if (v instanceof Ast.InitList il) {
            cur.i++;
            if (t.isScalar()) {
                if (il.items.isEmpty()) {
                    plan.elems.add(new Ir.Elem(offset, t, convert(iconst(0, CType.INT, il.tok), t, "initializing", il.tok), null));
                    return;
                }
                var sub = new InitCursor(il.items);
                elementInit(plan, t, offset, sub, isStatic);
                if (!sub.done()) diags.warning(il.items.get(sub.i).value.tok, "excess elements in scalar initializer");
                return;
            }
            if (cxx != null && t.isRecord() && !cxx.isAggregate(t)) {
                plan.elems.add(new Ir.Elem(offset, t, cxx.constructTemp(t, v, v.tok), null));
                return;
            }
            var sub = new InitCursor(il.items);
            aggregateInit(plan, t, offset, sub, true, isStatic);
            if (!sub.done()) {
                diags.warning(il.items.get(sub.i).value.tok, t.isArray() ? "excess elements in array initializer"
                    : "excess elements in " + (t.isUnion() ? "union" : "struct") + " initializer");
            }
            return;
        }
        if (t.isArray() || t.isRecord()) {
            if (t.isArray()) {
                if (isCharArray(t) && isStringLiteral(v)) {
                    cur.i++;
                    stringInit(plan, t, offset, expr(v), v.tok);
                    return;
                }
                aggregateInit(plan, t, offset, cur, false, isStatic);
                return;
            }
            var e = cxx != null ? expr(v) : rv(expr(v));
            if (e.type.isRecord() && e.type.rec == t.rec) {
                cur.i++;
                if (cxx != null) {
                    plan.elems.add(new Ir.Elem(offset, t, cxx.convertTo(e, t, "initializing", v.tok), null));
                    return;
                }
                if (isStatic) diags.error(v.tok, "initializer element is not a compile-time constant");
                plan.elems.add(new Ir.Elem(offset, t, e, null));
                return;
            }
            if (cxx != null && !cxx.isAggregate(t)) {
                cur.i++;
                plan.elems.add(new Ir.Elem(offset, t, cxx.convertTo(e, t, "initializing", v.tok), null));
                return;
            }
            aggregateInit(plan, t, offset, cur, false, isStatic);
            return;
        }
        cur.i++;
        var e = convert(rv(expr(v)), t, "initializing", v.tok);
        if (isStatic && !isConstantInit(e)) {
            diags.error(v.tok, "initializer element is not a compile-time constant");
        }
        plan.elems.add(new Ir.Elem(offset, t, e, null));
    }

    private boolean isStringLiteral(Ast.Expr e) {
        return e instanceof Ast.StrLit;
    }

    private void checkStaticInit(Ir.Init plan, boolean isStatic) {
        if (!isStatic || plan.expr == null) return;
        if (cpp) return;
        if (!isConstantInit(plan.expr)) {
            diags.error(plan.expr.tok, "initializer element is not a compile-time constant");
        }
    }

    boolean isConstantInit(E e) {
        if (cpp) return true;
        if (e.isConst()) return true;
        if (e.type.isError()) return true;
        return addressConstant(e) != null || e.op == Op.CAST && isConstantInit(Objects.requireNonNull(e.a)) && e.type.size() >= 8;
    }

    static Object @Nullable [] addressConstant(E e) {
        switch (e.op) {
            case ADDR -> {
                var a = Objects.requireNonNull(e.a);
                return lvalueAddress(a);
            }
            case FUNC -> {
                return new Object[]{ e.ref, 0L };
            }
            case CAST -> {
                var a = Objects.requireNonNull(e.a);
                if (e.type.isPointer() || e.type.size() == 8) return addressConstant(a);
                return null;
            }
            case PADD, PSUB -> {
                var base = addressConstant(Objects.requireNonNull(e.a));
                var b = Objects.requireNonNull(e.b);
                if (base == null || b.op != Op.ICONST) return null;
                var es = Math.max(1, e.type.elem().size());
                var off = (long) base[1] + (e.op == Op.PADD ? b.i : -b.i) * es;
                return new Object[]{ base[0], off };
            }
            case STR -> {
                return new Object[]{ e.ref, 0L };
            }
            default -> {
                return null;
            }
        }
    }

    private static Object @Nullable [] lvalueAddress(E a) {
        switch (a.op) {
            case VAR -> {
                var v = (Ir.Var) Objects.requireNonNull(a.ref);
                if (!v.isStatic()) return null;
                return new Object[]{ v, 0L };
            }
            case STR -> {
                return new Object[]{ a.ref, 0L };
            }
            case FUNC -> {
                return new Object[]{ a.ref, 0L };
            }
            case MEMBER -> {
                var base = lvalueAddress(Objects.requireNonNull(a.a));
                if (base == null) return null;
                var f = (Record.Field) Objects.requireNonNull(a.ref);
                return new Object[]{ base[0], (long) base[1] + f.offset };
            }
            case DEREF -> {
                return addressConstant(Objects.requireNonNull(a.a));
            }
            case COMPLIT -> {
                return null;
            }
            default -> {
                return null;
            }
        }
    }

    E iconst(long v, CType t, Token tok) {
        var e = new E(Op.ICONST, t, tok);
        e.i = Fold.normalize(v, t);
        return e;
    }

    E fconst(double v, CType t, Token tok) {
        var e = new E(Op.FCONST, t, tok);
        e.f = t.k == CType.K.FLOAT ? (float) v : v;
        return e;
    }

    E error(Token tok) {
        return new E(Op.ICONST, CType.ERROR, tok);
    }

    E expr(Ast.Expr x) {
        if (cxx != null) {
            var r = cxx.expr(x);
            if (r != null) return r;
        }
        return exprC(x);
    }

    E exprC(Ast.Expr x) {
        if (x instanceof Ast.IntLit il) return intLit(il);
        if (x instanceof Ast.FloatLit fl) {
            var t = fl.lit.suffix == 'f' ? CType.FLOAT : fl.lit.suffix == 'l' ? CType.LDOUBLE : CType.DOUBLE;
            return fconst(fl.lit.value, t, fl.tok);
        }
        if (x instanceof Ast.CharLit cl) return charLit(cl);
        if (x instanceof Ast.StrLit sl) return strLit(sl);
        if (x instanceof Ast.Ident id) return ident(id);
        if (x instanceof Ast.Unary u) return unary(u);
        if (x instanceof Ast.Binary b) return binary(b);
        if (x instanceof Ast.Cond c) return conditional(c);
        if (x instanceof Ast.Call c) return call(c);
        if (x instanceof Ast.Index ix) return index(ix);
        if (x instanceof Ast.Member m) return member(m);
        if (x instanceof Ast.Cast c) return cast(c);
        if (x instanceof Ast.SizeOf so) return sizeOf(so);
        if (x instanceof Ast.CompoundLit cl) return compoundLit(cl);
        if (x instanceof Ast.InitList il) {
            diags.error(il.tok, "expected expression");
            return error(il.tok);
        }
        if (x instanceof Ast.Generic g) return generic(g);
        if (x instanceof Ast.StmtExpr se) return stmtExpr(se);
        if (x instanceof Ast.TypeBuiltin tb) return typeBuiltin(tb);
        if (x instanceof Ast.BoolLit bl) return iconst(bl.value ? 1 : 0, cpp ? CType.BOOL : CType.INT, bl.tok);
        if (x instanceof Ast.NullptrLit nl) return iconst(0, cpp ? CType.NULLPTR : CType.ptr(CType.VOID), nl.tok);
        diags.error(x.tok, "expected expression");
        return error(x.tok);
    }

    private E intLit(Ast.IntLit il) {
        var lit = il.lit;
        var v = lit.value;
        CType t;
        var fitsInt = v >= 0 && v <= Integer.MAX_VALUE;
        var fitsUint = v >= 0 && v <= 0xFFFFFFFFL;
        var fitsLong = v >= 0;
        if (lit.sizeSuffix) {
            t = lit.unsigned ? CType.ULONG : CType.LONG;
        } else if (lit.unsigned) {
            if (lit.longs == 0 && fitsUint) {
                t = CType.UINT;
            } else if (lit.longs <= 1) {
                t = CType.ULONG;
            } else {
                t = CType.ULLONG;
            }
        } else if (lit.decimal) {
            if (lit.longs == 0 && fitsInt) {
                t = CType.INT;
            } else if (lit.longs <= 1 && fitsLong) {
                t = CType.LONG;
            } else if (fitsLong) {
                t = CType.LLONG;
            } else {
                diags.warning(il.tok, "integer literal is too large to be represented in a signed integer type, interpreting as unsigned");
                t = lit.longs == 2 ? CType.ULLONG : CType.ULONG;
            }
        } else {
            if (lit.longs == 0 && fitsInt) {
                t = CType.INT;
            } else if (lit.longs == 0 && fitsUint) {
                t = CType.UINT;
            } else if (lit.longs <= 1 && fitsLong) {
                t = CType.LONG;
            } else if (lit.longs <= 1) {
                t = CType.ULONG;
            } else if (fitsLong) {
                t = CType.LLONG;
            } else {
                t = CType.ULLONG;
            }
        }
        return iconst(v, t, il.tok);
    }

    private E charLit(Ast.CharLit cl) {
        var c = cl.lit;
        CType t = switch (c.prefix) {
            case 'L' -> cpp ? CType.WCHAR : CType.INT;
            case 'u' -> cpp ? CType.CHAR16 : CType.USHORT;
            case 'U' -> cpp ? CType.CHAR32 : CType.UINT;
            case '8' -> cpp ? CType.CHAR8 : CType.UCHAR;
            default -> cpp && !c.multi ? CType.CHAR : CType.INT;
        };
        if (c.multi && c.prefix == 0) diags.warning(cl.tok, "multi-character character constant");
        return iconst(c.value, t, cl.tok);
    }

    E strLit(Ast.StrLit sl) {
        int elemSize;
        CType elem;
        switch (sl.prefix) {
            case 'L' -> {
                elemSize = 4;
                elem = cpp ? CType.WCHAR : CType.INT;
            }
            case 'u' -> {
                elemSize = 2;
                elem = cpp ? CType.CHAR16 : CType.USHORT;
            }
            case 'U' -> {
                elemSize = 4;
                elem = cpp ? CType.CHAR32 : CType.UINT;
            }
            case '8' -> {
                elemSize = 1;
                elem = cpp ? CType.CHAR8 : CType.CHAR;
            }
            default -> {
                elemSize = 1;
                elem = CType.CHAR;
            }
        }
        var lit = stringLiteral(sl.units, elemSize);
        var t = CType.array(cpp ? elem.withConst() : elem, sl.units.length + 1L);
        var e = new E(Op.STR, t, sl.tok);
        e.ref = lit;
        e.lvalue = true;
        if (sl.udSuffix != null && cxx != null) return cxx.stringUdl(e, sl);
        return e;
    }

    Ir.StrLit stringLiteral(long[] units, int elemSize) {
        var key = new StringBuilder().append(elemSize).append(':');
        for (var u : units) key.append((char) (u & 0xFFFF)).append(u > 0xFFFF ? '+' : ',');
        var k = key.toString();
        var existing = stringPool.get(k);
        if (existing != null) return existing;
        var lit = new Ir.StrLit(units, elemSize, strings.size());
        strings.add(lit);
        stringPool.put(k, lit);
        return lit;
    }

    E ident(Ast.Ident id) {
        var name = id.name.id();
        var tok = id.name.tok;
        var o = lookup(name);
        if (o == null) {
            if (name.equals("__func__") || name.equals("__FUNCTION__") || name.equals("__PRETTY_FUNCTION__")) {
                var fname = fn == null ? "" : name.equals("__PRETTY_FUNCTION__") && cxx != null ? cxx.prettyFunction(fn) : fn.name;
                var units = new long[fname.length()];
                for (var i = 0; i < units.length; i++) units[i] = fname.charAt(i);
                var lit = stringLiteral(units, 1);
                var e = new E(Op.STR, CType.array(CType.CHAR.withConst(), units.length + 1L), tok);
                e.ref = lit;
                e.lvalue = true;
                return e;
            }
            if (Builtins.has(name)) {
                var f = builtinFunc(name, tok);
                var e = new E(Op.FUNC, f.type, tok);
                e.ref = f;
                return e;
            }
            if (!diags.lenient) diags.error(tok, "use of undeclared identifier '" + name + "'");
            return error(tok);
        }
        return entityRef(o, tok, name);
    }

    E entityRef(Object o, Token tok, String name) {
        if (o instanceof Ir.Var v) {
            v.uses++;
            v.used = true;
            var e = new E(Op.VAR, v.type, tok);
            e.ref = v;
            e.lvalue = true;
            return e;
        }
        if (o instanceof Ir.Func f) {
            useFunc(f, tok);
            var e = new E(Op.FUNC, f.type, tok);
            e.ref = f;
            return e;
        }
        if (o instanceof EnumInfo.Const k) {
            return iconst(k.value, k.type, tok);
        }
        if (o instanceof Scope.Typedef) {
            diags.error(tok, "unexpected type name '" + name + "': expected expression");
            return error(tok);
        }
        diags.error(tok, "unexpected type name '" + name + "': expected expression");
        return error(tok);
    }

    void useFunc(Ir.Func f, Token tok) {
        if (unevaluated > 0) return;
        f.used = true;
        if (fn != null && !fn.calls.contains(f)) fn.calls.add(f);
        if (f.system && !f.defined && f.runtime == null) f.runtime = f.name;
        if (!f.defined && f.runtime == null && !undefinedUses.containsKey(f)) undefinedUses.put(f, tok);
    }

    private final Map<String, Ir.Func> builtinFuncs = new HashMap<>();

    Ir.Func builtinFunc(String name, Token tok) {
        var f = builtinFuncs.get(name);
        if (f != null) return f;
        var proto = Objects.requireNonNull(Builtins.PROTOS.get(name));
        CType type;
        if (proto.contains("(...)")) {
            var ret = proto.substring(0, proto.indexOf('(')).trim();
            type = CType.func(simpleType(ret), List.of(), true, false);
        } else {
            var tn = Parser.parseTypeString(proto, new Diags(), cpp);
            var oldScope = scope;
            scope = global;
            try {
                type = typeName(tn);
            } finally {
                scope = oldScope;
            }
        }
        f = new Ir.Func(name, type, tok);
        f.runtime = name;
        f.system = true;
        builtinFuncs.put(name, f);
        return f;
    }

    private CType simpleType(String s) {
        return switch (s) {
            case "void" -> CType.VOID;
            case "int" -> CType.INT;
            case "_Bool" -> cpp ? CType.BOOL : CType.BOOL;
            case "long" -> CType.LONG;
            case "void *" -> CType.ptr(CType.VOID);
            default -> CType.INT;
        };
    }

    E rv(E e) {
        if (e.type.isArray()) {
            var d = new E(Op.ADDR, CType.ptr(e.type.elem()), e.tok);
            d.a = e;
            d.implicit = true;
            return d;
        }
        if (e.type.isFunc() && e.op == Op.FUNC) {
            var f = (Ir.Func) Objects.requireNonNull(e.ref);
            if (unevaluated == 0) f.addrTaken = true;
            var d = new E(Op.ADDR, CType.ptr(e.type), e.tok);
            d.a = e;
            d.implicit = true;
            return d;
        }
        if (e.type.isRef() && cxx != null) return cxx.derefRef(e);
        if (!e.lvalue) return e;
        var r = new E(e.op, e.type.unqual(), e.tok);
        copyInto(e, r);
        r.lvalue = false;
        return r;
    }

    static void copyInto(E from, E to) {
        to.a = from.a;
        to.b = from.b;
        to.c = from.c;
        to.args = from.args;
        to.i = from.i;
        to.f = from.f;
        to.ref = from.ref;
        to.s = from.s;
        to.t2 = from.t2;
        to.s2 = from.s2;
    }

    E promote(E e) {
        var t = e.type.arith();
        if (!t.isInteger()) return e;
        if (e.type.k == CType.K.ENUM) {
            var u = Objects.requireNonNull(e.type.en).underlying;
            if (u.rank() < CType.INT.rank()) return castTo(e, CType.INT);
            return castTo(e, u);
        }
        if (t.rank() < CType.INT.rank() || t.k == CType.K.WCHAR || t.k == CType.K.CHAR16 || t.k == CType.K.CHAR32) {
            if (t.k == CType.K.CHAR32) return castTo(e, CType.UINT);
            if (t.k == CType.K.WCHAR) return castTo(e, CType.INT);
            return castTo(e, CType.INT);
        }
        return e;
    }

    CType promoted(CType t) {
        var a = t.arith();
        if (!a.isInteger()) return t.unqual();
        if (a.rank() < CType.INT.rank() || a.k == CType.K.WCHAR || a.k == CType.K.CHAR16) return CType.INT;
        if (a.k == CType.K.CHAR32) return CType.UINT;
        return a.unqual();
    }

    CType usual(CType a, CType b) {
        a = a.arith().unqual().noAlias();
        b = b.arith().unqual().noAlias();
        if (a.isError() || b.isError()) return CType.ERROR;
        if (a.k == CType.K.LDOUBLE || b.k == CType.K.LDOUBLE) return CType.LDOUBLE;
        if (a.k == CType.K.DOUBLE || b.k == CType.K.DOUBLE) return CType.DOUBLE;
        if (a.k == CType.K.FLOAT || b.k == CType.K.FLOAT) return CType.FLOAT;
        a = promoted(a);
        b = promoted(b);
        if (a.equals(b)) return a;
        if (a.isSigned() == b.isSigned()) return a.rank() >= b.rank() ? a : b;
        var u = a.isUnsigned() ? a : b;
        var s = a.isUnsigned() ? b : a;
        if (u.rank() >= s.rank()) return u;
        if (s.size() > u.size()) return s;
        return s.toUnsigned();
    }

    E castTo(E e, CType t) {
        var target = t.unqual();
        var from = e.type;
        if (from.unqual().noAlias().equals(target.noAlias()) && !(from.isRecord())) {
            if (e.type.alias != null && !target.equals(e.type)) {
                var c = new E(e.op, target, e.tok);
                copyInto(e, c);
                c.lvalue = e.lvalue;
                return c;
            }
            return e;
        }
        if (target.isVoid()) {
            var c = new E(Op.CAST, CType.VOID, e.tok);
            c.a = e;
            return c;
        }
        if (e.op == Op.ICONST && !from.isError()) {
            if (target.isInteger() || target.isPointer() || target.k == CType.K.NULLPTR) {
                if (target.k == CType.K.BOOL) return iconst(e.i != 0 ? 1 : 0, target, e.tok);
                return iconst(e.i, target, e.tok);
            }
            if (target.isFloat()) return fconst(Fold.toDouble(e.i, from), target, e.tok);
        }
        if (e.op == Op.FCONST) {
            if (target.isFloat()) return fconst(e.f, target, e.tok);
            if (target.isInteger()) {
                if (target.k == CType.K.BOOL) return iconst(e.f != 0 || Double.isNaN(e.f) ? 1 : 0, target, e.tok);
                return iconst(Fold.fromDouble(e.f, target), target, e.tok);
            }
        }
        var c = new E(Op.CAST, target, e.tok);
        c.a = e;
        c.implicit = true;
        return c;
    }

    boolean isNullConstant(E e) {
        if (e.type.k == CType.K.NULLPTR) return true;
        if (e.op == Op.ICONST && e.type.isInteger() && e.i == 0) return true;
        if (e.op == Op.CAST && e.type.isPointer() && e.type.elem().isVoid() && e.a != null && e.a.op == Op.ICONST && e.a.i == 0) {
            return !cpp;
        }
        return e.op == Op.ICONST && e.type.isPointer() && e.i == 0 && !cpp;
    }

    E convert(E e, CType to, @Nullable String context, Token tok) {
        if (cxx != null) return cxx.convertTo(e, to, context, tok);
        return convertC(e, to, context, tok);
    }

    E convertC(E e, CType to, @Nullable String context, Token tok) {
        var from = e.type;
        if (from.isError() || to.isError()) return castTo(e, to.isError() ? from : to);
        var t = to.unqual();
        if (t.isArith() && from.isArith()) {
            if (context != null) checkConstantRange(e, t, tok);
            return castTo(e, t);
        }
        if (t.k == CType.K.BOOL && (from.isPointer() || from.k == CType.K.NULLPTR)) return castTo(e, t);
        if (t.isPointer()) {
            if (isNullConstant(e)) return castTo(e, t);
            if (from.isPointer()) {
                checkPointerAssign(from, t, context, tok);
                return castTo(e, t);
            }
            if (from.isInteger()) {
                if (context != null) {
                    var hint = "";
                    var src = hintSource;
                    if (src != null && src.lvalue && compatible(src.type.unqual(), t.elem().unqual())) hint = "; take the address with &";
                    diags.error(tok, "incompatible integer to pointer conversion " + contextPhrase(context, t, from) + hint);
                }
                return castTo(e, t);
            }
        }
        if (t.isInteger() && from.isPointer()) {
            if (context != null) {
                var hint = "";
                var src = hintSource;
                if (src != null && src.op == Op.ADDR && !src.implicit) hint = "; remove &";
                diags.error(tok, "incompatible pointer to integer conversion " + contextPhrase(context, t, from) + hint);
            }
            return castTo(e, t);
        }
        if (t.isRecord() && from.isRecord()) {
            if (t.rec == from.rec) return e;
        }
        if (context != null) {
            diags.error(tok, incompatible(context, t, from));
        }
        return error(tok);
    }

    private void checkConstantRange(E e, CType t, Token tok) {
        if (e.op != Op.ICONST || !t.isInteger() || t.k == CType.K.BOOL) return;
        var from = e.type;
        if (from.isError()) return;
        var v = e.i;
        var nv = Fold.normalize(v, t);
        if (nv != v && !(Fold.isUnsigned64(from) && t.bits() == 64) && !(from.isUnsigned() && t.isSigned() && t.bits() == from.bits())) {
            if (from.isSigned() && v < 0 && t.isUnsigned()) return;
            diags.warning(tok, "implicit conversion from " + typeStr(from) + " to " + typeStr(t) + " changes value from "
                + Fold.text(v, from) + " to " + Fold.text(nv, t));
        }
    }

    String contextPhrase(String context, CType to, CType from) {
        return switch (context) {
            case "assigning" -> "assigning to " + typeStr(to) + " from " + typeStr(from);
            case "initializing" -> "initializing " + typeStr(to) + " with an expression of type " + typeStr(from);
            case "passing" -> "passing " + typeStr(from) + " to parameter of type " + typeStr(to);
            case "returning" -> "returning " + typeStr(from) + " from a function with result type " + typeStr(to);
            default -> "converting " + typeStr(from) + " to " + typeStr(to);
        };
    }

    String incompatible(String context, CType to, CType from) {
        return switch (context) {
            case "assigning" -> "assigning to " + typeStr(to) + " from incompatible type " + typeStr(from);
            case "initializing" -> "initializing " + typeStr(to) + " with an expression of incompatible type " + typeStr(from);
            case "passing" -> "passing " + typeStr(from) + " to parameter of incompatible type " + typeStr(to);
            case "returning" -> "returning " + typeStr(from) + " from a function with incompatible result type " + typeStr(to);
            default -> "cannot convert " + typeStr(from) + " to " + typeStr(to);
        };
    }

    private void checkPointerAssign(CType from, CType to, @Nullable String context, Token tok) {
        if (context == null) return;
        var fe = from.elem();
        var te = to.elem();
        if (fe.isVoid() || te.isVoid()) {
            if (fe.cnst && !te.cnst) {
                diags.warning(tok, contextPhrase(context, to, from).replaceFirst("^", "") + " discards qualifiers");
            }
            return;
        }
        if (!compatible(fe.unqual(), te.unqual())) {
            if (fe.isFunc() || te.isFunc()) {
                diags.error(tok, "incompatible function pointer types " + contextPhrase(context, to, from));
            } else if (fe.isInteger() && te.isInteger() && fe.size() == te.size()) {
                diags.warning(tok, contextPhrase(context, to, from) + " converts between pointers to integer types with different sign");
            } else {
                diags.warning(tok, "incompatible pointer types " + contextPhrase(context, to, from));
            }
            return;
        }
        if (fe.cnst && !te.cnst || fe.vol && !te.vol) {
            diags.warning(tok, contextPhrase(context, to, from) + " discards qualifiers");
        }
    }

    E unary(Ast.Unary u) {
        var tok = u.tok;
        switch (u.op) {
            case "&" -> {
                var e = expr(u.e);
                return addressOf(e, tok, u.e);
            }
            case "*" -> {
                var e = rv(expr(u.e));
                return deref(e, tok);
            }
            case "+", "-" -> {
                var e = rv(expr(u.e));
                if (!e.type.isArith()) {
                    if (!e.type.isError()) {
                        diags.error(tok, "invalid argument type " + typeStr(e.type) + " to unary expression");
                    }
                    return error(tok);
                }
                e = promote(e);
                if (u.op.equals("+")) return e;
                return arith(Op.NEG, e, null, e.type, tok);
            }
            case "~" -> {
                var e = rv(expr(u.e));
                if (!e.type.isInteger()) {
                    if (!e.type.isError()) {
                        diags.error(tok, "invalid argument type " + typeStr(e.type) + " to unary expression");
                    }
                    return error(tok);
                }
                e = promote(e);
                return arith(Op.BNOT, e, null, e.type, tok);
            }
            case "!" -> {
                var e = rv(expr(u.e));
                if (!e.type.isScalar()) {
                    if (cxx != null && e.type.isRecord()) {
                        e = cxx.contextualBool(e, tok);
                    } else if (!e.type.isError()) {
                        diags.error(tok, "invalid argument type " + typeStr(e.type) + " to unary expression");
                        return error(tok);
                    }
                }
                var t = cpp ? CType.BOOL : CType.INT;
                if (e.op == Op.ICONST) return iconst(e.i == 0 ? 1 : 0, t, tok);
                if (e.op == Op.FCONST) return iconst(e.f == 0 ? 1 : 0, t, tok);
                var r = new E(Op.NOT, t, tok);
                r.a = e;
                return r;
            }
            case "++", "--" -> {
                var e = expr(u.e);
                return incDec(e, u.op.equals("++"), u.postfix, tok);
            }
            case "&&" -> {
                diags.error(tok, "address of label is not supported");
                return error(tok);
            }
            default -> {
                diags.error(tok, "unsupported operator '" + u.op + "'");
                return error(tok);
            }
        }
    }

    E addressOf(E e, Token tok, Ast.@Nullable Expr syntax) {
        if (cxx != null) e = cxx.ex.lvalueOf(e);
        if (e.type.isError()) return e;
        if (e.op == Op.FUNC) {
            var f = (Ir.Func) Objects.requireNonNull(e.ref);
            if (unevaluated == 0) f.addrTaken = true;
            var r = new E(Op.ADDR, CType.ptr(e.type), tok);
            r.a = e;
            return r;
        }
        if (!e.lvalue) {
            if (cxx != null && e.type.isRecord() && e.op == Op.TEMP) {
                diags.error(tok, "taking the address of a temporary object of type " + typeStr(e.type));
                return error(tok);
            }
            diags.error(tok, "cannot take the address of an rvalue of type " + typeStr(e.type));
            return error(tok);
        }
        if (e.op == Op.MEMBER && e.ref instanceof Record.Field f && f.bitWidth >= 0) {
            diags.error(tok, "address of bit-field requested");
            return error(tok);
        }
        if (e.op == Op.VAR) {
            var v = (Ir.Var) Objects.requireNonNull(e.ref);
            if (unevaluated == 0) markAddressTaken(v);
        } else {
            markAddressTakenIn(e);
        }
        var r = new E(Op.ADDR, CType.ptr(e.type), tok);
        r.a = e;
        return r;
    }

    void markAddressTaken(Ir.Var v) {
        v.addrTaken = true;
    }

    void markAddressTakenIn(E e) {
        var x = e;
        while (x != null) {
            if (x.op == Op.VAR) {
                markAddressTaken((Ir.Var) Objects.requireNonNull(x.ref));
                return;
            }
            if (x.op == Op.MEMBER) {
                x = x.a;
                continue;
            }
            return;
        }
    }

    E deref(E e, Token tok) {
        if (e.type.isError()) return e;
        if (!e.type.isPointer()) {
            diags.error(tok, "indirection requires pointer operand (" + typeStr(e.type) + " invalid)");
            return error(tok);
        }
        var elem = e.type.elem();
        if (elem.isFunc()) {
            return e;
        }
        var r = new E(Op.DEREF, elem, tok);
        r.a = e;
        r.lvalue = true;
        if (elem.isVoid() && unevaluated == 0) {
            if (cpp) {
                diags.error(tok, "indirection not permitted on operand of type " + typeStr(e.type));
            } else {
                diags.warning(tok, "ISO C does not allow indirection on operand of type " + typeStr(e.type));
            }
        }
        return r;
    }

    boolean modifiable(E e, Token tok, String what) {
        if (e.type.isError()) return false;
        if (!e.lvalue) {
            diags.error(tok, "expression is not assignable");
            return false;
        }
        if (e.type.isArray()) {
            diags.error(tok, "array type " + typeStr(e.type) + " is not assignable");
            return false;
        }
        if (e.type.cnst || e.op == Op.STR) {
            if (e.op == Op.VAR) {
                var v = (Ir.Var) Objects.requireNonNull(e.ref);
                diags.error(tok, "cannot assign to variable '" + v.name + "' with const-qualified type " + typeStr(e.type));
            } else if (e.op == Op.MEMBER && e.ref instanceof Record.Field f && f.owner.lambda) {
                diags.error(tok, "cannot assign to a variable captured by copy in a non-mutable lambda");
            } else if (e.op == Op.MEMBER && e.ref instanceof Record.Field f) {
                diags.error(tok, "cannot assign to non-static data member '" + f.name + "' with const-qualified type " + typeStr(e.type));
            } else {
                diags.error(tok, "read-only variable is not assignable");
            }
            return false;
        }
        if (e.type.isRecord() && hasConstMember(Objects.requireNonNull(e.type.rec))) {
            diags.error(tok, "cannot assign to variable with const-qualified member");
            return false;
        }
        if (e.op == Op.VAR) ((Ir.Var) Objects.requireNonNull(e.ref)).assigned = true;
        return true;
    }

    private boolean hasConstMember(Record r) {
        for (var f : r.fields) {
            if (f.type.cnst) return true;
            if (f.type.isRecord() && f.type.rec != null && hasConstMember(f.type.rec)) return true;
        }
        return false;
    }

    E incDec(E e, boolean inc, boolean post, Token tok) {
        if (cxx != null) e = cxx.ex.lvalueOf(e);
        if (cxx != null && e.type.isRecord()) return cxx.overloadedIncDec(e, inc, post, tok);
        if (e.type.isError()) return e;
        if (!e.type.isArith() && !e.type.isPointer()) {
            diags.error(tok, "cannot " + (inc ? "increment" : "decrement") + " value of type " + typeStr(e.type));
            return error(tok);
        }
        if (!modifiable(e, tok, inc ? "increment" : "decrement")) return error(tok);
        if (e.type.isPointer() && !e.type.elem().isComplete() && !e.type.elem().isVoid()) {
            diags.error(tok, "arithmetic on a pointer to an incomplete type " + typeStr(e.type.elem()));
        }
        if (cpp && e.type.k == CType.K.BOOL && !inc) {
            diags.error(tok, "cannot decrement expression of type bool");
        }
        var op = inc ? post ? Op.POSTINC : Op.PREINC : post ? Op.POSTDEC : Op.PREDEC;
        var r = new E(op, e.type.unqual(), tok);
        r.a = e;
        r.lvalue = cpp && !post;
        return r;
    }

    static @Nullable Op binOp(String op) {
        return switch (op) {
            case "+" -> Op.ADD;
            case "-" -> Op.SUB;
            case "*" -> Op.MUL;
            case "/" -> Op.DIV;
            case "%" -> Op.MOD;
            case "<<" -> Op.SHL;
            case ">>" -> Op.SHR;
            case "&" -> Op.AND;
            case "|" -> Op.OR;
            case "^" -> Op.XOR;
            case "==" -> Op.EQ;
            case "!=" -> Op.NE;
            case "<" -> Op.LT;
            case "<=" -> Op.LE;
            case ">" -> Op.GT;
            case ">=" -> Op.GE;
            case "&&" -> Op.LAND;
            case "||" -> Op.LOR;
            default -> null;
        };
    }

    E binary(Ast.Binary b) {
        var tok = b.tok;
        switch (b.op) {
            case "," -> {
                var l = expr(b.l);
                var r = expr(b.r);
                var e = new E(Op.COMMA, r.type, tok);
                e.a = rvForEffect(l);
                e.b = r;
                e.lvalue = cpp && r.lvalue;
                if (!cpp) {
                    var rr = rv(r);
                    e.b = rr;
                    e.type = rr.type;
                }
                return e;
            }
            case "=" -> {
                var l = expr(b.l);
                if (cxx != null && (l.type.isRecord() || l.type.isRef() && l.type.elem().isRecord())) return cxx.assignRecord(l, b.r, tok);
                var r = rv(expr(b.r));
                return assign(l, r, tok);
            }
            case "+=", "-=", "*=", "/=", "%=", "<<=", ">>=", "&=", "|=", "^=" -> {
                var l = expr(b.l);
                var r = rv(expr(b.r));
                if (cxx != null && (l.type.isRecord() || r.type.isRecord())) return cxx.overloadedBinary(b.op, l, r, tok);
                return compoundAssign(b.op.substring(0, b.op.length() - 1), l, r, tok);
            }
            default -> {
                var l = expr(b.l);
                var r = expr(b.r);
                return binaryOp(b.op, l, r, tok);
            }
        }
    }

    E rvForEffect(E e) {
        if (e.type.isRecord() || e.type.isArray()) return e;
        return rv(e);
    }

    E binaryOp(String op, E l, E r, Token tok) {
        if (cxx != null) {
            var o = cxx.maybeOverloadedBinary(op, l, r, tok);
            if (o != null) return o;
        }
        var lv = rv(l);
        var rvv = rv(r);
        var o = Objects.requireNonNull(binOp(op));
        return arithBinary(o, op, lv, rvv, tok);
    }

    E arithBinary(Op o, String op, E l, E r, Token tok) {
        if (l.type.isError() || r.type.isError()) return error(tok);
        switch (o) {
            case LAND, LOR -> {
                var lc = toCondition(l, l.tok);
                var rc = toCondition(r, r.tok);
                var t = cpp ? CType.BOOL : CType.INT;
                if (lc.op == Op.ICONST && rc.op == Op.ICONST) {
                    var lb = lc.i != 0;
                    var rb = rc.i != 0;
                    return iconst(o == Op.LAND ? lb && rb ? 1 : 0 : lb || rb ? 1 : 0, t, tok);
                }
                var e = new E(o, t, tok);
                e.a = lc;
                e.b = rc;
                return e;
            }
            case ADD, SUB -> {
                if (l.type.isPointer() && r.type.isInteger()) return pointerArith(o, l, r, tok);
                if (o == Op.ADD && l.type.isInteger() && r.type.isPointer()) return pointerArith(o, r, l, tok);
                if (o == Op.SUB && l.type.isPointer() && r.type.isPointer()) {
                    if (!compatible(l.type.elem().unqual(), r.type.elem().unqual())) {
                        diags.error(tok, "'" + l.type.str(false, cpp) + "' and '" + r.type.str(false, cpp) + "' are not pointers to compatible types");
                        return error(tok);
                    }
                    var e = new E(Op.PDIFF, CType.LONG.withAlias("ptrdiff_t"), tok);
                    e.a = l;
                    e.b = r;
                    return e;
                }
            }
            case EQ, NE, LT, LE, GT, GE -> {
                return comparison(o, op, l, r, tok);
            }
            default -> {
            }
        }
        var needInt = o == Op.MOD || o == Op.SHL || o == Op.SHR || o == Op.AND || o == Op.OR || o == Op.XOR;
        if (!l.type.isArith() || !r.type.isArith() || needInt && (!l.type.isInteger() || !r.type.isInteger())) {
            diags.error(tok, "invalid operands to binary expression (" + typeStr(l.type) + " and " + typeStr(r.type) + ")");
            return error(tok);
        }
        if (o == Op.SHL || o == Op.SHR) {
            var lp = promote(l);
            var rp = promote(r);
            if (rp.op == Op.ICONST) {
                var sh = rp.i;
                if (Fold.isUnsigned64(rp.type) ? sh < 0 || sh >= lp.type.bits() : sh < 0) {
                    diags.warning(rp.tok, "shift count is negative");
                } else if (sh >= lp.type.bits()) {
                    diags.warning(rp.tok, "shift count >= width of type");
                }
            }
            return arith(o, lp, rp, lp.type, tok);
        }
        var t = usual(l.type, r.type);
        var lc = castTo(l, t);
        var rc = castTo(r, t);
        if ((o == Op.DIV || o == Op.MOD) && t.isInteger() && rc.op == Op.ICONST && rc.i == 0 && unevaluated == 0) {
            diags.warning(rc.tok, (o == Op.DIV ? "division" : "remainder") + " by zero is undefined");
        }
        return arith(o, lc, rc, t, tok);
    }

    E arith(Op o, E a, @Nullable E b, CType t, Token tok) {
        if (t.isError()) return error(tok);
        if (b == null) {
            if (a.op == Op.ICONST && t.isInteger()) {
                if (o == Op.NEG) return iconst(-a.i, t, tok);
                if (o == Op.BNOT) return iconst(~a.i, t, tok);
            }
            if (a.op == Op.FCONST && o == Op.NEG) return fconst(-a.f, t, tok);
            var e = new E(o, t, tok);
            e.a = a;
            return e;
        }
        if (a.op == Op.ICONST && b.op == Op.ICONST && t.isInteger()) {
            var v = Fold.binary(o, a.i, b.i, t);
            if (v != null) return iconst(v, t, tok);
        }
        if (a.op == Op.FCONST && b.op == Op.FCONST && t.isFloat()) {
            double v;
            switch (o) {
                case ADD -> v = a.f + b.f;
                case SUB -> v = a.f - b.f;
                case MUL -> v = a.f * b.f;
                case DIV -> v = a.f / b.f;
                default -> v = Double.NaN;
            }
            if (o == Op.ADD || o == Op.SUB || o == Op.MUL || o == Op.DIV) {
                return fconst(v, t, tok);
            }
        }
        var e = new E(o, t, tok);
        e.a = a;
        e.b = b;
        return e;
    }

    private E pointerArith(Op o, E ptr, E idx, Token tok) {
        var elem = ptr.type.elem();
        if (elem.isFunc()) {
            diags.warning(tok, "arithmetic on a pointer to the function type " + typeStr(elem) + " is a GNU extension");
        } else if (!elem.isComplete() && !elem.isVoid()) {
            diags.error(tok, "arithmetic on a pointer to an incomplete type " + typeStr(elem));
            return error(tok);
        }
        var i = castTo(promote(idx), CType.LONG);
        var e = new E(o == Op.ADD ? Op.PADD : Op.PSUB, ptr.type.unqual(), tok);
        e.a = ptr;
        e.b = i;
        return e;
    }

    private E comparison(Op o, String op, E l, E r, Token tok) {
        var t = cpp ? CType.BOOL : CType.INT;
        if (l.type.isArith() && r.type.isArith()) {
            var ct = usual(l.type, r.type);
            var lc = castTo(l, ct);
            var rc = castTo(r, ct);
            if (lc.op == Op.ICONST && rc.op == Op.ICONST) {
                var c = Fold.compare(lc.i, rc.i, ct);
                return iconst(cmpResult(o, c) ? 1 : 0, t, tok);
            }
            if (lc.op == Op.FCONST && rc.op == Op.FCONST) {
                var x = lc.f;
                var y = rc.f;
                var res = switch (o) {
                    case EQ -> x == y;
                    case NE -> x != y;
                    case LT -> x < y;
                    case LE -> x <= y;
                    case GT -> x > y;
                    default -> x >= y;
                };
                return iconst(res ? 1 : 0, t, tok);
            }
            var e = new E(o, t, tok);
            e.a = lc;
            e.b = rc;
            return e;
        }
        var lp = l.type.isPointer() || l.type.k == CType.K.NULLPTR;
        var rp = r.type.isPointer() || r.type.k == CType.K.NULLPTR;
        if (lp || rp) {
            if (lp && rp) {
                if (l.type.isPointer() && r.type.isPointer()) {
                    var le = l.type.elem().unqual();
                    var re = r.type.elem().unqual();
                    if (!le.isVoid() && !re.isVoid() && !compatible(le, re) && !isNullConstant(l) && !isNullConstant(r)) {
                        if (cxx == null || !cxx.relatedClasses(le, re)) {
                            if (cpp) {
                                diags.error(tok, "comparison of distinct pointer types (" + typeStr(l.type) + " and " + typeStr(r.type) + ")");
                                return error(tok);
                            }
                            diags.warning(tok, "comparison of distinct pointer types (" + typeStr(l.type) + " and " + typeStr(r.type) + ")");
                        }
                    }
                }
            } else {
                var other = lp ? r : l;
                if (!isNullConstant(other)) {
                    if (other.type.isInteger()) {
                        if (cpp) {
                            diags.error(tok, "comparison between pointer and integer (" + typeStr(l.type) + " and " + typeStr(r.type) + ")");
                            return error(tok);
                        }
                        diags.warning(tok, "comparison between pointer and integer (" + typeStr(l.type) + " and " + typeStr(r.type) + ")");
                    } else {
                        diags.error(tok, "invalid operands to binary expression (" + typeStr(l.type) + " and " + typeStr(r.type) + ")");
                        return error(tok);
                    }
                }
            }
            var e = new E(o, t, tok);
            e.a = l.type.isPointer() ? l : castTo(l, CType.ptr(CType.VOID));
            e.b = r.type.isPointer() ? r : castTo(r, CType.ptr(CType.VOID));
            return e;
        }
        if (l.type.k == CType.K.MEMPTR || r.type.k == CType.K.MEMPTR) {
            var e = new E(o, t, tok);
            e.a = l;
            e.b = r;
            return e;
        }
        diags.error(tok, "invalid operands to binary expression (" + typeStr(l.type) + " and " + typeStr(r.type) + ")");
        return error(tok);
    }

    static boolean cmpResult(Op o, int c) {
        return switch (o) {
            case EQ -> c == 0;
            case NE -> c != 0;
            case LT -> c < 0;
            case LE -> c <= 0;
            case GT -> c > 0;
            default -> c >= 0;
        };
    }

    E assign(E l, E r, Token tok) {
        if (cxx != null) l = cxx.ex.lvalueOf(l);
        if (l.type.isError() || r.type.isError()) return error(tok);
        if (!modifiable(l, tok, "assign")) return error(tok);
        var lt = l.type;
        if (lt.isRecord()) {
            if (!r.type.isRecord() || r.type.rec != lt.rec) {
                diags.error(tok, incompatible("assigning", lt.unqual(), r.type));
                return error(tok);
            }
            var e = new E(Op.ASSIGN, lt.unqual(), tok);
            e.a = l;
            e.b = r;
            e.lvalue = cpp;
            return e;
        }
        var cv = convert(r, lt.unqual(), "assigning", r.tok);
        var e = new E(Op.ASSIGN, lt.unqual(), tok);
        e.a = l;
        e.b = cv;
        e.lvalue = cpp;
        return e;
    }

    E compoundAssign(String op, E l, E r, Token tok) {
        if (cxx != null) l = cxx.ex.lvalueOf(l);
        if (l.type.isError() || r.type.isError()) return error(tok);
        if (!modifiable(l, tok, "assign")) return error(tok);
        var o = Objects.requireNonNull(binOp(op));
        var lt = l.type.unqual();
        if ((o == Op.ADD || o == Op.SUB) && lt.isPointer()) {
            if (!r.type.isInteger()) {
                diags.error(tok, "invalid operands to binary expression (" + typeStr(l.type) + " and " + typeStr(r.type) + ")");
                return error(tok);
            }
            var e = new E(Op.CASSIGN, lt, tok);
            e.a = l;
            e.b = castTo(promote(r), CType.LONG);
            e.s = op;
            e.t2 = lt;
            e.lvalue = cpp;
            return e;
        }
        var needInt = o == Op.MOD || o == Op.SHL || o == Op.SHR || o == Op.AND || o == Op.OR || o == Op.XOR;
        if (!lt.isArith() || !r.type.isArith() || needInt && (!lt.isInteger() || !r.type.isInteger())) {
            diags.error(tok, "invalid operands to binary expression (" + typeStr(l.type) + " and " + typeStr(r.type) + ")");
            return error(tok);
        }
        CType ct;
        E rc;
        if (o == Op.SHL || o == Op.SHR) {
            ct = promoted(lt);
            rc = promote(r);
        } else {
            ct = usual(lt, r.type);
            rc = castTo(r, ct);
        }
        var e = new E(Op.CASSIGN, lt, tok);
        e.a = l;
        e.b = rc;
        e.s = op;
        e.t2 = ct;
        e.lvalue = cpp;
        return e;
    }

    E conditional(Ast.Cond c) {
        var cond = toCondition(rv(expr(c.c)), c.c.tok);
        if (c.a == null) {
            var cv = rv(expr(c.c));
            var b = rv(expr(c.b));
            return condResult(cond, cv, b, c.tok);
        }
        var a = expr(c.a);
        var b = expr(c.b);
        if (cxx != null) return cxx.conditional(cond, a, b, c.tok);
        return condResult(cond, rv(a), rv(b), c.tok);
    }

    E condResult(E cond, E a, E b, Token tok) {
        CType t;
        var at = a.type;
        var bt = b.type;
        if (at.isError() || bt.isError()) return error(tok);
        if (at.isArith() && bt.isArith()) {
            t = usual(at, bt);
            a = castTo(a, t);
            b = castTo(b, t);
        } else if (at.isVoid() || bt.isVoid()) {
            t = CType.VOID;
        } else if (at.isRecord() && bt.isRecord() && at.rec == bt.rec) {
            t = at.unqual();
        } else if (at.isPointer() && bt.isPointer()) {
            var ae = at.elem();
            var be = bt.elem();
            if (ae.isVoid() || be.isVoid()) {
                t = CType.ptr(CType.VOID.withQuals(ae.cnst || be.cnst, ae.vol || be.vol));
            } else if (compatible(ae.unqual(), be.unqual())) {
                t = CType.ptr(ae.withQuals(ae.cnst || be.cnst, ae.vol || be.vol));
            } else {
                diags.warning(tok, "pointer type mismatch (" + typeStr(at) + " and " + typeStr(bt) + ")");
                t = CType.ptr(CType.VOID);
            }
            a = castTo(a, t);
            b = castTo(b, t);
        } else if (at.isPointer() && isNullConstant(b)) {
            t = at.unqual();
            b = castTo(b, t);
        } else if (bt.isPointer() && isNullConstant(a)) {
            t = bt.unqual();
            a = castTo(a, t);
        } else if (at.isPointer() && bt.isInteger() || at.isInteger() && bt.isPointer()) {
            diags.warning(tok, "pointer/integer type mismatch in conditional expression (" + typeStr(at) + " and " + typeStr(bt) + ")");
            t = at.isPointer() ? at.unqual() : bt.unqual();
            a = castTo(a, t);
            b = castTo(b, t);
        } else {
            diags.error(tok, "incompatible operand types (" + typeStr(at) + " and " + typeStr(bt) + ")");
            return error(tok);
        }
        if (cond.op == Op.ICONST && t.isScalar()) return cond.i != 0 ? a : b;
        var e = new E(Op.COND, t, tok);
        e.a = cond;
        e.b = a;
        e.c = b;
        return e;
    }

    E index(Ast.Index ix) {
        var a = expr(ix.a);
        var i = expr(ix.i);
        if (cxx != null) {
            var o = cxx.maybeOverloadedIndex(a, i, ix.tok, ix.i);
            if (o != null) return o;
        }
        var av = rv(a);
        var iv = rv(i);
        if (av.type.isError() || iv.type.isError()) return error(ix.tok);
        if (!av.type.isPointer() && iv.type.isPointer()) {
            var tmp = av;
            av = iv;
            iv = tmp;
        }
        if (!av.type.isPointer()) {
            diags.error(ix.tok, "subscripted value is not an array, pointer, or vector");
            return error(ix.tok);
        }
        if (!iv.type.isInteger()) {
            diags.error(ix.i.tok, "array subscript is not an integer");
            return error(ix.tok);
        }
        if (av.type.elem().isVoid()) {
            diags.error(ix.tok, "subscript of pointer to incomplete type 'void'");
            return error(ix.tok);
        }
        if (a.type.isArray() && a.type.len >= 0 && iv.op == Op.ICONST && unevaluated == 0) {
            var n = iv.i;
            if (n < 0 || n >= a.type.len) {
                diags.warning(ix.i.tok, "array index " + Fold.text(n, iv.type) + " is past the end of the array (that has type " + typeStr(a.type) + ")");
            }
        }
        var p = pointerArith(Op.ADD, av, iv, ix.tok);
        return deref(p, ix.tok);
    }

    E member(Ast.Member m) {
        var base = expr(m.base);
        if (cxx != null) return cxx.member(m, base);
        return memberC(base, m.arrow, m.member.id(), m.member.tok, m.tok);
    }

    E memberC(E base, boolean arrow, String name, Token nameTok, Token tok) {
        if (base.type.isError()) return error(tok);
        E obj;
        if (arrow) {
            var p = rv(base);
            if (!p.type.isPointer()) {
                if (p.type.isRecord()) {
                    diags.error(tok, "member reference type " + typeStr(p.type) + " is not a pointer; did you mean to use '.'?");
                } else {
                    diags.error(tok, "member reference type " + typeStr(p.type) + " is not a pointer");
                }
                return error(tok);
            }
            if (!p.type.elem().isRecord()) {
                diags.error(tok, "member reference base type " + typeStr(p.type.elem()) + " is not a structure or union");
                return error(tok);
            }
            obj = deref(p, tok);
        } else {
            if (base.type.isPointer() && base.type.elem().isRecord()) {
                diags.error(tok, "member reference type " + typeStr(base.type) + " is a pointer; did you mean to use '->'?");
                return error(tok);
            }
            if (!base.type.isRecord()) {
                diags.error(tok, "member reference base type " + typeStr(base.type) + " is not a structure or union");
                return error(tok);
            }
            obj = base;
        }
        var rec = Objects.requireNonNull(obj.type.rec);
        if (!rec.complete) {
            diags.error(tok, "incomplete definition of type " + typeStr(obj.type));
            return error(tok);
        }
        var path = rec.findField(name);
        if (path == null) {
            diags.error(nameTok, "no member named '" + name + "' in " + typeStr(obj.type.unqual()));
            return error(tok);
        }
        var cur = obj;
        for (var f : path) cur = fieldAccess(cur, f, nameTok);
        return cur;
    }

    E fieldAccess(E obj, Record.Field f, Token tok) {
        var t = f.type;
        if (obj.type.cnst && !f.mutable) t = t.withConst();
        if (obj.type.vol) t = t.withQuals(t.cnst, true);
        var e = new E(Op.MEMBER, t, tok);
        e.a = obj;
        e.ref = f;
        e.lvalue = obj.lvalue || obj.op == Op.DEREF;
        return e;
    }

    E cast(Ast.Cast c) {
        if (cxx != null && !c.kind.equals("c")) return cxx.namedCast(c);
        var t = typeName(c.type);
        var e = expr(c.e);
        if (cxx != null) return cxx.cStyleCast(t, e, c.tok);
        return explicitCast(t, rv(e), c.tok);
    }

    E explicitCast(CType t, E e, Token tok) {
        if (t.isError() || e.type.isError()) return error(tok);
        if (t.isVoid()) return castTo(e, CType.VOID);
        if (t.isRecord() || t.isArray() || t.isFunc()) {
            if (t.isRecord() && e.type.isRecord() && t.rec == e.type.rec) return e;
            diags.error(tok, "used type " + typeStr(t) + " where arithmetic or pointer type is required");
            return error(tok);
        }
        if (!e.type.isScalar()) {
            diags.error(tok, "operand of type " + typeStr(e.type) + " where arithmetic or pointer type is required");
            return error(tok);
        }
        if (t.isFloat() && e.type.isPointer() || t.isPointer() && e.type.isFloat()) {
            diags.error(tok, "operand of type " + typeStr(e.type) + " cannot be cast to a pointer type");
            return error(tok);
        }
        var r = castTo(e, t);
        if (r == e && e.lvalue) {
            r = new E(e.op, e.type, e.tok);
            copyInto(e, r);
        }
        r.implicit = false;
        return r;
    }

    E sizeOf(Ast.SizeOf so) {
        CType t;
        if (so.type != null) {
            t = typeName(so.type);
        } else {
            unevaluated++;
            try {
                var e = expr(Objects.requireNonNull(so.e));
                t = e.type;
                if (e.op == Op.MEMBER && e.ref instanceof Record.Field f && f.bitWidth >= 0) {
                    diags.error(so.tok, "invalid application of 'sizeof' to bit-field");
                    return iconst(0, CType.ULONG, so.tok);
                }
                if (cxx != null && t.isRef()) t = t.elem();
            } finally {
                unevaluated--;
            }
        }
        var sizeT = CType.ULONG.withAlias("size_t");
        if (t.isError()) return iconst(0, sizeT, so.tok);
        if (t.isRef()) t = t.elem();
        if (so.align) {
            if (t.isFunc()) diags.warning(so.tok, "invalid application of 'alignof' to a function type");
            return iconst(t.align(), sizeT, so.tok);
        }
        if (t.isFunc()) {
            diags.warning(so.tok, "invalid application of 'sizeof' to a function type");
            return iconst(1, sizeT, so.tok);
        }
        if (t.isVoid()) {
            diags.warning(so.tok, "invalid application of 'sizeof' to a void type");
            return iconst(1, sizeT, so.tok);
        }
        if (t.isArray() && t.len == -2) {
            var e = new E(Op.SIZEOF_VLA, sizeT, so.tok);
            e.t2 = t;
            return e;
        }
        if (!t.isComplete()) {
            diags.error(so.tok, "invalid application of 'sizeof' to an incomplete type " + typeStr(t));
            return iconst(0, sizeT, so.tok);
        }
        return iconst(t.size(), sizeT, so.tok);
    }

    E compoundLit(Ast.CompoundLit cl) {
        var t = typeName(cl.type);
        if (t.isError()) return error(cl.tok);
        var isStatic = fn == null;
        var init = initializer(t, cl.init, isStatic, cl.tok);
        if (t.isArray() && t.len < 0) t = t.withLen(initArrayLength(init, t));
        var v = new Ir.Var("(compound literal)", t, cl.tok, isStatic ? Ir.Var.GLOBAL : Ir.Var.TEMP);
        v.init = init;
        v.defined = true;
        if (isStatic) {
            globals.add(v);
        } else {
            v.owner = fn;
            Objects.requireNonNull(fn).locals.add(v);
            v.addrTaken = true;
        }
        var e = new E(Op.COMPLIT, t, cl.tok);
        e.ref = init;
        e.s2 = v;
        e.lvalue = !cpp;
        if (isStatic) {
            var ve = new E(Op.VAR, t, cl.tok);
            ve.ref = v;
            ve.lvalue = true;
            return ve;
        }
        return e;
    }

    E generic(Ast.Generic g) {
        unevaluated++;
        CType ct;
        try {
            ct = rv(expr(g.control)).type.unqual();
        } finally {
            unevaluated--;
        }
        Ast.Expr chosen = null;
        Ast.Expr fallback = null;
        for (var a : g.assocs) {
            if (a.type == null) {
                fallback = a.value;
                continue;
            }
            var t = typeName(a.type);
            if (compatible(t.unqual().noAlias(), ct.noAlias())) {
                if (chosen != null) diags.error(a.value.tok, "type " + typeStr(t) + " in generic association compatible with previously specified type");
                chosen = a.value;
            }
        }
        if (chosen == null) chosen = fallback;
        if (chosen == null) {
            diags.error(g.tok, "controlling expression type " + typeStr(ct) + " not compatible with any generic association type");
            return error(g.tok);
        }
        return expr(chosen);
    }

    E stmtExpr(Ast.StmtExpr se) {
        if (fn == null) {
            diags.error(se.tok, "statement expression not allowed at file scope");
            return error(se.tok);
        }
        var old = scope;
        scope = new Scope(scope, Scope.BLOCK);
        try {
            var blk = new S(SOp.BLOCK, se.tok);
            var stmts = se.body.stmts;
            E value = null;
            for (var i = 0; i < stmts.size(); i++) {
                var st = stmts.get(i);
                if (i == stmts.size() - 1 && st instanceof Ast.ExprStmt es) {
                    value = expr(es.e);
                    break;
                }
                var s = stmt(st);
                if (s != null) blk.body.add(s);
            }
            var t = value == null ? CType.VOID : rv(value).type;
            var e = new E(Op.STMTEXPR, t, se.tok);
            e.ref = blk;
            e.a = value == null ? null : rv(value);
            return e;
        } finally {
            scope = old;
        }
    }

    E typeBuiltin(Ast.TypeBuiltin tb) {
        switch (tb.name) {
            case "__builtin_va_arg" -> {
                var ap = rv(expr(tb.args.get(0)));
                var t = typeName(tb.types.get(0));
                var e = new E(Op.VA_ARG, t.unqual(), tb.tok);
                e.a = ap;
                if (t.isRecord()) e.lvalue = false;
                if (fn != null) fn.usesVarargs = true;
                return e;
            }
            case "__builtin_offsetof" -> {
                var t = typeName(tb.types.get(0));
                if (!t.isRecord()) {
                    diags.error(tb.tok, "offsetof requires struct, union, or class type, " + typeStr(t) + " invalid");
                    return iconst(0, CType.ULONG, tb.tok);
                }
                long off = 0;
                var cur = t;
                for (var d : tb.path) {
                    if (d.field != null) {
                        if (!cur.isRecord()) {
                            diags.error(d.tok, "offsetof requires struct, union, or class type, " + typeStr(cur) + " invalid");
                            break;
                        }
                        var path = Objects.requireNonNull(cur.rec).findField(d.field);
                        if (path == null) {
                            diags.error(d.tok, "no member named '" + d.field + "' in " + typeStr(cur));
                            break;
                        }
                        for (var f : path) {
                            off += f.offset;
                            cur = f.type;
                        }
                    } else if (d.index != null) {
                        var iv = constInt(rv(expr(d.index)));
                        if (!cur.isArray() || iv == null) {
                            diags.error(d.tok, "offsetof requires an array and a constant index");
                            break;
                        }
                        off += iv * cur.elem().size();
                        cur = cur.elem();
                    }
                }
                return iconst(off, CType.ULONG.withAlias("size_t"), tb.tok);
            }
            case "__builtin_types_compatible_p" -> {
                var a = typeName(tb.types.get(0)).unqual();
                var b = typeName(tb.types.get(1)).unqual();
                return iconst(compatible(a.noAlias(), b.noAlias()) ? 1 : 0, CType.INT, tb.tok);
            }
            default -> {
                diags.error(tb.tok, "unsupported builtin '" + tb.name + "'");
                return error(tb.tok);
            }
        }
    }

    E call(Ast.Call c) {
        if (cxx != null) return cxx.call(c);
        Ir.Func direct = null;
        E callee;
        if (c.fn instanceof Ast.Ident id && id.name.simple()) {
            var name = id.name.id();
            var o = lookup(name);
            if (o == null) {
                if (Builtins.has(name)) {
                    return builtinCall(name, c);
                }
                if (name.equals("__builtin_va_start") || name.equals("__builtin_va_end") || name.equals("__builtin_va_copy")) {
                    return builtinCall(name, c);
                }
                if (!diags.lenient) {
                    var lib = LIBRARY_TYPES.get(name);
                    if (lib != null) {
                        diags.error(id.tok, "call to undeclared library function '" + name + "' with type '" + lib
                            + "'; ISO C99 and later do not support implicit function declarations");
                    } else {
                        diags.error(id.tok, "call to undeclared function '" + name + "'; ISO C99 and later do not support implicit function declarations");
                    }
                }
                for (var a : c.args) expr(a);
                return error(c.tok);
            }
            callee = entityRef(o, id.tok, name);
        } else {
            callee = expr(c.fn);
        }
        if (callee.op == Op.FUNC) direct = (Ir.Func) callee.ref;
        if (direct != null && direct.runtime != null && Builtins.has(direct.name)) return builtinCall(direct.name, c);
        var args = new ArrayList<E>();
        for (var a : c.args) args.add(expr(a));
        return callWith(callee, direct, args, c);
    }

    E callWith(E callee, Ir.@Nullable Func direct, List<E> rawArgs, Ast.Call c) {
        if (callee.type.isError()) return error(c.tok);
        CType ft;
        E target = null;
        if (direct != null) {
            ft = direct.type;
        } else {
            var cv = rv(callee);
            if (cv.type.isPointer() && cv.type.elem().isFunc()) {
                ft = cv.type.elem();
                target = cv;
            } else {
                diags.error(c.tok, "called object type " + typeStr(cv.type) + " is not a function or function pointer");
                return error(c.tok);
            }
        }
        var params = ft.params == null ? new CType[0] : ft.params;
        var nargs = rawArgs.size();
        if (!ft.noProto) {
            if (nargs < params.length) {
                var msg = "too few arguments to function call, " + (ft.variadic ? "at least argument" : "single argument") + " ";
                diags.error(c.close, "too few arguments to function call, expected " + (ft.variadic ? "at least " : "") + params.length + ", have " + nargs);
                if (msg.isEmpty()) return error(c.tok);
                return error(c.tok);
            }
            if (nargs > params.length && !ft.variadic) {
                diags.error(rawArgs.get(params.length).tok, "too many arguments to function call, expected " + params.length + ", have " + nargs);
                return error(c.tok);
            }
        }
        var args = new E[nargs];
        for (var i = 0; i < nargs; i++) {
            var a = rawArgs.get(i);
            var av = a.type.isRecord() ? rvRecord(a) : rv(a);
            if (i < params.length && !ft.noProto) {
                var pt = params[i];
                if (pt.isRecord()) {
                    if (!av.type.isRecord() || av.type.rec != pt.rec) {
                        diags.error(a.tok, incompatible("passing", pt, av.type));
                        args[i] = error(a.tok);
                    } else {
                        args[i] = av;
                    }
                } else {
                    args[i] = convert(av, pt, "passing", a.tok);
                }
            } else {
                args[i] = defaultPromote(av);
            }
        }
        if (direct != null && direct.runtime != null) checkFormat(direct.name, args, c);
        var ret = ft.elem();
        if (!ret.isVoid() && !ret.isComplete() && !ret.isError()) {
            diags.error(c.tok, "calling function with incomplete return type " + typeStr(ret));
            return error(c.tok);
        }
        var e = new E(Op.CALL, ret.unqual(), c.tok);
        e.ref = direct;
        e.a = target;
        e.args = args;
        if (fn != null && target != null) fn.hasIndirectCall = true;
        if (ret.isRecord()) e.s2 = recordTemp(ret, c.tok);
        return e;
    }

    E rvRecord(E e) {
        return e;
    }

    E defaultPromote(E e) {
        if (e.type.k == CType.K.FLOAT) return castTo(e, CType.DOUBLE);
        if (e.type.isInteger()) return promote(e);
        return e;
    }

    Ir.@Nullable Var recordTemp(CType t, Token tok) {
        if (fn == null) return null;
        var v = new Ir.Var("(temporary " + ++tempIds + ")", t, tok, Ir.Var.TEMP);
        v.owner = fn;
        v.addrTaken = true;
        fn.locals.add(v);
        return v;
    }

    E builtinCall(String name, Ast.Call c) {
        var args = new ArrayList<E>();
        for (var a : c.args) args.add(rv(expr(a)));
        switch (name) {
            case "__builtin_va_start", "__builtin_c23_va_start" -> {
                if (fn == null || !fn.type.variadic) {
                    diags.error(c.tok, "'va_start' used in function with fixed args");
                    return error(c.tok);
                }
                fn.usesVarargs = true;
                if (args.isEmpty()) {
                    diags.error(c.tok, "too few arguments to function call, expected 2, have 0");
                    return error(c.tok);
                }
                var ap = expr(c.args.get(0));
                if (!modifiable(ap, c.tok, "va_start")) return error(c.tok);
                var e = new E(Op.VA_START, CType.VOID, c.tok);
                e.a = ap;
                return e;
            }
            case "__builtin_va_end" -> {
                var e = new E(Op.VA_END, CType.VOID, c.tok);
                e.a = args.isEmpty() ? error(c.tok) : args.get(0);
                return e;
            }
            case "__builtin_va_copy" -> {
                if (args.size() < 2) {
                    diags.error(c.tok, "too few arguments to function call, expected 2, have " + args.size());
                    return error(c.tok);
                }
                var dst = expr(c.args.get(0));
                var e = new E(Op.VA_COPY, CType.VOID, c.tok);
                e.a = dst;
                e.b = args.get(1);
                return e;
            }
            case "__builtin_expect", "__builtin_expect_with_probability", "__builtin_assume_aligned" -> {
                if (args.isEmpty()) return error(c.tok);
                return args.get(0);
            }
            case "__builtin_constant_p" -> {
                return iconst(!args.isEmpty() && args.get(0).isConst() ? 1 : 0, CType.INT, c.tok);
            }
            case "__builtin_classify_type" -> {
                return iconst(1, CType.INT, c.tok);
            }
            case "__builtin_LINE" -> {
                return iconst(c.tok.lline, CType.UINT, c.tok);
            }
            case "__builtin_is_constant_evaluated" -> {
                return iconst(0, cpp ? CType.BOOL : CType.INT, c.tok);
            }
            case "__builtin_add_overflow", "__builtin_sub_overflow", "__builtin_mul_overflow" -> {
                if (args.size() != 3 || !args.get(2).type.isPointer()) {
                    diags.error(c.tok, "too few arguments to function call, expected 3, have " + args.size());
                    return error(c.tok);
                }
                var e = new E(Op.BUILTIN, cpp ? CType.BOOL : CType.BOOL, c.tok);
                e.s = name;
                e.args = args.toArray(new E[0]);
                return e;
            }
            default -> {
            }
        }
        var f = builtinFunc(name, c.tok);
        var proto = f.type;
        var params = proto.params == null ? new CType[0] : proto.params;
        var outArgs = new E[args.size()];
        for (var i = 0; i < args.size(); i++) {
            outArgs[i] = i < params.length ? convert(args.get(i), params[i], "passing", c.args.get(i).tok) : defaultPromote(args.get(i));
        }
        if (args.size() < params.length) {
            diags.error(c.close, "too few arguments to function call, expected " + params.length + ", have " + args.size());
            return error(c.tok);
        }
        var e = new E(Op.BUILTIN, proto.elem(), c.tok);
        e.s = name;
        e.args = outArgs;
        return e;
    }

    void checkFormat(String name, E[] args, Ast.Call c) {
        int fmtIndex;
        boolean scan;
        switch (name) {
            case "printf" -> {
                fmtIndex = 0;
                scan = false;
            }
            case "fprintf", "sprintf" -> {
                fmtIndex = 1;
                scan = false;
            }
            case "snprintf" -> {
                fmtIndex = 2;
                scan = false;
            }
            case "scanf" -> {
                fmtIndex = 0;
                scan = true;
            }
            case "fscanf", "sscanf" -> {
                fmtIndex = 1;
                scan = true;
            }
            default -> {
                return;
            }
        }
        if (args.length <= fmtIndex) return;
        var f = args[fmtIndex];
        while (f.op == Op.CAST && f.a != null) f = f.a;
        if (f.op != Op.ADDR || f.a == null || f.a.op != Op.STR) return;
        var lit = (Ir.StrLit) Objects.requireNonNull(f.a.ref);
        var specs = FormatCheck.parse(lit.units, scan);
        var argi = fmtIndex + 1;
        for (var sp : specs) {
            if (sp.star) {
                if (argi < args.length) argi++;
            }
            if (sp.starPrec) {
                if (argi < args.length) argi++;
            }
            if (sp.conv == '%' || sp.conv == 0 || sp.suppress) continue;
            if (argi >= args.length) {
                diags.warning(c.close, "more '%' conversions than data arguments");
                return;
            }
            var a = args[argi];
            var at = a.type;
            var problem = FormatCheck.check(sp, at, scan);
            if (problem != null) {
                var src = a;
                while (src.op == Op.CAST && src.implicit && src.a != null) src = src.a;
                var shown = src.type;
                diags.warning(c.args.get(argi).tok, "format specifies type '" + problem + "' but the argument has type " + typeStr(shown));
            }
            argi++;
        }
        if (argi < args.length && !scan) {
            diags.warning(c.args.get(argi).tok, "data argument not used by format string");
        }
    }

    @Nullable Long constInt(E e) {
        if (e.op == Op.ICONST && !e.type.isError()) return e.i;
        if (e.op == Op.ICONST) return 0L;
        if (e.op == Op.VAR && cpp) {
            var v = (Ir.Var) Objects.requireNonNull(e.ref);
            if (v.constValue != null && (v.type.cnst || v.isConst)) return v.constValue;
        }
        if (e.op == Op.CAST && e.type.isInteger() && e.a != null) {
            var inner = e.a;
            if (inner.op == Op.FCONST) return Fold.fromDouble(inner.f, e.type);
            var v = constInt(inner);
            if (v != null && inner.type.isInteger()) return Fold.normalize(v, e.type);
        }
        if (cxx != null) return cxx.constEval(e);
        return null;
    }
}
