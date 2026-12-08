// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

enum Tok {
    EOF("EOF"), NAME("name"), LITERAL("literal"), OPERATOR("op"), ASSIGNOP("op="), INCOP("opop"), ASSIGN("="),
    DEFINE(":="), ARROW("<-"), STAR("*"), LPAREN("("), LBRACK("["), LBRACE("{"), RPAREN(")"), RBRACK("]"),
    RBRACE("}"), COMMA(","), SEMI(";"), COLON(":"), DOT("."), DOTDOTDOT("..."),
    BREAK("break"), CASE("case"), CHAN("chan"), CONST("const"), CONTINUE("continue"), DEFAULT("default"),
    DEFER("defer"), ELSE("else"), FALLTHROUGH("fallthrough"), FOR("for"), FUNC("func"), GO("go"), GOTO("goto"),
    IF("if"), IMPORT("import"), INTERFACE("interface"), MAP("map"), PACKAGE("package"), RANGE("range"),
    RETURN("return"), SELECT("select"), STRUCT("struct"), SWITCH("switch"), TYPE("type"), VAR("var");

    final String text;

    Tok(String text) {
        this.text = text;
    }

    boolean isKeyword() {
        return ordinal() >= BREAK.ordinal();
    }

    String describe() {
        if (this == COMMA) return "comma";
        if (this == SEMI) return "semicolon or newline";
        if (isKeyword()) return "keyword " + text;
        return text;
    }

    static @Nullable Tok keyword(String name) {
        return switch (name) {
            case "break" -> BREAK;
            case "case" -> CASE;
            case "chan" -> CHAN;
            case "const" -> CONST;
            case "continue" -> CONTINUE;
            case "default" -> DEFAULT;
            case "defer" -> DEFER;
            case "else" -> ELSE;
            case "fallthrough" -> FALLTHROUGH;
            case "for" -> FOR;
            case "func" -> FUNC;
            case "go" -> GO;
            case "goto" -> GOTO;
            case "if" -> IF;
            case "import" -> IMPORT;
            case "interface" -> INTERFACE;
            case "map" -> MAP;
            case "package" -> PACKAGE;
            case "range" -> RANGE;
            case "return" -> RETURN;
            case "select" -> SELECT;
            case "struct" -> STRUCT;
            case "switch" -> SWITCH;
            case "type" -> TYPE;
            case "var" -> VAR;
            default -> null;
        };
    }
}
