// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import dan200.computercraft.client.gui.code.QuillDocument.Pos;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class QuillDocumentTest {
    private final AtomicLong time = new AtomicLong(1000);

    private QuillDocument document(String text) {
        var document = new QuillDocument(time::get);
        document.setText(text);
        return document;
    }

    private static void typeAll(QuillDocument document, String text) {
        for (var c : text.toCharArray()) document.type(String.valueOf(c), true);
    }

    @Test
    void typingIsOneUndoStep() {
        var document = document("");
        typeAll(document, "print");
        assertEquals("print", document.getText());
        assertTrue(document.isDirty());

        document.undo();
        assertEquals("", document.getText());
        assertEquals(new Pos(0, 0), document.cursor());

        document.redo();
        assertEquals("print", document.getText());
        assertEquals(new Pos(0, 5), document.cursor());
    }

    @Test
    void pausesSplitUndoSteps() {
        var document = document("");
        typeAll(document, "ab");
        time.addAndGet(5000);
        typeAll(document, "cd");
        document.undo();
        assertEquals("ab", document.getText());
    }

    @Test
    void savingClearsDirty() {
        var document = document("x");
        typeAll(document, "y");
        assertTrue(document.isDirty());
        document.markSaved();
        assertFalse(document.isDirty());
    }

    @Test
    void crlfBecomesLf() {
        var document = document("a\r\nb\rc");
        assertEquals(3, document.lineCount());
        assertEquals("a\nb\nc", document.getText());
    }

    @Test
    void enterKeepsAndAddsIndentation() {
        var document = document("if x then");
        document.moveTo(new Pos(0, 9), false);
        document.newline();
        assertEquals("if x then\n    ", document.getText());
        assertEquals(new Pos(1, 4), document.cursor());

        typeAll(document, "print(x)");
        document.newline();
        assertEquals("if x then\n    print(x)\n    ", document.getText());
    }

    @Test
    void enterBetweenBracketsOpensABlock() {
        var document = document("local t = {}");
        document.moveTo(new Pos(0, 11), false);
        document.newline();
        assertEquals("local t = {\n    \n}", document.getText());
        assertEquals(new Pos(1, 4), document.cursor());
    }

    @Test
    void typingEndOutdents() {
        var document = document("if x then\n    print(x)\n    ");
        document.moveTo(new Pos(2, 4), false);
        typeAll(document, "end");
        assertEquals("if x then\n    print(x)\nend", document.getText());
        assertEquals(new Pos(2, 3), document.cursor());
    }

    @Test
    void endInsideABodyStillOutdentsOnce() {
        var document = document("function f()\n    if x then\n        y()\n        ");
        document.moveTo(new Pos(3, 8), false);
        typeAll(document, "end");
        assertEquals("    end", document.line(3));
    }

    @Test
    void bracketsAndQuotesPair() {
        var document = document("");
        typeAll(document, "print(\"hi");
        assertEquals("print(\"hi\")", document.getText());
        typeAll(document, "\")");
        assertEquals("print(\"hi\")", document.getText());
        assertEquals(new Pos(0, 11), document.cursor());
    }

    @Test
    void quotesDoNotPairInsideWords() {
        var document = document("don");
        document.moveTo(new Pos(0, 3), false);
        typeAll(document, "'t");
        assertEquals("don't", document.getText());
    }

    @Test
    void backspaceRemovesAnEmptyPair() {
        var document = document("");
        typeAll(document, "(");
        assertEquals("()", document.getText());
        document.backspace(false);
        assertEquals("", document.getText());
    }

    @Test
    void typingABracketWrapsTheSelection() {
        var document = document("x + 1");
        document.select(new Pos(0, 0), new Pos(0, 5));
        document.type("(", true);
        assertEquals("(x + 1)", document.getText());
        assertEquals("x + 1", document.selectedText());
    }

    @Test
    void backspaceInIndentationGoesToTheLastTabStop() {
        var document = document("        x");
        document.moveTo(new Pos(0, 8), false);
        document.backspace(false);
        assertEquals("    x", document.getText());
    }

    @Test
    void toggleComment() {
        var document = document("a()\n  b()\n\nc()");
        document.select(new Pos(0, 0), new Pos(3, 3));
        document.toggleComment();
        assertEquals("-- a()\n--   b()\n\n-- c()", document.getText());
        document.toggleComment();
        assertEquals("a()\n  b()\n\nc()", document.getText());

        document.undo();
        assertEquals("-- a()\n--   b()\n\n-- c()", document.getText());
    }

    @Test
    void indentAndOutdentSelectedLines() {
        var document = document("a\nb\nc");
        document.select(new Pos(0, 0), new Pos(1, 1));
        document.indent();
        assertEquals("    a\n    b\nc", document.getText());
        document.outdent();
        assertEquals("a\nb\nc", document.getText());

        document.undo();
        assertEquals("    a\n    b\nc", document.getText());
        document.undo();
        assertEquals("a\nb\nc", document.getText());
    }

    @Test
    void tabInsertsSpacesToTheNextStop() {
        var document = document("ab");
        document.moveTo(new Pos(0, 2), false);
        document.indent();
        assertEquals("ab  ", document.getText());
    }

    @Test
    void moveAndCopyLines() {
        var document = document("one\ntwo\nthree");
        document.moveTo(new Pos(0, 1), false);
        document.moveLines(1);
        assertEquals("two\none\nthree", document.getText());
        assertEquals(new Pos(1, 1), document.cursor());

        document.copyLines(1);
        assertEquals("two\none\none\nthree", document.getText());
        assertEquals(new Pos(2, 1), document.cursor());

        document.undo();
        document.undo();
        assertEquals("one\ntwo\nthree", document.getText());
    }

    @Test
    void deleteLines() {
        var document = document("one\ntwo\nthree");
        document.moveTo(new Pos(1, 2), false);
        document.deleteLines();
        assertEquals("one\nthree", document.getText());

        document.moveTo(new Pos(1, 0), false);
        document.deleteLines();
        assertEquals("one", document.getText());
    }

    @Test
    void findWrapsAround() {
        var document = document("foo bar\nbar foo");
        var match = document.find("FOO", new Pos(0, 1), true, false);
        assertNotNull(match);
        assertEquals(new Pos(1, 4), match.start());

        match = document.find("foo", new Pos(1, 7), true, false);
        assertNotNull(match);
        assertEquals(new Pos(0, 0), match.start());

        assertNull(document.find("FOO", new Pos(0, 0), true, true));
        assertEquals(2, document.countMatches("bar", false, 100));
    }

    @Test
    void findBackwards() {
        var document = document("aa aa aa");
        var match = document.find("aa", new Pos(0, 5), false, false);
        assertNotNull(match);
        assertEquals(new Pos(0, 3), match.start());
    }

    @Test
    void replaceAllIsOneStep() {
        var document = document("x = x + x\nprint(x)");
        assertEquals(4, document.replaceAll("x", "value", true));
        assertEquals("value = value + value\nprint(value)", document.getText());
        document.undo();
        assertEquals("x = x + x\nprint(x)", document.getText());
    }

    @Test
    void tabsExpandForColumns() {
        var document = document("\tx\ty");
        assertEquals(4, document.visualColumn(0, 1));
        assertEquals(5, document.visualColumn(0, 2));
        assertEquals(8, document.visualColumn(0, 3));
        assertEquals(1, document.columnAt(0, 4));
        assertEquals(3, document.columnAt(0, 8));
    }

    @Test
    void wordMovement() {
        var document = document("local foo_bar = 12");
        document.moveTo(new Pos(0, 0), false);
        document.moveRight(true, false);
        assertEquals(new Pos(0, 5), document.cursor());
        document.moveRight(true, false);
        assertEquals(new Pos(0, 13), document.cursor());
        document.moveLeft(true, true);
        assertEquals("foo_bar", document.selectedText());
    }

    @Test
    void selectWordAndLines() {
        var document = document("print(value)\nnext");
        document.selectWord(new Pos(0, 8));
        assertEquals("value", document.selectedText());
        document.selectLines(0, 0);
        assertEquals("print(value)\n", document.selectedText());
    }

    @Test
    void indentationIsDetected() {
        var document = document("if x then\n\ty()\nend");
        assertTrue(document.usesTabs());
        document = document("if x then\n  y()\n  z()\nend");
        assertEquals("  ", document.indentUnit());
    }

    @Test
    void opensBlock() {
        assertTrue(QuillDocument.opensBlock("if x then"));
        assertTrue(QuillDocument.opensBlock("for i = 1, 10 do -- loop"));
        assertTrue(QuillDocument.opensBlock("local function go(a, b)"));
        assertTrue(QuillDocument.opensBlock("local t = {"));
        assertFalse(QuillDocument.opensBlock("if x then return end"));
        assertFalse(QuillDocument.opensBlock("print(\"then\")"));
    }
}
