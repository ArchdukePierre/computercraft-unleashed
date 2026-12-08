// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.rust;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RustAdversarialTest {
    @ParameterizedTest
    @ValueSource(strings = { "fn>{{\"\"}<", "fn){match(){(<)=>", "fn>{\"\"n!(", "fn:impl", "fn main() { let x = <i32 as Default>; }" })
    public void neverThrows(String source) {
        var compiler = new RustCompiler();
        var problems = compiler.check(source);
        assertFalse(problems.isEmpty(), "expected errors");
        var result = compiler.compile(source, "@/t.rs");
        assertNull(result.lua());
        for (var d : result.diagnostics()) {
            assertFalse(d.message().contains("ran into a problem") || d.message().contains("{missing}"), d.message());
        }
    }

    @Test
    public void implWithoutTraitIsAnError() {
        var problems = new RustCompiler().check("fn f(x: impl) {}\nfn main() {}\n");
        assertTrue(problems.stream().anyMatch(d -> d.isError() && d.message().equals("at least one trait must be specified")), problems::toString);
    }

    @Test
    public void literalRangeIsExact() {
        var result = LuaHarness.compileAndRun("rust", "fn main() {\n    let x: u64 = 18446744073709551616;\n}\n");
        var error = result.error();
        assertNotNull(error);
        assertTrue(error.contains("whose range is `0..=18446744073709551615`"), error);
        var neg = LuaHarness.compileAndRun("rust", "fn main() {\n    let x = -128i8;\n    println!(\"{}\", x.wrapping_neg());\n}\n");
        assertEquals("-128\n", neg.output(), neg.all());
    }

    @Test
    public void byteOrderMarkIsSkipped() {
        var bytes = "" + (char) 0xEF + (char) 0xBB + (char) 0xBF + "fn main() {\n    println!(\"bom\");\n}\n";
        var result = LuaHarness.compileAndRun("rust", bytes);
        assertEquals("bom\n", result.all());
    }

    private static final String COMPUTER = """
        local fuel, slot, depth = 5, 1, 0
        local slots = { [1] = { name = "minecraft:coal", count = 3, nbt = "x" } }
        turtle = {
            getFuelLevel = function() return fuel end,
            getFuelLimit = function() return "unlimited" end,
            select = function(s) slot = s return true end,
            refuel = function() fuel = fuel + 80 return true end,
            detectDown = function() return depth < 2 end,
            digDown = function() return true end,
            down = function() depth = depth + 1 return true end,
            up = function() depth = depth - 1 return true end,
            forward = function() return false, "Movement obstructed" end,
            inspect = function() return true, { name = "minecraft:stone", state = {} } end,
            inspectUp = function() return false, "No block to inspect" end,
            getItemDetail = function(s) return slots[s] end,
        }
        rednet = {
            open = function() end,
            send = function() return true end,
            receive = function(_, timeout) if timeout then return nil end return 7, { "a", "b" } end,
        }
        gps = { locate = function() return 10, 64, -5 end }
        textutils = { serialize = function(t) return "{" .. table.concat(t, ",") .. "}" end }
        """;

    @Test
    public void computerApis() {
        var source = """
            use cc::{turtle, rednet, gps, Value};
            fn main() {
                if turtle::fuel_level() < 10 {
                    turtle::select(1);
                    turtle::refuel();
                }
                println!("fuel {} limit {}", turtle::fuel_level(), turtle::fuel_limit());
                let mut dug = 0;
                while turtle::detect_down() {
                    if turtle::dig_down() && turtle::down() { dug += 1; }
                }
                println!("dug {} forward {}", dug, turtle::forward());
                println!("{:?} {:?}", turtle::inspect().map(|b| b.name), turtle::inspect_up());
                if let Some(item) = turtle::item_detail(1) { println!("{} x{}", item.name, item.count); }
                println!("{:?}", turtle::item_detail(2));
                rednet::open("left");
                println!("{}", rednet::send(3, "hi"));
                let (id, message) = rednet::receive();
                println!("{} {}", id, message);
                println!("{:?}", rednet::receive_timeout(0.5));
                println!("{:?}", gps::locate(2.0));
                println!("{:?}", cc::call("turtle.forward", vec![]));
                println!("{}", cc::call("string.rep", vec![Value::from("ab"), Value::from(3)])[0]);
            }
            """;
        var compiled = Languages.compile(Languages.byId("rust"), source, "@/test.rs");
        var lua = compiled.lua();
        assertNotNull(lua, () -> LuaHarness.describe(compiled.diagnostics()));
        var result = LuaHarness.run(COMPUTER.replace("\n", " ") + " " + lua, "@/test.rs");
        assertEquals("""
            fuel 85 limit 4294967295
            dug 2 forward false
            Some("minecraft:stone") None
            minecraft:coal x3
            None
            true
            7 {a,b}
            None
            Some((10.0, 64.0, -5.0))
            [Bool(false), Str("Movement obstructed")]
            ababab
            """, new String(result.all().getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8));
    }
}
