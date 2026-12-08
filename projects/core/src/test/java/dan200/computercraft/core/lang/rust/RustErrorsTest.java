// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RustErrorsTest {
    record Case(String name, String source, String expected) {
        @Override
        public String toString() {
            return name;
        }
    }

    static List<Case> cases() {
        return List.of(
            new Case("mismatch", "fn main() {\n    let x: i32 = \"hello\";\n}\n", "2:18: mismatched types: expected `i32`, found `&str`"),
            new Case("unknown_var", "fn main() {\n    println!(\"{}\", y);\n}\n", "2:20: cannot find value `y` in this scope"),
            new Case("unknown_fn", "fn main() {\n    foo();\n}\n", "2:5: cannot find function `foo` in this scope"),
            new Case("arg_count", "fn f(a: i32) {}\nfn main() {\n    f(1, 2);\n}\n", "3:5: this function takes 1 argument but 2 arguments were supplied"),
            new Case("no_method", "fn main() {\n    let v = vec![1];\n    v.foo();\n}\n", "3:7: no method named `foo` found for struct `Vec<{integer}>` in the current scope"),
            new Case("assign_twice", "fn main() {\n    let x = 5;\n    x = 6;\n    println!(\"{}\", x);\n}\n", "3:5: cannot assign twice to immutable variable `x`"),
            new Case("borrow_mut", "fn main() {\n    let v = vec![1];\n    v.push(2);\n}\n", "3:5: cannot borrow `v` as mutable, as it is not declared as mutable"),
            new Case("non_exhaustive", "fn main() {\n    let x = 3;\n    match x {\n        1 => println!(\"one\"),\n    }\n}\n",
                "3:11: non-exhaustive patterns: `i32::MIN..=0_i32` and `2_i32..=i32::MAX` not covered"),
            new Case("no_display", "struct P;\nfn main() {\n    println!(\"{}\", P);\n}\n", "3:20: `P` doesn't implement `std::fmt::Display`"),
            new Case("unknown_type", "fn main() {\n    let x: Foo = 1;\n}\n", "2:12: cannot find type `Foo` in this scope"),
            new Case("syntax", "fn main() {\n    let x = ;\n}\n", "2:13: expected expression, found `;`"),
            new Case("return_type", "fn f() -> i32 {\n    \"a\"\n}\nfn main() { f(); }\n", "2:5: mismatched types: expected `i32`, found `&str`"),
            new Case("no_field", "struct P { x: i32 }\nfn main() {\n    let p = P { x: 1 };\n    println!(\"{}\", p.y);\n}\n", "4:22: no field `y` on type `P`"),
            new Case("private_field", "mod m { pub struct P { x: i32 } impl P { pub fn new() -> P { P { x: 1 } } } }\nfn main() {\n    let p = m::P::new();\n    println!(\"{}\", p.x);\n}\n",
                "4:22: field `x` of struct `P` is private"),
            new Case("str_plus_str", "fn main() {\n    let a = \"x\";\n    let b = a + \"y\";\n}\n", "3:15: cannot add `&str` to `&str`"),
            new Case("missing_field", "struct P { x: i32, y: i32 }\nfn main() {\n    let p = P { x: 1 };\n}\n", "3:13: missing field `y` in initializer of `P`"),
            new Case("deref_int", "fn main() {\n    let x = 5;\n    let y = *x;\n}\n", "3:13: type `{integer}` cannot be dereferenced"),
            new Case("call_non_fn", "fn main() {\n    let x = 5;\n    x();\n}\n", "3:5: expected function, found `{integer}`"),
            new Case("question_in_main", "fn main() {\n    let n: i32 = \"5\".parse()?;\n}\n", "2:29: the `?` operator can only be used in a function that returns `Result` or `Option`"),
            new Case("trait_not_in_scope", "fn main() {\n    let out = std::io::stdout();\n    out.flush().unwrap();\n}\n", "3:9: no method named `flush` found")
        );
    }

    record Lints(String name, String source, List<String> expected) {
        @Override
        public String toString() {
            return name;
        }
    }

    static List<Lints> lints() {
        return List.of(
            new Lints("error_hides_unused", "fn main() {\n    let x: i32 = true;\n}\n",
                List.of("2:18: error: mismatched types: expected `i32`, found `bool`")),
            new Lints("other_fn_keeps_unused", "fn other() {\n    let unused = 5;\n}\n\nfn main() {\n    let x: i32 = true;\n    other();\n}\n",
                List.of("2:9: warning: unused variable: `unused`", "6:18: error: mismatched types: expected `i32`, found `bool`")),
            new Lints("resolve_error_hides_unused", "fn main() {\n    let y = 1;\n    let x: i32 = undefined_fn();\n}\n",
                List.of("3:18: error: cannot find function `undefined_fn` in this scope")),
            new Lints("unused_when_fine", "fn main() {\n    let y = 1;\n}\n", List.of("2:9: warning: unused variable: `y`"))
        );
    }

    @ParameterizedTest
    @MethodSource("lints")
    public void lintsAsRustc(Lints c) {
        var found = new RustCompiler().check(c.source()).stream()
            .map(d -> d.line() + ":" + d.column() + ": " + (d.isError() ? "error" : "warning") + ": " + d.message())
            .toList();
        assertEquals(c.expected(), found);
    }

    @ParameterizedTest
    @MethodSource("cases")
    public void reported(Case c) {
        var result = LuaHarness.compileAndRun("rust", c.source());
        var error = result.error();
        assertTrue(error != null && error.startsWith("compile error"), () -> "Expected a compile error, got " + result.all());
        assertTrue(error.contains(c.expected()), () -> "Expected\n" + c.expected() + "\nin\n" + error);
    }

    @ParameterizedTest
    @MethodSource("cases")
    public void checkFindsTheSameProblem(Case c) {
        var problems = new RustCompiler().check(c.source());
        var first = problems.stream().filter(d -> d.isError()).findFirst().orElse(null);
        assertTrue(first != null, "check() found nothing");
        assertNull(problems.stream().filter(d -> d.isError() && d.line() < first.line()).findFirst().orElse(null));
    }
}
