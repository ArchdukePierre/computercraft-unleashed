// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.golang.Info.Mode;
import dan200.computercraft.core.lang.golang.Type.Named;
import dan200.computercraft.core.lang.golang.Type.TypeParam;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

abstract class CheckTypes extends CheckBase {
    final List<Runnable> later = new ArrayList<>();
    final IdentityHashMap<Object, Obj.Scope> funcScopes = new IdentityHashMap<>();
    final Map<Named, List<Named>> instances;

    CheckTypes(Info info, Obj.Pkg pkg, String src, List<Err> errors, String fileName, boolean library, Map<Named, List<Named>> instances) {
        super(info, pkg, src, errors, fileName, library);
        this.instances = instances;
    }

    void processLater() {
        for (var i = 0; i < later.size() && i < 1_000_000; i++) later.get(i).run();
        later.clear();
    }

    void ident(Operand x, Ast.Name e, boolean wantType) {
        x.mode = Mode.INVALID;
        x.expr = e;
        x.type = Universe.INVALID;
        var obj = lookup(e.value);
        if (obj == null) {
            if (e.value.equals("_")) {
                error(e.pos, e.pos + 1, "cannot use _ as value or type");
            } else {
                error(e.pos, e.pos + e.value.length(), "undefined: " + e.value);
            }
            return;
        }
        recordUse(e, obj);
        var gotType = obj instanceof Obj.TypeName;
        if (!gotType && wantType) {
            error(e.pos, e.pos + e.value.length(), e.value + " is not a type");
            if (obj instanceof Obj.Var v && v.pkg == pkg) v.used = true;
            return;
        }
        if (obj.type == null || (gotType && wantType)) objDecl(obj);
        var typ = obj.type();
        markDotImport(obj);
        if (obj instanceof Obj.PkgName pn) {
            error(e.pos, e.pos + e.value.length(), "use of package " + pn.name + " not in selector");
            pn.used = true;
            return;
        } else if (obj instanceof Obj.Const c) {
            if (typ == Universe.INVALID) return;
            if (c == Universe.IOTA) {
                var i = iota;
                if (i == null) {
                    error(e.pos, e.pos + 4, "cannot use iota outside constant declaration");
                    return;
                }
                x.val = i;
            } else {
                x.val = c.value;
            }
            x.mode = Mode.CONSTANT;
        } else if (obj instanceof Obj.TypeName) {
            x.mode = Mode.TYPEXPR;
        } else if (obj instanceof Obj.Var v) {
            if (v.pkg == pkg) v.used = true;
            noteVarUse(v);
            if (typ == Universe.INVALID) return;
            x.mode = Mode.VARIABLE;
        } else if (obj instanceof Obj.Func) {
            x.mode = Mode.VALUE;
        } else if (obj instanceof Obj.Builtin b) {
            x.id = b.which;
            x.mode = Mode.BUILTIN;
        } else if (obj instanceof Obj.Nil) {
            x.mode = Mode.NILVALUE;
        }
        x.type = typ;
    }

    void markDotImport(Obj obj) {
    }

    void noteVarUse(Obj.Var v) {
        var f = fn;
        if (f == null || v.packageLevel || v.isField) return;
        if (v.owner != null && v.owner != f.node) v.captured = true;
    }

    @Override
    Type typExpr(Ast.Expr e) {
        return definedType(e, null);
    }

    Type varType(Ast.Expr e) {
        var t = definedType(e, null);
        validVarType(e, t);
        return t;
    }

    void validVarType(Ast.Expr e, Type t) {
        if (t instanceof TypeParam) return;
        later.add(() -> {
            if (t.under() instanceof Type.Interface i) {
                var set = Predicates.typeSet(i);
                if (set.terms != null || set.comparable) {
                    var why = set.comparable && set.terms == null ? "interface is (or embeds) comparable" : "interface contains type constraints";
                    error(Ast.startPos(e), Ast.endPos(e, src), "cannot use type " + typeString(t) + " outside a type constraint: " + why);
                }
            }
        });
    }

    Type definedType(Ast.Expr e, @Nullable Named def) {
        var t = typInternal(e, def);
        if (isGeneric(t)) {
            errorf(e, "cannot use generic type " + typeString(t) + " without instantiation");
            t = Universe.INVALID;
        }
        recordType(e, t);
        return t;
    }

    Type genericType(Ast.Expr e, @Nullable StringBuilder cause) {
        var t = typInternal(e, null);
        if (t != Universe.INVALID && !isGeneric(t)) {
            if (cause != null) cause.append(typeString(t)).append(" is not a generic type");
            t = Universe.INVALID;
        }
        recordType(e, t);
        return t;
    }

    private static void setDefType(@Nullable Named def, Type t) {
        if (def != null && def.underlying == null) def.underlying = t;
    }

    private Type typInternal(Ast.Expr e0, @Nullable Named def) {
        if (++depth > 300) {
            depth--;
            errorf(e0, "too deeply nested");
            return Universe.INVALID;
        }
        try {
            return typInternal0(e0, def);
        } finally {
            depth--;
        }
    }

    private Type typInternal0(Ast.Expr e0, @Nullable Named def) {
        if (e0 instanceof Ast.BadExpr) return Universe.INVALID;
        if (e0 instanceof Ast.Name e) {
            var x = new Operand();
            ident(x, e, true);
            switch (x.mode) {
                case TYPEXPR -> {
                    setDefType(def, x.type);
                    return x.type;
                }
                case INVALID -> {
                }
                case NOVALUE -> errorf(x, operandString(x) + " used as type");
                default -> errorf(x, operandString(x) + " is not a type");
            }
        } else if (e0 instanceof Ast.SelectorExpr e) {
            var x = new Operand();
            selectorType(x, e);
            switch (x.mode) {
                case TYPEXPR -> {
                    setDefType(def, x.type);
                    return x.type;
                }
                case INVALID -> {
                }
                case NOVALUE -> errorf(x, operandString(x) + " used as type");
                default -> errorf(x, operandString(x) + " is not a type");
            }
        } else if (e0 instanceof Ast.IndexExpr e) {
            return instantiatedType(e.x, e.index, def, e);
        } else if (e0 instanceof Ast.ParenExpr e) {
            return definedType(e.x, def);
        } else if (e0 instanceof Ast.ArrayType e) {
            if (e.len == null || e.len instanceof Ast.DotsType) {
                errorf(e, "invalid use of [...] array (outside a composite literal)");
                varType(e.elem);
                setDefType(def, Universe.INVALID);
                return Universe.INVALID;
            }
            var placeholder = new Type.Array(0, Universe.INVALID);
            setDefType(def, placeholder);
            var len = arrayLength(e.len);
            var elem = varType(e.elem);
            var t = new Type.Array(Math.max(len, 0), elem);
            if (def != null && def.underlying == placeholder) def.underlying = t;
            return len >= 0 ? t : Universe.INVALID;
        } else if (e0 instanceof Ast.SliceType e) {
            var t = new Type.Slice(varTypeLazy(e.elem));
            setDefType(def, t);
            return t;
        } else if (e0 instanceof Ast.DotsType e) {
            errorf(e, "invalid use of '...'");
        } else if (e0 instanceof Ast.StructType e) {
            var t = new Type.Struct(new ArrayList<>(), new ArrayList<>());
            setDefType(def, t);
            structType(t, e);
            return t;
        } else if (e0 instanceof Ast.Operation e && e.op == Ast.Op.MUL && e.y == null) {
            var t = new Type.Pointer(varTypeLazy(e.x));
            setDefType(def, t);
            return t.elem == Universe.INVALID ? Universe.INVALID : t;
        } else if (e0 instanceof Ast.FuncType e) {
            var sig = funcType(e, null, List.of(), null);
            setDefType(def, sig);
            return sig;
        } else if (e0 instanceof Ast.InterfaceType e) {
            var t = new Type.Interface();
            setDefType(def, t);
            interfaceType(t, e, def);
            return t;
        } else if (e0 instanceof Ast.MapType e) {
            var key = varType(e.key);
            var elem = varType(e.value);
            var t = new Type.MapT(key, elem);
            setDefType(def, t);
            later.add(() -> {
                if (key != Universe.INVALID && !Predicates.comparable(key)) {
                    var why = key instanceof TypeParam ? " (missing comparable constraint)" : "";
                    errorf(e.key, "invalid map key type " + typeString(key) + why);
                }
            });
            return t;
        } else if (e0 instanceof Ast.ChanType e) {
            var dir = switch (e.dir) {
                case Ast.CHAN_SEND -> Type.SEND_ONLY;
                case Ast.CHAN_RECV -> Type.RECV_ONLY;
                default -> Type.SEND_RECV;
            };
            var t = new Type.Chan(dir, varType(e.elem));
            setDefType(def, t);
            return t;
        } else {
            errorf(e0, expr(e0) + " is not a type");
        }
        setDefType(def, Universe.INVALID);
        return Universe.INVALID;
    }

    private Type varTypeLazy(Ast.Expr e) {
        return varType(e);
    }

    void selectorType(Operand x, Ast.SelectorExpr e) {
        x.mode = Mode.INVALID;
        x.expr = e;
        if (e.x instanceof Ast.Name n) {
            var obj = lookup(n.value);
            if (obj instanceof Obj.PkgName pn) {
                recordUse(n, pn);
                pn.used = true;
                var member = pn.imported.scope.lookupLocal(e.sel.value);
                if (member == null || !member.exported()) {
                    if (member == null) {
                        error(e.sel.pos, e.sel.pos + e.sel.value.length(), "undefined: " + n.value + "." + e.sel.value);
                    } else {
                        error(e.sel.pos, e.sel.pos + e.sel.value.length(), "name " + e.sel.value + " not exported by package " + pn.imported.name);
                    }
                    return;
                }
                recordUse(e.sel, member);
                if (member instanceof Obj.TypeName) {
                    x.mode = Mode.TYPEXPR;
                    x.type = member.type();
                    return;
                }
                x.mode = Mode.VALUE;
                x.type = member.type();
                return;
            }
        }
        var y = new Operand();
        expr(y, e);
        x.set(y);
    }

    long arrayLength(Ast.Expr e) {
        if (e instanceof Ast.Name name) {
            var obj = lookup(name.value);
            if (obj == null) {
                errorf(name, "undefined array length " + name.value + " or missing type constraint");
                return -1;
            }
            if (!(obj instanceof Obj.Const)) {
                errorf(name, "invalid array length " + name.value);
                return -1;
            }
        }
        var x = new Operand();
        expr(x, e);
        if (x.mode != Mode.CONSTANT) {
            if (x.mode != Mode.INVALID) errorf(x, "array length " + operandString(x) + " must be constant");
            return -1;
        }
        if (Predicates.isUntyped(x.type) || Predicates.isInteger(x.type)) {
            var v = x.val.toInt();
            if (v.kind == Constant.Kind.INT && v.num.signum() >= 0 && v.num.bitLength() < 63) {
                updateExprType(e, Predicates.isUntyped(x.type) ? Universe.INT : x.type, true);
                return v.num.longValue();
            }
        }
        if (Predicates.isInteger(x.type) || (Predicates.isUntyped(x.type) && x.val.isIntegral())) {
            errorf(x, "invalid array length " + operandString(x));
        } else {
            errorf(x, "array length " + operandString(x) + " must be integer");
        }
        return -1;
    }

    void structType(Type.Struct st, Ast.StructType e) {
        Type typ = Universe.INVALID;
        Ast.Expr prev = null;
        var names = new java.util.HashMap<String, Obj.Var>();
        for (var i = 0; i < e.fields.size(); i++) {
            var f = e.fields.get(i);
            if (i == 0 || f.type != prev) {
                typ = varType(f.type);
                prev = f.type;
            }
            var tagLit = i < e.tags.size() ? e.tags.get(i) : null;
            String tag = null;
            if (tagLit != null) {
                var c = Constant.fromLiteral(tagLit);
                if (c.kind == Constant.Kind.STRING) {
                    tag = c.str;
                } else {
                    errorf(tagLit, "incorrect tag syntax: " + tagLit.value);
                }
            }
            Ast.Name name;
            var embedded = f.name == null;
            if (f.name != null) {
                name = f.name;
            } else {
                var n = embeddedFieldIdent(f.type);
                if (n == null) {
                    errorf(f.type, "invalid embedded field type " + expr(f.type));
                    continue;
                }
                name = n;
                var embeddedType = typ;
                var at = f.type;
                later.add(() -> {
                    var t = embeddedType;
                    var isPtr = false;
                    if (t instanceof Type.Pointer p) {
                        t = p.elem;
                        isPtr = true;
                    }
                    var u = t.under();
                    if (u instanceof Type.Pointer) {
                        errorf(at, "embedded field type cannot be a pointer");
                    } else if (u instanceof Type.Interface) {
                        if (t instanceof TypeParam) {
                            errorf(at, "embedded field type cannot be a (pointer to a) type parameter");
                        } else if (isPtr) {
                            errorf(at, "embedded field type cannot be a pointer to an interface");
                        }
                    }
                });
            }
            var fld = new Obj.Var(name.value, typ, name.pos, pkg);
            fld.isField = true;
            fld.embedded = embedded;
            fld.index = st.fields.size();
            if (!name.value.equals("_")) {
                var alt = names.get(name.value);
                if (alt != null) {
                    error(name.pos, name.pos + name.value.length(), name.value + " redeclared\n\t" + where(alt.pos) + "other declaration of " + name.value);
                    continue;
                }
                names.put(name.value, fld);
            }
            recordDef(name, fld);
            st.fields.add(fld);
            st.tags.add(tag);
        }
    }

    static Ast.@Nullable Name embeddedFieldIdent(Ast.Expr e) {
        if (e instanceof Ast.Name n) return n;
        if (e instanceof Ast.Operation op && op.op == Ast.Op.MUL && op.y == null) {
            if (op.x instanceof Ast.Operation) return null;
            return embeddedFieldIdent(op.x);
        }
        if (e instanceof Ast.SelectorExpr sel) return sel.sel;
        if (e instanceof Ast.IndexExpr ix) return embeddedFieldIdent(ix.x);
        return null;
    }

    void interfaceType(Type.Interface it, Ast.InterfaceType e, @Nullable Named def) {
        for (var f : e.methods) {
            if (f.name == null) {
                it.embeddeds.add(parseUnion(f.type));
                continue;
            }
            var name = f.name.value;
            if (name.equals("_")) {
                errorf(f.name, "methods must have a unique non-blank name");
                continue;
            }
            var t = typExpr(f.type);
            if (!(t instanceof Type.Signature sig)) {
                if (t != Universe.INVALID) errorf(f.type, typeString(t) + " is not a method signature");
                continue;
            }
            Type recv = def != null ? def : it;
            sig.recv = new Obj.Var("", recv, f.name.pos, pkg);
            var m = new Obj.Func(name, sig, f.name.pos, pkg);
            m.isMethod = true;
            m.interfaceMethod = true;
            var dup = false;
            for (var o : it.methods) {
                if (o.name.equals(name)) {
                    error(f.name.pos, f.name.pos + name.length(), "duplicate method " + name + "\n\t" + where(o.pos) + "other declaration of " + name);
                    dup = true;
                }
            }
            if (dup) continue;
            recordDef(f.name, m);
            it.methods.add(m);
        }
        it.methods.sort(Comparator.comparing(m -> m.name));
        if (it.methods.isEmpty() && it.embeddeds.isEmpty()) {
            it.allMethods = new ArrayList<>();
            return;
        }
        later.add(() -> {
            Predicates.computeTypeSet(it, 0);
            var seen = new java.util.HashMap<String, Obj.Func>();
            var all = it.allMethods;
            if (all == null) return;
            for (var m : all) {
                var o = seen.get(m.name);
                if (o != null && !Predicates.identical(o.type(), m.type())) {
                    errorf(e, "duplicate method " + m.name);
                }
                seen.put(m.name, m);
            }
        });
    }

    private void flattenUnion(Ast.Expr e, List<Ast.Expr> out) {
        if (e instanceof Ast.Operation op && op.op == Ast.Op.OR && op.y != null) {
            flattenUnion(op.x, out);
            out.add(op.y);
        } else {
            out.add(e);
        }
    }

    Type parseUnion(Ast.Expr uexpr) {
        var tlist = new ArrayList<Ast.Expr>();
        flattenUnion(uexpr, tlist);
        var terms = new ArrayList<Type.Term>();
        for (var x : tlist) {
            var term = parseTilde(x);
            if (tlist.size() == 1 && !term.tilde()) return term.type();
            terms.add(term);
        }
        var u = new Type.Union(terms);
        later.add(() -> {
            for (var i = 0; i < terms.size(); i++) {
                var t = terms.get(i);
                if (t.type() == Universe.INVALID) continue;
                var under = t.type().under();
                var iface = under instanceof Type.Interface ii && !(t.type() instanceof TypeParam) ? ii : null;
                var at = tlist.get(i);
                if (t.tilde()) {
                    if (iface != null) {
                        errorf(at, "invalid use of ~ (" + typeString(t.type()) + " is an interface)");
                        continue;
                    }
                    if (!Predicates.identical(under, t.type())) {
                        errorf(at, "invalid use of ~ (underlying type of " + typeString(t.type()) + " is " + typeString(under) + ")");
                        continue;
                    }
                }
                if (iface != null) {
                    var set = Predicates.typeSet(iface);
                    var desc = typeString(t.type());
                    if (!set.methods.isEmpty()) {
                        errorf(at, "cannot use " + desc + " in union (" + desc + " contains methods)");
                    } else if (t.type() == Universe.COMPARABLE) {
                        errorf(at, "cannot use comparable in union");
                    } else if (set.comparable) {
                        errorf(at, "cannot use " + desc + " in union (" + desc + " embeds comparable)");
                    }
                    continue;
                }
                for (var j = 0; j < i; j++) {
                    var o = terms.get(j);
                    if (Predicates.termSubset(t, o) || Predicates.termSubset(o, t)) {
                        errorf(at, "overlapping terms " + termString(t) + " and " + termString(o));
                        break;
                    }
                }
            }
        });
        return u;
    }

    private String termString(Type.Term t) {
        return (t.tilde() ? "~" : "") + typeString(t.type());
    }

    private Type.Term parseTilde(Ast.Expr x) {
        var tilde = false;
        if (x instanceof Ast.Operation op && op.op == Ast.Op.TILDE && op.y == null) {
            x = op.x;
            tilde = true;
        }
        var t = typExpr(x);
        if (tilde && t == Universe.COMPARABLE) {
            errorf(x, "invalid use of ~ (comparable is an interface)");
        }
        return new Type.Term(tilde, t);
    }

    Type.Signature funcType(Ast.FuncType ft, Ast.@Nullable Field recv, List<Ast.Field> tparams, @Nullable Object node) {
        var outer = scope;
        openScope(node);
        var fscope = scope;
        try {
            var sig = new Type.Signature(Type.Tuple.EMPTY, Type.Tuple.EMPTY, false);
            if (recv != null) {
                var rtype = recv.type;
                if (rtype instanceof Ast.ParenExpr p) rtype = p.x;
                if (rtype instanceof Ast.Operation op && op.op == Ast.Op.MUL && op.y == null) rtype = op.x;
                if (rtype instanceof Ast.ParenExpr p) rtype = p.x;
                if (rtype instanceof Ast.IndexExpr ix) {
                    var rparams = new ArrayList<TypeParam>();
                    for (var arg : ix.index) {
                        if (!(arg instanceof Ast.Name n)) {
                            errorf(arg, "receiver type parameter " + expr(arg) + " must be an identifier");
                            continue;
                        }
                        rparams.add(declareTypeParam(n, Universe.EMPTY_INTERFACE));
                    }
                    sig.recvTypeParams = rparams;
                    var base = genericType(ix.x, null);
                    if (base instanceof Named named) {
                        var tps = named.typeParams;
                        if (tps.size() == rparams.size()) {
                            var subst = new Predicates.Subst(this::instantiate);
                            for (var i = 0; i < tps.size(); i++) subst.map.put(tps.get(i), rparams.get(i));
                            for (var i = 0; i < tps.size(); i++) {
                                rparams.get(i).constraint = Predicates.subst(tps.get(i).constraint, subst);
                            }
                        } else if (rparams.size() < tps.size()) {
                            errorf(recv, "got " + rparams.size() + " type parameter" + (rparams.size() == 1 ? "" : "s") + ", but receiver base type declares " + tps.size());
                        } else {
                            errorf(recv, "got " + rparams.size() + " type parameters, but receiver base type declares " + tps.size());
                        }
                    }
                }
            }
            if (!tparams.isEmpty()) sig.typeParams = collectTypeParams(tparams);

            var temp = new Obj.Scope(scope, node, true);
            if (recv != null) {
                var list = collectParams(temp, List.of(recv), false);
                sig.recv = list.vars.isEmpty() ? new Obj.Var("", Universe.INVALID, recv.pos, pkg) : list.vars.get(0);
            }
            var params = collectParams(temp, ft.params, true);
            var variadic = lastVariadic;
            var results = collectParams(temp, ft.results, false);
            sig.params = params;
            sig.results = results;
            sig.variadic = variadic;
            for (var obj : temp.elems.values()) {
                var alt = fscope.insert(obj);
                if (alt != null) {
                    error(obj.pos, obj.pos + obj.name.length(), obj.name + " redeclared in this block\n\t" + where(alt.pos) + "other declaration of " + obj.name);
                }
            }
            if (node != null) funcScopes.put(node, fscope);
            return sig;
        } finally {
            scope = outer;
        }
    }

    private boolean lastVariadic;

    Type.Tuple collectParams(Obj.Scope s, List<Ast.Field> list, boolean variadicOk) {
        lastVariadic = false;
        var variadic = false;
        var vars = new ArrayList<Obj.Var>();
        Type typ = Universe.INVALID;
        Ast.Expr prev = null;
        for (var i = 0; i < list.size(); i++) {
            var f = list.get(i);
            var ftype = f.type;
            if (ftype != prev) {
                prev = ftype;
                if (ftype instanceof Ast.DotsType dt && dt.elem != null) {
                    ftype = dt.elem;
                    if (variadicOk && i == list.size() - 1) {
                        variadic = true;
                    } else {
                        errorf(dt, "can only use ... with final parameter in list");
                    }
                }
                typ = varType(ftype);
            }
            var name = f.name;
            if (name != null) {
                var par = new Obj.Var(name.value, typ, name.pos, pkg);
                par.isParam = true;
                par.owner = s.func;
                if (!name.value.equals("_")) {
                    var alt = s.insert(par);
                    if (alt != null) {
                        error(name.pos, name.pos + name.value.length(), name.value + " redeclared in this block\n\t" + where(alt.pos) + "other declaration of " + name.value);
                    }
                }
                recordDef(name, par);
                vars.add(par);
            } else {
                var par = new Obj.Var("", typ, f.pos, pkg);
                par.isParam = true;
                par.owner = s.func;
                vars.add(par);
            }
        }
        if (variadic) {
            var last = vars.get(vars.size() - 1);
            last.type = new Type.Slice(last.type());
            recordType(list.get(list.size() - 1).type, last.type());
        }
        lastVariadic = variadic;
        return vars.isEmpty() ? Type.Tuple.EMPTY : new Type.Tuple(vars);
    }

    TypeParam declareTypeParam(Ast.Name name, Type bound) {
        var tn = new Obj.TypeName(name.value, null, name.pos, pkg);
        tn.isTypeParam = true;
        var tp = new TypeParam(tn, 0, bound);
        tn.type = tp;
        declare(scope, name, tn);
        return tp;
    }

    List<TypeParam> collectTypeParams(List<Ast.Field> list) {
        var tparams = new ArrayList<TypeParam>();
        for (var i = 0; i < list.size(); i++) {
            var f = list.get(i);
            var name = f.name;
            if (name == null) continue;
            var tn = new Obj.TypeName(name.value, null, name.pos, pkg);
            tn.isTypeParam = true;
            var tp = new TypeParam(tn, i, Universe.EMPTY_INTERFACE);
            tn.type = tp;
            declare(scope, name, tn);
            tparams.add(tp);
        }
        Type bound = Universe.INVALID;
        var j = 0;
        for (var i = 0; i < list.size(); i++) {
            var f = list.get(i);
            if (f.name == null) continue;
            if (i == 0 || f.type != list.get(i - 1).type) {
                bound = bound(f.type);
                if (bound instanceof TypeParam) {
                    errorf(f.type, "cannot use a type parameter as constraint");
                    bound = Universe.INVALID;
                }
            }
            tparams.get(j++).constraint = bound;
        }
        return tparams;
    }

    Type bound(Ast.Expr x) {
        if (x instanceof Ast.Operation op && (op.op == Ast.Op.TILDE || op.op == Ast.Op.OR)) {
            var it = new Type.Interface();
            it.embeddeds.add(parseUnion(x));
            it.implicit = true;
            later.add(() -> Predicates.computeTypeSet(it, 0));
            return it;
        }
        var t = typExpr(x);
        if (t != Universe.INVALID && !(t.under() instanceof Type.Interface) && !(t instanceof TypeParam)) {
            var it = new Type.Interface();
            it.embeddeds.add(t);
            it.implicit = true;
            return it;
        }
        return t;
    }

    Type instantiatedType(Ast.Expr x, List<Ast.Expr> xlist, @Nullable Named def, Ast.Expr whole) {
        var cause = new StringBuilder();
        var gtyp = genericType(x, cause);
        if (cause.length() > 0) {
            errorf(x, "invalid operation: " + expr(whole) + " (" + cause + ")");
        }
        if (!(gtyp instanceof Named orig)) {
            setDefType(def, Universe.INVALID);
            return Universe.INVALID;
        }
        var targs = new ArrayList<Type>();
        for (var a : xlist) {
            var t = varType(a);
            if (t == Universe.INVALID) {
                setDefType(def, Universe.INVALID);
                return Universe.INVALID;
            }
            targs.add(t);
        }
        var nparams = orig.typeParams.size();
        if (targs.size() != nparams) {
            var qual = targs.size() < nparams ? "not enough" : "too many";
            errorf(whole, qual + " type arguments for type " + orig.obj.name + ": have " + targs.size() + ", want " + nparams);
            setDefType(def, Universe.INVALID);
            return Universe.INVALID;
        }
        var inst = instantiate(orig, targs);
        setDefType(def, inst);
        later.add(() -> {
            var i = verify(orig.typeParams, targs);
            if (i >= 0) {
                var at = i < xlist.size() ? xlist.get(i) : whole;
                errorf(at, verifyCause);
            }
        });
        return inst;
    }

    String verifyCause = "";

    int verify(List<TypeParam> tparams, List<Type> targs) {
        var subst = new Predicates.Subst(this::instantiate);
        for (var i = 0; i < tparams.size() && i < targs.size(); i++) subst.map.put(tparams.get(i), targs.get(i));
        for (var i = 0; i < tparams.size() && i < targs.size(); i++) {
            var bound = Predicates.subst(tparams.get(i).constraint, subst);
            var cause = new StringBuilder();
            if (!implementsType(targs.get(i), bound, true, cause)) {
                verifyCause = cause.toString();
                return i;
            }
        }
        return -1;
    }

    Type instantiate(Named orig, List<Type> args) {
        Languages.checkCancelled();
        var list = instances.computeIfAbsent(orig, k -> new ArrayList<>());
        outer:
        for (var inst : list) {
            for (var i = 0; i < args.size(); i++) {
                if (!Predicates.identical(inst.typeArgs.get(i), args.get(i))) continue outer;
            }
            return inst;
        }
        var inst = new Named(orig.obj, null);
        inst.origin = orig;
        inst.typeArgs = new ArrayList<>(args);
        list.add(inst);
        inst.resolver = () -> {
            var u = orig.under();
            var subst = new Predicates.Subst(this::instantiate);
            for (var i = 0; i < orig.typeParams.size() && i < args.size(); i++) subst.map.put(orig.typeParams.get(i), args.get(i));
            inst.underlying = Predicates.subst(u, subst);
        };
        inst.expander = () -> expandMethods(orig, inst);
        return inst;
    }

    void expandMethods(Named orig, Named inst) {
        for (var m : new ArrayList<>(orig.methods)) {
            if (m.type == null) objDecl(m);
            var sig = m.sig();
            var subst = new Predicates.Subst(this::instantiate);
            var rparams = sig.recvTypeParams;
            for (var i = 0; i < rparams.size() && i < inst.typeArgs.size(); i++) subst.map.put(rparams.get(i), inst.typeArgs.get(i));
            var nsig = (Type.Signature) Predicates.subst(sig, subst);
            if (nsig == sig) {
                nsig = new Type.Signature(sig.params, sig.results, sig.variadic);
            }
            var recv = sig.recv;
            if (recv != null) {
                var rt = recv.type();
                var nr = new Obj.Var(recv.name, rt instanceof Type.Pointer ? new Type.Pointer(inst) : inst, recv.pos, recv.pkg);
                nr.isParam = true;
                nsig.recv = nr;
            }
            var nm = new Obj.Func(m.name, nsig, m.pos, m.pkg);
            nm.isMethod = true;
            nm.ptrRecv = m.ptrRecv;
            nm.origin = m;
            nm.recvNamed = inst;
            nm.decl = m.decl;
            nm.external = m.external;
            inst.methods.add(nm);
        }
    }

    abstract boolean implementsType(Type v, Type t, boolean constraint, @Nullable StringBuilder cause);
}
