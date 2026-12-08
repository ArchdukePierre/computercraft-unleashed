// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.home;

import dan200.computercraft.shared.ModRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

final class HomeApps {
    enum Action {
        TERMINAL,
        FILES,
        PASTE,
        EDIT,
        PAINT,
        RUN,
        SETTINGS,
        POWER,
        QUILL,
        GUIDE,
        HANDBOOK,
        SHARING,
    }

    record App(String id, Component name, Component description, ItemStack icon, Action action, String command, boolean ownerOnly) {
    }

    private HomeApps() {
    }

    private static App app(String id, Item icon, Action action) {
        return app(id, icon, action, "", false);
    }

    private static App app(String id, Item icon, Action action, String command, boolean ownerOnly) {
        return new App(
            id, Component.translatable("gui.computercraft.home.app." + id),
            Component.translatable("gui.computercraft.home.app." + id + ".desc"),
            new ItemStack(icon), action, command, ownerOnly
        );
    }

    static List<App> dock() {
        return List.of(
            app("terminal", Items.COMMAND_BLOCK, Action.TERMINAL),
            app("files", Items.CHEST, Action.FILES, "", true),
            app("quill", Items.WRITABLE_BOOK, Action.QUILL, "", true),
            app("lua", Items.HEART_OF_THE_SEA, Action.RUN, "lua", false)
        );
    }

    static List<App> builtIn(boolean colour) {
        var apps = new ArrayList<App>();
        apps.add(app("edit", Items.BOOK, Action.EDIT));
        if (colour) apps.add(app("paint", Items.PAINTING, Action.PAINT));
        apps.add(app("worm", Items.APPLE, Action.RUN, "worm", false));
        apps.add(app("adventure", Items.FILLED_MAP, Action.RUN, "adventure", false));
        apps.add(app("help", Items.KNOWLEDGE_BOOK, Action.RUN, "help", false));
        apps.add(app("guide", Items.SPYGLASS, Action.GUIDE));
        apps.add(app("handbook", Items.BOOKSHELF, Action.HANDBOOK));
        apps.add(app("vault", Items.ENDER_CHEST, Action.RUN, "vault", false));
        apps.add(app("paste", Items.PAPER, Action.PASTE, "", true));
        apps.add(app("settings", Items.COMPARATOR, Action.SETTINGS));
        apps.add(app("sharing", Items.PLAYER_HEAD, Action.SHARING));
        apps.add(app("power", Items.LEVER, Action.POWER));
        return apps;
    }

    static App program(String file) {
        var name = file.endsWith(".lua") ? file.substring(0, file.length() - 4) : file;
        return new App(
            "program:" + file, Component.literal(name),
            Component.translatable("gui.computercraft.home.app.program.desc", "/" + file),
            new ItemStack(iconFor(name)), Action.RUN, quote("/" + file), false
        );
    }

    static boolean isProgram(String file) {
        if (file.isEmpty() || file.startsWith(".")) return false;
        var dot = file.lastIndexOf('.');
        return dot < 0 || file.substring(dot).equalsIgnoreCase(".lua");
    }

    static String quote(String argument) {
        return argument.indexOf(' ') >= 0 || argument.indexOf('\t') >= 0 ? "\"" + argument + "\"" : argument;
    }

    private record Keywords(Supplier<? extends Item> item, List<String> words) {
        Keywords(Supplier<? extends Item> item, String... words) {
            this(item, List.of(words));
        }
    }

    private static final List<Keywords> KEYWORDS = List.of(
        new Keywords(ModRegistry.Items.COMPUTER_NORMAL, "startup", "boot", "init"),
        new Keywords(() -> Items.IRON_DOOR, "lock", "pass", "secure", "auth"),
        new Keywords(() -> Items.OAK_DOOR, "door", "gate"),
        new Keywords(() -> Items.IRON_PICKAXE, "mine", "dig", "quarry", "tunnel", "excavat", "strip", "bore"),
        new Keywords(() -> Items.WHEAT, "farm", "harvest", "wheat", "crop", "plant"),
        new Keywords(() -> Items.OAK_SAPLING, "tree", "lumber", "wood", "log"),
        new Keywords(() -> Items.EMERALD, "bank", "shop", "money", "pay", "coin", "atm", "trade"),
        new Keywords(() -> Items.BARREL, "storage", "store", "sort", "inventory", "item", "chest"),
        new Keywords(ModRegistry.Items.WIRELESS_MODEM_NORMAL, "chat", "net", "msg", "mail", "modem", "wireless", "message"),
        new Keywords(() -> Items.COMPASS, "gps", "nav", "locat", "map", "compass", "path"),
        new Keywords(() -> Items.CLOCK, "clock", "time", "timer", "alarm"),
        new Keywords(ModRegistry.Items.MONITOR_NORMAL, "monitor", "display", "screen", "dash", "status", "info"),
        new Keywords(() -> Items.JUKEBOX, "music", "song", "note", "speaker", "sound", "radio", "play"),
        new Keywords(ModRegistry.Items.TURTLE_NORMAL, "turtle", "robot", "bot"),
        new Keywords(() -> Items.REDSTONE_TORCH, "redstone", "signal", "lamp", "light", "power", "reactor", "energy"),
        new Keywords(() -> Items.CRAFTING_TABLE, "craft", "auto", "make", "build"),
        new Keywords(() -> Items.FURNACE, "smelt", "furnace", "cook", "fuel"),
        new Keywords(() -> Items.LADDER, "elevator", "lift", "stairs"),
        new Keywords(() -> Items.SHIELD, "guard", "defen", "turret", "security", "alert"),
        new Keywords(() -> Items.TNT, "tnt", "boom", "blast", "nuke"),
        new Keywords(() -> Items.FISHING_ROD, "fish"),
        new Keywords(() -> Items.SLIME_BALL, "game", "snake", "pong", "tetris")
    );

    static Item iconFor(String name) {
        var lower = name.toLowerCase(Locale.ROOT);
        for (var keywords : KEYWORDS) {
            for (var word : keywords.words()) {
                if (lower.contains(word)) return keywords.item().get();
            }
        }
        return ModRegistry.Items.DISK.get();
    }
}
