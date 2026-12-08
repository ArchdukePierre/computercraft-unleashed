// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.ruby;

final class Token {
    enum Kind {
        EOF, NL, SEMI,
        IDENT, FID, CONST, IVAR, CVAR, GVAR, NTH_REF, BACK_REF, LABEL, SYMBOL,
        INT, FLOAT, CHAR,
        STR_BEG, STR_CONTENT, STR_DBEG, STR_DEND, STR_DVAR, STR_END, LABEL_END,
        XSTR_BEG, REGEXP_BEG, REGEXP_END, WORDS_BEG, QWORDS_BEG, SYMBOLS_BEG, QSYMBOLS_BEG, WORD_SEP, DSYM_BEG,

        K_CLASS, K_MODULE, K_DEF, K_UNDEF, K_BEGIN, K_RESCUE, K_ENSURE, K_END, K_IF, K_UNLESS, K_THEN, K_ELSIF,
        K_ELSE, K_CASE, K_WHEN, K_IN, K_WHILE, K_UNTIL, K_FOR, K_BREAK, K_NEXT, K_REDO, K_RETRY, K_RETURN, K_DO,
        K_YIELD, K_SUPER, K_SELF, K_NIL, K_TRUE, K_FALSE, K_AND, K_OR, K_NOT, K_ALIAS, K_DEFINED, K_BEGIN_UP,
        K_END_UP, K_LINE, K_FILE, K_ENCODING,
        K_IF_MOD, K_UNLESS_MOD, K_WHILE_MOD, K_UNTIL_MOD, K_RESCUE_MOD,

        PLUS, MINUS, STAR, POW, DIV, PERCENT, LSHFT, RSHFT, AMPER, PIPE, CARET, TILDE, BANG,
        UPLUS, UMINUS, UMINUS_NUM, STAR_SPLAT, DSTAR, AMPER_BLOCK,
        EQ, EQQ, NEQ, MATCH, NMATCH, CMP, LT, LEQ, GT, GEQ, ANDOP, OROP,
        ASSIGN, OP_ASGN, DOT2, DOT3, BDOT2, BDOT3, COLON2, COLON3, DOT, ANDDOT, COMMA,
        LPAREN, LPAREN_ARG, LPAREN_CALL, RPAREN, LBRACK, LBRACK_INDEX, RBRACK, LBRACE, RBRACE,
        QUESTION, COLON, LAMBDA, ASSOC, AREF, ASET, BACKTICK,
    }

    final Kind kind;
    final int start;
    final int end;
    final boolean spaceBefore;
    final String text;
    final double num;

    Token(Kind kind, int start, int end, boolean spaceBefore, String text, double num) {
        this.kind = kind;
        this.start = start;
        this.end = end;
        this.spaceBefore = spaceBefore;
        this.text = text;
        this.num = num;
    }

    boolean is(Kind other) {
        return kind == other;
    }

    @Override
    public String toString() {
        return kind + (text.isEmpty() ? "" : "(" + text + ")");
    }
}
