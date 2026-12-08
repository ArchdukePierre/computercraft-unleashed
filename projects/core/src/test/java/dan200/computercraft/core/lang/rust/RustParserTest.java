// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RustParserTest {
    private static String parseErrors(String source) {
        var diagnostics = new Diagnostics(source);
        RustCompiler.parse(source, diagnostics);
        return LuaHarness.describe(diagnostics.sorted());
    }

    private static void assertParses(String source) {
        assertEquals("", parseErrors(source), source);
    }

    @Test
    public void parsesItems() {
        assertParses("""
            #![allow(dead_code)]
            use std::collections::{HashMap, HashSet as Set};
            use std::fmt::{self, Display};
            use std::io::*;

            const MAX: usize = 10;
            static mut COUNTER: i32 = 0;
            type Grid<T> = Vec<Vec<T>>;

            #[derive(Debug, Clone, Copy, PartialEq)]
            pub struct Point { pub x: f64, y: f64 }
            struct Pair(i32, i32);
            struct Unit;

            enum Shape { Circle { radius: f64 }, Rect(f64, f64), Empty = 3 }

            pub trait Area: Display + Clone {
                type Output;
                const SIDES: u32 = 0;
                fn area(&self) -> f64;
                fn describe(&self) -> String { format!("area {}", self.area()) }
            }

            impl<T: Display + Clone> Area for Wrapper<T> where T: Copy {
                type Output = T;
                fn area(&self) -> f64 { 0.0 }
            }

            impl Point {
                pub fn new(x: f64, y: f64) -> Self { Self { x, y } }
                fn len(&self) -> f64 { (self.x * self.x + self.y * self.y).sqrt() }
                fn scale(&mut self, by: f64) { self.x *= by; self.y *= by; }
                fn into_pair(self) -> (f64, f64) { (self.x, self.y) }
            }

            mod geometry {
                pub fn double(x: i32) -> i32 { x * 2 }
                pub mod inner { pub const ONE: i32 = 1; }
            }

            fn generic<T: PartialOrd + Copy, F>(items: &[T], f: F) -> Option<T> where F: Fn(T) -> bool {
                items.iter().copied().filter(|x| f(*x)).next()
            }

            fn main() {}
            """);
    }

    @Test
    public void parsesExpressions() {
        assertParses("""
            fn main() {
                let mut v: Vec<Vec<i32>> = vec![vec![1, 2], vec![3; 4]];
                let x = -5 + 3 * 2 - (4 / 2) % 3;
                let y = x as f64 / 2.0;
                let s = if x > 0 { "pos" } else if x < 0 { "neg" } else { "zero" };
                let t = (1, "two", 3.0);
                let n = t.0 + v[0][1];
                let r = 0..10;
                let r2 = ..=5;
                let total: i32 = (1..=100).filter(|n| n % 3 == 0).map(|n| n * n).sum();
                let words = "a b c".split_whitespace().collect::<Vec<_>>();
                let parsed = "42".parse::<i32>().unwrap_or(0);
                let closure = move |a: i32, b| -> i32 { a + b };
                let nothing = || {};
                v.push(vec![]);
                let mut count = 0;
                'outer: for i in 0..10 {
                    for j in 0..10 {
                        if i * j > 20 { break 'outer; }
                        if j % 2 == 0 { continue; }
                        count += 1;
                    }
                }
                let value = loop { break 7; };
                while let Some(top) = v.pop() { println!("{:?}", top); }
                if let Some(first) = v.first() && first.len() > 1 { }
                let p = Point { x: 1.0, ..Default::default() };
                let msg = match x {
                    0 => "zero".to_string(),
                    1 | 2 => String::from("small"),
                    n if n < 0 => format!("neg {}", n),
                    3..=9 => { "digit".into() }
                    _ => "big".to_owned(),
                };
                let a = &mut count;
                *a += 1;
                let b = &&x;
                let c = !true || false && x != 3;
                println!("{x} {} {:>8.2} {name}", y, y, name = s);
                assert_eq!(1 + 1, 2, "math works: {}", 2);
                assert!(x < 100);
                let m = matches!(Some(3), Some(n) if n > 2);
                let q = std::cmp::max(1, 2);
                let z = <i32 as Default>::default();
                let w = Vec::<i32>::with_capacity(10);
                let tuple_index = ((1, 2), 3).0.1;
                let e = { let inner = 5; inner * 2 };
                unsafe { COUNTER += 1; }
                let slice = &v[1..];
                let ch = 'a' as u8 + 1;
                let byte = b'x';
                let raw = r#"raw "string""#;
                let big = 1_000_000u64;
                let hex = 0xFF_u8;
                let float = 1e-3_f64;
                let res: Result<i32, String> = Ok(1);
                let val = res?;
            }
            """);
    }

    @Test
    public void parsesPatterns() {
        assertParses("""
            fn main() {
                let (a, mut b, ..) = (1, 2, 3, 4);
                let [first, .., last] = [1, 2, 3];
                let Point { x, y: ref mut why, .. } = p;
                match value {
                    Shape::Circle { radius } if radius > 1.0 => {}
                    Shape::Rect(w, h) | Shape::Square(w @ h) => {}
                    Some(&(x, _)) => {}
                    &[a, b] => {}
                    [head, tail @ ..] => {}
                    'a'..='z' | 'A'..='Z' => {}
                    -5..=-1 => {}
                    i32::MIN..=0 => {}
                    None => {}
                    _ => {}
                }
            }
            """);
    }

    @Test
    public void reportsSyntaxErrors() {
        assertEquals("2:14: expected `;`, found keyword `let`", parseErrors("fn main() {\n    let x = 5\n    let y = 6;\n}"));
        assertEquals("3:10: expected `;`, found `println`", parseErrors("fn main() {\n    let x = 5;\n    x + 1\n    println!(\"hi\");\n}"));
        assertTrue(parseErrors("fn main() { let x = ; }").contains("expected expression, found `;`"));
        assertTrue(parseErrors("fn main() {").contains("unclosed delimiter"));
        assertTrue(parseErrors("fn main() { foo!(1); }").contains("cannot find macro `foo`"));
        assertTrue(parseErrors("fn main() { let x = 'ab'; }").contains("character literal may only contain one codepoint"));
    }

    @Test
    @Timeout(120)
    public void neverThrowsOnGarbage() {
        var random = new Random(42);
        var pieces = new String[]{
            "fn", "main", "(", ")", "{", "}", "let", "x", "=", "1", ";", "if", "else", "match", "=>", ",", "<", ">",
            "::", "&", "mut", "'a", "\"s\"", "'c'", "..", "|", "struct", "impl", "for", "in", "while", "loop", "[", "]",
            "#", "!", "?", ".", "as", "-", "*", "/", "+", "where", "dyn", "Vec", "trait", "enum", "move", "return",
        };
        for (var i = 0; i < 3000; i++) {
            var out = new StringBuilder();
            var length = random.nextInt(60);
            for (var j = 0; j < length; j++) out.append(pieces[random.nextInt(pieces.length)]).append(' ');
            parseErrors(out.toString());
        }
        assertTrue(parseErrors("fn main() { let x = " + "(".repeat(5000) + "1" + ")".repeat(5000) + "; }").contains("too deeply nested"));
        assertTrue(parseErrors("fn main() { " + "{".repeat(5000) + " }").contains("too deeply nested"));
    }
}
