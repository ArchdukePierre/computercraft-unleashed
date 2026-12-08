// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

final class QuillCompletion {
    private static final Map<String, List<String>> APIS = Map.ofEntries(
        Map.entry("term", List.of(
            "write", "blit", "clear", "clearLine", "getCursorPos", "setCursorPos", "getCursorBlink", "setCursorBlink",
            "isColor", "isColour", "getSize", "scroll", "redirect", "current", "native", "setTextColor", "setTextColour",
            "getTextColor", "getTextColour", "setBackgroundColor", "setBackgroundColour", "getBackgroundColor",
            "getBackgroundColour", "setPaletteColor", "setPaletteColour", "getPaletteColor", "getPaletteColour",
            "nativePaletteColor", "nativePaletteColour"
        )),
        Map.entry("fs", List.of(
            "list", "exists", "isDir", "isReadOnly", "getName", "getDrive", "getSize", "getFreeSpace", "makeDir", "move",
            "copy", "delete", "combine", "open", "find", "getDir", "isDriveRoot", "getCapacity", "attributes", "complete"
        )),
        Map.entry("os", List.of(
            "version", "getComputerID", "getComputerLabel", "setComputerLabel", "computerID", "computerLabel", "run",
            "loadAPI", "unloadAPI", "pullEvent", "pullEventRaw", "sleep", "queueEvent", "startTimer", "cancelTimer",
            "setAlarm", "cancelAlarm", "shutdown", "reboot", "clock", "time", "day", "epoch", "date"
        )),
        Map.entry("turtle", List.of(
            "forward", "back", "up", "down", "turnLeft", "turnRight", "dig", "digUp", "digDown", "place", "placeUp",
            "placeDown", "drop", "dropUp", "dropDown", "select", "getItemCount", "getItemSpace", "detect", "detectUp",
            "detectDown", "compare", "compareUp", "compareDown", "attack", "attackUp", "attackDown", "suck", "suckUp",
            "suckDown", "getFuelLevel", "refuel", "compareTo", "transferTo", "getSelectedSlot", "getFuelLimit",
            "equipLeft", "equipRight", "getEquippedLeft", "getEquippedRight", "inspect", "inspectUp", "inspectDown",
            "getItemDetail", "craft"
        )),
        Map.entry("peripheral", List.of("getNames", "isPresent", "getType", "hasType", "getMethods", "getName", "call", "wrap", "find")),
        Map.entry("rednet", List.of("open", "close", "isOpen", "send", "broadcast", "receive", "host", "unhost", "lookup", "run")),
        Map.entry("redstone", List.of(
            "getSides", "setOutput", "getOutput", "getInput", "setAnalogOutput", "setAnalogueOutput", "getAnalogOutput",
            "getAnalogueOutput", "getAnalogInput", "getAnalogueInput", "setBundledOutput", "getBundledOutput",
            "getBundledInput", "testBundledInput"
        )),
        Map.entry("textutils", List.of(
            "slowWrite", "slowPrint", "formatTime", "pagedPrint", "tabulate", "pagedTabulate", "serialize", "serialise",
            "unserialize", "unserialise", "serializeJSON", "serialiseJSON", "unserializeJSON", "unserialiseJSON",
            "urlEncode", "complete"
        )),
        Map.entry("colors", List.of(
            "white", "orange", "magenta", "lightBlue", "yellow", "lime", "pink", "gray", "lightGray", "cyan", "purple",
            "blue", "brown", "green", "red", "black", "combine", "subtract", "test", "packRGB", "unpackRGB", "toBlit",
            "fromBlit"
        )),
        Map.entry("colours", List.of(
            "white", "orange", "magenta", "lightBlue", "yellow", "lime", "pink", "grey", "lightGrey", "cyan", "purple",
            "blue", "brown", "green", "red", "black", "combine", "subtract", "test", "packRGB", "unpackRGB", "toBlit",
            "fromBlit"
        )),
        Map.entry("shell", List.of(
            "exit", "dir", "setDir", "path", "setPath", "resolve", "resolveProgram", "aliases", "setAlias", "clearAlias",
            "programs", "getRunningProgram", "run", "execute", "openTab", "switchTab", "complete", "completeProgram",
            "setCompletionFunction", "getCompletionInfo"
        )),
        Map.entry("http", List.of("request", "get", "post", "checkURL", "websocket", "websocketAsync")),
        Map.entry("settings", List.of("define", "undefine", "set", "get", "getDetails", "unset", "clear", "getNames", "load", "save")),
        Map.entry("parallel", List.of("waitForAny", "waitForAll")),
        Map.entry("paintutils", List.of("parseImage", "loadImage", "drawPixel", "drawLine", "drawBox", "drawFilledBox", "drawImage")),
        Map.entry("window", List.of("create")),
        Map.entry("vector", List.of("new")),
        Map.entry("keys", List.of("getName")),
        Map.entry("gps", List.of("locate")),
        Map.entry("disk", List.of(
            "isPresent", "getLabel", "setLabel", "hasData", "getMountPath", "hasAudio", "getAudioTitle", "playAudio",
            "stopAudio", "eject", "getID"
        )),
        Map.entry("multishell", List.of("getFocus", "setFocus", "getTitle", "setTitle", "getCurrent", "launch", "getCount")),
        Map.entry("clipboard", List.of("set")),
        Map.entry("coroutine", List.of("create", "resume", "running", "status", "wrap", "yield", "isyieldable", "close")),
        Map.entry("string", List.of(
            "byte", "char", "dump", "find", "format", "gmatch", "gsub", "len", "lower", "match", "rep", "reverse", "sub",
            "upper", "pack", "unpack", "packsize"
        )),
        Map.entry("table", List.of("concat", "insert", "pack", "remove", "sort", "unpack", "move")),
        Map.entry("math", List.of(
            "abs", "acos", "asin", "atan", "ceil", "cos", "deg", "exp", "floor", "fmod", "huge", "log", "max",
            "maxinteger", "min", "mininteger", "modf", "pi", "rad", "random", "randomseed", "sin", "sqrt", "tan",
            "tointeger", "type", "ult"
        ))
    );

    private static final List<String> GENERAL = List.of(
        "and", "break", "do", "else", "elseif", "end", "false", "for", "function", "goto", "if", "in", "local", "nil",
        "not", "or", "repeat", "return", "then", "true", "until", "while",
        "assert", "error", "getmetatable", "ipairs", "load", "next", "pairs", "pcall", "print", "printError", "rawequal",
        "rawget", "rawlen", "rawset", "read", "require", "select", "setmetatable", "sleep", "tonumber", "tostring",
        "type", "unpack", "write", "xpcall",
        "clipboard", "colors", "colours", "coroutine", "disk", "fs", "gps", "http", "keys", "math", "multishell", "os",
        "paintutils", "parallel", "peripheral", "rednet", "redstone", "settings", "shell", "string", "table", "term",
        "textutils", "turtle", "vector", "window"
    );

    private QuillCompletion() {
    }

    record Context(String prefix, String api, int start) {
    }

    static Context context(String line, int column) {
        var start = column;
        while (start > 0 && LuaLexer.isNamePart(line.charAt(start - 1))) start--;
        var prefix = line.substring(start, column);
        var api = "";
        if (start > 0 && (line.charAt(start - 1) == '.' || line.charAt(start - 1) == ':')) {
            var apiEnd = start - 1;
            var apiStart = apiEnd;
            while (apiStart > 0 && LuaLexer.isNamePart(line.charAt(apiStart - 1))) apiStart--;
            api = line.substring(apiStart, apiEnd);
        }
        return new Context(prefix, api, start);
    }

    static List<String> suggest(Context context, QuillDocument document, int limit) {
        return suggest(context, document, limit, CodeLanguage.LUA);
    }

    static List<String> suggest(Context context, QuillDocument document, int limit, CodeLanguage language) {
        var prefix = context.prefix().toLowerCase(Locale.ROOT);
        var lua = language == CodeLanguage.LUA;
        var api = !lua ? "" : context.api().equals("rs") ? "redstone" : context.api();

        if (!api.isEmpty()) {
            var members = APIS.get(api);
            if (members == null) return List.of();
            var out = new ArrayList<String>();
            for (var member : members) {
                if (member.toLowerCase(Locale.ROOT).startsWith(prefix) && !member.equals(context.prefix())) out.add(member);
            }
            out.sort(String.CASE_INSENSITIVE_ORDER);
            return out.size() > limit ? out.subList(0, limit) : out;
        }

        if (prefix.isEmpty()) return List.of();
        var words = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (var word : lua ? GENERAL : language.keywords()) {
            if (word.toLowerCase(Locale.ROOT).startsWith(prefix) && !word.equals(context.prefix())) words.add(word);
        }
        var cursorLine = document.cursor().line();
        for (var i = 0; i < document.lineCount() && words.size() < 400; i++) {
            var line = document.line(i);
            var j = 0;
            while (j < line.length()) {
                if (!LuaLexer.isNameStart(line.charAt(j))) {
                    j++;
                    continue;
                }
                var k = j + 1;
                while (k < line.length() && LuaLexer.isNamePart(line.charAt(k))) k++;
                if (k - j >= 3 && !(i == cursorLine && j == context.start())) {
                    var word = line.substring(j, k);
                    if (word.toLowerCase(Locale.ROOT).startsWith(prefix) && !word.equals(context.prefix())) words.add(word);
                }
                j = k;
            }
        }

        var out = new ArrayList<>(words);
        out.sort((a, b) -> {
            var ap = a.startsWith(context.prefix()) ? 0 : 1;
            var bp = b.startsWith(context.prefix()) ? 0 : 1;
            return ap != bp ? Integer.compare(ap, bp) : a.compareToIgnoreCase(b);
        });
        return out.size() > limit ? out.subList(0, limit) : out;
    }
}
