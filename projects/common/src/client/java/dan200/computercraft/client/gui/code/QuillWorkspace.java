// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import dan200.computercraft.core.lua.LuaSyntax;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class QuillWorkspace {
    private static final Map<Integer, QuillWorkspace> WORKSPACES = new HashMap<>();

    final List<OpenFile> files = new ArrayList<>();
    int active = -1;
    final Set<String> expanded = new HashSet<>(Set.of(""));
    boolean sidebar = true;
    boolean panel;
    int sidebarWidth = 170;

    private QuillWorkspace() {
    }

    static QuillWorkspace forComputer(int computerId) {
        return WORKSPACES.computeIfAbsent(computerId, id -> new QuillWorkspace());
    }

    public static boolean hasUnsavedChanges(int computerId) {
        var workspace = WORKSPACES.get(computerId);
        if (workspace == null) return false;
        for (var file : workspace.files) {
            if (file.document.isDirty()) return true;
        }
        return false;
    }

    @Nullable
    OpenFile activeFile() {
        return active >= 0 && active < files.size() ? files.get(active) : null;
    }

    int indexOf(String path) {
        for (var i = 0; i < files.size(); i++) {
            if (files.get(i).path.equals(path)) return i;
        }
        return -1;
    }

    enum Encoding {
        CC("CC charset"),
        UTF8("UTF-8");

        final String label;

        Encoding(String label) {
            this.label = label;
        }
    }

    static Encoding detect(byte[] data) {
        var ascii = true;
        for (var b : data) {
            if (b < 0) {
                ascii = false;
                break;
            }
        }
        if (ascii) return Encoding.CC;
        try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(data));
            return Encoding.UTF8;
        } catch (CharacterCodingException e) {
            return Encoding.CC;
        }
    }

    static String decode(byte[] data, Encoding encoding) {
        return encoding == Encoding.UTF8 ? new String(data, StandardCharsets.UTF_8) : new String(data, StandardCharsets.ISO_8859_1);
    }

    static byte[] encode(String text, Encoding encoding) {
        if (encoding == Encoding.UTF8) return text.getBytes(StandardCharsets.UTF_8);
        var out = new byte[text.length()];
        for (var i = 0; i < text.length(); i++) {
            var c = text.charAt(i);
            out[i] = (byte) (c <= 255 ? c : '?');
        }
        return out;
    }

    static final class OpenFile {
        String path;
        final QuillDocument document = new QuillDocument();
        final LexCache lex = new LexCache(document, this);
        Encoding encoding = Encoding.CC;
        boolean crlf;
        boolean loading = true;
        boolean saving;
        @Nullable Component error;
        int scrollLine;
        int scrollColumn;

        LuaSyntax.@Nullable Problem problem;
        long checkedVersion = -1;
        long checkDue;

        OpenFile(String path) {
            this.path = path;
            document.setListener(lex);
            document.setLanguage(language());
        }

        @Nullable CodeLanguage language() {
            return CodeLanguage.forName(name());
        }

        String name() {
            var slash = path.lastIndexOf('/');
            return slash < 0 ? path : path.substring(slash + 1);
        }

        boolean isLua() {
            return language() == CodeLanguage.LUA;
        }

        void load(byte[] data) {
            encoding = detect(data);
            var text = decode(data, encoding);
            crlf = text.contains("\r\n");
            document.setText(text);
            loading = false;
            error = null;
            checkedVersion = -1;
            checkDue = 0;
        }

        byte[] bytes() {
            var text = document.getText();
            if (crlf) text = text.replace("\n", "\r\n");
            return encode(text, encoding);
        }
    }

    static final class LexCache implements QuillDocument.Listener {
        private final QuillDocument document;
        private final OpenFile file;
        private int[] states = new int[64];
        private int valid = 1;
        private @Nullable CodeLanguage language = CodeLanguage.LUA;

        LexCache(QuillDocument document, OpenFile file) {
            this.document = document;
            this.file = file;
        }

        @Override
        public void changed(int firstLine, int oldLines, int newLines) {
            valid = Math.min(valid, firstLine + 1);
            var needed = document.lineCount() + 1;
            if (states.length < needed) states = Arrays.copyOf(states, Math.max(needed, states.length * 2));
        }

        int stateAt(int line) {
            if (states.length < document.lineCount() + 1) states = Arrays.copyOf(states, document.lineCount() + 64);
            var current = file.language();
            if (current != language) {
                language = current;
                valid = 1;
                document.setLanguage(current);
            }
            states[0] = LuaLexer.NORMAL;
            while (valid <= line) {
                states[valid] = current == null ? 0 : current.lex(document.line(valid - 1), states[valid - 1], (s, e, k) -> {
                });
                valid++;
            }
            return states[line];
        }
    }
}
