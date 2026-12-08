// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.CompileResult;
import dan200.computercraft.core.lang.Diagnostic;
import dan200.computercraft.core.lang.LanguageCompiler;
import dan200.computercraft.core.lang.rust.Types.FnDef;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class RustCompiler implements LanguageCompiler {
    @Override
    public String id() {
        return "rust";
    }

    @Override
    public String name() {
        return "Rust";
    }

    @Override
    public List<String> extensions() {
        return List.of("rs");
    }

    record Front(Resolver resolver, Checker checker, @Nullable FnDef main) {
    }

    static String decodeSource(String source) {
        var bytes = new byte[source.length()];
        var high = false;
        for (var i = 0; i < source.length(); i++) {
            var c = source.charAt(i);
            if (c > 255) return source;
            if (c > 127) high = true;
            bytes[i] = (byte) c;
        }
        if (!high) return source;
        var decoder = java.nio.charset.StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT);
        try {
            return decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            return source;
        }
    }

    @Override
    public CompileResult compile(String rawSource, String chunkName) {
        var source = decodeSource(rawSource);
        var diagnostics = new Diagnostics(source);
        var front = analyze(source, diagnostics);
        if (diagnostics.hasErrors() || front == null) return new CompileResult(null, diagnostics.sorted());
        var main = front.main();
        if (main == null) return new CompileResult(null, diagnostics.sorted());
        var lua = new Codegen(front.checker(), diagnostics, chunkName).generate(main);
        if (diagnostics.hasErrors()) return new CompileResult(null, diagnostics.sorted());
        return new CompileResult(lua, diagnostics.sorted());
    }

    @Override
    public List<Diagnostic> check(String rawSource) {
        var source = decodeSource(rawSource);
        var diagnostics = new Diagnostics(source);
        analyze(source, diagnostics);
        return diagnostics.sorted();
    }

    static Ast.Crate parse(String source, Diagnostics diagnostics) {
        var tokens = new RustLexer(source, diagnostics).lex();
        return new RustParser(tokens, diagnostics).parseCrate();
    }

    static @Nullable Front analyze(String source, Diagnostics diagnostics) {
        var std = Std.crate();
        var user = parse(source, diagnostics);
        var stdDiagnostics = new Diagnostics(Std.source());
        var resolver = new Resolver(diagnostics);
        resolver.collectCrate(std, resolver.stdRoot);
        for (var name : List.of("cc", "rand")) {
            var crate = resolver.stdRoot.types.get(name + "_crate");
            if (crate instanceof Types.ModuleDef m) resolver.crates.put(name, m);
        }
        resolver.collectCrate(user, resolver.userRoot);
        resolver.buildPrelude();
        var checker = new Checker(resolver, diagnostics, stdDiagnostics);
        checker.lowerSignatures();
        resolver.checkImports();
        checker.checkUserBodies();

        FnDef main = null;
        if (resolver.userRoot.values.get("main") instanceof FnDef f && f.ast != null) {
            main = f;
            if (!f.params.isEmpty()) diagnostics.error(f.ast.nameStart(), f.ast.nameEnd(), "`main` function cannot have parameters");
            if (!f.generics.isEmpty()) diagnostics.error(f.ast.nameStart(), f.ast.nameEnd(), "`main` function is not allowed to have generic parameters");
        } else if (!diagnostics.hasErrors()) {
            diagnostics.error(Math.max(0, source.length() - 1), source.length(), "`main` function not found in crate: add `fn main() { }` to run this program");
        }
        lastStdErrors = stdDiagnostics.sorted().stream().filter(Diagnostic::isError).map(d -> d.line() + ":" + d.column() + ": " + d.message()).toList();
        return new Front(resolver, checker, main);
    }

    static volatile List<String> lastStdErrors = List.of();
}
