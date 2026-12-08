// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.handbook;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class Handbook {
    private static final Logger LOG = LoggerFactory.getLogger(Handbook.class);
    private static final ResourceLocation FILE = new ResourceLocation("computercraft", "handbook/book.json");

    private static @Nullable Book cached;

    record Part(String numeral, String title, int colour) {
    }

    record Block(String type, JsonObject data, String plain, String lower) {
    }

    record Chapter(Part part, int number, String title, String lead, List<Block> blocks) {
    }

    record Book(List<Part> parts, List<Chapter> chapters) {
    }

    private Handbook() {
    }

    static Book get() {
        var book = cached;
        if (book != null) return book;
        book = load();
        if (!book.chapters().isEmpty()) cached = book;
        return book;
    }

    private static Book load() {
        try {
            var resource = Minecraft.getInstance().getResourceManager().getResource(FILE);
            if (resource.isEmpty()) {
                LOG.error("The handbook is missing: {}", FILE);
                return new Book(List.of(), List.of());
            }
            JsonObject root;
            try (var reader = resource.get().openAsReader()) {
                root = GsonHelper.parse(reader);
            }

            var parts = new ArrayList<Part>();
            for (var element : root.getAsJsonArray("parts")) {
                var part = element.getAsJsonObject();
                parts.add(new Part(text(part, "num"), text(part, "title"), Integer.parseInt(text(part, "colour"), 16)));
            }

            var chapters = new ArrayList<Chapter>();
            for (var element : root.getAsJsonArray("chapters")) {
                var chapter = element.getAsJsonObject();
                var blocks = new ArrayList<Block>();
                for (var blockElement : chapter.getAsJsonArray("blocks")) {
                    var block = blockElement.getAsJsonObject();
                    var words = plain(words(block));
                    blocks.add(new Block(text(block, "t"), block, words, words.toLowerCase(Locale.ROOT)));
                }
                chapters.add(new Chapter(
                    parts.get(chapter.get("part").getAsInt()), chapter.get("n").getAsInt(),
                    text(chapter, "title"), text(chapter, "lead"), blocks
                ));
            }
            return new Book(parts, chapters);
        } catch (IOException | RuntimeException e) {
            LOG.error("Cannot read the handbook", e);
            return new Book(List.of(), List.of());
        }
    }

    static String text(JsonObject object, String key) {
        var element = object.get(key);
        return element == null || !element.isJsonPrimitive() ? "" : element.getAsString();
    }

    static String plain(String text) {
        return text.replace("`", "").replace("**", "").replace("*", "");
    }

    private static String words(JsonObject block) {
        var out = new StringBuilder();
        for (var key : new String[]{ "label", "text", "caption" }) {
            var value = text(block, key);
            if (!value.isEmpty()) out.append(value).append(' ');
        }
        var rows = block.get("rows");
        if (rows != null && rows.isJsonArray()) {
            for (var row : rows.getAsJsonArray()) {
                for (JsonElement cell : row.getAsJsonArray()) out.append(cell.getAsString()).append(' ');
            }
        }
        var items = block.get("items");
        if (items != null && items.isJsonArray()) {
            for (var item : items.getAsJsonArray()) {
                var object = item.getAsJsonObject();
                out.append(text(object, "name")).append(' ');
                var type = text(object, "type");
                if (!type.isEmpty() && !type.equals("none")) out.append(type).append(' ');
            }
        }
        return out.toString().trim();
    }
}
