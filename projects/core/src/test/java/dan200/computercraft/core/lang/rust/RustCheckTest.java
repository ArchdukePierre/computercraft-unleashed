// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RustCheckTest {
    private static String check(String source) {
        var diagnostics = new Diagnostics(source);
        RustCompiler.analyze(source, diagnostics);
        var errors = new ArrayList<dan200.computercraft.core.lang.Diagnostic>();
        for (var d : diagnostics.sorted()) {
            if (d.isError()) errors.add(d);
        }
        return LuaHarness.describe(errors);
    }

    @Test
    public void stdParses() {
        assertEquals("", String.join("\n", Std.parseErrors()));
    }

    @Test
    public void stdSignaturesLower() {
        check("fn main() {}");
        assertEquals("", String.join("\n", RustCompiler.lastStdErrors));
    }

    @Test
    public void stdBodiesCheck() {
        var diagnostics = new Diagnostics("fn main() {}");
        var front = RustCompiler.analyze("fn main() {}", diagnostics);
        assertTrue(front != null);
        var checker = front.checker();
        var res = front.resolver();
        for (var i = 0; i < res.fns.size(); i++) {
            var fn = res.fns.get(i);
            if (fn.std && fn.ast != null && fn.ast.body() != null) checker.ensureBody(fn);
        }
        for (var i = 0; i < res.impls.size(); i++) {
            for (var fn : res.impls.get(i).methods.values()) {
                if (fn.std && fn.ast != null && fn.ast.body() != null) checker.ensureBody(fn);
            }
        }
        for (var i = 0; i < res.traits.size(); i++) {
            for (var fn : res.traits.get(i).methods.values()) {
                if (fn.std && fn.ast != null && fn.ast.body() != null) checker.ensureBody(fn);
            }
        }
        var lines = Std.source().split("\n", -1);
        var errors = checker.stdDiag.sorted().stream().filter(d -> d.isError())
            .map(d -> d.line() + ":" + d.column() + ": " + d.message() + "   | " + lines[d.line() - 1].strip()).toList();
        assertEquals("", String.join("\n", errors.subList(0, Math.min(errors.size(), 40))));
    }

    @Test
    public void acceptsValidPrograms() {
        assertEquals("", check("""
            use std::collections::HashMap;
            use std::fmt;

            #[derive(Debug, Clone, PartialEq)]
            struct Point { x: f64, y: f64 }

            impl Point {
                fn new(x: f64, y: f64) -> Self { Point { x, y } }
                fn dist(&self, other: &Point) -> f64 { ((self.x - other.x).powi(2) + (self.y - other.y).powi(2)).sqrt() }
            }

            impl fmt::Display for Point {
                fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result { write!(f, "({}, {})", self.x, self.y) }
            }

            enum Shape { Circle(f64), Rect { w: f64, h: f64 } }

            fn area(s: &Shape) -> f64 {
                match s {
                    Shape::Circle(r) => 3.14 * r * r,
                    Shape::Rect { w, h } => w * h,
                }
            }

            fn main() {
                let p = Point::new(1.0, 2.0);
                let q = Point { x: 4.0, y: 6.0 };
                println!("{} {:?} {:.2}", p, q, p.dist(&q));
                let shapes = vec![Shape::Circle(1.0), Shape::Rect { w: 2.0, h: 3.0 }];
                let total: f64 = shapes.iter().map(area).sum();
                println!("{}", total);
                let mut counts: HashMap<String, i32> = HashMap::new();
                for word in "a b a c".split_whitespace() {
                    *counts.entry(word.to_string()).or_insert(0) += 1;
                }
                let mut v: Vec<i32> = (1..=10).filter(|n| n % 2 == 0).collect();
                v.sort_by(|a, b| b.cmp(a));
                let s: String = v.iter().map(|n| n.to_string()).collect::<Vec<_>>().join(", ");
                println!("{s}");
                if let Some(x) = v.first() { println!("{}", x); }
                let opt: Option<i32> = None;
                println!("{}", opt.unwrap_or(5));
            }
            """));
    }

    @Test
    public void reportsTypeErrors() {
        assertTrue(check("fn main() { let x: i32 = \"hi\"; }").contains("mismatched types: expected `i32`, found `&str`"));
        assertTrue(check("fn main() { let x = 5; x = 6; }").contains("cannot assign twice to immutable variable `x`"));
        assertTrue(check("fn main() { let v = Vec::new(); v.push(1); }").contains("cannot borrow `v` as mutable"));
        assertTrue(check("fn main() { println!(\"{}\", y); }").contains("cannot find value `y` in this scope"));
        assertTrue(check("fn main() { let x = 5; x.foo(); }").contains("no method named `foo`"));
        assertTrue(check("fn f(a: i32) {} fn main() { f(1, 2); }").contains("this function takes 1 argument but 2 arguments were supplied"));
        assertTrue(check("enum E { A, B } fn main() { let e = E::A; match e { E::A => {} } }").contains("non-exhaustive patterns: `E::B` not covered"));
        assertTrue(check("fn main() { let o: Option<i32> = None; match o { Some(_) => {} } }").contains("non-exhaustive patterns: `None` not covered"));
        assertTrue(check("struct S; fn main() { let s = S; println!(\"{}\", s); }").contains("`S` doesn't implement `std::fmt::Display`"));
    }
}
