// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.golang.Type.Basic;
import dan200.computercraft.core.lang.golang.Type.Named;
import org.jspecify.annotations.Nullable;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Gen {
    static final char TOK = marker(1);
    static final char LINE = marker(3);
    private static final int MAX_TOP_LOCALS = 110;

    private static final Set<String> LUA_KEYWORDS = Set.of(
        "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto", "if", "in", "local", "nil",
        "not", "or", "repeat", "return", "then", "true", "until", "while"
    );

    final Program program;
    final Info info;
    final Obj.Pkg mainPkg;
    final String chunkName;
    final LuaOut out;
    final LineMap lines;

    private final List<String> topNames = new ArrayList<>();
    private final Map<String, Integer> topIds = new HashMap<>();
    private final IdentityHashMap<Obj, String> objNames = new IdentityHashMap<>();
    private final Map<String, String> rtUsed = new LinkedHashMap<>();
    private final Map<String, String> modules = new LinkedHashMap<>();
    private final java.util.Set<String> mutableNames = new java.util.HashSet<>();
    private static final char MIRRORS = marker(2);
    final StringBuilder setup = new StringBuilder();
    final StringBuilder setupLate = new StringBuilder();

    private final ArrayDeque<Runnable> work = new ArrayDeque<>();
    private final IdentityHashMap<Obj, Boolean> emitted = new IdentityHashMap<>();
    private final Map<String, String> instanceNames = new HashMap<>();
    final Descs descs;
    private final Map<String, String> bigConsts = new HashMap<>();
    private final Map<Obj.Pkg, List<String>> libInits = new LinkedHashMap<>();
    private final List<String> userInits = new ArrayList<>();
    final Map<String, String> funcNames = new LinkedHashMap<>();

    Gen(Program program, Obj.Pkg mainPkg, String src, String chunkName) {
        this.program = program;
        this.info = program.info;
        this.mainPkg = mainPkg;
        this.chunkName = chunkName;
        this.lines = new LineMap(src);
        this.out = new LuaOut(lines.lineCount());
        this.descs = new Descs(this);
    }

    static String luaName(String name) {
        var ascii = true;
        for (var i = 0; i < name.length(); i++) {
            if (name.charAt(i) >= 0x80) {
                ascii = false;
                break;
            }
        }
        if (!ascii) {
            var sb = new StringBuilder("_u");
            for (var i = 0; i < name.length(); i++) {
                var c = name.charAt(i);
                if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')) {
                    sb.append(c);
                } else {
                    sb.append('_').append(Integer.toHexString(c & 0xFF));
                }
            }
            return sb.toString();
        }
        if (name.startsWith("_")) name = "_x" + name;
        if (name.endsWith("_")) name = name + "_";
        if (LUA_KEYWORDS.contains(name)) name = name + "_";
        return name;
    }

    String top(String name) {
        var id = topIds.get(name);
        if (id == null) {
            id = topNames.size();
            topNames.add(name);
            topIds.put(name, id);
        }
        return TOK + Integer.toString(id) + TOK;
    }

    String tickCounter() {
        mutableNames.add("_Rtk");
        return top("_Rtk");
    }

    String rt(String name) {
        var local = "_R" + name;
        rtUsed.putIfAbsent(local, "_R." + name);
        return top(local);
    }

    String module(Obj.Pkg pkg) {
        var local = "_P" + pkg.path.replace('/', '_');
        if (!modules.containsKey(local)) modules.put(local, "_R.pkg(\"" + pkg.path + "\")");
        return top(local);
    }

    static String sanitize(String s) {
        var sb = new StringBuilder();
        for (var i = 0; i < s.length(); i++) {
            var c = s.charAt(i);
            sb.append((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') ? c : '_');
        }
        return sb.toString();
    }

    String objName(Obj obj) {
        var n = objNames.get(obj);
        if (n != null) return n;
        var pkg = obj.pkg;
        String name;
        if (obj instanceof Obj.Func f && f.isMethod) {
            var recv = f.recvNamed != null ? f.recvNamed.orig().obj.name : "T";
            name = (pkg == mainPkg ? "_M" : "_L" + sanitize(pkg == null ? "" : pkg.path) + "_") + sanitize(recv) + "_" + sanitize(f.name);
        } else if (pkg == mainPkg) {
            name = luaName(obj.name);
        } else {
            name = "_L" + sanitize(pkg == null ? "" : pkg.path) + "_" + sanitize(obj.name);
        }
        var base = name;
        var i = 2;
        while (objNames.containsValue(name)) name = base + "_" + i++;
        objNames.put(obj, name);
        return name;
    }

    String ref(Obj obj) {
        if (obj instanceof Obj.Func f) {
            requireFunc(f);
            if (f.external) return externalRef(f);
        } else if (obj instanceof Obj.Var v && v.packageLevel) {
            requireVar(v);
            mutableNames.add(objName(obj));
        }
        return top(objName(obj));
    }

    private String externalRef(Obj.Func f) {
        var pkg = f.pkg;
        if (pkg == null) return "nil";
        var key = f.isMethod && f.recvNamed != null ? f.recvNamed.orig().obj.name + "_" + f.name : f.name;
        if (LUA_KEYWORDS.contains(key)) return module(pkg) + "[\"" + key + "\"]";
        return module(pkg) + "." + key;
    }

    String bigInt(BigInteger v, boolean unsigned) {
        var key = (unsigned ? "u" : "s") + v;
        var name = bigConsts.get(key);
        if (name != null) return top(name);
        name = "_K" + bigConsts.size();
        bigConsts.put(key, name);
        var bits = v.signum() < 0 ? v.add(BigInteger.ONE.shiftLeft(64)) : v;
        var hi = bits.shiftRight(32).longValue() & 0xFFFFFFFFL;
        var lo = bits.longValue() & 0xFFFFFFFFL;
        setup.append(top(name)).append(" = ").append(rt(unsigned ? "ubox" : "ibox")).append('(').append(hi).append(", ").append(lo).append(");\n");
        return top(name);
    }

    static String luaString(String s) {
        var sb = new StringBuilder(s.length() + 2);
        sb.append('"');
        for (var i = 0; i < s.length(); i++) {
            var c = s.charAt(i) & 0xFF;
            if (c == '"' || c == '\\') {
                sb.append('\\').append((char) c);
            } else if (c >= 0x20 && c < 0x7F) {
                sb.append((char) c);
            } else if (c == '\n') {
                sb.append("\\n");
            } else {
                sb.append('\\');
                if (c < 100) sb.append('0');
                if (c < 10) sb.append('0');
                sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    void requireFunc(Obj.Func f) {
        var o = f.orig();
        if (emitted.containsKey(o)) return;
        emitted.put(o, true);
        if (o.external || o.decl == null) return;
        if (!o.sig().typeParams.isEmpty() || (o.isMethod && o.recvNamed != null && !o.recvNamed.typeParams.isEmpty())) return;
        if (o.pkg == mainPkg) return;
        work.add(() -> emitFunc(o, null, objName(o)));
    }

    void requireVar(Obj.Var v) {
        if (emitted.containsKey(v)) return;
        emitted.put(v, true);
        if (v.pkg == mainPkg) return;
        work.add(() -> emitLibVar(v));
    }

    String instance(Obj.Func f, List<Type> targs) {
        var o = f.orig();
        var key = System.identityHashCode(o) + ":" + o.name + "[" + typeKey(targs) + "]";
        var name = instanceNames.get(key);
        if (name == null) {
            name = "_G" + instanceNames.size() + "_" + sanitize(o.name);
            instanceNames.put(key, name);
            var finalName = name;
            var subst = new Predicates.Subst(this::instantiate);
            var sig = o.sig();
            var tparams = o.isMethod ? sig.recvTypeParams : sig.typeParams;
            for (var i = 0; i < tparams.size() && i < targs.size(); i++) subst.map.put(tparams.get(i), targs.get(i));
            if (o.external) {
                return externalRef(o);
            }
            work.add(() -> emitFunc(o, subst, finalName));
        }
        return top(name);
    }

    Type instantiate(Named orig, List<Type> args) {
        Languages.checkCancelled();
        var checker = program.checkers.get(mainPkg);
        if (checker == null) return orig;
        return checker.instantiate(orig, args);
    }

    static String typeKey(List<Type> types) {
        var sb = new StringBuilder();
        for (var t : types) {
            if (sb.length() > 0) sb.append(',');
            sb.append(Descs.key(t));
        }
        return sb.toString();
    }

    private void runWork() {
        for (var job = work.poll(); job != null; job = work.poll()) job.run();
    }

    String generate() {
        out.main();
        var userFuncs = new ArrayList<Obj.Func>();
        for (var f : info.funcs) {
            if (f.pkg == mainPkg) userFuncs.add(f);
        }
        for (var f : userFuncs) {
            var generic = !f.sig().typeParams.isEmpty() || (f.isMethod && f.recvNamed != null && !f.recvNamed.typeParams.isEmpty());
            emitted.put(f, true);
            if (generic) continue;
            emitFunc(f, null, f.name.equals("init") && !f.isMethod ? "_Iinit" + userInits.size() : objName(f));
            if (f.name.equals("init") && !f.isMethod) userInits.add(top("_Iinit" + userInits.size()));
        }
        var checker = program.checkers.get(mainPkg);
        var order = program.varOrder.get(mainPkg);
        var userVarInits = new ArrayList<String>();
        if (order != null && checker != null) {
            for (var d : order) userVarInits.add(emitVarInit(checker, d, false));
        }
        runWork();
        out.extra("setup");
        runWork();

        var tail = new StringBuilder();
        tail.append('\n');
        tail.append(setup);
        descs.emitAll(tail);
        while (!work.isEmpty()) {
            out.extra("setup");
            runWork();
            descs.emitAll(tail);
        }
        tail.append(setupLate);
        if (topIds.containsKey("_Rtk")) tail.append(top("_Rtk")).append(" = 4096;\n");
        tail.append(MIRRORS);
        tail.append(zeroPackageVars());
        var allInits = new ArrayList<String>();
        for (var pkg : info.packages) {
            var inits = libInits.get(pkg);
            if (inits != null) allInits.addAll(inits);
        }
        for (var s : userVarInits) {
            if (!s.isEmpty()) allInits.add(s);
        }
        allInits.addAll(userInits);
        var mainObj = mainPkg.scope.lookupLocal("main");
        var mainRef = mainObj instanceof Obj.Func ? top(objName(mainObj)) : "nil";
        tail.append("return ").append(rt("start")).append('(').append(mainRef).append(", {");
        for (var i = 0; i < allInits.size(); i++) {
            if (i > 0) tail.append(", ");
            tail.append(allInits.get(i));
        }
        tail.append("}, ").append(lineInfo()).append(", ...)\n");
        out.extra("setup");
        out.w(tail.toString());

        var code = out.build();
        var n = topNames.size();
        var plan = Tokens.plan(code, n);
        var byUse = new ArrayList<Integer>();
        for (var i = 0; i < n; i++) byUse.add(i);
        byUse.sort((x, y) -> plan.totals[y] != plan.totals[x] ? plan.totals[y] - plan.totals[x] : x - y);
        var isLocal = new boolean[n];
        var localCount = 3;
        for (var id : byUse) {
            var name = topNames.get(id);
            if (mutableNames.contains(name) && plan.indirectAnywhere.get(id)) continue;
            if (localCount >= MAX_TOP_LOCALS) break;
            isLocal[id] = true;
            localCount++;
        }
        var direct = new String[n];
        var indirect = new String[n];
        var prologue = new StringBuilder();
        prologue.append("local _R = require(\"cc.internal.golang.rt\"); local _T = {}; local _X = {}; ");
        var plainLocals = new ArrayList<String>();
        var mirrors = new StringBuilder();
        for (var id = 0; id < n; id++) {
            var name = topNames.get(id);
            var rtExpr = rtUsed.get(name);
            var slot = "_X[" + (id + 1) + "]";
            if (rtExpr != null) {
                indirect[id] = rtExpr;
                direct[id] = isLocal[id] ? name : rtExpr;
                if (isLocal[id]) prologue.append("local ").append(name).append(" = ").append(rtExpr).append("; ");
                continue;
            }
            indirect[id] = slot;
            direct[id] = isLocal[id] ? name : slot;
            var moduleExpr = modules.get(name);
            if (moduleExpr != null) {
                prologue.append(isLocal[id] ? "local " + name : slot).append(" = ").append(moduleExpr).append("; ");
            } else if (isLocal[id]) {
                plainLocals.add(name);
            }
            if (isLocal[id] && plan.indirectAnywhere.get(id)) mirrors.append(slot).append(" = ").append(name).append("; ");
        }
        for (var i = 0; i < plainLocals.size(); i += 50) {
            prologue.append("local ").append(String.join(", ", plainLocals.subList(i, Math.min(plainLocals.size(), i + 50)))).append("; ");
        }
        var resolved = Tokens.resolve(code, plan, direct, indirect).replace(String.valueOf(MIRRORS), mirrors.toString());
        return prologue + resolved;
    }

    private String lineInfo() {
        var sb = new StringBuilder("{chunk = ").append(luaString(chunkName)).append(", lines = ").append(out.lineCount()).append(", extra = {");
        var files = new LinkedHashMap<String, Integer>();
        var first = true;
        for (var i = 0; i < out.extraLines.size(); i++) {
            var goLine = out.extraLines.get(i);
            if (goLine <= 0) continue;
            var file = out.extraFiles.get(i);
            var fid = files.computeIfAbsent(file, k -> files.size() + 1);
            if (!first) sb.append(',');
            first = false;
            sb.append('[').append(out.lineCount() + i).append("]={").append(fid).append(',').append(goLine).append('}');
        }
        sb.append("}, files = {");
        first = true;
        for (var f : files.keySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append(luaString(f));
        }
        sb.append("}, funcs = {");
        first = true;
        for (var e : funcNames.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append('[').append(e.getKey()).append("]=").append(luaString(e.getValue()));
        }
        sb.append("}}");
        return sb.toString();
    }

    private String zeroPackageVars() {
        var sb = new StringBuilder();
        for (var pkg : info.packages) {
            for (var obj : pkg.objects) {
                if (!(obj instanceof Obj.Var v) || !v.packageLevel) continue;
                if (pkg != mainPkg && !emitted.containsKey(v)) continue;
                var z = FuncGen.zeroValue(this, v.type(), null);
                if (FuncGen.needsCell(v)) z = "{" + z + "}";
                if (z.equals("nil")) continue;
                mutableNames.add(objName(v));
                sb.append(top(objName(v))).append(" = ").append(z).append(";\n");
            }
        }
        return sb.toString();
    }

    void emitFunc(Obj.Func f, Predicates.@Nullable Subst subst, String name) {
        var decl = f.decl;
        if (decl == null || decl.body == null) return;
        var lib = f.pkg != mainPkg || subst != null;
        if (lib) {
            var pkg = f.pkg;
            out.extra(pkg == null || pkg == mainPkg ? "main.go" : "std/" + pkg.path + ".go");
        } else {
            out.main();
        }
        var fileLines = lib && f.pkg != mainPkg ? libLines(f.pkg) : lines;
        var gen = new FuncGen(this, f.pkg == null ? mainPkg : f.pkg, fileLines, subst);
        var startLine = fileLines.line(decl.pos);
        out.at(startLine);
        var luaLine = out.inExtra() ? out.lineCount() + out.extraLineCount() : startLine;
        funcNames.putIfAbsent(Integer.toString(luaLine), goFuncName(f));
        out.w(top(name) + " = ");
        gen.function(decl, f.sig(), subst);
        out.w(";");
        if (lib) out.main();
    }

    private final IdentityHashMap<Obj.Pkg, LineMap> libLineMaps = new IdentityHashMap<>();

    LineMap libLines(Obj.@Nullable Pkg pkg) {
        if (pkg == null || pkg == mainPkg) return lines;
        return libLineMaps.computeIfAbsent(pkg, p -> {
            var s = Std.source(p.path);
            return new LineMap(s == null ? "" : s);
        });
    }

    static String goFuncName(Obj.Func f) {
        var pkg = f.pkg;
        var p = pkg == null ? "main" : pkg.name;
        if (f.isMethod && f.recvNamed != null) {
            var ptr = Predicates.ptrRecv(f);
            return p + "." + (ptr ? "(*" + f.recvNamed.orig().obj.name + ")" : f.recvNamed.orig().obj.name) + "." + f.name;
        }
        return p + "." + f.name;
    }

    private void emitLibVar(Obj.Var v) {
        var pkg = v.pkg;
        if (pkg == null) return;
        var checker = program.checkers.get(pkg);
        var order = program.varOrder.get(pkg);
        if (checker == null || order == null) return;
        for (var d : order) {
            var vd = (Ast.VarDecl) d.decl;
            var has = false;
            for (var n : vd.names) {
                if (info.defs.get(n) == v) has = true;
            }
            if (!has) continue;
            for (var n : vd.names) {
                var o = info.defs.get(n);
                if (o != null) emitted.put(o, true);
            }
            var init = emitVarInit(checker, d, true);
            if (!init.isEmpty()) libInits.computeIfAbsent(pkg, k -> new ArrayList<>()).add(init);
            var list = libInits.get(pkg);
            if (list != null) list.sort((a, b) -> Integer.compare(initPos.getOrDefault(a, 0), initPos.getOrDefault(b, 0)));
        }
    }

    private final Map<String, Integer> initPos = new HashMap<>();

    private String emitVarInit(Checker checker, Checker.DeclInfo d, boolean lib) {
        var vd = (Ast.VarDecl) d.decl;
        if (vd.values.isEmpty()) return "";
        var pkg = checker.pkg;
        if (lib) {
            out.extra("std/" + pkg.path + ".go");
        } else {
            out.main();
        }
        var fileLines = lib ? libLines(pkg) : lines;
        var gen = new FuncGen(this, pkg, fileLines, null);
        var name = "_I" + sanitize(pkg.path) + "_" + sanitize(vd.names.get(0).value) + "_" + initPos.size();
        out.at(fileLines.line(vd.pos));
        out.w(top(name) + " = function() ");
        gen.packageVarInit(vd, d);
        out.w(" end;");
        if (lib) out.main();
        var ref = top(name);
        var order = program.varOrder.get(pkg);
        initPos.put(ref, order == null ? 0 : order.indexOf(d));
        return ref;
    }

    static boolean isBasic(Type t, Type.Kind... kinds) {
        if (!(t.under() instanceof Basic b)) return false;
        for (var k : kinds) {
            if (b.kind == k) return true;
        }
        return false;
    }

    static boolean isAggregate(Type t) {
        var u = t.under();
        return u instanceof Type.Struct || u instanceof Type.Array;
    }

    private static char marker(int code) {
        return (char) code;
    }
}
