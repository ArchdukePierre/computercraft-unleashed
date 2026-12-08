// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import dan200.computercraft.client.gui.code.LuaLexer.Kind;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class CodeLanguageTest {
    private record Token(String text, Kind kind) {
    }

    private static List<Token> lex(CodeLanguage language, String line) {
        var out = new ArrayList<Token>();
        language.lex(line, 0, (start, end, kind) -> out.add(new Token(line.substring(start, end), kind)));
        return out;
    }

    private static Kind kindOf(CodeLanguage language, String line, String text) {
        for (var token : lex(language, line)) {
            if (token.text().equals(text)) return token.kind();
        }
        fail("No token " + text + " in " + lex(language, line));
        return Kind.TEXT;
    }

    @Test
    void languagesFromNames() {
        assertEquals(CodeLanguage.RUST, CodeLanguage.forName("main.rs"));
        assertEquals(CodeLanguage.PYTHON, CodeLanguage.forName("game.py"));
        assertEquals(CodeLanguage.RUBY, CodeLanguage.forName("a.rb"));
        assertEquals(CodeLanguage.GO, CodeLanguage.forName("x.go"));
        assertEquals(CodeLanguage.JAVA, CodeLanguage.forName("Main.java"));
        assertEquals(CodeLanguage.CSHARP, CodeLanguage.forName("Program.cs"));
        assertEquals(CodeLanguage.C, CodeLanguage.forName("prog.c"));
        assertEquals(CodeLanguage.CPP, CodeLanguage.forName("prog.cpp"));
        assertEquals(CodeLanguage.LUA, CodeLanguage.forName("startup"));
        assertNull(CodeLanguage.forName("notes.txt"));
    }

    @Test
    void rust() {
        var line = "let mut v: Vec<i32> = vec![1, 2]; // hi";
        assertEquals(Kind.KEYWORD, kindOf(CodeLanguage.RUST, line, "let"));
        assertEquals(Kind.GLOBAL, kindOf(CodeLanguage.RUST, line, "Vec"));
        assertEquals(Kind.FUNCTION, kindOf(CodeLanguage.RUST, line, "vec!"));
        assertEquals(Kind.NUMBER, kindOf(CodeLanguage.RUST, line, "1"));
        assertEquals(Kind.COMMENT, kindOf(CodeLanguage.RUST, line, "// hi"));
        assertEquals(Kind.CONSTANT, kindOf(CodeLanguage.RUST, "fn f<'a>(x: &'a str) {}", "'a"));
        assertEquals(Kind.STRING, kindOf(CodeLanguage.RUST, "let c = 'x';", "'x'"));
        assertEquals(Kind.STRING, kindOf(CodeLanguage.RUST, "let s = r#\"a\"b\"#;", "r#\"a\"b\"#"));
        assertEquals(Kind.CONSTANT, kindOf(CodeLanguage.RUST, "#[derive(Debug)]", "#[derive(Debug)]"));
    }

    @Test
    void blockCommentsSpanLines() {
        var state = CodeLanguage.RUST.lex("let x = 1; /* start /* nested */", 0, (s, e, k) -> {
        });
        assertNotEquals(0, state);
        var tokens = new ArrayList<Token>();
        var line = "still comment */ let y = 2;";
        var end = CodeLanguage.RUST.lex(line, state, (s, e, k) -> tokens.add(new Token(line.substring(s, e), k)));
        assertEquals(0, end);
        assertEquals(new Token("still comment */", Kind.COMMENT), tokens.get(0));
        assertEquals(Kind.KEYWORD, tokens.get(1).kind());
    }

    @Test
    void python() {
        assertEquals(Kind.KEYWORD, kindOf(CodeLanguage.PYTHON, "def greet(name):", "def"));
        assertEquals(Kind.FUNCTION, kindOf(CodeLanguage.PYTHON, "def greet(name):", "greet"));
        assertEquals(Kind.COMMENT, kindOf(CodeLanguage.PYTHON, "x = 1  # note", "# note"));
        assertEquals(Kind.STRING, kindOf(CodeLanguage.PYTHON, "s = f\"{x}!\"", "f\"{x}!\""));
        assertEquals(Kind.CONSTANT, kindOf(CodeLanguage.PYTHON, "return None", "None"));
        var state = CodeLanguage.PYTHON.lex("doc = \"\"\"first", 0, (s, e, k) -> {
        });
        assertNotEquals(0, state);
        assertEquals(0, CodeLanguage.PYTHON.lex("last\"\"\"", state, (s, e, k) -> {
        }));
    }

    @Test
    void ruby() {
        assertEquals(Kind.KEYWORD, kindOf(CodeLanguage.RUBY, "def hello", "def"));
        assertEquals(Kind.CONSTANT, kindOf(CodeLanguage.RUBY, "h = { :name => 1 }", ":name"));
        assertEquals(Kind.GLOBAL, kindOf(CodeLanguage.RUBY, "@count += 1", "@count"));
        assertEquals(Kind.STRING, kindOf(CodeLanguage.RUBY, "puts \"hi #{name}\"", "\"hi #{name}\""));
    }

    @Test
    void cFamily() {
        assertEquals(Kind.KEYWORD, kindOf(CodeLanguage.C, "#include <stdio.h>", "#include"));
        assertEquals(Kind.KEYWORD, kindOf(CodeLanguage.CPP, "template <typename T>", "template"));
        assertEquals(Kind.STRING, kindOf(CodeLanguage.GO, "s := `raw`", "`raw`"));
        assertEquals(Kind.CONSTANT, kindOf(CodeLanguage.JAVA, "@Override", "@Override"));
        assertEquals(Kind.STRING, kindOf(CodeLanguage.CSHARP, "var p = @\"C:\\dir\";", "@\"C:\\dir\""));
        assertEquals(Kind.KEYWORD, kindOf(CodeLanguage.CSHARP, "foreach (var x in xs)", "foreach"));
    }

    private static QuillDocument document(CodeLanguage language, String text) {
        var time = new AtomicLong(1000);
        var document = new QuillDocument(time::get);
        document.setLanguage(language);
        document.setText(text);
        return document;
    }

    @Test
    void commentsUseTheLanguagesMarker() {
        var rust = document(CodeLanguage.RUST, "let x = 1;");
        rust.toggleComment();
        assertEquals("// let x = 1;", rust.getText());
        rust.toggleComment();
        assertEquals("let x = 1;", rust.getText());

        var python = document(CodeLanguage.PYTHON, "x = 1");
        python.toggleComment();
        assertEquals("# x = 1", python.getText());
    }

    @Test
    void indentation() {
        assertTrue(CodeLanguage.RUST.opensBlock("fn main() {"));
        assertTrue(CodeLanguage.PYTHON.opensBlock("for i in range(3):"));
        assertTrue(CodeLanguage.RUBY.opensBlock("def hello"));
        assertTrue(CodeLanguage.RUBY.opensBlock("items.each do |x|"));
        assertFalse(CodeLanguage.RUBY.opensBlock("x = 1"));
        assertTrue(CodeLanguage.GO.closesBlock("}"));

        var document = document(CodeLanguage.RUST, "fn main() {");
        document.moveTo(new QuillDocument.Pos(0, 11), false);
        document.newline();
        assertEquals("fn main() {\n    ", document.getText());
    }
}
