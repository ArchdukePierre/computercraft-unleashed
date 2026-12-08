// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

import dan200.computercraft.core.lang.ruby.Token.Kind;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class Lexer {
    enum State { BEG, MID, END, ENDFN, ARG, FNAME, DOT, CLASS }

    private static final Map<String, Kind> KEYWORDS = new HashMap<>();

    static {
        KEYWORDS.put("class", Kind.K_CLASS);
        KEYWORDS.put("module", Kind.K_MODULE);
        KEYWORDS.put("def", Kind.K_DEF);
        KEYWORDS.put("undef", Kind.K_UNDEF);
        KEYWORDS.put("begin", Kind.K_BEGIN);
        KEYWORDS.put("rescue", Kind.K_RESCUE);
        KEYWORDS.put("ensure", Kind.K_ENSURE);
        KEYWORDS.put("end", Kind.K_END);
        KEYWORDS.put("if", Kind.K_IF);
        KEYWORDS.put("unless", Kind.K_UNLESS);
        KEYWORDS.put("then", Kind.K_THEN);
        KEYWORDS.put("elsif", Kind.K_ELSIF);
        KEYWORDS.put("else", Kind.K_ELSE);
        KEYWORDS.put("case", Kind.K_CASE);
        KEYWORDS.put("when", Kind.K_WHEN);
        KEYWORDS.put("in", Kind.K_IN);
        KEYWORDS.put("while", Kind.K_WHILE);
        KEYWORDS.put("until", Kind.K_UNTIL);
        KEYWORDS.put("for", Kind.K_FOR);
        KEYWORDS.put("break", Kind.K_BREAK);
        KEYWORDS.put("next", Kind.K_NEXT);
        KEYWORDS.put("redo", Kind.K_REDO);
        KEYWORDS.put("retry", Kind.K_RETRY);
        KEYWORDS.put("return", Kind.K_RETURN);
        KEYWORDS.put("do", Kind.K_DO);
        KEYWORDS.put("yield", Kind.K_YIELD);
        KEYWORDS.put("super", Kind.K_SUPER);
        KEYWORDS.put("self", Kind.K_SELF);
        KEYWORDS.put("nil", Kind.K_NIL);
        KEYWORDS.put("true", Kind.K_TRUE);
        KEYWORDS.put("false", Kind.K_FALSE);
        KEYWORDS.put("and", Kind.K_AND);
        KEYWORDS.put("or", Kind.K_OR);
        KEYWORDS.put("not", Kind.K_NOT);
        KEYWORDS.put("alias", Kind.K_ALIAS);
        KEYWORDS.put("defined?", Kind.K_DEFINED);
        KEYWORDS.put("BEGIN", Kind.K_BEGIN_UP);
        KEYWORDS.put("END", Kind.K_END_UP);
        KEYWORDS.put("__LINE__", Kind.K_LINE);
        KEYWORDS.put("__FILE__", Kind.K_FILE);
        KEYWORDS.put("__ENCODING__", Kind.K_ENCODING);
    }

    private static final int CODE = 0;
    private static final int DQ = 1;
    private static final int SQ = 2;
    private static final int XSTR = 3;
    private static final int REGEX = 4;
    private static final int WORDS = 5;
    private static final int QWORDS = 6;
    private static final int HEREDOC = 7;

    private static final class Mode {
        final int kind;
        int braceDepth;
        char open;
        char close;
        int nest;
        boolean interp;
        boolean labelAllowed;
        boolean dvarPending;
        boolean regex;
        int startPos;
        int bodyEnd;
        int returnPos;
        int afterPos;
        int dedent;
        boolean lineStart;

        Mode(int kind) {
            this.kind = kind;
        }
    }

    private final String src;
    private final int length;
    private final Predicate<String> isLocal;
    private int pos;
    State state = State.BEG;
    boolean labelOk;
    private boolean defName;
    private int heredocResume = -1;
    private final ArrayList<Mode> modes = new ArrayList<>();
    private @Nullable Token last;
    int dataStart = -1;
    boolean frozenLiterals;
    private boolean seenCode;

    Lexer(String src, Predicate<String> isLocal) {
        this.src = src;
        this.length = src.length();
        this.isLocal = isLocal;
        if (length >= 3 && src.charAt(0) == (char) 0xEF && src.charAt(1) == (char) 0xBB && src.charAt(2) == (char) 0xBF) {
            pos = 3;
        } else if (length >= 1 && src.charAt(0) == (char) 0xFEFF) {
            pos = 1;
        }
        if (src.startsWith("#!", pos)) {
            while (pos < length && src.charAt(pos) != '\n') pos++;
        }
    }

    int position() {
        return pos;
    }

    private int ch(int p) {
        return p < length ? src.charAt(p) : -1;
    }

    private static boolean isIdentStart(int c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_' || c >= 0x80;
    }

    private static boolean isIdentChar(int c) {
        return isIdentStart(c) || (c >= '0' && c <= '9');
    }

    private static boolean isDigit(int c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isSpace(int c) {
        return c == ' ' || c == '\t' || c == '\f' || c == '\r' || c == 0x0b;
    }

    private CompileError error(int start, int end, String message) {
        return new CompileError(start, end, message);
    }

    private Token make(Kind kind, int start, boolean space, String text, double num, State next) {
        var token = new Token(kind, start, pos, space, text, num);
        state = next;
        last = token;
        return token;
    }

    private Token make(Kind kind, int start, boolean space, State next) {
        return make(kind, start, space, "", 0, next);
    }

    private boolean atLineStart(int p) {
        return p == 0 || src.charAt(p - 1) == '\n';
    }

    private @Nullable Mode top() {
        return modes.isEmpty() ? null : modes.get(modes.size() - 1);
    }

    boolean inString() {
        var mode = top();
        return mode != null && mode.kind != CODE;
    }

    Token next() {
        var mode = top();
        if (mode != null && mode.kind != CODE) return lexString(mode);
        return lexCode(mode);
    }

    private boolean isBeg() {
        return state == State.BEG || state == State.MID || state == State.CLASS;
    }

    private boolean isArg() {
        return state == State.ARG;
    }

    private boolean isEnd() {
        return state == State.END || state == State.ENDFN;
    }

    private boolean spaceAfter() {
        int c = ch(pos);
        return c == -1 || isSpace(c) || c == '\n';
    }

    private boolean argStart(boolean space) {
        return isBeg() || (isArg() && space && !spaceAfter());
    }

    private boolean newlineSignificant() {
        return !(state == State.BEG || state == State.FNAME || state == State.DOT || state == State.CLASS);
    }

    private Token lexCode(@Nullable Mode mode) {
        boolean space = false;
        while (true) {
            int c = ch(pos);
            if (c == -1) {
                if (!modes.isEmpty()) {
                    throw error(length, length, "unterminated string meets end of file");
                }
                return make(Kind.EOF, pos, space, State.END);
            }
            if (isSpace(c)) {
                pos++;
                space = true;
                continue;
            }
            if (c == '\\' && ch(pos + 1) == '\n') {
                pos += 2;
                space = true;
                continue;
            }
            if (c == '\\' && ch(pos + 1) == '\r' && ch(pos + 2) == '\n') {
                pos += 3;
                space = true;
                continue;
            }
            if (c == '#') {
                int start = pos;
                while (pos < length && src.charAt(pos) != '\n') pos++;
                if (!seenCode) magicComment(src.substring(start, pos));
                space = true;
                continue;
            }
            if (c == '\n') {
                int nlPos = pos;
                pos++;
                if (heredocResume >= 0) {
                    pos = heredocResume;
                    heredocResume = -1;
                }
                if (lineStartSpecial()) {
                    if (dataStart >= 0) {
                        if (newlineSignificant()) return make(Kind.NL, nlPos, space, State.BEG);
                        return make(Kind.EOF, pos, true, State.END);
                    }
                    space = true;
                    continue;
                }
                if (!newlineSignificant()) {
                    space = true;
                    continue;
                }
                if (leadingDot()) {
                    space = true;
                    continue;
                }
                labelOk = false;
                var token = new Token(Kind.NL, nlPos, nlPos + 1, space, "", 0);
                state = State.BEG;
                last = token;
                return token;
            }
            if (atLineStart(pos) && lineStartSpecial()) {
                if (dataStart >= 0) return make(Kind.EOF, pos, true, State.END);
                space = true;
                continue;
            }
            break;
        }
        seenCode = true;
        return lexToken(mode, space);
    }

    private void magicComment(String comment) {
        var text = comment.toLowerCase(java.util.Locale.ROOT).replace('-', '_');
        if (text.contains("frozen_string_literal: true")) frozenLiterals = true;
    }

    private boolean lineStartSpecial() {
        if (pos >= length) return false;
        if (src.startsWith("=begin", pos) && (pos + 6 >= length || isSpace(ch(pos + 6)) || ch(pos + 6) == '\n')) {
            int start = pos;
            while (true) {
                while (pos < length && src.charAt(pos) != '\n') pos++;
                if (pos >= length) throw error(start, start + 6, "embedded document meets end of file");
                pos++;
                if (src.startsWith("=end", pos) && (pos + 4 >= length || isSpace(ch(pos + 4)) || ch(pos + 4) == '\n')) {
                    while (pos < length && src.charAt(pos) != '\n') pos++;
                    return true;
                }
            }
        }
        if (src.startsWith("__END__", pos) && (pos + 7 >= length || ch(pos + 7) == '\n' || ch(pos + 7) == '\r') && modes.isEmpty()) {
            int p = pos + 7;
            while (p < length && src.charAt(p) != '\n') p++;
            dataStart = Math.min(length, p + 1);
            pos = length;
            return true;
        }
        return false;
    }

    private boolean leadingDot() {
        int p = pos;
        while (true) {
            while (p < length && isSpace(src.charAt(p))) p++;
            if (p < length && src.charAt(p) == '#') {
                while (p < length && src.charAt(p) != '\n') p++;
            }
            if (p < length && src.charAt(p) == '\n') {
                p++;
                continue;
            }
            break;
        }
        if (p + 1 < length && src.charAt(p) == '.' && src.charAt(p + 1) != '.') {
            pos = p;
            return true;
        }
        if (p + 1 < length && src.charAt(p) == '&' && src.charAt(p + 1) == '.') {
            pos = p;
            return true;
        }
        return false;
    }

    private Token lexToken(@Nullable Mode mode, boolean space) {
        int start = pos;
        int c = src.charAt(pos);
        boolean wasLabelOk = labelOk;
        labelOk = false;

        switch (c) {
            case '"' -> {
                pos++;
                return beginString(DQ, '"', '"', true, start, space, wasLabelOk);
            }
            case '\'' -> {
                pos++;
                return beginString(SQ, '\'', '\'', false, start, space, wasLabelOk);
            }
            case '`' -> {
                pos++;
                if (state == State.FNAME || state == State.DOT) {
                    return make(Kind.BACKTICK, start, space, "`", 0, afterName());
                }
                var m = new Mode(XSTR);
                m.open = '`';
                m.close = '`';
                m.interp = true;
                m.startPos = start;
                modes.add(m);
                return make(Kind.XSTR_BEG, start, space, State.BEG);
            }
            case '@' -> {
                return lexIvar(start, space);
            }
            case '$' -> {
                return lexGvar(start, space);
            }
            case ';' -> {
                pos++;
                return make(Kind.SEMI, start, space, State.BEG);
            }
            case ',' -> {
                pos++;
                labelOk = true;
                return make(Kind.COMMA, start, space, State.BEG);
            }
            case '(' -> {
                pos++;
                labelOk = true;
                Kind kind;
                if (!space && last != null && callable(last)) {
                    kind = Kind.LPAREN_CALL;
                } else if (state == State.ENDFN && !space) {
                    kind = Kind.LPAREN_CALL;
                } else if (isArg() && space) {
                    kind = Kind.LPAREN_ARG;
                } else {
                    kind = Kind.LPAREN;
                }
                return make(kind, start, space, State.BEG);
            }
            case ')' -> {
                pos++;
                return make(Kind.RPAREN, start, space, State.ENDFN);
            }
            case '[' -> {
                pos++;
                if ((state == State.FNAME || state == State.DOT) && ch(pos) == ']') {
                    pos++;
                    if (ch(pos) == '=') {
                        pos++;
                        return make(Kind.ASET, start, space, "[]=", 0, afterName());
                    }
                    return make(Kind.AREF, start, space, "[]", 0, afterName());
                }
                labelOk = true;
                if (isBeg() || (isArg() && space)) return make(Kind.LBRACK, start, space, State.BEG);
                return make(Kind.LBRACK_INDEX, start, space, State.BEG);
            }
            case ']' -> {
                pos++;
                return make(Kind.RBRACK, start, space, State.END);
            }
            case '{' -> {
                pos++;
                if (mode != null) mode.braceDepth++;
                labelOk = true;
                return make(Kind.LBRACE, start, space, State.BEG);
            }
            case '}' -> {
                pos++;
                if (mode != null && mode.kind == CODE) {
                    if (mode.braceDepth == 0) {
                        modes.remove(modes.size() - 1);
                        return make(Kind.STR_DEND, start, space, State.END);
                    }
                    mode.braceDepth--;
                }
                return make(Kind.RBRACE, start, space, State.END);
            }
            case '.' -> {
                pos++;
                if (ch(pos) == '.') {
                    pos++;
                    boolean three = ch(pos) == '.';
                    if (three) pos++;
                    boolean beginless = isBeg();
                    Kind kind = three ? (beginless ? Kind.BDOT3 : Kind.DOT3) : (beginless ? Kind.BDOT2 : Kind.DOT2);
                    return make(kind, start, space, State.BEG);
                }
                if (isDigit(ch(pos))) throw error(start, pos + 1, "no .<digit> floating literal anymore; put 0 before dot");
                return make(Kind.DOT, start, space, State.DOT);
            }
            case ':' -> {
                return lexColon(start, space);
            }
            case '?' -> {
                return lexQuestion(start, space);
            }
            case '=' -> {
                pos++;
                if (state == State.FNAME || state == State.DOT) {
                    if (ch(pos) == '=') {
                        pos++;
                        if (ch(pos) == '=') {
                            pos++;
                            return make(Kind.EQQ, start, space, "===", 0, afterName());
                        }
                        return make(Kind.EQ, start, space, "==", 0, afterName());
                    }
                    if (ch(pos) == '~') {
                        pos++;
                        return make(Kind.MATCH, start, space, "=~", 0, afterName());
                    }
                }
                if (ch(pos) == '=') {
                    pos++;
                    if (ch(pos) == '=') {
                        pos++;
                        return make(Kind.EQQ, start, space, "===", 0, State.BEG);
                    }
                    return make(Kind.EQ, start, space, "==", 0, State.BEG);
                }
                if (ch(pos) == '~') {
                    pos++;
                    return make(Kind.MATCH, start, space, "=~", 0, State.BEG);
                }
                if (ch(pos) == '>') {
                    pos++;
                    return make(Kind.ASSOC, start, space, State.BEG);
                }
                return make(Kind.ASSIGN, start, space, State.BEG);
            }
            case '!' -> {
                pos++;
                boolean fname = state == State.FNAME || state == State.DOT;
                if (ch(pos) == '=') {
                    pos++;
                    return make(Kind.NEQ, start, space, "!=", 0, fname ? afterName() : State.BEG);
                }
                if (ch(pos) == '~') {
                    pos++;
                    return make(Kind.NMATCH, start, space, "!~", 0, fname ? afterName() : State.BEG);
                }
                if (fname && ch(pos) == '@') pos++;
                return make(Kind.BANG, start, space, "!", 0, fname ? afterName() : State.BEG);
            }
            case '<' -> {
                pos++;
                boolean fname = state == State.FNAME || state == State.DOT;
                if (ch(pos) == '=') {
                    pos++;
                    if (ch(pos) == '>') {
                        pos++;
                        return make(Kind.CMP, start, space, "<=>", 0, fname ? afterName() : State.BEG);
                    }
                    return make(Kind.LEQ, start, space, "<=", 0, fname ? afterName() : State.BEG);
                }
                if (ch(pos) == '<') {
                    if (!fname && state != State.CLASS && !isEnd() && (!isArg() || space)) {
                        var heredoc = tryHeredoc(start, space);
                        if (heredoc != null) return heredoc;
                    }
                    pos++;
                    if (ch(pos) == '=' && !fname) {
                        pos++;
                        return make(Kind.OP_ASGN, start, space, "<<", 0, State.BEG);
                    }
                    return make(Kind.LSHFT, start, space, "<<", 0, fname ? afterName() : State.BEG);
                }
                return make(Kind.LT, start, space, "<", 0, fname ? afterName() : State.BEG);
            }
            case '>' -> {
                pos++;
                boolean fname = state == State.FNAME || state == State.DOT;
                if (ch(pos) == '=') {
                    pos++;
                    return make(Kind.GEQ, start, space, ">=", 0, fname ? afterName() : State.BEG);
                }
                if (ch(pos) == '>') {
                    pos++;
                    if (ch(pos) == '=' && !fname) {
                        pos++;
                        return make(Kind.OP_ASGN, start, space, ">>", 0, State.BEG);
                    }
                    return make(Kind.RSHFT, start, space, ">>", 0, fname ? afterName() : State.BEG);
                }
                return make(Kind.GT, start, space, ">", 0, fname ? afterName() : State.BEG);
            }
            case '+', '-' -> {
                return lexPlusMinus(c, start, space);
            }
            case '*' -> {
                pos++;
                boolean fname = state == State.FNAME || state == State.DOT;
                if (ch(pos) == '*') {
                    pos++;
                    if (ch(pos) == '=' && !fname) {
                        pos++;
                        return make(Kind.OP_ASGN, start, space, "**", 0, State.BEG);
                    }
                    if (fname) return make(Kind.POW, start, space, "**", 0, afterName());
                    if (argStart(space)) return make(Kind.DSTAR, start, space, "**", 0, State.BEG);
                    return make(Kind.POW, start, space, "**", 0, State.BEG);
                }
                if (ch(pos) == '=' && !fname) {
                    pos++;
                    return make(Kind.OP_ASGN, start, space, "*", 0, State.BEG);
                }
                if (fname) return make(Kind.STAR, start, space, "*", 0, afterName());
                if (argStart(space)) return make(Kind.STAR_SPLAT, start, space, "*", 0, State.BEG);
                return make(Kind.STAR, start, space, "*", 0, State.BEG);
            }
            case '/' -> {
                pos++;
                boolean fname = state == State.FNAME || state == State.DOT;
                if (fname) return make(Kind.DIV, start, space, "/", 0, afterName());
                if (isBeg() || (isArg() && space && !spaceAfter() && ch(pos) != '=')) {
                    var m = new Mode(REGEX);
                    m.open = '/';
                    m.close = '/';
                    m.interp = true;
                    m.regex = true;
                    m.startPos = start;
                    modes.add(m);
                    return make(Kind.REGEXP_BEG, start, space, State.BEG);
                }
                if (ch(pos) == '=') {
                    pos++;
                    return make(Kind.OP_ASGN, start, space, "/", 0, State.BEG);
                }
                return make(Kind.DIV, start, space, "/", 0, State.BEG);
            }
            case '%' -> {
                return lexPercent(start, space);
            }
            case '&' -> {
                pos++;
                boolean fname = state == State.FNAME || state == State.DOT;
                if (ch(pos) == '&') {
                    pos++;
                    if (ch(pos) == '=') {
                        pos++;
                        return make(Kind.OP_ASGN, start, space, "&&", 0, State.BEG);
                    }
                    return make(Kind.ANDOP, start, space, "&&", 0, State.BEG);
                }
                if (ch(pos) == '.' && !fname) {
                    pos++;
                    return make(Kind.ANDDOT, start, space, State.DOT);
                }
                if (ch(pos) == '=' && !fname) {
                    pos++;
                    return make(Kind.OP_ASGN, start, space, "&", 0, State.BEG);
                }
                if (fname) return make(Kind.AMPER, start, space, "&", 0, afterName());
                if (argStart(space)) return make(Kind.AMPER_BLOCK, start, space, "&", 0, State.BEG);
                return make(Kind.AMPER, start, space, "&", 0, State.BEG);
            }
            case '|' -> {
                pos++;
                boolean fname = state == State.FNAME || state == State.DOT;
                if (ch(pos) == '|' && !isBeg()) {
                    pos++;
                    if (ch(pos) == '=') {
                        pos++;
                        return make(Kind.OP_ASGN, start, space, "||", 0, State.BEG);
                    }
                    return make(Kind.OROP, start, space, "||", 0, State.BEG);
                }
                if (ch(pos) == '|' && isBeg()) {
                    pos++;
                    return make(Kind.OROP, start, space, "||", 0, State.BEG);
                }
                if (ch(pos) == '=' && !fname) {
                    pos++;
                    return make(Kind.OP_ASGN, start, space, "|", 0, State.BEG);
                }
                labelOk = true;
                return make(Kind.PIPE, start, space, "|", 0, fname ? afterName() : State.BEG);
            }
            case '^' -> {
                pos++;
                boolean fname = state == State.FNAME || state == State.DOT;
                if (ch(pos) == '=' && !fname) {
                    pos++;
                    return make(Kind.OP_ASGN, start, space, "^", 0, State.BEG);
                }
                return make(Kind.CARET, start, space, "^", 0, fname ? afterName() : State.BEG);
            }
            case '~' -> {
                pos++;
                boolean fname = state == State.FNAME || state == State.DOT;
                if (fname && ch(pos) == '@') pos++;
                return make(Kind.TILDE, start, space, "~", 0, fname ? afterName() : State.BEG);
            }
            default -> {
            }
        }

        if (isDigit(c)) return lexNumber(start, space, false);
        if (isIdentStart(c)) return lexIdent(start, space, wasLabelOk);
        pos++;
        throw error(start, pos, "Invalid char '" + printable(c) + "' in expression");
    }

    private static String printable(int c) {
        if (c < 32 || c >= 127) return String.format("\\x%02X", c);
        return String.valueOf((char) c);
    }

    private static boolean callable(Token token) {
        return switch (token.kind) {
            case IDENT, FID, CONST, K_SUPER, K_YIELD, K_DEFINED, K_NOT, DOT, ANDDOT, LAMBDA, AREF, ASET, BACKTICK -> true;
            default -> false;
        };
    }

    private State afterName() {
        if (state == State.FNAME) {
            if (ch(pos) == '.') {
                defName = true;
                return State.FNAME;
            }
            defName = false;
            return State.ENDFN;
        }
        if (defName) {
            defName = false;
            return State.ENDFN;
        }
        return State.ARG;
    }

    private Token lexPlusMinus(int c, int start, boolean space) {
        pos++;
        boolean fname = state == State.FNAME || state == State.DOT;
        String op = c == '+' ? "+" : "-";
        if (fname) {
            if (ch(pos) == '@') {
                pos++;
                return make(c == '+' ? Kind.UPLUS : Kind.UMINUS, start, space, op + "@", 0, afterName());
            }
            return make(c == '+' ? Kind.PLUS : Kind.MINUS, start, space, op, 0, afterName());
        }
        if (c == '-' && ch(pos) == '>') {
            pos++;
            return make(Kind.LAMBDA, start, space, State.ENDFN);
        }
        if (ch(pos) == '=') {
            pos++;
            return make(Kind.OP_ASGN, start, space, op, 0, State.BEG);
        }
        if (argStart(space)) {
            if (isDigit(ch(pos))) {
                if (c == '+') return lexNumber(start, space, false);
                return make(Kind.UMINUS_NUM, start, space, "-", 0, State.BEG);
            }
            return make(c == '+' ? Kind.UPLUS : Kind.UMINUS, start, space, op, 0, State.BEG);
        }
        return make(c == '+' ? Kind.PLUS : Kind.MINUS, start, space, op, 0, State.BEG);
    }

    private Token lexColon(int start, boolean space) {
        pos++;
        if (ch(pos) == ':') {
            pos++;
            if (isBeg() || (isArg() && space) || state == State.CLASS) {
                return make(Kind.COLON3, start, space, State.DOT);
            }
            return make(Kind.COLON2, start, space, State.DOT);
        }
        int c = ch(pos);
        if (isEnd() || c == -1 || isSpace(c) || c == '\n' || c == '#') {
            return make(Kind.COLON, start, space, State.BEG);
        }
        if (c == '"' || c == '\'') {
            pos++;
            var m = new Mode(c == '"' ? DQ : SQ);
            m.open = (char) c;
            m.close = (char) c;
            m.interp = c == '"';
            m.startPos = start;
            modes.add(m);
            return make(Kind.DSYM_BEG, start, space, State.BEG);
        }
        var name = symbolName();
        if (name == null) return make(Kind.COLON, start, space, State.BEG);
        return make(Kind.SYMBOL, start, space, name, 0, State.END);
    }

    private @Nullable String symbolName() {
        int start = pos;
        int c = ch(pos);
        if (isIdentStart(c)) {
            while (isIdentChar(ch(pos))) pos++;
            int d = ch(pos);
            if ((d == '?' || d == '!') && ch(pos + 1) != '=') {
                pos++;
            } else if (d == '=' && ch(pos + 1) != '=' && ch(pos + 1) != '~' && ch(pos + 1) != '>') {
                pos++;
            } else if (d == '=' && ch(pos + 1) == '>' && ch(pos + 2) == '>') {
                pos++;
            }
            return src.substring(start, pos);
        }
        if (c == '@') {
            pos++;
            if (ch(pos) == '@') pos++;
            if (!isIdentStart(ch(pos))) {
                pos = start;
                return null;
            }
            while (isIdentChar(ch(pos))) pos++;
            return src.substring(start, pos);
        }
        if (c == '$') {
            pos++;
            int d = ch(pos);
            if (isIdentStart(d)) {
                while (isIdentChar(ch(pos))) pos++;
            } else if (isDigit(d)) {
                while (isDigit(ch(pos))) pos++;
            } else if (d != -1 && "~*$?!@/\\;,.=:<>\"&`'+0_".indexOf(d) >= 0) {
                pos++;
            } else {
                pos = start;
                return null;
            }
            return src.substring(start, pos);
        }
        String[] ops = { "[]=", "[]", "**", "+@", "-@", "!@", "~@", "<=>", "<=", "<<", ">=", ">>", "===", "==", "=~", "!=", "!~",
            "+", "-", "*", "/", "%", "<", ">", "!", "&", "|", "^", "~", "`", };
        for (var op : ops) {
            if (src.startsWith(op, pos)) {
                pos += op.length();
                if (op.equals("!@")) return "!";
                if (op.equals("~@")) return "~";
                return op;
            }
        }
        return null;
    }

    private Token lexQuestion(int start, boolean space) {
        pos++;
        if (isEnd() || (isArg() && !space)) return make(Kind.QUESTION, start, space, State.BEG);
        int c = ch(pos);
        if (c == -1 || isSpace(c) || c == '\n') return make(Kind.QUESTION, start, space, State.BEG);
        if (isIdentChar(c) && c < 0x80 && isIdentChar(ch(pos + 1))) return make(Kind.QUESTION, start, space, State.BEG);
        if (state == State.ARG && !space) return make(Kind.QUESTION, start, space, State.BEG);
        var out = new StringBuilder();
        if (c == '\\') {
            pos++;
            readEscape(out);
        } else {
            pos++;
            out.append((char) c);
            if (c >= 0xC0) {
                while (ch(pos) >= 0x80 && ch(pos) < 0xC0) out.append(src.charAt(pos++));
            }
        }
        return make(Kind.CHAR, start, space, out.toString(), 0, State.END);
    }

    private Token lexIvar(int start, boolean space) {
        pos++;
        boolean cvar = false;
        if (ch(pos) == '@') {
            pos++;
            cvar = true;
        }
        if (!isIdentStart(ch(pos))) {
            if (isDigit(ch(pos))) {
                throw error(start, pos + 1, "'" + src.substring(start, pos + 1) + "' is not allowed as " + (cvar ? "a class" : "an instance") + " variable name");
            }
            throw error(start, pos, "'" + src.substring(start, pos) + "' without identifiers is not allowed as " + (cvar ? "a class" : "an instance") + " variable name");
        }
        while (isIdentChar(ch(pos))) pos++;
        return make(cvar ? Kind.CVAR : Kind.IVAR, start, space, src.substring(start, pos), 0, State.END);
    }

    private Token lexGvar(int start, boolean space) {
        pos++;
        int c = ch(pos);
        if (isIdentStart(c)) {
            while (isIdentChar(ch(pos))) pos++;
            return make(Kind.GVAR, start, space, src.substring(start, pos), 0, State.END);
        }
        if (c >= '1' && c <= '9') {
            while (isDigit(ch(pos))) pos++;
            var digits = src.substring(start + 1, pos);
            return make(Kind.NTH_REF, start, space, digits, Double.parseDouble(digits), State.END);
        }
        if (c == '&' || c == '`' || c == '\'' || c == '+') {
            pos++;
            return make(Kind.BACK_REF, start, space, src.substring(start, pos), 0, State.END);
        }
        if (c == '-' && isIdentChar(ch(pos + 1))) {
            pos += 2;
            return make(Kind.GVAR, start, space, src.substring(start, pos), 0, State.END);
        }
        if (c != -1 && "~*$?!@/\\;,.=:<>\"0_".indexOf(c) >= 0) {
            pos++;
            return make(Kind.GVAR, start, space, src.substring(start, pos), 0, State.END);
        }
        throw error(start, pos, "'$' without identifiers is not allowed as a global variable name");
    }

    private Token lexIdent(int start, boolean space, boolean wasLabelOk) {
        while (isIdentChar(ch(pos))) pos++;
        int c = ch(pos);
        boolean fid = false;
        if ((c == '?' || c == '!') && (ch(pos + 1) != '=' || ch(pos + 2) == '=' || ch(pos + 2) == '~' || ch(pos + 2) == '>')) {
            pos++;
            fid = true;
        }
        var name = src.substring(start, pos);
        boolean constant = Character.isUpperCase(name.charAt(0)) && name.charAt(0) < 0x80;

        boolean labelPossible = wasLabelOk || state == State.ARG || state == State.ENDFN || state == State.MID;
        if (labelPossible && state != State.FNAME && state != State.DOT && ch(pos) == ':' && ch(pos + 1) != ':') {
            pos++;
            labelOk = false;
            return make(Kind.LABEL, start, space, name, 0, State.BEG);
        }

        if (state == State.FNAME) {
            if (!fid && ch(pos) == '=' && ch(pos + 1) != '=' && ch(pos + 1) != '~' && (ch(pos + 1) != '>' || ch(pos + 2) == '>')) {
                if (!isSpaceBefore(pos)) {
                    pos++;
                    name = name + "=";
                }
            }
            var keyword = KEYWORDS.get(name);
            Kind kind = keyword != null ? keyword : fid ? Kind.FID : constant ? Kind.CONST : Kind.IDENT;
            return make(kind, start, space, name, 0, afterName());
        }
        if (state == State.DOT) {
            boolean afterColon = last != null && (last.kind == Kind.COLON2 || last.kind == Kind.COLON3);
            Kind kind = fid ? Kind.FID : constant ? Kind.CONST : Kind.IDENT;
            State next = afterName();
            if (kind == Kind.CONST && afterColon && next == State.ARG) next = State.END;
            return make(kind, start, space, name, 0, next);
        }

        var keyword = KEYWORDS.get(name);
        if (keyword != null) return keyword(keyword, start, space, name);
        if (fid) return make(Kind.FID, start, space, name, 0, State.ARG);
        if (constant) return make(Kind.CONST, start, space, name, 0, State.END);
        if (isLocal.test(name)) return make(Kind.IDENT, start, space, name, 0, State.END);
        return make(Kind.IDENT, start, space, name, 0, State.ARG);
    }

    private boolean isSpaceBefore(int p) {
        return p > 0 && isSpace(src.charAt(p - 1));
    }

    private Token keyword(Kind kind, int start, boolean space, String name) {
        boolean beg = state == State.BEG || state == State.CLASS;
        return switch (kind) {
            case K_IF -> make(beg ? Kind.K_IF : Kind.K_IF_MOD, start, space, name, 0, State.BEG);
            case K_UNLESS -> make(beg ? Kind.K_UNLESS : Kind.K_UNLESS_MOD, start, space, name, 0, State.BEG);
            case K_WHILE -> make(beg ? Kind.K_WHILE : Kind.K_WHILE_MOD, start, space, name, 0, State.BEG);
            case K_UNTIL -> make(beg ? Kind.K_UNTIL : Kind.K_UNTIL_MOD, start, space, name, 0, State.BEG);
            case K_RESCUE -> make(beg ? Kind.K_RESCUE : Kind.K_RESCUE_MOD, start, space, name, 0, State.MID);
            case K_CLASS -> make(kind, start, space, name, 0, State.CLASS);
            case K_DEF -> {
                defName = false;
                yield make(kind, start, space, name, 0, State.FNAME);
            }
            case K_UNDEF, K_ALIAS -> make(kind, start, space, name, 0, State.FNAME);
            case K_END, K_SELF, K_NIL, K_TRUE, K_FALSE, K_REDO, K_RETRY, K_LINE, K_FILE, K_ENCODING, K_BEGIN_UP, K_END_UP ->
                make(kind, start, space, name, 0, State.END);
            case K_BREAK, K_NEXT, K_RETURN -> {
                labelOk = true;
                yield make(kind, start, space, name, 0, State.MID);
            }
            case K_YIELD, K_SUPER, K_NOT, K_DEFINED -> make(kind, start, space, name, 0, State.ARG);
            case K_IN -> {
                labelOk = true;
                yield make(kind, start, space, name, 0, State.BEG);
            }
            default -> make(kind, start, space, name, 0, State.BEG);
        };
    }

    private static final Set<String> KEYWORDS_AFTER_NUMBER = Set.of(
        "if", "unless", "while", "until", "and", "or", "then", "do", "end", "rescue", "else", "elsif", "when", "in"
    );

    private Token lexNumber(int start, boolean space, boolean negative) {
        int p = pos;
        if (src.charAt(p) == '+') p++;
        pos = p;
        int base = 10;
        boolean isFloat = false;
        var digits = new StringBuilder();
        if (src.charAt(pos) == '0' && pos + 1 < length) {
            int d = Character.toLowerCase(src.charAt(pos + 1));
            if (d == 'x') {
                base = 16;
                pos += 2;
            } else if (d == 'b') {
                base = 2;
                pos += 2;
            } else if (d == 'o') {
                base = 8;
                pos += 2;
            } else if (d == 'd') {
                base = 10;
                pos += 2;
            } else if (isDigit(d) || d == '_') {
                base = 8;
                pos += 1;
            }
        }
        int digitStart = pos;
        while (pos < length) {
            int d = src.charAt(pos);
            if (d == '_') {
                if (!isDigitIn(ch(pos + 1), base)) throw error(pos, pos + 1, "trailing '_' in number");
                pos++;
                continue;
            }
            if (!isDigitIn(d, base)) {
                if (base == 8 && (d == '8' || d == '9')) throw error(pos, pos + 1, "Invalid octal digit");
                break;
            }
            digits.append((char) d);
            pos++;
        }
        if (digits.isEmpty()) {
            if (pos == digitStart && base != 10) throw error(start, pos, "numeric literal without digits");
            if (base == 8 && pos > start) digits.append('0');
        }
        if (base == 10 && ch(pos) == '.' && isDigit(ch(pos + 1))) {
            isFloat = true;
            digits.append('.');
            pos++;
            while (pos < length) {
                int d = src.charAt(pos);
                if (d == '_' && isDigit(ch(pos + 1))) {
                    pos++;
                    continue;
                }
                if (!isDigit(d)) break;
                digits.append((char) d);
                pos++;
            }
        }
        if (base == 10 && (ch(pos) == 'e' || ch(pos) == 'E')) {
            int q = pos + 1;
            if (ch(q) == '+' || ch(q) == '-') q++;
            if (isDigit(ch(q))) {
                isFloat = true;
                digits.append('e');
                pos++;
                if (ch(pos) == '+' || ch(pos) == '-') digits.append(src.charAt(pos++));
                while (isDigit(ch(pos)) || (ch(pos) == '_' && isDigit(ch(pos + 1)))) {
                    if (src.charAt(pos) != '_') digits.append(src.charAt(pos));
                    pos++;
                }
            }
        }
        if ((ch(pos) == 'r' || ch(pos) == 'i') && !isIdentChar(ch(pos + 1))) pos++;
        if (isIdentChar(ch(pos)) && !(base == 10 && ch(pos) == 'e')) {
            int bad = pos;
            while (isIdentChar(ch(pos))) pos++;
            if (KEYWORDS_AFTER_NUMBER.contains(src.substring(bad, pos))) {
                pos = bad;
            } else if (base != 10 || isDigit(src.charAt(bad - 1))) {
                throw error(bad, pos, "unexpected local variable or method, expecting end-of-input");
            }
        }
        double value;
        if (isFloat) {
            value = Double.parseDouble(digits.toString());
        } else if (base == 10) {
            value = parseIntegral(digits.toString(), 10);
        } else {
            value = parseIntegral(digits.toString(), base);
        }
        if (negative) value = -value;
        return make(isFloat ? Kind.FLOAT : Kind.INT, start, space, src.substring(start, pos), value, State.END);
    }

    private static double parseIntegral(String digits, int base) {
        if (digits.isEmpty()) return 0;
        double value = 0;
        for (int i = 0; i < digits.length(); i++) value = value * base + Character.digit(digits.charAt(i), base);
        if (base == 10 && value > 9007199254740992.0) value = Double.parseDouble(digits);
        return value;
    }

    private static boolean isDigitIn(int c, int base) {
        if (c < 0) return false;
        return switch (base) {
            case 2 -> c == '0' || c == '1';
            case 8 -> c >= '0' && c <= '7';
            case 16 -> isDigit(c) || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            default -> isDigit(c);
        };
    }

    private Token lexPercent(int start, boolean space) {
        pos++;
        boolean fname = state == State.FNAME || state == State.DOT;
        if (fname) return make(Kind.PERCENT, start, space, "%", 0, afterName());
        boolean literal = isBeg() || (isArg() && space && !spaceAfter() && ch(pos) != '=');
        if (literal) {
            int c = ch(pos);
            char type = 'Q';
            if (c != -1 && Character.isLetter(c) && c < 0x80) {
                type = (char) c;
                pos++;
                c = ch(pos);
            } else if (c == -1 || isIdentChar(c) || isSpace(c) || c == '\n') {
                throw error(start, pos, "unknown type of %string");
            }
            if (c == -1 || isIdentChar(c) && c < 0x80 || (type != 'Q' && (isSpace(c) || c == '\n'))) {
                throw error(start, pos, "unknown type of %string");
            }
            pos++;
            char open = (char) c;
            char close = switch (open) {
                case '(' -> ')';
                case '[' -> ']';
                case '{' -> '}';
                case '<' -> '>';
                default -> open;
            };
            return switch (type) {
                case 'Q' -> beginString(DQ, open, close, true, start, space, false);
                case 'q' -> beginString(SQ, open, close, false, start, space, false);
                case 'w', 'W', 'i', 'I' -> {
                    var m = new Mode(type == 'w' || type == 'i' ? QWORDS : WORDS);
                    m.open = open;
                    m.close = close;
                    m.interp = type == 'W' || type == 'I';
                    m.startPos = start;
                    modes.add(m);
                    Kind kind = switch (type) {
                        case 'w' -> Kind.QWORDS_BEG;
                        case 'W' -> Kind.WORDS_BEG;
                        case 'i' -> Kind.QSYMBOLS_BEG;
                        default -> Kind.SYMBOLS_BEG;
                    };
                    yield make(kind, start, space, State.BEG);
                }
                case 'r' -> {
                    var m = new Mode(REGEX);
                    m.open = open;
                    m.close = close;
                    m.interp = true;
                    m.regex = true;
                    m.startPos = start;
                    modes.add(m);
                    yield make(Kind.REGEXP_BEG, start, space, State.BEG);
                }
                case 's' -> {
                    var m = new Mode(SQ);
                    m.open = open;
                    m.close = close;
                    m.startPos = start;
                    modes.add(m);
                    yield make(Kind.DSYM_BEG, start, space, State.BEG);
                }
                case 'x' -> {
                    var m = new Mode(XSTR);
                    m.open = open;
                    m.close = close;
                    m.interp = true;
                    m.startPos = start;
                    modes.add(m);
                    yield make(Kind.XSTR_BEG, start, space, State.BEG);
                }
                default -> throw error(start, pos, "unknown type of %string");
            };
        }
        if (ch(pos) == '=') {
            pos++;
            return make(Kind.OP_ASGN, start, space, "%", 0, State.BEG);
        }
        return make(Kind.PERCENT, start, space, "%", 0, State.BEG);
    }

    private Token beginString(int kind, char open, char close, boolean interp, int start, boolean space, boolean wasLabelOk) {
        var m = new Mode(kind);
        m.open = open;
        m.close = close;
        m.interp = interp;
        m.startPos = start;
        m.labelAllowed = (wasLabelOk || state == State.ARG || state == State.ENDFN) && (open == '"' || open == '\'');
        modes.add(m);
        return make(Kind.STR_BEG, start, space, State.BEG);
    }

    private @Nullable Token tryHeredoc(int start, boolean space) {
        int p = pos + 1;
        boolean dash = false;
        boolean squiggly = false;
        int c = ch(p);
        if (c == '-') {
            dash = true;
            p++;
        } else if (c == '~') {
            squiggly = true;
            p++;
        }
        c = ch(p);
        int quote = 0;
        String id;
        if (c == '"' || c == '\'' || c == '`') {
            quote = c;
            int idStart = p + 1;
            int q = idStart;
            while (q < length && src.charAt(q) != quote && src.charAt(q) != '\n') q++;
            if (q >= length || src.charAt(q) != quote) throw error(start, q, "unterminated here document identifier");
            id = src.substring(idStart, q);
            p = q + 1;
        } else if (isIdentChar(c)) {
            int idStart = p;
            while (isIdentChar(ch(p))) p++;
            id = src.substring(idStart, p);
        } else {
            return null;
        }
        pos = p;

        int bodyStart;
        if (heredocResume >= 0) {
            bodyStart = heredocResume;
            heredocResume = -1;
        } else {
            int nl = src.indexOf('\n', pos);
            bodyStart = nl < 0 ? length : nl + 1;
        }
        boolean indent = dash || squiggly;
        int lineStart = bodyStart;
        int bodyEnd = -1;
        int after = -1;
        while (lineStart < length) {
            int lineEnd = src.indexOf('\n', lineStart);
            if (lineEnd < 0) lineEnd = length;
            int s = lineStart;
            if (indent) {
                while (s < lineEnd && isSpace(src.charAt(s))) s++;
            }
            int e = lineEnd;
            if (e > s && src.charAt(e - 1) == '\r') e--;
            if (src.substring(s, e).equals(id)) {
                bodyEnd = lineStart;
                after = Math.min(length, lineEnd + 1);
                break;
            }
            lineStart = lineEnd + 1;
        }
        if (bodyEnd < 0) throw error(start, pos, "can't find string \"" + id + "\" anywhere before EOF");

        var m = new Mode(HEREDOC);
        m.interp = quote != '\'';
        m.open = 0;
        m.close = 0;
        m.bodyEnd = bodyEnd;
        m.returnPos = pos;
        m.afterPos = after;
        m.lineStart = true;
        m.startPos = start;
        m.dedent = squiggly ? dedentWidth(bodyStart, bodyEnd) : 0;
        modes.add(m);
        pos = bodyStart;
        return make(quote == '`' ? Kind.XSTR_BEG : Kind.STR_BEG, start, space, State.BEG);
    }

    private int dedentWidth(int start, int end) {
        int min = Integer.MAX_VALUE;
        int p = start;
        while (p < end) {
            int width = 0;
            int q = p;
            while (q < end && (src.charAt(q) == ' ' || src.charAt(q) == '\t')) {
                width = src.charAt(q) == '\t' ? (width / 8 + 1) * 8 : width + 1;
                q++;
            }
            boolean blank = q >= end || src.charAt(q) == '\n' || (src.charAt(q) == '\r' && ch(q + 1) == '\n');
            if (!blank) min = Math.min(min, width);
            int nl = src.indexOf('\n', q);
            if (nl < 0 || nl >= end) break;
            p = nl + 1;
        }
        return min == Integer.MAX_VALUE ? 0 : min;
    }

    private Token lexString(Mode mode) {
        int start = pos;
        if (mode.dvarPending) {
            mode.dvarPending = false;
            if (ch(pos) == '@') return lexIvar(start, false);
            return lexGvar(start, false);
        }
        if (mode.kind == HEREDOC) return lexHeredoc(mode);

        boolean words = mode.kind == WORDS || mode.kind == QWORDS;
        if (words) {
            boolean sawSpace = false;
            while (pos < length && (isSpace(src.charAt(pos)) || src.charAt(pos) == '\n')) {
                pos++;
                sawSpace = true;
            }
            if (sawSpace) return make(Kind.WORD_SEP, start, true, State.BEG);
        }
        if (pos >= length) throw unterminated(mode);
        int c = src.charAt(pos);
        if (c == mode.close && mode.nest == 0) {
            pos++;
            modes.remove(modes.size() - 1);
            if (mode.regex) {
                int flagStart = pos;
                while (pos < length && "imxounse".indexOf(src.charAt(pos)) >= 0) pos++;
                return make(Kind.REGEXP_END, start, false, src.substring(flagStart, pos), 0, State.END);
            }
            if (mode.labelAllowed && ch(pos) == ':' && ch(pos + 1) != ':') {
                pos++;
                labelOk = false;
                return make(Kind.LABEL_END, start, false, State.BEG);
            }
            return make(Kind.STR_END, start, false, State.END);
        }
        if (mode.interp && c == '#') {
            int d = ch(pos + 1);
            if (d == '{') {
                pos += 2;
                modes.add(new Mode(CODE));
                return make(Kind.STR_DBEG, start, false, State.BEG);
            }
            if (isDvar(pos)) {
                pos++;
                mode.dvarPending = true;
                return make(Kind.STR_DVAR, start, false, State.BEG);
            }
        }

        var out = new StringBuilder();
        while (pos < length) {
            c = src.charAt(pos);
            if (c == mode.close && mode.nest == 0) break;
            if (words && (isSpace(c) || c == '\n')) break;
            if (mode.interp && c == '#') {
                int d = ch(pos + 1);
                if (d == '{' || isDvar(pos)) break;
            }
            if (c == mode.open && mode.open != mode.close) mode.nest++;
            if (c == mode.close && mode.open != mode.close) mode.nest--;
            if (c == '\\') {
                pos++;
                if (pos >= length) break;
                int e = src.charAt(pos);
                if (mode.regex) {
                    if (e == mode.close && mode.close == '/') {
                        out.append('/');
                        pos++;
                    } else if (e == '\n') {
                        pos++;
                    } else {
                        out.append('\\').append((char) e);
                        pos++;
                    }
                    continue;
                }
                if (!mode.interp) {
                    if (e == '\\' || e == mode.close || e == mode.open) {
                        out.append((char) e);
                    } else if (words && (isSpace(e) || e == '\n')) {
                        out.append((char) e);
                    } else {
                        out.append('\\').append((char) e);
                    }
                    pos++;
                    continue;
                }
                if (words && (isSpace(e) || e == '\n')) {
                    out.append((char) e);
                    pos++;
                    continue;
                }
                if (e == '\n') {
                    pos++;
                    continue;
                }
                readEscape(out);
                continue;
            }
            out.append((char) c);
            pos++;
        }
        return make(Kind.STR_CONTENT, start, false, out.toString(), 0, State.BEG);
    }

    private boolean isDvar(int p) {
        int d = ch(p + 1);
        if (d == '@') {
            int e = ch(p + 2);
            if (e == '@') return isIdentStart(ch(p + 3));
            return isIdentStart(e);
        }
        if (d == '$') {
            int e = ch(p + 2);
            return isIdentStart(e) || (e != -1 && "~*$?!@/\\;,.=:<>\"&`'+0".indexOf(e) >= 0);
        }
        return false;
    }

    private CompileError unterminated(Mode mode) {
        if (mode.regex) return error(mode.startPos, mode.startPos + 1, "unterminated regexp meets end of file");
        if (mode.kind == WORDS || mode.kind == QWORDS) return error(mode.startPos, mode.startPos + 1, "unterminated list meets end of file");
        return error(mode.startPos, mode.startPos + 1, "unterminated string meets end of file");
    }

    private Token lexHeredoc(Mode mode) {
        int start = pos;
        if (pos >= mode.bodyEnd) {
            modes.remove(modes.size() - 1);
            pos = mode.returnPos;
            heredocResume = mode.afterPos;
            return make(Kind.STR_END, start, false, State.END);
        }
        if (mode.interp && ch(pos) == '#' && !mode.lineStart) {
            int d = ch(pos + 1);
            if (d == '{') {
                pos += 2;
                modes.add(new Mode(CODE));
                return make(Kind.STR_DBEG, start, false, State.BEG);
            }
            if (isDvar(pos)) {
                pos++;
                mode.dvarPending = true;
                return make(Kind.STR_DVAR, start, false, State.BEG);
            }
        }
        var out = new StringBuilder();
        while (pos < mode.bodyEnd) {
            if (mode.lineStart) {
                mode.lineStart = false;
                if (mode.dedent > 0) {
                    int width = 0;
                    while (pos < mode.bodyEnd && width < mode.dedent) {
                        char s = src.charAt(pos);
                        if (s == ' ') {
                            width++;
                        } else if (s == '\t') {
                            int next = (width / 8 + 1) * 8;
                            if (next > mode.dedent) break;
                            width = next;
                        } else {
                            break;
                        }
                        pos++;
                    }
                }
                if (mode.interp && ch(pos) == '#' && (ch(pos + 1) == '{' || isDvar(pos))) {
                    if (!out.isEmpty()) break;
                    return lexHeredoc(mode);
                }
            }
            int c = src.charAt(pos);
            if (mode.interp && c == '#') {
                int d = ch(pos + 1);
                if (d == '{' || isDvar(pos)) break;
            }
            if (c == '\n') {
                out.append('\n');
                pos++;
                mode.lineStart = true;
                continue;
            }
            if (c == '\r' && ch(pos + 1) == '\n') {
                pos++;
                continue;
            }
            if (c == '\\' && mode.interp) {
                pos++;
                if (pos >= mode.bodyEnd) break;
                int e = src.charAt(pos);
                if (e == '\n') {
                    pos++;
                    mode.lineStart = true;
                    continue;
                }
                readEscape(out);
                continue;
            }
            out.append((char) c);
            pos++;
        }
        return make(Kind.STR_CONTENT, start, false, out.toString(), 0, State.BEG);
    }

    private void readEscape(StringBuilder out) {
        int e = ch(pos);
        if (e == -1) return;
        pos++;
        switch (e) {
            case 'n' -> out.append('\n');
            case 't' -> out.append('\t');
            case 's' -> out.append(' ');
            case 'r' -> out.append('\r');
            case '0', '1', '2', '3', '4', '5', '6', '7' -> {
                int value = e - '0';
                for (int i = 0; i < 2 && ch(pos) >= '0' && ch(pos) <= '7'; i++) value = value * 8 + (src.charAt(pos++) - '0');
                out.append((char) (value & 0xFF));
            }
            case 'a' -> out.append((char) 7);
            case 'b' -> out.append((char) 8);
            case 'e' -> out.append((char) 27);
            case 'f' -> out.append('\f');
            case 'v' -> out.append((char) 11);
            case 'x' -> {
                int value = 0;
                int count = 0;
                while (count < 2 && isDigitIn(ch(pos), 16)) {
                    value = value * 16 + Character.digit(src.charAt(pos++), 16);
                    count++;
                }
                if (count == 0) throw error(pos - 2, pos, "invalid hex escape");
                out.append((char) value);
            }
            case 'u' -> {
                if (ch(pos) == '{') {
                    pos++;
                    while (true) {
                        while (ch(pos) == ' ' || ch(pos) == '\t') pos++;
                        if (ch(pos) == '}') {
                            pos++;
                            break;
                        }
                        int value = 0;
                        int count = 0;
                        while (isDigitIn(ch(pos), 16)) {
                            value = value * 16 + Character.digit(src.charAt(pos++), 16);
                            count++;
                        }
                        if (count == 0 || count > 6) throw error(pos - 1, pos, "invalid Unicode escape");
                        utf8(out, value);
                    }
                } else {
                    int value = 0;
                    for (int i = 0; i < 4; i++) {
                        if (!isDigitIn(ch(pos), 16)) throw error(pos - 2, pos, "invalid Unicode escape");
                        value = value * 16 + Character.digit(src.charAt(pos++), 16);
                    }
                    utf8(out, value);
                }
            }
            case 'c' -> out.append((char) (controlChar() & 0x9F));
            case 'C' -> {
                if (ch(pos) == '-') pos++;
                out.append((char) (controlChar() & 0x9F));
            }
            case 'M' -> {
                if (ch(pos) == '-') pos++;
                int value;
                if (ch(pos) == '\\') {
                    pos++;
                    var inner2 = new StringBuilder();
                    readEscape(inner2);
                    value = inner2.isEmpty() ? 0 : inner2.charAt(0);
                } else {
                    value = ch(pos);
                    pos++;
                }
                out.append((char) ((value | 0x80) & 0xFF));
            }
            default -> out.append((char) e);
        }
    }

    private int controlChar() {
        int c = ch(pos);
        if (c == '\\') {
            pos++;
            var inner = new StringBuilder();
            readEscape(inner);
            return inner.isEmpty() ? 0 : inner.charAt(0);
        }
        if (c == '?') {
            pos++;
            return 127;
        }
        pos++;
        return c < 0 ? 0 : c;
    }

    static void utf8(StringBuilder out, int cp) {
        if (cp < 0x80) {
            out.append((char) cp);
        } else if (cp < 0x800) {
            out.append((char) (0xC0 | (cp >> 6))).append((char) (0x80 | (cp & 0x3F)));
        } else if (cp < 0x10000) {
            out.append((char) (0xE0 | (cp >> 12))).append((char) (0x80 | ((cp >> 6) & 0x3F))).append((char) (0x80 | (cp & 0x3F)));
        } else {
            out.append((char) (0xF0 | (cp >> 18))).append((char) (0x80 | ((cp >> 12) & 0x3F)))
                .append((char) (0x80 | ((cp >> 6) & 0x3F))).append((char) (0x80 | (cp & 0x3F)));
        }
    }
}
