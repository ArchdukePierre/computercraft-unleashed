// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

final class QuillTheme {
    static final int TITLE_BAR = 0xFF15161A;
    static final int ACTIVITY_BAR = 0xFF191A1F;
    static final int SIDE_BAR = 0xFF1F2026;
    static final int EDITOR = 0xFF1C1E23;
    static final int TAB_BAR = 0xFF17181C;
    static final int TAB = 0xFF1A1B20;
    static final int PANEL = 0xFF17181C;
    static final int STATUS_BAR = 0xFF3D3118;
    static final int BORDER = 0xFF2B2D34;
    static final int ACCENT = 0xFFE5B84B;
    static final int ACCENT_DIM = 0xFF8C7232;

    static final int TEXT = 0xFFD7DAE0;
    static final int TEXT_DIM = 0xFF9097A3;
    static final int TEXT_FAINT = 0xFF5F6672;
    static final int TEXT_ON_STATUS = 0xFFF0E6CC;
    static final int ERROR = 0xFFFF6B6B;
    static final int DIRECTORY = 0xFF8FB8E8;

    static final int HOVER = 0x14FFFFFF;
    static final int ROW_SELECTED = 0x33E5B84B;
    static final int CURRENT_LINE = 0x0FFFFFFF;
    static final int SELECTION = 0x664D6FA8;
    static final int SELECTION_INACTIVE = 0x3A4D6FA8;
    static final int MATCH = 0x45E5B84B;
    static final int MATCH_CURRENT = 0x80E5B84B;
    static final int INDENT_GUIDE = 0x14FFFFFF;
    static final int BRACKET_MATCH = 0x70FFFFFF;
    static final int GUTTER = 0xFF4F5561;
    static final int GUTTER_ACTIVE = 0xFFC0C5CE;
    static final int CURSOR = ACCENT;

    static final int MENU = 0xFF25272E;
    static final int MENU_BORDER = 0xFF3A3D47;
    static final int INPUT = 0xFF121317;
    static final int BUTTON = 0xFF30333B;
    static final int BUTTON_HOVER = 0xFF3B3F49;
    static final int DIM = 0x99000000;

    private QuillTheme() {
    }

    static int token(LuaLexer.Kind kind) {
        return switch (kind) {
            case TEXT -> TEXT;
            case KEYWORD -> 0xFFC792EA;
            case CONSTANT -> 0xFFF78C6C;
            case GLOBAL -> 0xFFFFCB6B;
            case FUNCTION -> 0xFF82AAFF;
            case STRING -> 0xFFC3E88D;
            case NUMBER -> 0xFFF78C6C;
            case COMMENT -> 0xFF6A7285;
            case OPERATOR -> 0xFF89DDFF;
            case BRACKET -> 0xFFB4BAC4;
        };
    }
}
