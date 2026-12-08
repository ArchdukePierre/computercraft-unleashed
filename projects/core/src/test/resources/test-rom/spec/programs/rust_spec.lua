-- SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
--
-- SPDX-License-Identifier: MPL-2.0

local capture = require "test_helpers".capture_program

describe("The rust program", function()
    local function write_file(path, contents)
        local handle = fs.open(path, "w")
        handle.write(contents)
        handle.close()
    end

    it("runs a program with arguments", function()
        write_file("/test-files/rust/hello.rs", [[
fn main() {
    let args: Vec<String> = std::env::args().collect();
    println!("Hello, {}!", args[1]);
    let doubled: Vec<i32> = [1, 2, 3].iter().map(|x| x * 2).collect();
    println!("{:?}", doubled);
}
]])
        expect(capture("rust", "/test-files/rust/hello.rs", "World"))
            :matches { ok = true, output = "Hello, World!\n[2, 4, 6]\n", error = "" }
    end)

    it("finds a program without its extension", function()
        write_file("/test-files/rust/short.rs", 'fn main() { println!("found"); }\n')
        expect(capture("rust", "/test-files/rust/short"))
            :matches { ok = true, output = "found\n", error = "" }
    end)

    it("runs a program typed at the shell by its file name", function()
        write_file("/test-files/rust/direct.rs", 'fn main() { println!("{}", 6 * 7); }\n')
        expect(capture("/test-files/rust/direct.rs"))
            :matches { ok = true, output = "42\n", error = "" }
    end)

    it("calls the computer's APIs", function()
        write_file("/test-files/rust/api.rs", [[
fn main() {
    let (w, h) = cc::term::size();
    println!("{}", w > 0 && h > 0);
    println!("{}", cc::os::computer_id());
}
]])
        expect(capture("rust", "/test-files/rust/api.rs"))
            :matches { ok = true, output = "true\n" .. os.getComputerID() .. "\n", error = "" }
    end)

    it("calls any Lua function with cc::call, and runs Drop", function()
        write_file("/test-files/rust/call.rs", table.concat({
            "struct Guard(&'static str);",
            "impl Drop for Guard {",
            "    fn drop(&mut self) { println!(\"drop {}\", self.0); }",
            "}",
            "fn main() {",
            "    let _g = Guard(\"g\");",
            "    let id = cc::call(\"os.getComputerID\", vec![]);",
            "    println!(\"{}\", id[0]);",
            "    println!(\"{}\", cc::call(\"string.rep\", vec![cc::Value::from(\"ab\"), cc::Value::from(2)])[0]);",
            "}",
            "",
        }, "\n"))
        expect(capture("rust", "/test-files/rust/call.rs"))
            :matches { ok = true, output = os.getComputerID() .. "\nabab\ndrop g\n", error = "" }
    end)

    it("lets the computer breathe in a long loop and keeps the events", function()
        write_file("/test-files/rust/busy.rs", table.concat({
            "use cc::os;",
            "fn main() {",
            "    os::queue_event(\"mine\");",
            "    let start = os::clock();",
            "    let mut n: u64 = 0;",
            "    while os::clock() < start + 1.5 { n += 1; }",
            "    let (event, _) = os::pull_event_named(\"mine\");",
            "    println!(\"{} {}\", n > 0, event);",
            "}",
            "",
        }, "\n"))
        expect(capture("rust", "/test-files/rust/busy.rs"))
            :matches { ok = true, output = "true mine\n", error = "" }
    end)

    it("keeps the events to itself while it breathes", function()
        write_file("/test-files/rust/neighbour.rs", table.concat({
            "use cc::os;",
            "fn main() {",
            "    let start = os::epoch(\"utc\");",
            "    let mut n: u64 = 0;",
            "    while os::epoch(\"utc\") < start + 2000 { n += 1; }",
            "    let (event, _) = os::pull_event_named(\"probe\");",
            "    println!(\"{} {}\", n > 0, event);",
            "}",
            "",
        }, "\n"))
        local probes, done, result = 0, false, nil
        os.queueEvent("probe", "ok")
        parallel.waitForAll(function()
            result = capture("rust", "/test-files/rust/neighbour.rs")
            done = true
            os.queueEvent("spec_done")
        end, function()
            while not done do
                if os.pullEvent() == "probe" then probes = probes + 1 end
            end
        end)
        expect(result):matches { ok = true, output = "true probe\n", error = "" }
        expect(probes):eq(1)
    end)

    it("shows compile errors with the line and a marker, and does not run", function()
        write_file("/test-files/rust/bad.rs", 'fn main() {\n    println!("not run");\n    let x: i32 = "text";\n}\n')
        local result = capture("rust", "/test-files/rust/bad.rs")
        expect(result.ok):eq(false)
        expect(result.output:find("not run", 1, true)):eq(nil)
        expect(result.output:find("error: mismatched types", 1, true)):ne(nil)
        expect(result.output:find("--> bad.rs:3:18", 1, true)):ne(nil)
        expect(result.output:find('3 |     let x: i32 = "text";', 1, true)):ne(nil)
        expect(result.output:find("^^^^^^", 1, true)):ne(nil)
    end)

    it("prints a panic with the program's line", function()
        write_file("/test-files/rust/panic.rs", [[
fn main() {
    println!("before");
    let v: Vec<i32> = Vec::new();
    println!("{}", v[3]);
}
]])
        local result = capture("rust", "/test-files/rust/panic.rs")
        expect(result.ok):eq(false)
        expect(result.output):eq("before\n")
        expect(result.error:find(":4:", 1, true)):ne(nil)
        expect(result.error:find("index out of bounds: the len is 0 but the index is 3", 1, true)):ne(nil)
    end)

    it("uses the exit code", function()
        write_file("/test-files/rust/exit.rs", "fn main() { std::process::exit(3); }\n")
        expect(capture("rust", "/test-files/rust/exit.rs")):matches { ok = false, output = "", error = "" }
        write_file("/test-files/rust/exit0.rs", "fn main() { std::process::exit(0); }\n")
        expect(capture("rust", "/test-files/rust/exit0.rs")):matches { ok = true, output = "", error = "" }
    end)

    it("reports a missing program", function()
        expect(capture("rust", "/test-files/rust/missing.rs"))
            :matches { ok = false, output = "", error = "rust: no such file: /test-files/rust/missing.rs\n" }
    end)
end)
