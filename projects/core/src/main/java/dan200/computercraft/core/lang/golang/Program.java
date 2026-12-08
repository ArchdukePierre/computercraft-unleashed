// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class Program {
    final Info info = new Info();
    final List<CheckBase.Err> errors = new ArrayList<>();
    final IdentityHashMap<Type.Named, List<Type.Named>> instances = new IdentityHashMap<>();
    final Map<String, Obj.Pkg> packages = new HashMap<>();
    final IdentityHashMap<Obj.Pkg, List<Checker.DeclInfo>> varOrder = new IdentityHashMap<>();
    final IdentityHashMap<Obj.Pkg, Checker> checkers = new IdentityHashMap<>();
    private final Set<String> loading = new HashSet<>();

    final java.util.Set<Integer> failedImports = new java.util.HashSet<>();

    Obj.@Nullable Pkg importPackage(String path, CheckBase from, Ast.ImportDecl imp) {
        var cached = packages.get(path);
        if (cached != null) return cached;
        var source = Std.source(path);
        if (source == null) {
            var known = Std.isRealGoPackage(path);
            String msg;
            if (known) {
                msg = "package " + path + " is not available on CC computers";
            } else if (path.contains(".") && path.contains("/")) {
                msg = "no required module provides package " + path + "; to add it:\n\tgo get " + path;
            } else {
                msg = "package " + path + " is not in std (/usr/local/go/src/" + path + ")";
            }
            from.error(imp.path.pos, Ast.endPos(imp.path, from.src), msg);
            if (!from.library) failedImports.add(imp.path.pos);
            return null;
        }
        if (!loading.add(path)) {
            from.error(imp.path.pos, Ast.endPos(imp.path, from.src), "import cycle not allowed");
            return null;
        }
        try {
            Ast.File file;
            try {
                file = new Parser(source).file();
            } catch (Lexer.SyntaxFailure e) {
                var lines = new LineMap(source);
                from.error(imp.path.pos, imp.path.pos + 1, "internal error: library " + path + ":" + lines.line(e.pos) + ":" + lines.column(e.pos) + ": " + e.getMessage());
                return null;
            }
            var name = file.pkgName == null ? path : file.pkgName.value;
            var pkg = new Obj.Pkg(path, name, true);
            packages.put(path, pkg);
            var checker = new Checker(this, pkg, source, "std/" + path + ".go", true);
            checkers.put(pkg, checker);
            info.libFiles.put(path, file);
            checker.checkFile(file);
            info.packages.add(pkg);
            return pkg;
        } finally {
            loading.remove(path);
        }
    }
}
