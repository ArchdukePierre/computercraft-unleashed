// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

final class CType {
    enum K {
        VOID, BOOL, CHAR, SCHAR, UCHAR, SHORT, USHORT, INT, UINT, LONG, ULONG, LLONG, ULLONG, INT128, UINT128,
        WCHAR, CHAR8, CHAR16, CHAR32,
        FLOAT, DOUBLE, LDOUBLE,
        NULLPTR, PTR, ARRAY, FUNC, RECORD, ENUM, REF, RREF, MEMPTR,
        AUTO,
        ERROR,
    }

    final K k;
    final boolean cnst;
    final boolean vol;
    final @Nullable CType base;
    final long len;
    final CType @Nullable [] params;
    final boolean variadic;
    final boolean noProto;
    final @Nullable Record rec;
    final @Nullable EnumInfo en;
    final boolean fconst;
    final int fref;
    final boolean noexcept;
    final @Nullable Record memOf;
    final @Nullable String alias;
    final Ir.@Nullable E vla;

    private CType(K k, boolean cnst, boolean vol, @Nullable CType base, long len, CType @Nullable [] params,
                  boolean variadic, boolean noProto, @Nullable Record rec, @Nullable EnumInfo en, boolean fconst,
                  int fref, boolean noexcept, @Nullable Record memOf, @Nullable String alias, Ir.@Nullable E vla) {
        this.k = k;
        this.cnst = cnst;
        this.vol = vol;
        this.base = base;
        this.len = len;
        this.params = params;
        this.variadic = variadic;
        this.noProto = noProto;
        this.rec = rec;
        this.en = en;
        this.fconst = fconst;
        this.fref = fref;
        this.noexcept = noexcept;
        this.memOf = memOf;
        this.alias = alias;
        this.vla = vla;
    }

    private static CType prim(K k) {
        return new CType(k, false, false, null, 0, null, false, false, null, null, false, 0, false, null, null, null);
    }

    static final CType VOID = prim(K.VOID);
    static final CType BOOL = prim(K.BOOL);
    static final CType CHAR = prim(K.CHAR);
    static final CType SCHAR = prim(K.SCHAR);
    static final CType UCHAR = prim(K.UCHAR);
    static final CType SHORT = prim(K.SHORT);
    static final CType USHORT = prim(K.USHORT);
    static final CType INT = prim(K.INT);
    static final CType UINT = prim(K.UINT);
    static final CType LONG = prim(K.LONG);
    static final CType ULONG = prim(K.ULONG);
    static final CType LLONG = prim(K.LLONG);
    static final CType ULLONG = prim(K.ULLONG);
    static final CType INT128 = prim(K.INT128);
    static final CType UINT128 = prim(K.UINT128);
    static final CType WCHAR = prim(K.WCHAR);
    static final CType CHAR8 = prim(K.CHAR8);
    static final CType CHAR16 = prim(K.CHAR16);
    static final CType CHAR32 = prim(K.CHAR32);
    static final CType FLOAT = prim(K.FLOAT);
    static final CType DOUBLE = prim(K.DOUBLE);
    static final CType LDOUBLE = prim(K.LDOUBLE);
    static final CType NULLPTR = prim(K.NULLPTR);
    static final CType AUTO = prim(K.AUTO);
    static final CType DECLTYPE_AUTO = prim(K.AUTO);
    static final CType ERROR = prim(K.ERROR);

    static CType ptr(CType to) {
        return new CType(K.PTR, false, false, to, 0, null, false, false, null, null, false, 0, false, null, null, null);
    }

    static CType ref(CType to, boolean rvalue) {
        return new CType(rvalue ? K.RREF : K.REF, false, false, to, 0, null, false, false, null, null, false, 0, false, null, null, null);
    }

    static CType array(CType of, long len) {
        return new CType(K.ARRAY, false, false, of, len, null, false, false, null, null, false, 0, false, null, null, null);
    }

    static CType vlaArray(CType of, Ir.E length) {
        return new CType(K.ARRAY, false, false, of, -2, null, false, false, null, null, false, 0, false, null, null, length);
    }

    static CType func(CType ret, List<CType> params, boolean variadic, boolean noProto) {
        return new CType(K.FUNC, false, false, ret, 0, params.toArray(new CType[0]), variadic, noProto, null, null, false, 0,
            false, null, null, null);
    }

    static CType method(CType ret, List<CType> params, boolean variadic, boolean fconst, int fref, boolean noexcept) {
        return new CType(K.FUNC, false, false, ret, 0, params.toArray(new CType[0]), variadic, false, null, null, fconst, fref,
            noexcept, null, null, null);
    }

    static CType record(Record r) {
        return new CType(K.RECORD, false, false, null, 0, null, false, false, r, null, false, 0, false, null, null, null);
    }

    static CType enumType(EnumInfo e) {
        return new CType(K.ENUM, false, false, null, 0, null, false, false, null, e, false, 0, false, null, null, null);
    }

    static CType memptr(Record cls, CType member) {
        return new CType(K.MEMPTR, false, false, member, 0, null, false, false, null, null, false, 0, false, cls, null, null);
    }

    CType withQuals(boolean c, boolean v) {
        if (c == cnst && v == vol) return this;
        if (k == K.ARRAY && base != null) {
            return new CType(k, false, false, base.withQuals(c || base.cnst, v || base.vol), len, params, variadic, noProto, rec,
                en, fconst, fref, noexcept, memOf, alias, vla);
        }
        return new CType(k, c, v, base, len, params, variadic, noProto, rec, en, fconst, fref, noexcept, memOf, alias, vla);
    }

    CType withConst() {
        return withQuals(true, vol);
    }

    CType unqual() {
        if (k == K.ARRAY && base != null && (base.cnst || base.vol)) {
            return new CType(k, false, false, base.unqual(), len, params, variadic, noProto, rec, en, fconst, fref, noexcept,
                memOf, null, vla);
        }
        if (!cnst && !vol && alias == null) return this;
        return new CType(k, false, false, base, len, params, variadic, noProto, rec, en, fconst, fref, noexcept, memOf, null, vla);
    }

    CType withAlias(@Nullable String name) {
        return new CType(k, cnst, vol, base, len, params, variadic, noProto, rec, en, fconst, fref, noexcept, memOf, name, vla);
    }

    CType noAlias() {
        if (alias == null) return this;
        return withAlias(null);
    }

    CType withLen(long n) {
        return new CType(k, cnst, vol, base, n, params, variadic, noProto, rec, en, fconst, fref, noexcept, memOf, alias, null);
    }

    CType withParams(List<CType> ps) {
        return new CType(k, cnst, vol, base, len, ps.toArray(new CType[0]), variadic, noProto, rec, en, fconst, fref, noexcept,
            memOf, alias, vla);
    }

    CType withReturn(CType ret) {
        return new CType(k, cnst, vol, ret, len, params, variadic, noProto, rec, en, fconst, fref, noexcept, memOf, alias, vla);
    }

    CType withMethodQuals(boolean c, int r) {
        return new CType(k, cnst, vol, base, len, params, variadic, noProto, rec, en, c, r, noexcept, memOf, alias, vla);
    }

    CType withNoexcept(boolean n) {
        return new CType(k, cnst, vol, base, len, params, variadic, noProto, rec, en, fconst, fref, n, memOf, alias, vla);
    }

    boolean isVoid() {
        return k == K.VOID;
    }

    boolean isError() {
        return k == K.ERROR;
    }

    boolean isInteger() {
        return switch (k) {
            case BOOL, CHAR, SCHAR, UCHAR, SHORT, USHORT, INT, UINT, LONG, ULONG, LLONG, ULLONG, INT128, UINT128, WCHAR, CHAR8,
                 CHAR16, CHAR32, ENUM -> true;
            default -> false;
        };
    }

    boolean isFloat() {
        return k == K.FLOAT || k == K.DOUBLE || k == K.LDOUBLE;
    }

    boolean isArith() {
        return isInteger() || isFloat();
    }

    boolean isPointer() {
        return k == K.PTR;
    }

    boolean isScalar() {
        return isArith() || k == K.PTR || k == K.NULLPTR || k == K.MEMPTR;
    }

    boolean isArray() {
        return k == K.ARRAY;
    }

    boolean isFunc() {
        return k == K.FUNC;
    }

    boolean isRecord() {
        return k == K.RECORD;
    }

    boolean isRef() {
        return k == K.REF || k == K.RREF;
    }

    boolean isUnion() {
        return k == K.RECORD && rec != null && rec.isUnion;
    }

    boolean isSigned() {
        return switch (k) {
            case CHAR, SCHAR, SHORT, INT, LONG, LLONG, INT128, WCHAR -> true;
            case ENUM -> en != null && en.underlying.isSigned();
            default -> false;
        };
    }

    boolean isUnsigned() {
        return isInteger() && !isSigned();
    }

    boolean isComplete() {
        return switch (k) {
            case VOID -> false;
            case ARRAY -> len != -1 && base != null && base.isComplete();
            case RECORD -> rec != null && rec.complete;
            case ENUM -> en != null && en.complete;
            case FUNC -> false;
            default -> true;
        };
    }

    CType arith() {
        if (k == K.ENUM && en != null) return en.underlying;
        return this;
    }

    long size() {
        return switch (k) {
            case VOID, BOOL, CHAR, SCHAR, UCHAR, CHAR8 -> 1;
            case SHORT, USHORT, CHAR16 -> 2;
            case INT, UINT, FLOAT, WCHAR, CHAR32 -> 4;
            case LONG, ULONG, LLONG, ULLONG, DOUBLE, PTR, NULLPTR, REF, RREF -> 8;
            case INT128, UINT128, LDOUBLE -> 16;
            case MEMPTR -> base != null && base.isFunc() ? 16 : 8;
            case ARRAY -> len < 0 || base == null ? 0 : len * base.size();
            case FUNC -> 1;
            case RECORD -> rec == null ? 0 : rec.size;
            case ENUM -> en == null ? 4 : en.underlying.size();
            default -> 0;
        };
    }

    int align() {
        return switch (k) {
            case ARRAY -> base == null ? 1 : base.align();
            case RECORD -> rec == null ? 1 : rec.align;
            case ENUM -> en == null ? 4 : en.underlying.align();
            case FUNC, VOID -> 1;
            default -> (int) Math.min(16, Math.max(1, size()));
        };
    }

    int rank() {
        return switch (k) {
            case BOOL -> 1;
            case CHAR, SCHAR, UCHAR, CHAR8 -> 2;
            case SHORT, USHORT, CHAR16 -> 3;
            case INT, UINT, WCHAR, CHAR32 -> 4;
            case LONG, ULONG -> 5;
            case LLONG, ULLONG -> 6;
            case INT128, UINT128 -> 7;
            case ENUM -> en == null ? 4 : en.underlying.rank();
            default -> 0;
        };
    }

    int bits() {
        return (int) size() * 8;
    }

    CType toUnsigned() {
        return switch (k) {
            case CHAR, SCHAR -> UCHAR;
            case SHORT -> USHORT;
            case INT -> UINT;
            case LONG -> ULONG;
            case LLONG -> ULLONG;
            case INT128 -> UINT128;
            case WCHAR -> UINT;
            case ENUM -> en == null ? UINT : en.underlying.toUnsigned();
            default -> this;
        };
    }

    CType elem() {
        return Objects.requireNonNull(base);
    }

    @Override
    public boolean equals(@Nullable Object o) {
        if (this == o) return true;
        if (!(o instanceof CType t)) return false;
        if (k != t.k || cnst != t.cnst || vol != t.vol || len != t.len || variadic != t.variadic || fconst != t.fconst
            || fref != t.fref) {
            return false;
        }
        if (rec != t.rec || en != t.en || memOf != t.memOf) return false;
        if (!Objects.equals(base, t.base)) return false;
        if (k == K.FUNC) {
            if (noProto != t.noProto && !noProto && !t.noProto) return false;
            return Arrays.equals(params, t.params);
        }
        return true;
    }

    @Override
    public int hashCode() {
        var h = k.hashCode() * 31 + (cnst ? 1 : 0) + (vol ? 2 : 0);
        if (base != null) h = h * 31 + base.hashCode();
        if (rec != null) h = h * 31 + System.identityHashCode(rec);
        if (en != null) h = h * 31 + System.identityHashCode(en);
        h = h * 31 + Long.hashCode(len);
        if (params != null) h = h * 31 + Arrays.hashCode(params);
        return h;
    }

    boolean sameUnqual(CType o) {
        return unqual().equals(o.unqual());
    }

    @Override
    public String toString() {
        return str(false, false);
    }

    String describe(boolean cpp) {
        var plain = str(false, cpp);
        if (hasAliasInside()) {
            var canon = str(true, cpp);
            if (!canon.equals(plain)) return "'" + plain + "' (aka '" + canon + "')";
        }
        return "'" + plain + "'";
    }

    private boolean hasAliasInside() {
        if (alias != null) return true;
        if (params != null) {
            for (var param : params) {
                if (param.hasAliasInside()) return true;
            }
        }
        return base != null && base.hasAliasInside();
    }

    String str(boolean canonical, boolean cpp) {
        return declare("", canonical, cpp);
    }

    private String quals() {
        var sb = new StringBuilder();
        if (cnst) sb.append("const ");
        if (vol) sb.append("volatile ");
        return sb.toString();
    }

    String baseName(boolean canonical, boolean cpp) {
        if (!canonical && alias != null) return alias;
        return switch (k) {
            case VOID -> "void";
            case BOOL -> cpp ? "bool" : "_Bool";
            case CHAR -> "char";
            case SCHAR -> "signed char";
            case UCHAR -> "unsigned char";
            case SHORT -> "short";
            case USHORT -> "unsigned short";
            case INT -> "int";
            case UINT -> "unsigned int";
            case LONG -> "long";
            case ULONG -> "unsigned long";
            case LLONG -> "long long";
            case ULLONG -> "unsigned long long";
            case INT128 -> "__int128";
            case UINT128 -> "unsigned __int128";
            case WCHAR -> "wchar_t";
            case CHAR8 -> "char8_t";
            case CHAR16 -> "char16_t";
            case CHAR32 -> "char32_t";
            case FLOAT -> "float";
            case DOUBLE -> "double";
            case LDOUBLE -> "long double";
            case NULLPTR -> "std::nullptr_t";
            case RECORD -> rec == null ? "struct ?" : rec.displayName(cpp);
            case ENUM -> en == null ? "enum ?" : en.displayName(cpp);
            case AUTO -> "auto";
            case ERROR -> "<error>";
            default -> "?";
        };
    }

    String declare(String inner, boolean canonical, boolean cpp) {
        if (!canonical && alias != null) {
            var s = quals() + alias;
            if (inner.isEmpty()) return s;
            return inner.startsWith("[") ? s + inner : s + " " + inner;
        }
        switch (k) {
            case PTR, REF, RREF, MEMPTR -> {
                var b = Objects.requireNonNull(base);
                var sym = k == K.PTR ? "*" : k == K.REF ? "&" : k == K.RREF ? "&&" : memOf == null ? "?::*" : memOf.name + "::*";
                var q = (cnst ? "const" : "") + (vol ? (cnst ? " volatile" : "volatile") : "");
                var mine = sym + q + (q.isEmpty() || inner.isEmpty() ? "" : " ") + inner;
                if ((b.k == K.ARRAY || b.k == K.FUNC) && (canonical || b.alias == null)) {
                    return b.declare("(" + mine + ")", canonical, cpp);
                }
                var bs = b.declare("", canonical, cpp);
                return bs + (bs.endsWith("*") || bs.endsWith("&") ? "" : " ") + mine;
            }
            case ARRAY -> {
                var b = Objects.requireNonNull(base);
                var dim = len >= 0 ? "[" + len + "]" : "[]";
                return b.declare(inner + dim, canonical, cpp);
            }
            case FUNC -> {
                var b = Objects.requireNonNull(base);
                var sb = new StringBuilder(inner).append('(');
                var ps = params == null ? new CType[0] : params;
                for (var i = 0; i < ps.length; i++) {
                    if (i > 0) sb.append(", ");
                    sb.append(ps[i].declare("", canonical, cpp));
                }
                if (variadic) sb.append(ps.length > 0 ? ", ..." : "...");
                if (ps.length == 0 && !variadic && !noProto && !cpp) sb.append("void");
                sb.append(')');
                if (fconst) sb.append(" const");
                if (fref == 1) sb.append(" &");
                if (fref == 2) sb.append(" &&");
                var rs = b.declare("", canonical, cpp);
                return rs + " " + sb;
            }
            default -> {
                var s = quals() + baseName(canonical, cpp);
                if (inner.isEmpty()) return s;
                return inner.startsWith("[") ? s + inner : s + " " + inner;
            }
        }
    }
}
