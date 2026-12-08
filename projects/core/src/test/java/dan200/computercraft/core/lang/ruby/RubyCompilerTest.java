// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

import dan200.computercraft.core.lang.Diagnostic;
import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.squiddev.cobalt.LuaError;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.compiler.CompileException;
import org.squiddev.cobalt.compiler.LoadState;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public class RubyCompilerTest {
    private static final RubyCompiler COMPILER = new RubyCompiler();

    record Bad(String source, String expected) {
        @Override
        public String toString() {
            return source.replace("\n", "\\n");
        }
    }

    static Stream<Bad> syntaxErrors() {
        return Stream.of(
            new Bad("puts(1, 2\nend\n", "2:1: syntax error, unexpected 'end', expecting ')'"),
            new Bad("def foo\n  puts 1\n", "3:1: syntax error, unexpected end-of-input, expecting 'end'"),
            new Bad("x = [1, 2\n", "2:1: syntax error, unexpected end-of-input, expecting ']'"),
            new Bad("x = {a: 1\n", "2:1: syntax error, unexpected end-of-input, expecting '}'"),
            new Bad("if x\n  1\nelse\n  2\nend\nend\n", "6:1: syntax error, unexpected 'end', expecting end-of-input"),
            new Bad("class foo\nend\n", "1:7: class/module name must be CONSTANT"),
            new Bad("x = 1 +\n", "2:1: syntax error, unexpected end-of-input"),
            new Bad("puts \"abc\n", "1:6: unterminated string meets end of file"),
            new Bad("def f(a, a)\nend\n", "1:10: duplicated argument name"),
            new Bad("p 1 2\n", "1:5: syntax error, unexpected integer literal, expecting end-of-input"),
            new Bad("@1 = 2\n", "1:1: '@1' is not allowed as an instance variable name"),
            new Bad("case x\nwhen 1\n  puts 1\nelse\n", "5:1: syntax error, unexpected end-of-input, expecting 'end'"),
            new Bad("x = 08\n", "1:6: Invalid octal digit"),
            new Bad("%w[a b\n", "1:1: unterminated list meets end of file"),
            new Bad("break\n", "1:1: Invalid break"),
            new Bad("yield\n", "1:1: Invalid yield"),
            new Bad("class A\n  def f\n    class B; end\n  end\nend\n", "3:5: class definition in method body"),
            new Bad("def f\n  X = 1\nend\n", "2:5: dynamic constant assignment"),
            new Bad("foo(**)\n", "1:5: no anonymous keyword rest parameter"),
            new Bad("[1, 2].each do |x|\n  puts x\n", "3:1: syntax error, unexpected end-of-input, expecting 'end'"),
            new Bad("x = (1 + \n", "2:1: syntax error, unexpected end-of-input"),
            new Bad("puts 'a' 'b' c d\n", "1:14: syntax error, unexpected local variable or method, expecting end-of-input"),
            new Bad("def foo(a b)\nend\n", "1:11: syntax error, unexpected local variable or method, expecting ')'"),
            new Bad("1.times { |x| \n", "2:1: syntax error, unexpected end-of-input, expecting '}'"),
            new Bad("a = \"#{1 + }\"\n", "1:12: syntax error, unexpected '}'"),
            new Bad("x = <<~EOS\n  text\n", "1:5: can't find string \"EOS\" anywhere before EOF"),
            new Bad("/abc\n", "1:1: unterminated regexp meets end of file"),
            new Bad("alias 1 2\n", "1:7: syntax error, unexpected integer literal, expecting method name")
        );
    }

    @ParameterizedTest
    @MethodSource("syntaxErrors")
    public void reportsSyntaxErrors(Bad bad) {
        var result = COMPILER.compile(bad.source(), "@/test.rb");
        assertNull(result.lua(), "Should not compile");
        var errors = result.diagnostics().stream().filter(Diagnostic::isError).toList();
        assertFalse(errors.isEmpty());
        var first = errors.get(0);
        assertEquals(bad.expected(), first.line() + ":" + first.column() + ": " + first.message());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "puts [1, 2].map { |x| x * 2 }.inspect",
        "puts [1, 2].map do |x| x * 2 end",
        "x = 5\nputs x ++ 1",
        "a = b = c = 1",
        "p(*[1, 2], **{})",
        "def f(a, b = a * 2, *r, c:, d: 4, **k, &blk) = nil",
        "def method_missing(name, *) = super",
        "def fwd(...) = other(...)",
        "x = if true then 1 else 2 end",
        "puts(<<~A, <<~B)\n  one\nA\n  two\nB",
        "a, (b, *c), d = 1, [2, 3, 4], 5",
        "h = { \"key\": 1, 'b' => 2, c: 3, \"d#{1}\": 4 }",
        "p ->(x, y = 2) { x + y }.(1)",
        "case [1, [2, 3]]\nin [Integer => a, [b, *]] if a > 0 then p a\nend",
        "x = 1 if false unless true while false",
        "begin; raise 'x'; rescue => e; retry if false; ensure; end",
        "puts(%w[a b], %i[c d], %q(e), %Q(f#{1}), %r{g}i)",
        "p 1.then { _1 + 1 }, [3].map { it * 2 }",
        "a = [1, 2, 3]\na[1..] = 5\na[0], a[1] = a[1], a[0]",
        "class Foo < Struct.new(:a); end",
        "obj&.foo&.bar = 1 rescue nil",
        "x = *1..3",
        "puts :\"quoted sym\", :+, :[]=, :a?, :b!, :c=",
        "def self.[](x) = x\ndef +(o) = o\ndef -@ = 1\ndef !; end",
        "BEGIN { p 1 }\nEND { p 2 }",
        "p __FILE__, __LINE__, __method__, __dir__",
        "x = y rescue z",
        "p({a: 1}) { }",
        "foo = 1\nfoo [1]\nputs foo",
        "$stdout.puts 'hi'; $, = nil; p $0, $PROGRAM_NAME, $1, $~",
        "p ?a, ?\\n, 1r rescue p 1",
        "p 1.0e3, 0x1F, 0b101, 0o17, 017, 1_000, 3.14_15",
        "loop do\n  next\n  redo if false\n  break 5\nend",
        "for a, b in [[1, 2]] do p a end",
        "x = (1; 2)",
        "not true and false or nil",
        "p [1, 2] in [Integer, *]",
        "-> do end.call",
        "def f = puts 1 rescue nil",
        "puts <<-X.strip + 'y'\n  text\n  X",
        "p 1if true",
        "s = \"abc\" \\\n  \"def\"",
        "x = 5\ncase 5\nin ^(x) then p 1\nend",
        "a = 1\nbegin\n  a += 1\nend while a < 3",
        "def f((a, b), c) = [a, b, c]",
        "p [[1, [2, 3]]].map { |a, (b, c)| a + b + c }",
        "alias $new_out $stdout",
        "__END__\nthis is data"
    })
    public void compilesValidRuby(String source) {
        var result = COMPILER.compile(source + "\n", "@/test.rb");
        var errors = result.diagnostics().stream().filter(Diagnostic::isError).toList();
        assertTrue(errors.isEmpty(), () -> LuaHarness.describe(errors));
        assertNotNull(result.lua());
        assertLoads(result.lua());
    }

    @Test
    public void warnsAboutUnusedVariables() {
        var problems = COMPILER.check("def f\n  x = 1\n  _y = 2\n  z = 3\n  z\nend\n");
        assertEquals(1, problems.size(), () -> LuaHarness.describe(problems));
        var warning = problems.get(0);
        assertFalse(warning.isError());
        assertEquals("assigned but unused variable - x", warning.message());
        assertEquals(2, warning.line());
        assertEquals(3, warning.column());
    }

    @Test
    public void validProgramsHaveNoWarnings() {
        for (var file : RubyCasesTest.FILES) {
            for (var c : RubyCasesTest.parse(RubyCasesTest.read(file))) {
                for (var problem : COMPILER.check(c.code())) {
                    if (problem.isError()) continue;
                    assertTrue(problem.message().startsWith("assigned but unused variable"), c.name() + ": " + problem.message());
                }
            }
        }
    }

    @Test
    public void byteOrderMarkIsSkipped() {
        var source = "" + (char) 0xEF + (char) 0xBB + (char) 0xBF + "puts \"bom\"\n";
        assertEquals("bom\n", LuaHarness.compileAndRun("ruby", source).all());
    }

    @Test
    public void bigLiteralsAreExact() {
        var result = LuaHarness.compileAndRun("ruby", "p 123456789012345678901234567890, -0x10000000000000001, 9007199254740993 - 1\n");
        assertEquals("123456789012345678901234567890\n-18446744073709551617\n9007199254740992\n", result.all());
    }

    @Test
    public void keepsLineNumbers() {
        var source = """
            # A comment
            def add(a, b)
              a + b
            end

            class Box
              attr_reader :items
              def initialize
                @items = []
              end
            end

            puts add(1, 2)
            """;
        var result = COMPILER.compile(source, "@/lines.rb");
        var lua = result.lua();
        assertNotNull(lua);
        var luaLines = lua.split("\n", -1);
        var rubyLines = source.split("\n", -1);
        assertTrue(luaLines.length <= rubyLines.length, "Lua has " + luaLines.length + " lines, Ruby " + rubyLines.length);
        assertTrue(luaLines[2].contains("ADD(a, b)"), luaLines[2]);
        assertTrue(luaLines[8].contains("@items"), luaLines[8]);
        assertTrue(luaLines[12].contains("add"), luaLines[12]);
    }

    @Test
    public void errorsReportTheRubyLine() {
        var result = LuaHarness.compileAndRun("ruby", "x = 1\n\n\ny = nil\nz = y + x\n");
        assertTrue(result.errors().contains("/test.rb:5:in '<main>': undefined method '+' for nil (NoMethodError)"), result.all());
    }

    @Test
    public void reportsDeepNesting() {
        var deep = "x = " + "(".repeat(5000) + "1" + ")".repeat(5000) + "\n";
        var result = COMPILER.compile(deep, "@/test.rb");
        assertNull(result.lua());
        assertEquals("too deeply nested", result.diagnostics().get(0).message());

        var arrays = "p " + "[".repeat(3000) + "]".repeat(3000) + "\n";
        assertEquals("too deeply nested", COMPILER.compile(arrays, "@/test.rb").diagnostics().get(0).message());

        var ifs = "if true\n".repeat(200) + "1\n" + "end\n".repeat(200);
        var result200 = Languages.compile(COMPILER, ifs, "@/test.rb");
        assertNotNull(result200.lua(), result200.diagnostics().toString());
    }

    @Test
    public void realisticNestingRuns() {
        var program = new StringBuilder();
        for (int i = 0; i < 10; i++) program.append("[1].each do |b").append(i).append("|\n");
        for (int i = 0; i < 20; i++) program.append("if true\n");
        for (int i = 0; i < 10; i++) program.append("i").append(i).append(" = 0\nwhile i").append(i).append(" < 1\ni").append(i).append(" += 1\n");
        for (int i = 0; i < 10; i++) program.append("begin\n");
        program.append("p ").append("[".repeat(20)).append("1").append("]".repeat(20)).append(".flatten\n");
        program.append("puts (((((((((((((((((((((((((((((((7)))))))))))))))))))))))))))))))\n");
        for (int i = 0; i < 10; i++) program.append("rescue\nend\n");
        for (int i = 0; i < 40; i++) program.append("end\n");

        var result = LuaHarness.compileAndRun("ruby", program.toString());
        assertEquals("[1]\n7\n", result.all());
    }

    @Test
    public void longButShallowProgramsCompileAndLoad() {
        var sum = new StringBuilder("x = 1");
        for (int i = 0; i < 2000; i++) sum.append(" + 1");
        sum.append("\nputs x\n");
        var result = LuaHarness.compileAndRun("ruby", sum.toString());
        assertEquals("2001\n", result.all());

        var lines = new StringBuilder();
        for (int i = 0; i < 400; i++) lines.append("v").append(i).append(" = ").append(i).append('\n');
        lines.append("puts v399 + v0\n");
        assertEquals("399\n", LuaHarness.compileAndRun("ruby", lines.toString()).all());

        var chain = new StringBuilder("s = \"\"");
        for (int i = 0; i < 300; i++) chain.append(".to_s");
        chain.append("\np s\n");
        assertEquals("\"\"\n", LuaHarness.compileAndRun("ruby", chain.toString()).all());
    }

    private static final String[] TOKENS = {
        "def", "end", "class", "module", "if", "unless", "else", "elsif", "while", "until", "do", "begin", "rescue",
        "ensure", "case", "when", "in", "then", "return", "yield", "super", "self", "nil", "true", "false", "and", "or",
        "not", "x", "y", "Foo", "@a", "@@b", "$c", "1", "2.5", "0x1f", "\"s\"", "'t'", "\"#{", "}", ":sym", "%w[", "]",
        "[", "(", ")", "{", "|", ",", ".", "&.", "::", "=", "==", "+", "-", "*", "**", "/", "%", "<<", "<=>", "=~",
        "!", "?", ":", "->", "=>", "...", "..", ";", "\n", " ", "&", "&&", "||", "<<~E\n", "E\n", "/re/", "__END__",
        "puts", "lambda", "proc", "loop", "->(a)", "*", "**k", "&b", "a:", "?c", "#", "=begin\n", "=end\n", "`ls`",
    };

    @Test
    public void neverFailsOnRandomInput() {
        var random = new Random(1234);
        for (int i = 0; i < 3000; i++) {
            var source = new StringBuilder();
            int count = 1 + random.nextInt(40);
            for (int j = 0; j < count; j++) source.append(TOKENS[random.nextInt(TOKENS.length)]).append(random.nextInt(3) == 0 ? " " : "");
            checkNeverFails(source.toString());
        }
        for (int i = 0; i < 1000; i++) {
            var bytes = new byte[random.nextInt(80)];
            random.nextBytes(bytes);
            checkNeverFails(new String(bytes, StandardCharsets.ISO_8859_1));
        }
    }

    @Test
    public void neverFailsOnTruncatedOrMangledPrograms() {
        var random = new Random(99);
        var programs = new ArrayList<String>();
        for (var file : RubyCasesTest.FILES) {
            for (var c : RubyCasesTest.parse(RubyCasesTest.read(file))) programs.add(c.code());
        }
        for (var program : programs) {
            for (int i = 0; i < 12; i++) {
                int cut = random.nextInt(program.length() + 1);
                checkNeverFails(program.substring(0, cut));
                if (cut < program.length()) {
                    checkNeverFails(program.substring(0, cut) + program.substring(cut + 1));
                    checkNeverFails(program.substring(0, cut + 1) + program.substring(cut));
                }
            }
        }
    }

    private static void checkNeverFails(String source) {
        List<Diagnostic> problems;
        String lua;
        try {
            var result = COMPILER.compile(source, "@/fuzz.rb");
            problems = result.diagnostics();
            lua = result.lua();
            COMPILER.check(source);
        } catch (Throwable e) {
            throw new AssertionError("Compiler threw on: " + source, e);
        }
        for (var problem : problems) {
            if (problem.message().contains("problem of its own") || problem.message().startsWith("internal")) {
                fail("Internal error " + problem.message() + " on: " + source);
            }
            assertTrue(problem.line() >= 1, "Bad line for " + source);
        }
        if (lua != null) assertLoads(lua, source);
    }

    private static void assertLoads(String lua) {
        assertLoads(lua, lua);
    }

    private static void assertLoads(String lua, String what) {
        try {
            var state = LuaState.builder().build();
            LoadState.load(state, new ByteArrayInputStream(lua.getBytes(StandardCharsets.ISO_8859_1)), "@/test.rb", state.globals());
        } catch (CompileException | LuaError e) {
            fail("Generated Lua does not load (" + e.getMessage() + ") for: " + what);
        }
    }
}
