// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.light;

public enum LampKind {
    LIGHT_BULB("light_bulb", 1, 0xFFD9A0),
    TABLE_LAMP("table_lamp", 1, 0xFFD9A0),
    FLOOR_LAMP("floor_lamp", 2, 0xFFD9A0),
    CEILING_LAMP("ceiling_lamp", 2, 0xFFF1DC),
    CHANDELIER("chandelier", 4, 0xFFC978),
    WALL_LAMP("wall_lamp", 1, 0xFFD9A0),
    LIGHT_PANEL("light_panel", 1, 0xFFFFFF);

    private final String id;
    private final int maxUse;
    private final int defaultColour;

    LampKind(String id, int maxUse, int defaultColour) {
        this.id = id;
        this.maxUse = maxUse;
        this.defaultColour = defaultColour;
    }

    public String id() {
        return id;
    }

    public int maxUse() {
        return maxUse;
    }

    public int defaultColour() {
        return defaultColour;
    }

    public int use(int brightness) {
        return brightness <= 0 ? 0 : Math.max(1, (int) Math.round(maxUse * brightness / 15.0));
    }
}
