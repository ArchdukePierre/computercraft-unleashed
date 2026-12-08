// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.handbook;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dan200.computercraft.client.gui.code.QuillCanvas;
import dan200.computercraft.client.guide.GuideScreen;
import dan200.computercraft.client.guide.Guides;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class HandbookScreen extends Screen {
    private static final int HEADER = 22;
    private static final int PAD = 14;
    private static final int LINE = 10;
    private static final int MAX_TEXT = 470;
    private static final int MAX_RESULTS = 100;
    private static final int CHAR_W = 6;

    private static final int BG_TOP = 0xFF1B232D;
    private static final int BG_BOTTOM = 0xFF0B0F14;
    private static final int BAR = 0xFF101419;
    private static final int SIDE = 0xFF0E1319;
    private static final int PANEL = 0xFF141B23;
    private static final int EDGE = 0xFF27313C;
    private static final int TEXT = 0xFFE8ECF0;
    private static final int BODY = 0xFFD3DAE1;
    private static final int DIM = 0xFF8B98A6;
    private static final int FAINT = 0xFF64707D;
    private static final int CODE = 0xFFFFD27A;
    private static final int COMMENT = 0xFF7E9C88;
    private static final int GOLD = 0xFFE0A030;
    private static final int RED = 0xFFE05A4F;

    private static final Component SEARCH = Component.translatable("gui.computercraft.handbook.search");
    private static final Component HINT = Component.translatable("gui.computercraft.handbook.hint");
    private static final Component NONE = Component.translatable("gui.computercraft.handbook.none");
    private static final Component MISSING = Component.translatable("gui.computercraft.handbook.missing");
    private static final Component FIGURE = Component.translatable("gui.computercraft.handbook.figure");
    private static final Component ANY_ORDER = Component.translatable("gui.computercraft.handbook.any_order");
    private static final Component PREVIOUS = Component.translatable("gui.computercraft.handbook.previous");
    private static final Component NEXT = Component.translatable("gui.computercraft.handbook.next");
    private static final Component TIP = Component.translatable("gui.computercraft.handbook.tip");
    private static final Component WARN = Component.translatable("gui.computercraft.handbook.warn");
    private static final Component[] FACTS = {
        Component.translatable("gui.computercraft.handbook.tier"),
        Component.translatable("gui.computercraft.handbook.casing"),
        Component.translatable("gui.computercraft.handbook.power"),
        Component.translatable("gui.computercraft.handbook.starts"),
    };

    private static final Pattern MARKS = Pattern.compile("\\*\\*([^*]+)\\*\\*|(?<![\\w*])\\*([^*\\s][^*]*)\\*(?!\\w)");

    private static int lastChapter;
    private static double lastScroll;

    private interface Painter {
        void paint(GuiGraphics graphics, int x, int y, int mouseX, int mouseY);
    }

    private record Row(int y, int height, Painter painter) {
    }

    private record Section(String text, int y) {
    }

    private record Result(int chapter, int block, String text, boolean heading) {
    }

    private record Slot(List<ItemStack> stacks, String name) {
    }

    private record Recipe(String name, boolean anyOrder, List<Slot> grid, Slot result) {
    }

    private final @Nullable Screen parent;
    private final Handbook.Book book;
    private final QuillCanvas mono = new QuillCanvas();

    private int chapter;
    private double scroll;
    private double sideScroll;
    private boolean revealSide = true;

    private String searchText = "";
    private String query = "";
    private List<Result> results = List.of();
    private boolean moreResults;
    private @Nullable EditBox search;

    private final List<Row> rows = new ArrayList<>();
    private final List<Section> sections = new ArrayList<>();
    private int[] blockY = new int[0];
    private int blockTop;
    private int contentHeight;
    private int sideHeight;

    private int sideW;
    private int colX;
    private int colW;

    private @Nullable Runnable hoverAction;
    private @Nullable List<Component> hoverTip;
    private boolean draggingBar;

    public HandbookScreen(@Nullable Screen parent) {
        super(Component.translatable("gui.computercraft.handbook.title"));
        this.parent = parent;
        book = Handbook.get();
        chapter = Mth.clamp(lastChapter, 0, Math.max(0, book.chapters().size() - 1));
        scroll = lastScroll;
    }

    public void showChapter(int number) {
        for (var i = 0; i < book.chapters().size(); i++) {
            if (book.chapters().get(i).number() == number) openChapter(i, -1);
        }
    }

    public void scrollBy(double amount) {
        scrollTo(scroll + amount);
    }

    public void showSearch(String words) {
        if (search != null) search.setValue(words);
    }

    public int chapterCount() {
        return book.chapters().size();
    }

    public int resultCount() {
        return results.size();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        sideW = Mth.clamp(width * 28 / 100, 112, 176);
        var room = width - sideW - 2 * PAD - 6;
        colW = Math.max(120, Math.min(room, MAX_TEXT));
        colX = sideW + PAD + Math.max(0, (room - colW) / 2);

        var box = new EditBox(font, 13, HEADER + 10, sideW - 27, 10, SEARCH);
        box.setBordered(false);
        box.setMaxLength(48);
        box.setTextColor(TEXT);
        box.setHint(SEARCH.copy().withStyle(Style.EMPTY.withColor(FAINT & 0xFFFFFF)));
        box.setValue(searchText);
        box.setResponder(this::onSearch);
        search = addRenderableWidget(box);

        layout();
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    @Override
    public void removed() {
        lastChapter = chapter;
        lastScroll = scroll;
        super.removed();
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    private void openChapter(int index, int block) {
        if (index < 0 || index >= book.chapters().size()) return;
        chapter = index;
        revealSide = true;
        layout();
        scroll = 0;
        if (block >= 0 && block < blockY.length) scroll = blockY[block] - 6;
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    private void scrollTo(double to) {
        scroll = Mth.clamp(to, 0, maxScroll());
    }

    private double maxScroll() {
        return Math.max(0, contentHeight + 10 - (height - HEADER));
    }

    private void onSearch(String text) {
        searchText = text;
        query = text.trim().toLowerCase(Locale.ROOT);
        sideScroll = 0;
        results = List.of();
        moreResults = false;
        if (query.isEmpty()) {
            revealSide = true;
            return;
        }

        var words = query.split("\\s+");
        var headings = new ArrayList<Result>();
        var others = new ArrayList<Result>();
        for (var c = 0; c < book.chapters().size(); c++) {
            var entry = book.chapters().get(c);
            if (matches(entry.title().toLowerCase(Locale.ROOT), words)) headings.add(new Result(c, -1, entry.title(), true));
            for (var b = 0; b < entry.blocks().size(); b++) {
                var block = entry.blocks().get(b);
                if (!matches(block.lower(), words)) continue;
                var heading = switch (block.type()) {
                    case "h2", "h3", "h4", "sig" -> true;
                    default -> false;
                };
                (heading ? headings : others).add(new Result(c, b, snippet(block, words[0]), heading));
            }
        }
        headings.addAll(others);
        moreResults = headings.size() > MAX_RESULTS;
        results = moreResults ? List.copyOf(headings.subList(0, MAX_RESULTS)) : headings;
    }

    private static boolean matches(String text, String[] words) {
        for (var word : words) {
            if (!text.contains(word)) return false;
        }
        return true;
    }

    private static String snippet(Handbook.Block block, String word) {
        var text = block.plain();
        var at = block.lower().indexOf(word);
        if (at < 24 || at >= text.length()) return text;
        var from = text.lastIndexOf(' ', at - 14);
        return from <= 0 ? text : "..." + text.substring(from);
    }

    private void row(int y, int height, Painter painter) {
        rows.add(new Row(y, height, painter));
    }

    private void layout() {
        rows.clear();
        sections.clear();
        if (book.chapters().isEmpty()) {
            blockY = new int[0];
            var lines = font.split(MISSING, colW);
            row(10, lines.size() * LINE, (g, x, y, mx, my) -> draw(g, lines, x, y, DIM));
            contentHeight = 40;
            return;
        }

        var entry = book.chapters().get(chapter);
        var colour = 0xFF000000 | entry.part().colour();
        var tint = mix(colour, 0xFFFFFFFF, 0.5f);
        var y = opener(entry, colour);
        blockY = new int[entry.blocks().size()];
        for (var i = 0; i < entry.blocks().size(); i++) {
            var block = entry.blocks().get(i);
            blockTop = y;
            var d = block.data();
            y = switch (block.type()) {
                case "h2" -> heading2(d, y, colour, tint);
                case "h3" -> heading3(d, y, tint);
                case "h4" -> paragraph(rich(Handbook.text(d, "text"), Style.EMPTY.withBold(true)), y + 8, 0, 0xFFC9D2DB) + 1;
                case "p" -> paragraph(rich(Handbook.text(d, "text"), Style.EMPTY), y + 5, 0, BODY);
                case "li" -> item(d, y, tint);
                case "desc" -> description(d, y);
                case "sig" -> signature(d, y, colour);
                case "code" -> code(d, y);
                case "note" -> note(d, y);
                case "table" -> table(d, y, colour);
                case "figure" -> figure(d, y);
                case "recipes" -> recipes(d, y, colour);
                case "machines" -> machines(d, y, colour);
                default -> y;
            };
            blockY[i] = blockTop;
        }
        y = turnPages(y + 16);
        contentHeight = y + 12;
    }

    private int opener(Handbook.Chapter entry, int colour) {
        var number = Integer.toString(entry.number());
        var numberW = font.width(number) * 3;
        var title = font.split(Component.literal(entry.title()), Math.max(40, (colW - numberW - 22) / 2));
        var bandH = 22 + Math.max(24, title.size() * 20 - 4) + 6;
        var part = Component.translatable("gui.computercraft.handbook.part", entry.part().numeral(), entry.part().title().toUpperCase(Locale.ROOT));
        var numberText = FormattedCharSequence.forward(number, Style.EMPTY);
        row(0, bandH, (g, x, y, mx, my) -> {
            g.fillGradient(x - 8, y, x + colW + 8, y + bandH, colour, mix(colour, BG_BOTTOM, 0.4f));
            g.drawString(font, part, x + 2, y + 7, 0xD8FFFFFF, false);
            var areaH = bandH - 19 - 5;
            scaled(g, numberText, x + 2, y + 19 + (areaH - 21) / 2, 3, 0xFFFFFFFF);
            var titleY = y + 19 + (areaH - (title.size() * 20 - 6)) / 2;
            for (var i = 0; i < title.size(); i++) scaled(g, title.get(i), x + numberW + 14, titleY + i * 20, 2, 0xFFFFFFFF);
        });
        var y = bandH + 4;
        if (!entry.lead().isEmpty()) y = paragraph(rich(entry.lead(), Style.EMPTY.withItalic(true)), y + 5, 2, 0xFFB9C4CF) + 2;
        return y;
    }

    private int paragraph(Component text, int y, int indent, int colour) {
        blockTop = y;
        var lines = font.split(text, colW - indent);
        row(y, lines.size() * LINE, (g, x, sy, mx, my) -> draw(g, lines, x + indent, sy, colour));
        return y + lines.size() * LINE;
    }

    private int heading2(JsonObject d, int y, int colour, int tint) {
        var top = y + 15;
        blockTop = top;
        var label = Handbook.text(d, "label");
        var text = Handbook.text(d, "text");
        var named = d.has("mono");
        sections.add(new Section(Handbook.plain(text), top));
        var labelW = label.isEmpty() ? 0 : font.width(label) + 7;
        var lines = font.split(rich(text, Style.EMPTY.withBold(true)), colW - labelW);
        var h = lines.size() * LINE + 4;
        row(top, h, (g, x, sy, mx, my) -> {
            g.drawString(font, label, x, sy, tint, false);
            draw(g, lines, x + labelW, sy, named ? CODE : TEXT);
            g.fill(x, sy + h - 2, x + colW, sy + h - 1, (colour & 0xFFFFFF) | 0xB0000000);
        });
        return top + h + 1;
    }

    private int heading3(JsonObject d, int y, int tint) {
        var top = y + 10;
        blockTop = top;
        var tag = Handbook.text(d, "tag");
        var tagW = tag.isEmpty() ? 0 : font.width(tag) + 10;
        var lines = font.split(rich(Handbook.text(d, "text"), Style.EMPTY.withBold(true)), colW - tagW);
        row(top, lines.size() * LINE + 1, (g, x, sy, mx, my) -> {
            draw(g, lines, x, sy, tint);
            if (!tag.isEmpty()) g.drawString(font, tag, x + colW - font.width(tag), sy, FAINT, false);
        });
        return top + lines.size() * LINE + 1;
    }

    private int item(JsonObject d, int y, int tint) {
        var top = y + 3;
        blockTop = top;
        var n = d.get("n");
        var number = n == null || n.isJsonNull() ? "" : n.getAsString() + ".";
        var lines = font.split(rich(Handbook.text(d, "text"), Style.EMPTY), colW - 14);
        row(top, lines.size() * LINE, (g, x, sy, mx, my) -> {
            if (number.isEmpty()) {
                g.fill(x + 4, sy + 3, x + 6, sy + 5, tint);
            } else {
                g.drawString(font, number, x + 11 - font.width(number), sy, tint, false);
            }
            draw(g, lines, x + 14, sy, BODY);
        });
        return top + lines.size() * LINE;
    }

    private int description(JsonObject d, int y) {
        var top = y + 2;
        blockTop = top;
        var lines = font.split(rich(Handbook.text(d, "text"), Style.EMPTY), colW - 10);
        row(top, lines.size() * LINE, (g, x, sy, mx, my) -> {
            g.fill(x + 3, sy - 1, x + 4, sy + lines.size() * LINE - 1, EDGE);
            draw(g, lines, x + 10, sy, BODY);
        });
        return top + lines.size() * LINE;
    }

    private int signature(JsonObject d, int y, int colour) {
        var top = y + 8;
        blockTop = top;
        var lines = wrapMono(Handbook.text(d, "text"), (colW - 12) / CHAR_W);
        var h = lines.size() * LINE + 5;
        var back = mix(colour, BG_BOTTOM, 0.7f);
        row(top, h, (g, x, sy, mx, my) -> {
            g.fill(x, sy, x + colW, sy + h, back);
            g.fill(x, sy, x + 2, sy + h, colour);
            for (var i = 0; i < lines.size(); i++) mono.text(x + 7, sy + 3 + i * LINE, lines.get(i), 0xFFFFFFFF);
        });
        return top + h + 1;
    }

    private int code(JsonObject d, int y) {
        var top = y + 6;
        blockTop = top;
        var lines = wrapMono(Handbook.text(d, "text"), (colW - 14) / CHAR_W);
        var h = lines.size() * LINE + 9;
        row(top, h, (g, x, sy, mx, my) -> {
            g.fill(x, sy, x + colW, sy + h, EDGE);
            g.fill(x + 1, sy + 1, x + colW - 1, sy + h - 1, 0xFF0C1116);
            for (var i = 0; i < lines.size(); i++) {
                var ly = sy + 5 + i * LINE;
                if (ly < HEADER - LINE || ly > height) continue;
                var line = lines.get(i);
                var start = line.stripLeading();
                mono.text(x + 7, ly, line, start.startsWith("--") || start.startsWith("//") ? COMMENT : 0xFFDCE4EC);
            }
        });
        return top + h + 2;
    }

    private int note(JsonObject d, int y) {
        var top = y + 8;
        blockTop = top;
        var warn = Handbook.text(d, "kind").equals("warn");
        var bar = warn ? RED : GOLD;
        var text = Component.empty()
            .append((warn ? WARN : TIP).copy().withStyle(Style.EMPTY.withBold(true).withColor(bar & 0xFFFFFF)))
            .append("  ")
            .append(rich(Handbook.text(d, "text"), Style.EMPTY));
        var lines = font.split(text, colW - 18);
        var h = lines.size() * LINE + 9;
        var back = mix(bar, BG_BOTTOM, 0.86f);
        row(top, h, (g, x, sy, mx, my) -> {
            g.fill(x, sy, x + colW, sy + h, back);
            g.fill(x, sy, x + 2, sy + h, bar);
            draw(g, lines, x + 10, sy + 5, BODY);
        });
        return top + h + 2;
    }

    private int table(JsonObject d, int y, int colour) {
        var data = d.getAsJsonArray("rows");
        var columns = 0;
        for (var line : data) columns = Math.max(columns, line.getAsJsonArray().size());
        if (columns == 0) return y;
        var top = y + 8;
        blockTop = top;
        var count = columns;
        var widths = columnWidths(d, data, count);
        var offsets = new int[count];
        for (var c = 1; c < count; c++) offsets[c] = offsets[c - 1] + widths[c - 1];

        var head = mix(colour, BG_BOTTOM, 0.5f);
        var rowY = top;
        for (var r = 0; r < data.size(); r++) {
            var line = data.get(r).getAsJsonArray();
            var header = r == 0;
            var cells = new ArrayList<List<FormattedCharSequence>>();
            var deepest = 1;
            for (var c = 0; c < count; c++) {
                var text = c < line.size() ? line.get(c).getAsString() : "";
                var split = font.split(rich(text, header ? Style.EMPTY.withBold(true) : Style.EMPTY), Math.max(12, widths[c] - 7));
                cells.add(split);
                deepest = Math.max(deepest, split.size());
            }
            var h = deepest * LINE + 5;
            var fill = header ? head : r % 2 == 0 ? 0x12FFFFFF : 0;
            row(rowY, h, (g, x, sy, mx, my) -> {
                if (fill != 0) g.fill(x, sy, x + colW, sy + h, fill);
                for (var c = 0; c < count; c++) draw(g, cells.get(c), x + offsets[c] + 4, sy + 3, header ? 0xFFFFFFFF : BODY);
            });
            rowY += h;
        }
        row(rowY, 1, (g, x, sy, mx, my) -> g.fill(x, sy, x + colW, sy + 1, EDGE));
        return rowY + 3;
    }

    private int[] columnWidths(JsonObject d, JsonArray data, int columns) {
        var weights = new double[columns];
        var given = d.get("widths");
        if (given != null && given.isJsonArray() && given.getAsJsonArray().size() == columns) {
            for (var c = 0; c < columns; c++) weights[c] = Math.max(0.03, given.getAsJsonArray().get(c).getAsDouble());
        } else {
            for (var line : data) {
                var cells = line.getAsJsonArray();
                for (var c = 0; c < cells.size(); c++) {
                    weights[c] = Math.max(weights[c], Math.min(170, font.width(Handbook.plain(cells.get(c).getAsString())) + 10));
                }
            }
            for (var c = 0; c < columns; c++) weights[c] = Math.max(weights[c], 26);
        }
        var sum = 0.0;
        for (var weight : weights) sum += weight;
        var widths = new int[columns];
        var used = 0;
        for (var c = 0; c < columns; c++) {
            widths[c] = c == columns - 1 ? colW - used : (int) (colW * weights[c] / sum);
            used += widths[c];
        }

        var need = new int[columns];
        for (var r = 0; r < data.size(); r++) {
            var cells = data.get(r).getAsJsonArray();
            for (var c = 0; c < cells.size(); c++) {
                for (var word : Handbook.plain(cells.get(c).getAsString()).split(" ", -1)) {
                    need[c] = Math.max(need[c], font.width(word) + (r == 0 ? word.length() : 0) + 9);
                }
            }
        }
        var lacking = 0;
        var spare = 0;
        for (var c = 0; c < columns; c++) {
            need[c] = Math.min(need[c], colW / 3);
            if (widths[c] < need[c]) {
                lacking += need[c] - widths[c];
                widths[c] = need[c];
            } else {
                spare += widths[c] - need[c];
            }
        }
        if (lacking > 0 && spare > 0) {
            var take = Math.min(lacking, spare);
            var total = 0;
            var widest = 0;
            for (var c = 0; c < columns; c++) {
                if (widths[c] > need[c]) widths[c] -= (int) ((long) take * (widths[c] - need[c]) / spare);
                total += widths[c];
                if (widths[c] > widths[widest]) widest = c;
            }
            widths[widest] += colW - total;
        }
        return widths;
    }

    private int figure(JsonObject d, int y) {
        var top = y + 9;
        blockTop = top;
        var id = Handbook.text(d, "scene");
        var known = false;
        for (var scene : Guides.all()) {
            if (scene.id().equals(id)) known = true;
        }
        var open = known;
        var lines = font.split(rich(Handbook.text(d, "caption"), Style.EMPTY), colW - 38);
        var h = Math.max(26, lines.size() * LINE + (open ? 12 : 0) + 11);
        var icon = new ItemStack(Items.SPYGLASS);
        row(top, h, (g, x, sy, mx, my) -> {
            var hover = open && over(mx, my, x, sy, colW, h);
            g.fill(x, sy, x + colW, sy + h, hover ? 0xFF3A4654 : EDGE);
            g.fill(x + 1, sy + 1, x + colW - 1, sy + h - 1, hover ? 0xFF1D2731 : PANEL);
            g.renderItem(icon, x + 8, sy + (h - 16) / 2);
            draw(g, lines, x + 32, sy + 6, BODY);
            if (open) g.drawString(font, FIGURE, x + 32, sy + 8 + lines.size() * LINE, GOLD, false);
            if (hover) hoverAction = () -> openScene(id);
        });
        return top + h + 3;
    }

    private void openScene(String id) {
        for (var scene : Guides.all()) {
            if (scene.id().equals(id)) {
                Minecraft.getInstance().setScreen(new GuideScreen(List.of(scene), 0, this));
                return;
            }
        }
    }

    private int recipes(JsonObject d, int y, int colour) {
        var top = y + 8;
        blockTop = top;
        var cards = new ArrayList<Recipe>();
        for (var element : d.getAsJsonArray("items")) {
            var r = element.getAsJsonObject();
            var cells = r.getAsJsonArray("cells");
            var ids = r.getAsJsonArray("ids");
            var grid = new ArrayList<Slot>();
            for (var i = 0; i < 9; i++) {
                var name = i < cells.size() ? cells.get(i).getAsString() : "";
                var id = ids != null && i < ids.size() ? ids.get(i).getAsString() : "";
                grid.add(new Slot(stacks(id, 1), name));
            }
            var made = Math.max(1, r.has("count") ? r.get("count").getAsInt() : 1);
            var name = Handbook.text(r, "name");
            var result = new Slot(stacks(Handbook.text(r, "id"), made), made > 1 ? name + " x" + made : name);
            cards.add(new Recipe(name, Handbook.text(r, "kind").equals("shapeless"), grid, result));
        }

        var gap = 6;
        var perRow = Math.max(1, colW / 132);
        var cardW = (colW - gap * (perRow - 1)) / perRow;
        var cardH = 78;
        var rowY = top;
        for (var i = 0; i < cards.size(); i += perRow) {
            var line = List.copyOf(cards.subList(i, Math.min(cards.size(), i + perRow)));
            row(rowY, cardH, (g, x, sy, mx, my) -> {
                for (var n = 0; n < line.size(); n++) recipe(g, line.get(n), x + n * (cardW + gap), sy, cardW, cardH, mx, my, colour);
            });
            rowY += cardH + gap;
        }
        return rowY - gap + 3;
    }

    private void recipe(GuiGraphics g, Recipe r, int x, int y, int w, int h, int mx, int my, int colour) {
        g.fill(x, y, x + w, y + h, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL);
        g.drawString(font, fit(r.name(), w - 12), x + 6, y + 6, TEXT, false);
        var gx = x + Math.max(6, (w - 98) / 2);
        var gy = y + 20;
        for (var i = 0; i < 9; i++) slot(g, r.grid().get(i), gx + (i % 3) * 17, gy + (i / 3) * 17, mx, my, EDGE);
        var ax = gx + 58;
        var ay = gy + 25;
        g.fill(ax, ay, ax + 10, ay + 2, DIM);
        for (var k = 0; k < 4; k++) g.fill(ax + 10 + k, ay - 3 + k, ax + 11 + k, ay + 5 - k, DIM);
        slot(g, r.result(), gx + 80, gy + 17, mx, my, colour);
        if (r.anyOrder()) g.drawString(font, ANY_ORDER, gx + 98 - font.width(ANY_ORDER), gy + 42, FAINT, false);
    }

    private void slot(GuiGraphics g, Slot slot, int x, int y, int mx, int my, int edge) {
        g.fill(x, y, x + 18, y + 18, edge);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF1A222B);
        if (!slot.stacks().isEmpty()) {
            var stack = slot.stacks().get((int) ((Util.getMillis() / 1200) % slot.stacks().size()));
            g.renderItem(stack, x + 1, y + 1);
            g.renderItemDecorations(font, stack, x + 1, y + 1);
        }
        if (!slot.name().isEmpty() && over(mx, my, x, y, 18, 18)) {
            g.fill(x + 1, y + 1, x + 17, y + 17, 0x38FFFFFF);
            hoverTip = List.of(Component.literal(slot.name()));
        }
    }

    private static List<ItemStack> stacks(String id, int count) {
        if (id.isEmpty()) return List.of();
        var name = ResourceLocation.tryParse(id.startsWith("#") ? id.substring(1) : id);
        if (name == null) return List.of();
        if (id.startsWith("#")) {
            var out = new ArrayList<ItemStack>();
            var tag = BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, name));
            if (tag.isPresent()) {
                for (var holder : tag.get()) out.add(new ItemStack(holder.value(), count));
            }
            return out;
        }
        var item = BuiltInRegistries.ITEM.get(name);
        return item == Items.AIR ? List.of() : List.of(new ItemStack(item, count));
    }

    private int machines(JsonObject d, int y, int colour) {
        var top = y + 8;
        blockTop = top;
        var inner = colW - 38;
        var widths = new int[]{ inner * 12 / 100, inner * 20 / 100, inner * 38 / 100, 0 };
        widths[3] = inner - widths[0] - widths[1] - widths[2];
        var offsets = new int[]{ 0, widths[0], widths[0] + widths[1], widths[0] + widths[1] + widths[2] };

        var rowY = top;
        for (var element : d.getAsJsonArray("items")) {
            var m = element.getAsJsonObject();
            var icon = stacks(Handbook.text(m, "id"), 1);
            var name = Handbook.text(m, "name");
            var type = Handbook.text(m, "type").equals("none") ? "" : Handbook.text(m, "type");
            var values = new ArrayList<List<FormattedCharSequence>>();
            var deepest = 1;
            for (var key : new String[]{ "tier", "casing", "power", "starts" }) {
                var split = font.split(rich(Handbook.text(m, key), Style.EMPTY), Math.max(12, widths[values.size()] - 6));
                values.add(split);
                deepest = Math.max(deepest, split.size());
            }
            var h = 32 + deepest * LINE + 6;
            var title = Component.literal(name).withStyle(Style.EMPTY.withBold(true));
            row(rowY, h, (g, x, sy, mx, my) -> {
                g.fill(x, sy, x + colW, sy + h, EDGE);
                g.fill(x + 1, sy + 1, x + colW - 1, sy + h - 1, PANEL);
                g.fill(x, sy, x + 2, sy + h, colour);
                g.fill(x + 9, sy + 7, x + 29, sy + 27, 0xFF1A222B);
                if (!icon.isEmpty()) g.renderItem(icon.get(0), x + 11, sy + 9);
                g.drawString(font, title, x + 36, sy + 7, TEXT, false);
                if (!type.isEmpty()) mono.text(x + 36 + font.width(title) + 8, sy + 7, type, DIM);
                for (var i = 0; i < 4; i++) {
                    g.drawString(font, FACTS[i], x + 36 + offsets[i], sy + 20, FAINT, false);
                    draw(g, values.get(i), x + 36 + offsets[i], sy + 31, BODY);
                }
            });
            rowY += h + 4;
        }
        return rowY - 1;
    }

    private int turnPages(int y) {
        var gap = 6;
        var w = (colW - gap) / 2;
        var h = 26;
        var before = chapter > 0 ? book.chapters().get(chapter - 1) : null;
        var after = chapter + 1 < book.chapters().size() ? book.chapters().get(chapter + 1) : null;
        row(y, h, (g, x, sy, mx, my) -> {
            if (before != null) turnPage(g, before, PREVIOUS, chapter - 1, x, sy, w, h, mx, my, false);
            if (after != null) turnPage(g, after, NEXT, chapter + 1, x + w + gap, sy, colW - w - gap, h, mx, my, true);
        });
        return y + h;
    }

    private void turnPage(GuiGraphics g, Handbook.Chapter to, Component label, int index, int x, int y, int w, int h, int mx, int my, boolean right) {
        var hover = over(mx, my, x, y, w, h);
        g.fill(x, y, x + w, y + h, hover ? 0xFF3A4654 : EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hover ? 0xFF1D2731 : PANEL);
        var name = fit(to.number() + "  " + to.title(), w - 14);
        var tint = mix(0xFF000000 | to.part().colour(), 0xFFFFFFFF, 0.5f);
        g.drawString(font, label, right ? x + w - 7 - font.width(label) : x + 7, y + 4, FAINT, false);
        g.drawString(font, name, right ? x + w - 7 - font.width(name) : x + 7, y + 14, hover ? TEXT : tint, false);
        if (hover) hoverAction = () -> openChapter(index, -1);
    }

    private static MutableComponent rich(String text, Style base) {
        var out = Component.empty();
        var pieces = text.split("`", -1);
        for (var i = 0; i < pieces.length; i++) {
            var piece = pieces[i];
            if (piece.isEmpty()) continue;
            if (i % 2 == 1) {
                out.append(Component.literal(piece).withStyle(base.withColor(CODE & 0xFFFFFF)));
                continue;
            }
            var marks = MARKS.matcher(piece);
            var last = 0;
            while (marks.find()) {
                if (marks.start() > last) out.append(Component.literal(piece.substring(last, marks.start())).withStyle(base));
                var bold = marks.group(1);
                var italic = marks.group(2);
                if (bold != null) {
                    out.append(Component.literal(bold).withStyle(base.withBold(true)));
                } else if (italic != null) {
                    out.append(Component.literal(italic).withStyle(base.withItalic(true)));
                }
                last = marks.end();
            }
            if (last < piece.length()) out.append(Component.literal(piece.substring(last)).withStyle(base));
        }
        return out;
    }

    private static List<String> wrapMono(String text, int chars) {
        var room = Math.max(12, chars);
        var out = new ArrayList<String>();
        for (var raw : text.split("\n", -1)) {
            var line = terminal(raw);
            if (line.length() <= room) {
                out.add(line);
                continue;
            }
            var indent = 0;
            while (indent < line.length() && line.charAt(indent) == ' ') indent++;
            var pad = " ".repeat(Math.min(indent + 2, room / 2));
            var rest = line;
            var first = true;
            while (rest.length() > (first ? room : room - pad.length())) {
                var limit = first ? room : room - pad.length();
                var cut = rest.lastIndexOf(' ', limit);
                if (cut < limit / 2) cut = limit;
                out.add((first ? "" : pad) + rest.substring(0, cut).stripTrailing());
                rest = rest.substring(cut).stripLeading();
                first = false;
            }
            if (!rest.isEmpty()) out.add((first ? "" : pad) + rest);
        }
        return out;
    }

    private static String terminal(String line) {
        var out = new StringBuilder(line.length());
        for (var i = 0; i < line.length(); i++) {
            var c = line.charAt(i);
            switch (c) {
                case '\t' -> out.append("    ");
                case '‘', '’' -> out.append('\'');
                case '“', '”' -> out.append('"');
                case '–', '—' -> out.append('-');
                case '…' -> out.append("...");
                case '→' -> out.append("->");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private String fit(String text, int room) {
        if (font.width(text) <= room) return text;
        return font.plainSubstrByWidth(text, Math.max(0, room - font.width("..."))).stripTrailing() + "...";
    }

    private void draw(GuiGraphics g, List<FormattedCharSequence> lines, int x, int y, int colour) {
        for (var i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), x, y + i * LINE, colour, false);
    }

    private void scaled(GuiGraphics g, FormattedCharSequence text, int x, int y, float scale, int colour) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, colour, false);
        g.pose().popPose();
    }

    private static boolean over(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static int mix(int from, int to, float amount) {
        var r = Math.round(((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * amount);
        var g = Math.round(((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * amount);
        var b = Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * amount);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        hoverAction = null;
        hoverTip = null;
        graphics.fillGradient(0, 0, width, height, BG_TOP, BG_BOTTOM);
        renderChapter(graphics, mouseX, mouseY);
        renderSide(graphics, mouseX, mouseY);
        renderHeader(graphics);
        super.render(graphics, mouseX, mouseY, partial);
        var tip = hoverTip;
        if (tip != null) graphics.renderComponentTooltip(font, tip, mouseX, mouseY);
    }

    private void renderChapter(GuiGraphics graphics, int mouseX, int mouseY) {
        var inside = mouseX >= sideW && mouseX < width - 8 && mouseY >= HEADER;
        var mx = inside ? mouseX : -10000;
        var my = inside ? mouseY : -10000;
        graphics.enableScissor(sideW, HEADER, width, height);
        var top = HEADER + 10 - (int) scroll;
        for (var row : rows) {
            var y = top + row.y();
            if (y + row.height() < HEADER || y > height) continue;
            row.painter().paint(graphics, colX, y, mx, my);
        }
        mono.flush(graphics);
        graphics.disableScissor();

        var max = maxScroll();
        if (max > 0) {
            var view = height - HEADER;
            var thumb = Math.max(18, (int) ((double) view * view / (contentHeight + 10)));
            var at = HEADER + (int) ((view - thumb) * scroll / max);
            graphics.fill(width - 5, HEADER, width - 2, height, 0x18FFFFFF);
            graphics.fill(width - 5, at, width - 2, at + thumb, draggingBar ? 0xFFB7C2CD : 0xFF5F6B78);
        }
    }

    private void renderSide(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.fill(0, HEADER, sideW, height, SIDE);
        graphics.fill(sideW - 1, HEADER, sideW, height, EDGE);
        var typing = search != null && search.isFocused();
        graphics.fill(8, HEADER + 6, sideW - 9, HEADER + 22, typing ? 0xFF5F6B78 : EDGE);
        graphics.fill(9, HEADER + 7, sideW - 10, HEADER + 21, 0xFF0A0E12);

        var listTop = HEADER + 28;
        var inside = mouseX < sideW - 1 && mouseY >= listTop;
        var mx = inside ? mouseX : -10000;
        var my = inside ? mouseY : -10000;
        graphics.enableScissor(0, listTop, sideW - 1, height);
        var start = listTop - (int) sideScroll;
        var end = query.isEmpty() ? sideChapters(graphics, start, listTop, mx, my) : sideResults(graphics, start, mx, my);
        sideHeight = end - start + 8;
        graphics.disableScissor();
        sideScroll = Mth.clamp(sideScroll, 0, Math.max(0, sideHeight - (height - listTop)));
    }

    private int currentSection() {
        var current = -1;
        for (var i = 0; i < sections.size(); i++) {
            if (sections.get(i).y() <= scroll + 40) current = i;
        }
        return current;
    }

    private int sideChapters(GuiGraphics g, int start, int listTop, int mx, int my) {
        var y = start;
        var current = currentSection();
        Handbook.Part part = null;
        for (var i = 0; i < book.chapters().size(); i++) {
            var entry = book.chapters().get(i);
            var colour = 0xFF000000 | entry.part().colour();
            var tint = mix(colour, 0xFFFFFFFF, 0.45f);
            if (part == null || !part.equals(entry.part())) {
                part = entry.part();
                y += i == 0 ? 2 : 9;
                g.drawString(font, fit(part.numeral() + "  " + part.title().toUpperCase(Locale.ROOT), sideW - 20), 10, y, tint, false);
                g.fill(10, y + 10, sideW - 10, y + 11, (colour & 0xFFFFFF) | 0x80000000);
                y += 14;
            }

            var selected = i == chapter;
            var hover = over(mx, my, 4, y, sideW - 9, 12);
            if (selected) {
                g.fill(4, y, sideW - 5, y + 12, 0xFF1D2731);
                g.fill(4, y, 6, y + 12, colour);
            } else if (hover) {
                g.fill(4, y, sideW - 5, y + 12, 0xFF161D25);
            }
            var number = Integer.toString(entry.number());
            g.drawString(font, number, 22 - font.width(number), y + 2, selected ? tint : FAINT, false);
            g.drawString(font, fit(entry.title(), sideW - 36), 27, y + 2, selected || hover ? TEXT : 0xFFB3BDC8, false);
            if (hover) {
                var index = i;
                hoverAction = () -> openChapter(index, -1);
            }
            if (selected && revealSide) {
                revealSide = false;
                var at = y - start;
                var view = height - listTop;
                if (at < sideScroll + 16) {
                    sideScroll = Math.max(0, at - 30);
                } else if (at + 30 > sideScroll + view) {
                    sideScroll = at + 60 - view;
                }
            }
            y += 12;

            if (!selected) continue;
            for (var s = 0; s < sections.size(); s++) {
                var section = sections.get(s);
                var on = over(mx, my, 4, y, sideW - 9, 10);
                if (s == current) g.fill(29, y + 3, 31, y + 6, tint);
                g.drawString(font, fit(section.text(), sideW - 44), 35, y + 1, s == current ? TEXT : on ? BODY : DIM, false);
                if (on) hoverAction = () -> scrollTo(section.y() - 6);
                y += 10;
            }
            if (!sections.isEmpty()) y += 3;
        }
        return y;
    }

    private int sideResults(GuiGraphics g, int start, int mx, int my) {
        var y = start;
        Component count;
        if (results.isEmpty()) {
            count = NONE;
        } else if (moreResults) {
            count = Component.translatable("gui.computercraft.handbook.found_many", results.size());
        } else {
            count = Component.translatable("gui.computercraft.handbook.found", results.size());
        }
        g.drawString(font, count, 10, y + 2, DIM, false);
        y += 15;
        for (var result : results) {
            var entry = book.chapters().get(result.chapter());
            var tint = mix(0xFF000000 | entry.part().colour(), 0xFFFFFFFF, 0.45f);
            var lines = font.split(Component.literal(result.text()), sideW - 22);
            var shown = Math.min(2, lines.size());
            var h = 13 + shown * LINE;
            var hover = over(mx, my, 4, y, sideW - 9, h);
            if (hover) {
                g.fill(4, y, sideW - 5, y + h, 0xFF1D2731);
                hoverAction = () -> openChapter(result.chapter(), result.block());
            }
            g.drawString(font, fit(entry.number() + "  " + entry.title(), sideW - 22), 10, y + 2, tint, false);
            for (var i = 0; i < shown; i++) g.drawString(font, lines.get(i), 10, y + 12 + i * LINE, result.heading() ? TEXT : DIM, false);
            y += h + 2;
        }
        return y;
    }

    private void renderHeader(GuiGraphics graphics) {
        graphics.fill(0, 0, width, HEADER, BAR);
        graphics.fill(0, HEADER - 1, width, HEADER, 0x40FFFFFF);
        graphics.drawString(font, title, 10, 7, TEXT, false);
        var right = width - 10;
        if (font.width(HINT) < width - sideW - 60) {
            right -= font.width(HINT);
            graphics.drawString(font, HINT, right, 7, FAINT, false);
            right -= 12;
        }
        if (book.chapters().isEmpty()) return;
        var entry = book.chapters().get(chapter);
        var tint = mix(0xFF000000 | entry.part().colour(), 0xFFFFFFFF, 0.45f);
        var where = fit(entry.number() + "  " + entry.title(), Math.max(0, right - colX));
        graphics.drawString(font, where, colX, 7, tint, false);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (mx < sideW) {
            sideScroll = Mth.clamp(sideScroll - delta * 24, 0, Math.max(0, sideHeight - (height - HEADER - 28)));
        } else {
            scrollTo(scroll - delta * 30);
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            if (mx >= width - 8 && my >= HEADER && maxScroll() > 0) {
                draggingBar = true;
                dragBar(my);
                return true;
            }
            var box = search;
            if (box != null && mx >= 8 && mx < sideW - 9 && my >= HEADER + 6 && my < HEADER + 22) {
                setFocused(box);
                box.mouseClicked(Math.max(mx, box.getX()), box.getY() + 2, button);
                return true;
            }
            setFocused(null);
            var action = hoverAction;
            if (action != null) {
                hoverAction = null;
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
                action.run();
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void dragBar(double my) {
        var view = height - HEADER;
        var thumb = Math.max(18, (int) ((double) view * view / (contentHeight + 10)));
        if (view <= thumb) return;
        scrollTo((my - HEADER - thumb / 2.0) / (view - thumb) * maxScroll());
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (draggingBar) {
            dragBar(my);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        draggingBar = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        var box = search;
        if (box != null && !box.isFocused() && Character.isLetterOrDigit(c)) setFocused(box);
        return super.charTyped(c, modifiers);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        var box = search;
        var typing = box != null && box.isFocused();
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (box != null && !searchText.isEmpty()) {
                box.setValue("");
                setFocused(null);
            } else {
                onClose();
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_F && hasControlDown() && box != null) {
            setFocused(box);
            return true;
        }
        if (typing) {
            if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && !results.isEmpty()) {
                var first = results.get(0);
                openChapter(first.chapter(), first.block());
                return true;
            }
            return super.keyPressed(key, scanCode, modifiers);
        }

        var page = Math.max(40, height - HEADER - 30);
        switch (key) {
            case GLFW.GLFW_KEY_DOWN -> scrollTo(scroll + 30);
            case GLFW.GLFW_KEY_UP -> scrollTo(scroll - 30);
            case GLFW.GLFW_KEY_PAGE_DOWN, GLFW.GLFW_KEY_SPACE -> scrollTo(scroll + page);
            case GLFW.GLFW_KEY_PAGE_UP -> scrollTo(scroll - page);
            case GLFW.GLFW_KEY_HOME -> scrollTo(0);
            case GLFW.GLFW_KEY_END -> scrollTo(maxScroll());
            case GLFW.GLFW_KEY_RIGHT -> openChapter(chapter + 1, -1);
            case GLFW.GLFW_KEY_LEFT -> openChapter(chapter - 1, -1);
            default -> {
                return super.keyPressed(key, scanCode, modifiers);
            }
        }
        return true;
    }
}
