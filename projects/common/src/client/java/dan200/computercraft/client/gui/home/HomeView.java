// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.home;

import dan200.computercraft.client.gui.ClientComputerActions;
import dan200.computercraft.client.gui.PasteToFileScreen;
import dan200.computercraft.client.gui.home.HomeApps.App;
import dan200.computercraft.client.gui.transfer.ClientExports;
import dan200.computercraft.client.gui.transfer.ClientTransfers;
import dan200.computercraft.client.guide.GuideIndexScreen;
import dan200.computercraft.client.handbook.HandbookScreen;
import dan200.computercraft.client.network.ClientNetworking;
import dan200.computercraft.shared.computer.core.ComputerFamily;
import dan200.computercraft.shared.computer.core.ComputerSharing;
import dan200.computercraft.shared.computer.inventory.AbstractComputerMenu;
import dan200.computercraft.shared.computer.transfer.ComputerFiles;
import dan200.computercraft.shared.computer.transfer.ServerTransfers;
import dan200.computercraft.shared.computer.transfer.TransferStatus;
import dan200.computercraft.shared.network.client.SharingStateClientMessage;
import dan200.computercraft.shared.network.server.SharingUpdateServerMessage;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class HomeView extends AbstractWidget {
    private static final Component DESCRIPTION = Component.translatable("gui.computercraft.home");
    private static final Component LOCKED = Component.translatable("gui.computercraft.home.locked");
    private static final Component TURN_ON = Component.translatable("gui.computercraft.home.turn_on");
    private static final Component EDIT_TITLE = Component.translatable("gui.computercraft.home.edit.title");
    private static final Component PAINT_TITLE = Component.translatable("gui.computercraft.home.paint.title");
    private static final Component FILE_HINT = Component.translatable("gui.computercraft.home.file.hint");
    private static final Component OPEN = Component.translatable("gui.computercraft.home.open");
    private static final Component NO_NAME = Component.translatable("gui.computercraft.home.file.no_name");
    private static final Component BAD_NAME = Component.translatable("gui.computercraft.home.file.bad_name");
    private static final Component SETTINGS_TITLE = Component.translatable("gui.computercraft.home.settings.title");
    private static final Component NAME_HINT = Component.translatable("gui.computercraft.home.settings.name_hint");
    private static final Component SAVE = Component.translatable("gui.computercraft.home.settings.save");
    private static final Component SAVED = Component.translatable("gui.computercraft.home.settings.saved");
    private static final Component NOT_OWNER = Component.translatable("gui.computercraft.home.settings.not_owner");
    private static final Component START_ON_HOME = Component.translatable("gui.computercraft.home.settings.start_on_home");
    private static final Component POWER_TITLE = Component.translatable("gui.computercraft.home.power.title");
    private static final Component POWER_IS_ON = Component.translatable("gui.computercraft.home.power.is_on");
    private static final Component POWER_IS_OFF = Component.translatable("gui.computercraft.home.power.is_off");
    private static final Component SHUT_DOWN = Component.translatable("gui.computercraft.home.power.shut_down");
    private static final Component RESTART = Component.translatable("gui.computercraft.home.power.restart");
    private static final Component POWER_ON = Component.translatable("gui.computercraft.home.power.turn_on");
    private static final Component PASTE_TITLE = Component.translatable("gui.computercraft.paste_to_file");
    private static final Component PASTE = Component.translatable("gui.computercraft.paste_to_file.paste");
    private static final Component PASTE_EXACT = Component.translatable("gui.computercraft.home.paste.exact");
    private static final Component REPLACE_TITLE = Component.translatable("gui.computercraft.transfer.replace_title");
    private static final Component REPLACE = Component.translatable("gui.computercraft.transfer.replace");
    private static final Component REPLACE_QUESTION = Component.translatable("gui.computercraft.home.replace_question");
    private static final Component SAVING = Component.translatable("gui.computercraft.home.saving");
    private static final Component FAILED = Component.translatable("gui.computercraft.transfer.failed");
    private static final Component FILES_TITLE = Component.translatable("gui.computercraft.files");
    private static final Component FILES_EXPORT = Component.translatable("gui.computercraft.files.export");
    private static final Component FILES_IMPORT = Component.translatable("gui.computercraft.files.import");
    private static final Component FILES_FOLDER = Component.translatable("gui.computercraft.files.open_folder");
    private static final Component FILES_LOADING = Component.translatable("gui.computercraft.files.loading");
    private static final Component FILES_EMPTY = Component.translatable("gui.computercraft.files.empty");
    private static final Component FILES_DROP = Component.translatable("gui.computercraft.files.drop_hint");
    private static final Component FILES_SKIP = Component.translatable("gui.computercraft.home.files.skip");
    private static final Component FILES_BUSY = Component.translatable("gui.computercraft.home.files.busy");
    private static final Component SHARING_TITLE = Component.translatable("gui.computercraft.sharing.title");
    private static final Component SHARING_OPEN = Component.translatable("gui.computercraft.sharing.open");
    private static final Component SHARING_PASSWORD_HINT = Component.translatable("gui.computercraft.sharing.password_hint");
    private static final Component SHARING_SET = Component.translatable("gui.computercraft.sharing.set");
    private static final Component SHARING_REMOVE_PASSWORD = Component.translatable("gui.computercraft.sharing.remove_password");
    private static final Component SHARING_NO_PASSWORD = Component.translatable("gui.computercraft.sharing.no_password");
    private static final Component SHARING_FRIENDS = Component.translatable("gui.computercraft.sharing.friends");
    private static final Component SHARING_NO_FRIENDS = Component.translatable("gui.computercraft.sharing.friends.none");
    private static final Component SHARING_REMOVE = Component.translatable("gui.computercraft.sharing.friend.remove");
    private static final Component SHARING_ADD = Component.translatable("gui.computercraft.sharing.add");
    private static final Component SHARING_ADD_TITLE = Component.translatable("gui.computercraft.sharing.add.title");
    private static final Component SHARING_ADD_HELP = Component.translatable("gui.computercraft.sharing.add.help");
    private static final Component SHARING_ADD_NONE = Component.translatable("gui.computercraft.sharing.add.none");
    private static final Component SHARING_LOADING = Component.translatable("gui.computercraft.sharing.loading");
    private static final Component FILES_HELP = Component.translatable("gui.computercraft.home.files.help");

    private static final int CELL_W = 51;
    private static final int CELL_H = 48;
    private static final int TILE = 36;
    private static final int STATUS_H = 13;
    private static final int DOCK_H = 52;
    private static final int DOCK_MARGIN = 3;
    private static final int DOTS_H = 7;
    private static final int MAX_PROGRAMS = 96;

    private static final int BADGE_Z = 200;
    private static final int SHEET_Z = 300;

    private static final long TOOLTIP_DELAY = 500;
    private static final float BRIGHT = 0.72f;

    private static final int TEXT = 0xFFFFFF;
    private static final int TEXT_DIM = 0xC8CED8;
    private static final int TEXT_FAINT = 0x9AA3AF;
    private static final int TEXT_ERROR = 0xFF8A80;

    private static final HomeGlass.Style SHEET_STYLE = new HomeGlass.Style(0xBF161A22, 0.9f, true, false);

    public interface Host {
        AbstractComputerMenu menu();

        ClientComputerActions actions();

        void showTerminal();

        boolean typeInTerminal(int key, int scancode, int modifiers);

        boolean typeCharInTerminal(char c, int modifiers);

        void openQuill(@Nullable String path);

        void cancelTransfer();

        void launch(String command);

        void listFiles(String path, FileListCallback callback);

        void rename(@Nullable String label);

        String clipboard();

        void writeFile(String path, byte[] data, boolean overwrite, Consumer<ClientTransfers.Result> callback);

        void onWriteResult(String path, byte[] data, ClientTransfers.Result result);

        boolean isExporting();

        void exportFile(String path, Consumer<ClientExports.Outcome> callback);

        void openExportFolder();

        void toast(Component title, @Nullable Component message);
    }

    @FunctionalInterface
    public interface FileListCallback {
        void onList(String path, List<ComputerFiles.Entry> entries, @Nullable Component error);
    }

    private record Layout(
        int cols, int rows, int perPage, int gridLeft, int gridTop, int dockX, int dockY, int dockW, int dockCount,
        int pages
    ) {
    }

    private record Tile(App app, int x, int y, boolean dock) {
        boolean contains(double mx, double my) {
            return mx >= x && my >= y && mx < x + TILE && my < y + TILE;
        }
    }

    private final Host host;
    private final Font font;
    private final HomeGlass glass = new HomeGlass();
    private final List<App> dockApps = HomeApps.dock();
    private final List<App> builtIn;

    private List<String> rootFiles = List.of();
    private List<App> programs = List.of();
    private @Nullable HomeWallpaper wallpaper;

    private int page;
    private float pageAnim;
    private long lastFrame;
    private long lastScroll;

    private boolean tracking;
    private boolean dragging;
    private double pressX;
    private double dragDx;
    private @Nullable App pressed;

    private int focus = -1;
    private @Nullable App hoverApp;
    private long hoverSince;

    private @Nullable Sheet sheet;
    private boolean returnToTerminal;
    private @Nullable Component banner;
    private long bannerUntil;

    private int ticks;
    private int nextListTick;
    private boolean listPending;

    public HomeView(Host host, Font font, int x, int y, int width, int height) {
        super(x, y, width, height, DESCRIPTION);
        this.host = host;
        this.font = font;
        builtIn = HomeApps.builtIn(host.menu().getFamily() != ComputerFamily.NORMAL);
    }

    public void onShown() {
        nextListTick = ticks;
        tracking = dragging = false;
        pressed = null;
    }

    public boolean hasSheet() {
        return sheet != null;
    }

    public void closeSheet() {
        var openSheet = sheet;
        sheet = null;
        if (openSheet != null) {
            openSheet.closed();
            nextListTick = ticks;
        }
        if (returnToTerminal) {
            returnToTerminal = false;
            host.showTerminal();
        }
    }

    public void openFiles(boolean fromTerminal) {
        openSheet(new FilesSheet());
        returnToTerminal = fromTerminal;
    }

    public void openPaste(String text, boolean fromTerminal) {
        openSheet(new PasteSheet(text));
        returnToTerminal = fromTerminal;
    }

    public boolean onFilesDrop(List<Path> files) {
        if (!(sheet instanceof FilesSheet filesSheet)) return false;
        filesSheet.importFiles(files);
        return true;
    }

    public void onSharingState(SharingStateClientMessage.State state) {
        if (sheet instanceof SharingSheet sharing) sharing.update(state);
    }

    public void showMessage(Component message) {
        flash(message);
    }

    public boolean isTracking() {
        var openSheet = sheet;
        return tracking || (openSheet != null && openSheet.dragging);
    }

    public void close() {
        if (wallpaper != null) wallpaper.close();
        wallpaper = null;
    }

    public void tick() {
        ticks++;
        var openSheet = sheet;
        if (openSheet != null) openSheet.tick();
        if (!visible) return;

        if (openSheet == null && host.menu().canReadFiles() && !listPending && ticks >= nextListTick) {
            listPending = true;
            host.listFiles("", this::onRootListed);
        }
    }

    private void onRootListed(String path, List<ComputerFiles.Entry> entries, @Nullable Component error) {
        listPending = false;
        if (error != null) {
            nextListTick = ticks + 60;
            return;
        }
        nextListTick = ticks + 100;

        var files = new ArrayList<String>();
        for (var entry : entries) {
            if (!entry.directory() && !entry.name().startsWith(".")) files.add(entry.name());
        }
        files.sort(String.CASE_INSENSITIVE_ORDER);
        if (files.equals(rootFiles)) return;

        rootFiles = List.copyOf(files);
        var newPrograms = new ArrayList<App>();
        for (var file : files) {
            if (HomeApps.isProgram(file) && newPrograms.size() < MAX_PROGRAMS) newPrograms.add(HomeApps.program(file));
        }
        programs = List.copyOf(newPrograms);

        var pages = layout().pages();
        if (page >= pages) page = pages - 1;
        focus = -1;
    }

    private List<App> gridApps(Layout layout) {
        var apps = new ArrayList<App>(dockApps.size() + builtIn.size() + programs.size());
        apps.addAll(dockApps.subList(layout.dockCount(), dockApps.size()));
        apps.addAll(builtIn);
        apps.addAll(programs);
        return apps;
    }

    private Layout layout() {
        var cols = Math.max(1, (width - 4) / CELL_W);
        var dockCount = Math.min(dockApps.size(), cols);
        var dockY = getY() + height - DOCK_H - DOCK_MARGIN;
        var gridTop = getY() + STATUS_H + 2;
        var rows = Math.max(0, (dockY - gridTop - DOTS_H) / CELL_H);
        var perPage = cols * rows;
        var gridLeft = getX() + (width - cols * CELL_W) / 2;
        var dockW = dockCount * CELL_W + 2;
        var dockX = getX() + (width - dockW) / 2;

        var gridCount = (dockApps.size() - dockCount) + builtIn.size() + programs.size();
        var pages = perPage == 0 ? 1 : Math.max(1, (gridCount + perPage - 1) / perPage);
        return new Layout(cols, rows, perPage, gridLeft, gridTop, dockX, dockY, dockW, dockCount, pages);
    }

    private List<Tile> gridTiles(Layout layout, List<App> apps, int forPage, int offset) {
        var tiles = new ArrayList<Tile>();
        if (layout.perPage() == 0 || forPage < 0) return tiles;
        var start = forPage * layout.perPage();
        for (var i = start; i < Math.min(apps.size(), start + layout.perPage()); i++) {
            var slot = i - start;
            var cx = layout.gridLeft() + (slot % layout.cols()) * CELL_W + offset;
            var cy = layout.gridTop() + (slot / layout.cols()) * CELL_H;
            tiles.add(new Tile(apps.get(i), cx + (CELL_W - TILE) / 2, cy + 1, false));
        }
        return tiles;
    }

    private List<Tile> dockTiles(Layout layout) {
        var tiles = new ArrayList<Tile>();
        for (var i = 0; i < layout.dockCount(); i++) {
            var x = layout.dockX() + 1 + i * CELL_W + (CELL_W - TILE) / 2;
            tiles.add(new Tile(dockApps.get(i), x, layout.dockY() + 3, true));
        }
        return tiles;
    }

    private List<Tile> activeTiles(Layout layout) {
        var tiles = gridTiles(layout, gridApps(layout), page, 0);
        tiles.addAll(dockTiles(layout));
        return tiles;
    }

    public int @Nullable [] appCentre(String id) {
        var layout = layout();
        var grid = gridApps(layout);
        for (var i = 0; i < grid.size() && layout.perPage() > 0; i++) {
            if (grid.get(i).id().equals(id)) {
                page = i / layout.perPage();
                pageAnim = page;
            }
        }
        for (var tile : activeTiles(layout())) {
            if (tile.app().id().equals(id)) return new int[]{ tile.x() + TILE / 2, tile.y() + TILE / 2 };
        }
        return null;
    }

    private boolean isLocked(App app) {
        var menu = host.menu();
        if (app.action() == HomeApps.Action.SHARING) return !menu.canShare();
        if (menu.isReadOnly()) {
            return switch (app.action()) {
                case TERMINAL, GUIDE, HANDBOOK, SETTINGS -> false;
                case FILES, QUILL -> !menu.canReadFiles();
                case RUN -> !app.id().startsWith("program:") || !menu.canReadFiles();
                default -> true;
            };
        }
        return app.ownerOnly() && !menu.canManage();
    }

    private HomeWallpaper wallpaper() {
        var current = wallpaper;
        if (current == null || current.isClosed() || current.width() != width || current.height() != height) {
            if (current != null) current.close();
            var ground = height - DOCK_H - DOCK_MARGIN - 9;
            var seed = host.menu().getComputerId() * 341873128712L + 132897987541L;
            current = wallpaper = new HomeWallpaper(width, height, ground, seed);
        }
        return current;
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        var minecraft = Minecraft.getInstance();
        var wallpaper = wallpaper();
        wallpaper.update(minecraft.level);

        var x = getX();
        var y = getY();
        var layout = layout();
        animate(layout);

        var mx = sheet == null ? mouseX : Integer.MIN_VALUE;
        var my = sheet == null ? mouseY : Integer.MIN_VALUE;

        graphics.enableScissor(x, y, x + width, y + height);
        graphics.blit(wallpaper.sharp(), x, y, 0, 0, width, height, width, height);

        var settled = Math.abs(pageAnim - page) < 0.05f && !dragging;
        App hot = null;
        var active = activeTiles(layout);
        if (settled) {
            for (var tile : active) {
                if (tile.contains(mx, my)) hot = tile.app();
            }
        }
        var focused = focus >= 0 && focus < active.size() ? active.get(focus).app() : null;

        var dockLum = wallpaper.luminance(layout.dockX() - x, layout.dockY() - y, layout.dockW(), DOCK_H);
        var dockBright = dockLum > BRIGHT;
        glass.panel(layout.dockX(), layout.dockY(), layout.dockW(), DOCK_H, HomeGlass.PANEL,
            new HomeGlass.Style(dockBright ? 0x33101418 : 0x30FFFFFF, 1.0f, true, true));

        var drawn = new ArrayList<Tile>();
        for (var tile : dockTiles(layout)) {
            queueTile(wallpaper, tile, tile.app() == hot, tile.app() == pressed && tile.app() == hot, tile.app() == focused);
            drawn.add(tile);
        }

        var apps = gridApps(layout);
        var base = (int) Math.floor(pageAnim);
        for (var p = base; p <= base + 1 && p < layout.pages(); p++) {
            var offset = Math.round((p - pageAnim) * width);
            if (Math.abs(offset) >= width) continue;
            for (var tile : gridTiles(layout, apps, p, offset)) {
                var isHot = settled && tile.app() == hot;
                queueTile(wallpaper, tile, isHot, isHot && tile.app() == pressed, settled && tile.app() == focused);
                drawn.add(tile);
            }
        }

        if (layout.pages() > 1) {
            var dotsW = layout.pages() * 7 - 4;
            var dx = x + (width - dotsW) / 2;
            var dy = layout.dockY() - 6;
            for (var p = 0; p < layout.pages(); p++) {
                glass.rect(dx + p * 7 + 1, dy + 1, dx + p * 7 + 4, dy + 4, 0x40000000);
                glass.rect(dx + p * 7, dy, dx + p * 7 + 3, dy + 3, p == page ? 0xFFFFFFFF : 0x73FFFFFF);
            }
        }

        if (!host.menu().isOn()) {
            var pill = offPill();
            var hover = pill[0] <= mx && mx < pill[0] + pill[2] && pill[1] <= my && my < pill[1] + pill[3];
            glass.panel(pill[0], pill[1], pill[2], pill[3], HomeGlass.PILL,
                new HomeGlass.Style(hover ? 0xE0F0B43C : 0xC0D99A2B, 1.0f, true, false));
        }

        glass.flush(graphics, wallpaper.blurred(), x, y, width, height);

        for (var tile : drawn) {
            var lift = tile.app() == hot && tile.app() != pressed && settled ? 1 : 0;
            drawIcon(graphics, tile.app().icon(), tile.x() + 2, tile.y() + 2 - lift);
        }
        var unsaved = dan200.computercraft.client.gui.code.QuillWorkspace.hasUnsavedChanges(host.menu().getComputerId());
        for (var tile : drawn) {
            if (isLocked(tile.app())) {
                drawLock(graphics, tile.x() + TILE - 8, tile.y() + 1);
            } else if (unsaved && tile.app().action() == HomeApps.Action.QUILL) {
                drawUnsaved(graphics, tile.x() + TILE - 7, tile.y() + 1);
            }
        }
        for (var tile : drawn) {
            label(graphics, tile.app().name(), tile.x() + TILE / 2, tile.y() + TILE + 2, labelRoom(tile, drawn));
        }

        renderStatusBar(graphics);

        if (!host.menu().isOn()) {
            var pill = offPill();
            graphics.drawString(font, TURN_ON, pill[0] + (pill[2] - font.width(TURN_ON)) / 2, pill[1] + 2, TEXT, true);
        }
        renderBanner(graphics, layout, wallpaper);

        var openSheet = sheet;
        if (openSheet != null) {
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, SHEET_Z);
            graphics.fill(x, y, x + width, y + height, 0x5A000000);
            openSheet.render(graphics, mouseX, mouseY, partialTick);
            graphics.pose().popPose();
        }

        graphics.disableScissor();

        updateHoverTooltip(minecraft, sheet == null ? hot : null);
    }

    private void renderBanner(GuiGraphics graphics, Layout layout, HomeWallpaper wallpaper) {
        var text = Util.getMillis() < bannerUntil ? banner : null;
        if (text == null) return;

        var lines = wrap(text, width - 26, 2);
        var w = 0;
        for (var line : lines) w = Math.max(w, font.width(line));
        var h = lines.size() * 10 + 3;
        var bx = getX() + (width - w - 14) / 2;
        var by = layout.dockY() - 6 - h;

        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, BADGE_Z + 50);
        glass.panel(bx, by, w + 14, h, HomeGlass.PILL, SHEET_STYLE);
        glass.flush(graphics, wallpaper.blurred(), getX(), getY(), width, height);
        for (var i = 0; i < lines.size(); i++) {
            var line = lines.get(i);
            graphics.drawString(font, line, getX() + (width - font.width(line)) / 2, by + 2 + i * 10, TEXT, false);
        }
        graphics.pose().popPose();
    }

    private void queueTile(HomeWallpaper wallpaper, Tile tile, boolean hot, boolean down, boolean focused) {
        var lift = hot && !down ? 1 : 0;
        var bright = wallpaper.luminance(tile.x() - getX(), tile.y() - getY(), TILE, TILE) > BRIGHT;
        int tint;
        if (down) {
            tint = 0x38000000;
        } else if (bright) {
            tint = hot ? 0x1A101418 : 0x2E101418;
        } else {
            tint = hot ? 0x4DFFFFFF : tile.dock() ? 0x21FFFFFF : 0x2EFFFFFF;
        }
        glass.panel(tile.x(), tile.y() - lift, TILE, TILE, HomeGlass.TILE, new HomeGlass.Style(tint, hot ? 1.25f : 1.0f, true, false));
        if (focused) glass.outline(tile.x() - 2, tile.y() - lift - 2, TILE + 4, TILE + 4, HomeGlass.PANEL, 0xF2FFFFFF);
    }

    private static void drawIcon(GuiGraphics graphics, ItemStack stack, int x, int y) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(2, 2, 1);
        graphics.renderItem(stack, 0, 0);
        graphics.pose().popPose();
    }

    private static void drawUnsaved(GuiGraphics graphics, int x, int y) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, BADGE_Z);
        graphics.fill(x, y + 1, x + 6, y + 5, 0xFF2A2418);
        graphics.fill(x + 1, y, x + 5, y + 6, 0xFF2A2418);
        graphics.fill(x + 1, y + 1, x + 5, y + 5, 0xFFF0B43C);
        graphics.pose().popPose();
    }

    private static void drawLock(GuiGraphics graphics, int x, int y) {
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, BADGE_Z);
        graphics.fill(x - 1, y - 1, x + 8, y + 9, 0xD0202428);
        graphics.fill(x + 2, y + 1, x + 5, y + 2, 0xFFE8ECF2);
        graphics.fill(x + 1, y + 2, x + 2, y + 4, 0xFFE8ECF2);
        graphics.fill(x + 5, y + 2, x + 6, y + 4, 0xFFE8ECF2);
        graphics.fill(x, y + 4, x + 7, y + 8, 0xFFE8ECF2);
        graphics.fill(x + 3, y + 5, x + 4, y + 7, 0xFF202428);
        graphics.pose().popPose();
    }

    private int labelRoom(Tile tile, List<Tile> drawn) {
        var own = CELL_W - 3;
        var leftFree = Integer.MAX_VALUE;
        var rightFree = Integer.MAX_VALUE;
        for (var other : drawn) {
            if (other.dock() != tile.dock() || other.y() != tile.y()) continue;
            if (other.x() == tile.x() - CELL_W) leftFree = Math.max(0, (own - Math.min(own, font.width(other.app().name()))) / 2);
            if (other.x() == tile.x() + CELL_W) rightFree = Math.max(0, (own - Math.min(own, font.width(other.app().name()))) / 2);
        }
        var centre = tile.x() + TILE / 2;
        var edgeLeft = centre - (CELL_W / 2) - getX();
        var edgeRight = getX() + width - (centre + CELL_W / 2);
        if (leftFree == Integer.MAX_VALUE) leftFree = Math.max(0, edgeLeft - 1);
        if (rightFree == Integer.MAX_VALUE) rightFree = Math.max(0, edgeRight - 1);
        return own + 2 * Math.min(leftFree, rightFree);
    }

    private void label(GuiGraphics graphics, Component text, int centreX, int y, int maxWidth) {
        var string = text.getString();
        if (font.width(string) > maxWidth) string = font.plainSubstrByWidth(string, maxWidth - font.width("..")) + "..";
        softText(graphics, string, centreX - font.width(string) / 2, y, TEXT);
    }

    private void softText(GuiGraphics graphics, String text, int x, int y, int colour) {
        graphics.drawString(font, text, x - 1, y, 0x4A000000, false);
        graphics.drawString(font, text, x + 1, y, 0x4A000000, false);
        graphics.drawString(font, text, x, y - 1, 0x4A000000, false);
        graphics.drawString(font, text, x + 2, y + 1, 0x4A000000, false);
        graphics.drawString(font, text, x + 1, y + 2, 0x4A000000, false);
        graphics.drawString(font, text, x, y, colour, true);
    }

    private void renderStatusBar(GuiGraphics graphics) {
        var menu = host.menu();
        var x = getX();
        var y = getY();

        var label = menu.getLabel();
        var title = label != null ? label : Component.translatable("gui.computercraft.home.unnamed", menu.getComputerId()).getString();
        var maxTitle = menu.isOn() ? width / 2 - 10 : (width - offPill()[2]) / 2 - 12;
        if (font.width(title) > maxTitle) title = font.plainSubstrByWidth(title, maxTitle - font.width("..")) + "..";
        softText(graphics, title, x + 5, y + 3, TEXT);

        var level = Minecraft.getInstance().level;
        if (level != null && !level.dimensionType().hasFixedTime()) {
            var time = Math.floorMod(level.getDayTime(), 24000L);
            var hours = (int) ((time / 1000 + 6) % 24);
            var minutes = (int) (time % 1000 * 60 / 1000);
            var clock = (hours % 12 == 0 ? 12 : hours % 12) + ":" + (minutes < 10 ? "0" : "") + minutes;
            var cw = font.width(clock);
            softText(graphics, clock, x + width - 5 - cw, y + 3, TEXT);

            var day = time < 12500 || time >= 23500;
            var ix = x + width - 5 - cw - 9;
            if (day) {
                graphics.fill(ix, y + 4, ix + 6, y + 10, 0xFFFFE26E);
                graphics.fill(ix + 1, y + 5, ix + 5, y + 9, 0xFFFFF6C8);
            } else {
                graphics.fill(ix, y + 4, ix + 6, y + 10, 0xFFE2E8F4);
                graphics.fill(ix + 3, y + 4, ix + 6, y + 7, 0xFF8A96B0);
            }
        }
    }

    private int[] offPill() {
        var w = font.width(TURN_ON) + 16;
        return new int[]{ getX() + (width - w) / 2, getY() + 1, w, 12 };
    }

    private void updateHoverTooltip(Minecraft minecraft, @Nullable App hot) {
        if (hot != hoverApp) {
            hoverApp = hot;
            hoverSince = Util.getMillis();
        }
        if (hot == null || Util.getMillis() - hoverSince < TOOLTIP_DELAY || tracking) return;

        var lines = new ArrayList<FormattedCharSequence>();
        lines.add(hot.name().getVisualOrderText());
        lines.addAll(font.split(hot.description().copy().withStyle(ChatFormatting.GRAY), 170));
        if (isLocked(hot)) lines.addAll(font.split(LOCKED.copy().withStyle(ChatFormatting.RED), 170));
        if (minecraft.screen != null) minecraft.screen.setTooltipForNextRenderPass(lines);
    }

    private void animate(Layout layout) {
        var now = Util.getMillis();
        var dt = lastFrame == 0 ? 1 : Math.min(100, now - lastFrame) / 1000.0f;
        lastFrame = now;

        if (page >= layout.pages()) page = layout.pages() - 1;
        if (dragging) {
            var dx = dragDx;
            if ((page == 0 && dx > 0) || (page == layout.pages() - 1 && dx < 0)) dx *= 0.3;
            pageAnim = page - (float) (dx / width);
        } else {
            pageAnim += (page - pageAnim) * Math.min(1, dt * 14);
            if (Math.abs(page - pageAnim) < 0.002f) pageAnim = page;
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, DESCRIPTION);
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    private void open(App app) {
        click();
        if (isLocked(app)) {
            flash(LOCKED);
            return;
        }

        if (host.menu().isReadOnly() && app.action() == HomeApps.Action.RUN) {
            host.openQuill(app.id().substring("program:".length()));
            return;
        }

        switch (app.action()) {
            case TERMINAL -> host.showTerminal();
            case FILES -> openSheet(new FilesSheet());
            case QUILL -> host.openQuill(null);
            case PASTE -> {
                var text = host.clipboard();
                if (text.isEmpty()) {
                    flash(Component.translatable("gui.computercraft.paste_to_file.empty"));
                } else {
                    openSheet(new PasteSheet(text));
                }
            }
            case EDIT -> openSheet(new FileSheet(EDIT_TITLE, "edit", "startup.lua", f -> true));
            case PAINT -> openSheet(new FileSheet(PAINT_TITLE, "paint", "picture.nfp", f -> f.endsWith(".nfp")));
            case RUN -> host.launch(app.command());
            case SETTINGS -> openSheet(new SettingsSheet());
            case POWER -> openSheet(new PowerSheet());
            case GUIDE -> Minecraft.getInstance().setScreen(new GuideIndexScreen(Minecraft.getInstance().screen));
            case HANDBOOK -> Minecraft.getInstance().setScreen(new HandbookScreen(Minecraft.getInstance().screen));
            case SHARING -> openSheet(new SharingSheet());
        }
    }

    private void openSheet(Sheet sheet) {
        var old = this.sheet;
        this.sheet = sheet;
        returnToTerminal = false;
        if (old != null) old.closed();
        tracking = dragging = false;
        pressed = null;
    }

    private void flash(Component message) {
        banner = message;
        bannerUntil = Util.getMillis() + 2500;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!active || !visible || !isMouseOver(mouseX, mouseY)) return false;

        var openSheet = sheet;
        if (openSheet != null) {
            openSheet.mouseClicked(mouseX, mouseY, button);
            return true;
        }

        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            for (var tile : activeTiles(layout())) {
                if (tile.contains(mouseX, mouseY) && tile.app().id().startsWith("program:")) {
                    click();
                    host.openQuill(tile.app().id().substring("program:".length()));
                }
            }
            return true;
        }
        if (button != 0) return true;

        if (!host.menu().isOn()) {
            var pill = offPill();
            if (pill[0] <= mouseX && mouseX < pill[0] + pill[2] && pill[1] <= mouseY && mouseY < pill[1] + pill[3]) {
                click();
                host.actions().turnOn();
                return true;
            }
        }

        var layout = layout();
        if (layout.pages() > 1 && clickDots(layout, mouseX, mouseY)) return true;

        focus = -1;
        tracking = true;
        dragging = false;
        pressX = mouseX;
        dragDx = 0;
        pressed = null;
        if (Math.abs(pageAnim - page) < 0.05f) {
            for (var tile : activeTiles(layout)) {
                if (tile.contains(mouseX, mouseY)) pressed = tile.app();
            }
        }
        return true;
    }

    private boolean clickDots(Layout layout, double mouseX, double mouseY) {
        var dotsW = layout.pages() * 7 - 4;
        var dx = getX() + (width - dotsW) / 2;
        var dy = layout.dockY() - 6;
        if (mouseY < dy - 2 || mouseY >= dy + 5 || mouseX < dx - 2 || mouseX >= dx + dotsW + 2) return false;
        var p = (int) Math.floor((mouseX - dx + 2) / 7);
        page = Math.max(0, Math.min(layout.pages() - 1, p));
        focus = -1;
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        var openSheet = sheet;
        if (openSheet != null) return openSheet.mouseDragged();
        if (!tracking) return false;
        dragDx = mouseX - pressX;
        if (!dragging && Math.abs(dragDx) > 6 && layout().pages() > 1) {
            dragging = true;
            pressed = null;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        var openSheet = sheet;
        if (openSheet != null) return openSheet.mouseReleased();
        if (!tracking) return false;
        tracking = false;

        var layout = layout();
        if (dragging) {
            dragging = false;
            if (dragDx < -width / 6.0 && page < layout.pages() - 1) page++;
            if (dragDx > width / 6.0 && page > 0) page--;
            dragDx = 0;
            return true;
        }

        var app = pressed;
        pressed = null;
        if (app == null) return true;
        for (var tile : activeTiles(layout)) {
            if (tile.app() == app && tile.contains(mouseX, mouseY)) {
                open(app);
                break;
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (!active || !visible) return false;
        var openSheet = sheet;
        if (openSheet != null) return openSheet.scrolled(delta);

        var layout = layout();
        var now = Util.getMillis();
        if (layout.pages() <= 1 || delta == 0 || now - lastScroll < 150) return true;
        lastScroll = now;
        page = Math.max(0, Math.min(layout.pages() - 1, page + (delta < 0 ? 1 : -1)));
        focus = -1;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        var openSheet = sheet;
        if (openSheet != null) return openSheet.keyPressed(key, scancode, modifiers);

        var layout = layout();
        switch (key) {
            case GLFW.GLFW_KEY_LEFT -> {
                moveFocus(layout, -1, 0);
                return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                moveFocus(layout, 1, 0);
                return true;
            }
            case GLFW.GLFW_KEY_UP -> {
                moveFocus(layout, 0, -1);
                return true;
            }
            case GLFW.GLFW_KEY_DOWN -> {
                moveFocus(layout, 0, 1);
                return true;
            }
            case GLFW.GLFW_KEY_TAB -> {
                var tiles = activeTiles(layout);
                if (tiles.isEmpty()) return true;
                var step = Screen.hasShiftDown() ? -1 : 1;
                focus = focus < 0 ? 0 : Math.floorMod(focus + step, tiles.size());
                return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                var tiles = activeTiles(layout);
                if (focus >= 0 && focus < tiles.size()) open(tiles.get(focus).app());
                return true;
            }
            case GLFW.GLFW_KEY_SPACE -> {
                var tiles = activeTiles(layout);
                if (focus >= 0 && focus < tiles.size()) {
                    open(tiles.get(focus).app());
                    return true;
                }
            }
            default -> {
            }
        }

        if (isTypingKey(key)) return host.typeInTerminal(key, scancode, modifiers);
        return false;
    }

    private static boolean isTypingKey(int key) {
        return (key >= GLFW.GLFW_KEY_SPACE && key <= GLFW.GLFW_KEY_GRAVE_ACCENT)
            || key == GLFW.GLFW_KEY_WORLD_1 || key == GLFW.GLFW_KEY_WORLD_2
            || (key >= GLFW.GLFW_KEY_KP_0 && key <= GLFW.GLFW_KEY_KP_EQUAL && key != GLFW.GLFW_KEY_KP_ENTER)
            || key == GLFW.GLFW_KEY_BACKSPACE;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        var openSheet = sheet;
        if (openSheet != null) return openSheet.charTyped(codePoint, modifiers);
        return codePoint >= ' ' && host.typeCharInTerminal(codePoint, modifiers);
    }

    private void moveFocus(Layout layout, int dx, int dy) {
        var tiles = activeTiles(layout);
        if (tiles.isEmpty()) return;
        if (focus < 0 || focus >= tiles.size()) {
            focus = 0;
            return;
        }

        var from = tiles.get(focus);
        var fx = from.x() + TILE / 2;
        var fy = from.y() + TILE / 2;
        var best = -1;
        var bestScore = Double.MAX_VALUE;
        for (var i = 0; i < tiles.size(); i++) {
            if (i == focus) continue;
            var tile = tiles.get(i);
            var ox = tile.x() + TILE / 2 - fx;
            var oy = tile.y() + TILE / 2 - fy;
            var along = dx != 0 ? ox * dx : oy * dy;
            var across = Math.abs(dx != 0 ? oy : ox);
            if (along <= 0 || across > along * 2 + 8) continue;
            var score = along + across * 2.0;
            if (score < bestScore) {
                bestScore = score;
                best = i;
            }
        }

        if (best >= 0) {
            focus = best;
            return;
        }

        if (dx != 0 && !from.dock()) {
            var next = page + dx;
            if (next < 0 || next >= layout.pages()) return;
            var row = (from.y() - layout.gridTop()) / CELL_H;
            page = next;
            var newTiles = activeTiles(layout);
            var col = dx > 0 ? 0 : layout.cols() - 1;
            var target = -1;
            for (var i = 0; i < newTiles.size(); i++) {
                var tile = newTiles.get(i);
                if (tile.dock()) continue;
                var tileRow = (tile.y() - layout.gridTop()) / CELL_H;
                var tileCol = (tile.x() - layout.gridLeft()) / CELL_W;
                if (tileRow == row && (target < 0 || (dx > 0 ? tileCol < col : tileCol > col))) {
                    target = i;
                    col = tileCol;
                }
            }
            focus = target >= 0 ? target : 0;
        }
    }

    private final class Button {
        private int x;
        private int y;
        private int w;
        private final Component label;
        private final Runnable action;
        private final boolean primary;
        private final BooleanSupplier enabled;

        Button(Component label, boolean primary, Runnable action) {
            this(label, primary, action, () -> true);
        }

        Button(Component label, boolean primary, Runnable action, BooleanSupplier enabled) {
            this.label = label;
            this.primary = primary;
            this.action = action;
            this.enabled = enabled;
            w = Math.max(44, font.width(label) + 14);
        }

        boolean contains(double mx, double my) {
            return mx >= x && my >= y && mx < x + w && my < y + 16;
        }

        boolean isEnabled() {
            return enabled.getAsBoolean();
        }

        void queue(int mx, int my) {
            var on = isEnabled();
            var hot = on && contains(mx, my);
            int tint;
            if (!on) {
                tint = 0x14FFFFFF;
            } else if (primary) {
                tint = hot ? 0xF2F0B43C : 0xD9D99A2B;
            } else {
                tint = hot ? 0x4DFFFFFF : 0x29FFFFFF;
            }
            glass.panel(x, y, w, 16, HomeGlass.PILL, new HomeGlass.Style(tint, hot ? 1.2f : on ? 0.9f : 0.5f, false, false));
        }

        void text(GuiGraphics graphics) {
            graphics.drawString(font, label, x + (w - font.width(label)) / 2, y + 4, isEnabled() ? TEXT : TEXT_FAINT, isEnabled());
        }
    }

    private void queueSwitch(int x, int y, boolean on) {
        glass.shape(x, y, 22, 12, HomeGlass.PILL, on ? 0xE6D99A2B : 0x66000000);
        glass.outline(x, y, 22, 12, HomeGlass.PILL, 0x40FFFFFF);
        glass.shape(on ? x + 12 : x + 2, y + 2, 8, 8, HomeGlass.SMALL, 0xFFFFFFFF);
    }

    private abstract class Sheet {
        int sx;
        int sy;
        int sw;
        int sh;
        final List<Button> buttons = new ArrayList<>();
        private final long opened = Util.getMillis();
        boolean dragging;

        abstract Component title();

        abstract void layout(int areaW, int areaH);

        void queueContent(int mx, int my) {
        }

        void renderContent(GuiGraphics graphics, int mx, int my, float partialTick) {
        }

        void submit() {
        }

        boolean contentClicked(double mx, double my, int button) {
            return false;
        }

        boolean contentKey(int key, int scancode, int modifiers) {
            return false;
        }

        boolean charTyped(char c, int modifiers) {
            return false;
        }

        boolean scrolled(double delta) {
            return true;
        }

        void tick() {
        }

        void closed() {
        }

        final int buttonsHeight(int sheetWidth) {
            var rows = 1;
            var rowWidth = 0;
            for (var i = buttons.size() - 1; i >= 0; i--) {
                var w = buttons.get(i).w;
                if (rowWidth > 0 && rowWidth + 4 + w > sheetWidth - 16) {
                    rows++;
                    rowWidth = 0;
                }
                rowWidth += (rowWidth > 0 ? 4 : 0) + w;
            }
            return rows * 16 + (rows - 1) * 4;
        }

        final void placeButtons(int bottom) {
            var bx = sx + sw - 8;
            var by = bottom;
            for (var i = buttons.size() - 1; i >= 0; i--) {
                var button = buttons.get(i);
                if (bx < sx + sw - 8 && bx - button.w < sx + 8) {
                    bx = sx + sw - 8;
                    by -= 20;
                }
                bx -= button.w;
                button.x = bx;
                button.y = by;
                bx -= 4;
            }
        }

        private int slide() {
            var t = Math.min(1, (Util.getMillis() - opened) / 140.0f);
            return (int) ((1 - t) * (1 - t) * 18);
        }

        final void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            layout(width, height);
            var offset = slide();
            graphics.pose().pushPose();
            graphics.pose().translate(0, offset, 0);
            var my = mouseY - offset;

            var wallpaper = wallpaper();
            glass.panel(sx, sy, sw, sh, HomeGlass.PANEL, SHEET_STYLE);
            queueContent(mouseX, my);
            for (var button : buttons) button.queue(mouseX, my);
            glass.flush(graphics, wallpaper.blurred(), getX(), getY(), width, height);

            graphics.drawString(font, title(), sx + 9, sy + 8, TEXT, true);
            renderContent(graphics, mouseX, my, partialTick);
            for (var button : buttons) button.text(graphics);
            graphics.pose().popPose();
        }

        final void mouseClicked(double mx, double my, int button) {
            layout(width, height);
            if (mx < sx || my < sy || mx >= sx + sw || my >= sy + sh) {
                if (Util.getMillis() - opened > 400) closeSheet();
                return;
            }
            if (button == 0) {
                for (var b : buttons) {
                    if (b.contains(mx, my)) {
                        if (b.isEnabled()) {
                            click();
                            b.action.run();
                        }
                        return;
                    }
                }
            }
            contentClicked(mx, my, button);
        }

        boolean mouseDragged() {
            return true;
        }

        boolean mouseReleased() {
            dragging = false;
            return true;
        }

        final boolean keyPressed(int key, int scancode, int modifiers) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                submit();
                return true;
            }
            contentKey(key, scancode, modifiers);
            return true;
        }
    }

    private List<FormattedCharSequence> wrap(Component text, int maxWidth, int maxLines) {
        var lines = font.split(text, Math.max(20, maxWidth));
        return lines.size() > maxLines ? lines.subList(0, maxLines) : lines;
    }

    private void drawLines(GuiGraphics graphics, List<FormattedCharSequence> lines, int x, int y, int colour) {
        for (var i = 0; i < lines.size(); i++) graphics.drawString(font, lines.get(i), x, y + i * 10, colour, false);
    }

    private EditBox field(Component hint, int maxLength, String value) {
        var field = new EditBox(font, 0, 0, 10, 9, hint);
        field.setBordered(false);
        field.setMaxLength(maxLength);
        field.setTextColor(TEXT);
        field.setHint(hint.copy().withStyle(ChatFormatting.DARK_GRAY));
        field.setValue(value);
        field.setCanLoseFocus(false);
        field.setFocused(true);
        return field;
    }

    private final class FileSheet extends Sheet {
        private static final int ROW = 11;

        private final Component title;
        private final String program;
        private final EditBox field;
        private final List<String> files;
        private int rows;
        private int scroll;
        private int listY;
        private long lastClick;
        private int lastClickRow = -1;
        private @Nullable Component error;

        FileSheet(Component title, String program, String defaultName, Predicate<String> show) {
            this.title = title;
            this.program = program;
            field = field(FILE_HINT, 128, defaultName);
            field.moveCursorToEnd();
            field.setHighlightPos(0);
            var shown = new ArrayList<String>();
            for (var file : rootFiles) {
                if (show.test(file)) shown.add(file);
            }
            files = shown;
            buttons.add(new Button(CommonComponents.GUI_CANCEL, false, HomeView.this::closeSheet));
            buttons.add(new Button(OPEN, true, this::submit));
        }

        @Override
        Component title() {
            return title;
        }

        @Override
        void layout(int areaW, int areaH) {
            sw = Math.min(232, areaW - 12);
            rows = files.isEmpty() ? 0 : Math.max(0, Math.min(Math.min(5, files.size()), (areaH - 12 - 72) / ROW));
            var errorLines = error == null ? 0 : wrap(error, sw - 22, 2).size();
            sh = 19 + 16 + 4 + (rows > 0 ? rows * ROW + 4 : 0) + errorLines * 10 + (errorLines > 0 ? 2 : 0) + buttonsHeight(sw) + 9;
            sx = getX() + (areaW - sw) / 2;
            sy = getY() + Math.max(4, (areaH - sh) / 2);

            field.setX(sx + 13);
            field.setY(sy + 19 + 4);
            field.setWidth(sw - 26);
            listY = sy + 19 + 16 + 4;
            scroll = Math.max(0, Math.min(scroll, files.size() - rows));
            placeButtons(sy + sh - 16 - 8);
        }

        @Override
        void queueContent(int mx, int my) {
            glass.panel(sx + 8, sy + 19, sw - 16, 16, HomeGlass.PILL, new HomeGlass.Style(0x8C000000, 0.6f, false, false));
            for (var i = 0; i < rows; i++) {
                var index = scroll + i;
                if (index >= files.size()) break;
                var ry = listY + i * ROW;
                var selected = files.get(index).equals(field.getValue().strip());
                var hot = mx >= sx + 8 && mx < sx + sw - 8 && my >= ry && my < ry + ROW;
                if (selected) {
                    glass.shape(sx + 8, ry, sw - 16, ROW, HomeGlass.SMALL, 0x4DF0B43C);
                } else if (hot) {
                    glass.shape(sx + 8, ry, sw - 16, ROW, HomeGlass.SMALL, 0x26FFFFFF);
                }
            }
        }

        @Override
        void renderContent(GuiGraphics graphics, int mx, int my, float partialTick) {
            if (field.getValue().isEmpty()) graphics.drawString(font, FILE_HINT, field.getX(), field.getY(), TEXT_FAINT, false);
            field.render(graphics, mx, my, partialTick);
            for (var i = 0; i < rows; i++) {
                var index = scroll + i;
                if (index >= files.size()) break;
                var name = files.get(index);
                var selected = name.equals(field.getValue().strip());
                var shown = font.width(name) > sw - 26 ? font.plainSubstrByWidth(name, sw - 26 - font.width("..")) + ".." : name;
                graphics.drawString(font, shown, sx + 13, listY + i * ROW + 2, selected ? TEXT : TEXT_DIM, false);
            }
            if (rows > 0 && files.size() > rows) {
                var trackH = rows * ROW;
                var barH = Math.max(6, trackH * rows / files.size());
                var barY = listY + (trackH - barH) * scroll / Math.max(1, files.size() - rows);
                graphics.fill(sx + sw - 11, barY, sx + sw - 9, barY + barH, 0x80FFFFFF);
            }
            var errorText = error;
            if (errorText != null) {
                var lines = wrap(errorText, sw - 22, 2);
                drawLines(graphics, lines, sx + 11, sy + sh - 9 - buttonsHeight(sw) - 2 - lines.size() * 10, TEXT_ERROR);
            }
        }

        @Override
        boolean contentClicked(double mx, double my, int button) {
            if (field.mouseClicked(mx, my, button)) return true;
            if (mx < sx + 8 || mx >= sx + sw - 8 || my < listY || my >= listY + rows * ROW) return false;

            var row = (int) ((my - listY) / ROW);
            var index = scroll + row;
            if (index < 0 || index >= files.size()) return false;
            field.setValue(files.get(index));
            field.moveCursorToEnd();
            error = null;

            var now = Util.getMillis();
            if (lastClickRow == index && now - lastClick < 400) submit();
            lastClick = now;
            lastClickRow = index;
            return true;
        }

        @Override
        boolean contentKey(int key, int scancode, int modifiers) {
            error = null;
            return field.keyPressed(key, scancode, modifiers);
        }

        @Override
        boolean charTyped(char c, int modifiers) {
            error = null;
            return field.charTyped(c, modifiers);
        }

        @Override
        boolean scrolled(double delta) {
            if (files.size() > rows) scroll = Math.max(0, Math.min(files.size() - rows, scroll + (delta < 0 ? 1 : -1)));
            return true;
        }

        @Override
        void tick() {
            field.tick();
        }

        @Override
        void submit() {
            var name = field.getValue().strip();
            if (name.isEmpty()) {
                error = NO_NAME;
                return;
            }
            if (name.indexOf('"') >= 0) {
                error = BAD_NAME;
                return;
            }
            var path = name.startsWith("/") ? name : "/" + name;
            closeSheet();
            host.launch(program + " " + HomeApps.quote(path));
        }
    }

    private final class SettingsSheet extends Sheet {
        private final @Nullable EditBox name;
        private final @Nullable Button save;
        private long savedAt;
        private int toggleX;
        private int toggleY;
        private int nameH;
        private List<FormattedCharSequence> toggleLines = List.of();

        SettingsSheet() {
            var menu = host.menu();
            if (menu.canManage()) {
                var label = menu.getLabel();
                name = field(NAME_HINT, 32, label == null ? "" : label);
                name.moveCursorToEnd();
                save = new Button(SAVE, false, this::submit);
            } else {
                name = null;
                save = null;
            }
            buttons.add(new Button(CommonComponents.GUI_DONE, true, HomeView.this::closeSheet));
        }

        @Override
        Component title() {
            return SETTINGS_TITLE;
        }

        @Override
        void layout(int areaW, int areaH) {
            sw = Math.min(232, areaW - 12);
            toggleX = sx + sw - 8 - 22;
            toggleLines = wrap(START_ON_HOME, toggleX - 6 - (sx + 9), 2);
            nameH = name != null ? 16 : 10 + wrap(NOT_OWNER, sw - 18, 2).size() * 10;
            sh = 19 + nameH + 8 + Math.max(12, toggleLines.size() * 10) + 8 + 10 + 6 + buttonsHeight(sw) + 9;
            sx = getX() + (areaW - sw) / 2;
            sy = getY() + Math.max(4, (areaH - sh) / 2);

            if (name != null && save != null) {
                save.x = sx + sw - 8 - save.w;
                save.y = sy + 19;
                name.setX(sx + 13);
                name.setY(sy + 19 + 4);
                name.setWidth(save.x - 4 - 5 - (sx + 13));
            }
            toggleX = sx + sw - 8 - 22;
            toggleY = sy + 19 + nameH + 8;
            placeButtons(sy + sh - 16 - 8);
        }

        @Override
        void queueContent(int mx, int my) {
            if (name != null && save != null) {
                glass.panel(sx + 8, sy + 19, save.x - 4 - (sx + 8), 16, HomeGlass.PILL, new HomeGlass.Style(0x8C000000, 0.6f, false, false));
                save.queue(mx, my);
            }

            queueSwitch(toggleX, toggleY, HomePreferences.startOnHome());
        }

        @Override
        void renderContent(GuiGraphics graphics, int mx, int my, float partialTick) {
            var menu = host.menu();
            if (name != null && save != null) {
                if (name.getValue().isEmpty()) graphics.drawString(font, NAME_HINT, name.getX(), name.getY(), TEXT_FAINT, false);
                name.render(graphics, mx, my, partialTick);
                save.text(graphics);
                if (Util.getMillis() - savedAt < 2000) {
                    graphics.drawString(font, SAVED, sx + 9, sy + sh - 16 - 8 + 4, TEXT_FAINT, false);
                }
            } else {
                var label = menu.getLabel();
                var text = label != null ? label : Component.translatable("gui.computercraft.home.unnamed", menu.getComputerId()).getString();
                graphics.drawString(font, text, sx + 9, sy + 19 + 1, TEXT, false);
                drawLines(graphics, wrap(NOT_OWNER, sw - 18, 2), sx + 9, sy + 19 + 11, TEXT_FAINT);
            }

            drawLines(graphics, toggleLines, sx + 9, toggleY + 2, TEXT_DIM);

            var info = Component.translatable("gui.computercraft.home.settings.id", menu.getComputerId()).getString()
                + "   " + menu.getDisplayStack().getItem().getDescription().getString();
            if (menu.getDisplayStack().isEmpty()) {
                info = Component.translatable("gui.computercraft.home.settings.id", menu.getComputerId()).getString();
            }
            if (font.width(info) > sw - 18) info = font.plainSubstrByWidth(info, sw - 18 - font.width("..")) + "..";
            graphics.drawString(font, info, sx + 9, toggleY + Math.max(12, toggleLines.size() * 10) + 8, TEXT_FAINT, false);
        }

        @Override
        boolean contentClicked(double mx, double my, int button) {
            if (save != null && save.contains(mx, my)) {
                click();
                submit();
                return true;
            }
            if (name != null && name.mouseClicked(mx, my, button)) return true;
            if (mx >= sx + 8 && mx < sx + sw - 8 && my >= toggleY - 2 && my < toggleY + Math.max(14, toggleLines.size() * 10 + 2)) {
                click();
                HomePreferences.setStartOnHome(!HomePreferences.startOnHome());
                return true;
            }
            return false;
        }

        @Override
        boolean contentKey(int key, int scancode, int modifiers) {
            return name != null && name.keyPressed(key, scancode, modifiers);
        }

        @Override
        boolean charTyped(char c, int modifiers) {
            return name != null && name.charTyped(c, modifiers);
        }

        @Override
        void tick() {
            if (name != null) name.tick();
        }

        @Override
        void submit() {
            if (name == null) {
                closeSheet();
                return;
            }
            var value = name.getValue().strip();
            host.rename(value.isEmpty() ? null : value);
            savedAt = Util.getMillis();
        }
    }

    private final class PowerSheet extends Sheet {
        private final boolean wasOn;

        PowerSheet() {
            wasOn = host.menu().isOn();
            buttons.add(new Button(CommonComponents.GUI_CANCEL, false, HomeView.this::closeSheet));
            if (wasOn) {
                buttons.add(new Button(RESTART, false, () -> {
                    closeSheet();
                    host.actions().reboot();
                }));
                buttons.add(new Button(SHUT_DOWN, true, () -> {
                    closeSheet();
                    host.actions().shutdown();
                }));
            } else {
                buttons.add(new Button(POWER_ON, true, () -> {
                    closeSheet();
                    host.actions().turnOn();
                }));
            }
        }

        @Override
        Component title() {
            return POWER_TITLE;
        }

        @Override
        void layout(int areaW, int areaH) {
            var buttonsW = 16 - 4;
            for (var button : buttons) buttonsW += button.w + 4;
            sw = Math.min(areaW - 12, Math.max(160, buttonsW));
            sh = 19 + 12 + 6 + buttonsHeight(sw) + 9;
            sx = getX() + (areaW - sw) / 2;
            sy = getY() + Math.max(4, (areaH - sh) / 2);
            placeButtons(sy + sh - 16 - 8);
        }

        @Override
        void renderContent(GuiGraphics graphics, int mx, int my, float partialTick) {
            graphics.drawString(font, wasOn ? POWER_IS_ON : POWER_IS_OFF, sx + 9, sy + 20, TEXT_DIM, false);
        }

        @Override
        void submit() {
            buttons.get(buttons.size() - 1).action.run();
        }
    }

    private final class PasteSheet extends Sheet {
        private final String text;
        private final Component summary;
        private final EditBox field;
        private boolean exact = PasteToFileScreen.lastExact();
        private @Nullable Component error;
        private boolean saving;
        private boolean abandoned;
        private int switchY;
        private List<FormattedCharSequence> switchLines = List.of();

        private @Nullable String replacePath;
        private byte @Nullable [] replaceData;
        private @Nullable Component replaceMessage;

        PasteSheet(String text) {
            this.text = PasteToFileScreen.normaliseLineEndings(text);
            summary = PasteToFileScreen.summary(this.text);
            field = field(FILE_HINT, ServerTransfers.MAX_PATH, PasteToFileScreen.lastPath());
            field.moveCursorToEnd();
            field.setHighlightPos(0);
            showPasteButtons();
        }

        private void showPasteButtons() {
            buttons.clear();
            buttons.add(new Button(CommonComponents.GUI_CANCEL, false, HomeView.this::closeSheet));
            buttons.add(new Button(PASTE, true, this::submit, () -> !saving));
        }

        @Override
        Component title() {
            return replacePath != null ? REPLACE_TITLE : PASTE_TITLE;
        }

        @Override
        void layout(int areaW, int areaH) {
            sw = Math.min(232, areaW - 12);
            var errorLines = error == null ? 0 : wrap(error, sw - 22, 2).size();
            if (replacePath != null) {
                var lines = replaceLines().size();
                sh = 19 + lines * 10 + 6 + buttonsHeight(sw) + 9;
            } else {
                switchLines = wrap(PASTE_EXACT, sw - 9 - 30 - 6 - 9, 2);
                var switchH = Math.max(12, switchLines.size() * 10);
                sh = 19 + 12 + 16 + 8 + switchH + 6 + (errorLines > 0 || saving ? 10 : 0) + buttonsHeight(sw) + 9;
            }
            sx = getX() + (areaW - sw) / 2;
            sy = getY() + Math.max(4, (areaH - sh) / 2);

            field.setX(sx + 13);
            field.setY(sy + 31 + 4);
            field.setWidth(sw - 26);
            switchY = sy + 31 + 16 + 8;
            placeButtons(sy + sh - 16 - 8);
        }

        private List<FormattedCharSequence> replaceLines() {
            var message = replaceMessage != null ? replaceMessage : Component.empty();
            var lines = new ArrayList<>(wrap(message, sw - 18, 2));
            lines.addAll(wrap(REPLACE_QUESTION, sw - 18, 1));
            return lines;
        }

        @Override
        void queueContent(int mx, int my) {
            if (replacePath != null) return;
            glass.panel(sx + 8, sy + 31, sw - 16, 16, HomeGlass.PILL, new HomeGlass.Style(0x8C000000, 0.6f, false, false));
            queueSwitch(sx + sw - 8 - 22, switchY, exact);
        }

        @Override
        void renderContent(GuiGraphics graphics, int mx, int my, float partialTick) {
            if (replacePath != null) {
                drawLines(graphics, replaceLines(), sx + 9, sy + 20, TEXT_DIM);
                return;
            }

            graphics.drawString(font, summary, sx + 9, sy + 19, TEXT_FAINT, false);
            if (field.getValue().isEmpty()) graphics.drawString(font, FILE_HINT, field.getX(), field.getY(), TEXT_FAINT, false);
            field.render(graphics, mx, my, partialTick);
            drawLines(graphics, switchLines, sx + 9, switchY + 2, TEXT_DIM);

            var line = saving ? SAVING : error;
            if (line != null) {
                var lines = wrap(line, sw - 22, 2);
                drawLines(graphics, lines, sx + 9, sy + sh - 9 - buttonsHeight(sw) - 2 - lines.size() * 10, saving ? TEXT_FAINT : TEXT_ERROR);
            }
        }

        @Override
        boolean contentClicked(double mx, double my, int button) {
            if (replacePath != null) return false;
            if (field.mouseClicked(mx, my, button)) return true;
            if (mx >= sx + 8 && mx < sx + sw - 8 && my >= switchY - 2 && my < switchY + Math.max(14, switchLines.size() * 10 + 2)) {
                click();
                exact = !exact;
                return true;
            }
            return false;
        }

        @Override
        boolean contentKey(int key, int scancode, int modifiers) {
            if (replacePath != null) return false;
            error = null;
            return field.keyPressed(key, scancode, modifiers);
        }

        @Override
        boolean charTyped(char c, int modifiers) {
            if (replacePath != null) return false;
            error = null;
            return field.charTyped(c, modifiers);
        }

        @Override
        void tick() {
            field.tick();
        }

        @Override
        void submit() {
            if (saving) return;
            var path = replacePath;
            var data = replaceData;
            if (path != null && data != null) {
                write(path, data, true);
                return;
            }

            var name = field.getValue().strip();
            if (name.isEmpty()) {
                error = NO_NAME;
                return;
            }
            PasteToFileScreen.remember(name, exact);
            write(name, PasteToFileScreen.encode(text, exact), false);
        }

        private void write(String path, byte[] data, boolean overwrite) {
            saving = true;
            error = null;
            host.writeFile(path, data, overwrite, result -> onResult(path, data, result));
        }

        private void onResult(String path, byte[] data, ClientTransfers.Result result) {
            if (abandoned) return;
            if (sheet != this) {
                host.onWriteResult(path, data, result);
                return;
            }

            saving = false;
            if (result.status() == TransferStatus.DONE) {
                closeSheet();
                host.toast(PASTE_TITLE, result.message());
            } else if (result.status() == TransferStatus.EXISTS) {
                replacePath = path;
                replaceData = data;
                replaceMessage = result.message();
                buttons.clear();
                buttons.add(new Button(CommonComponents.GUI_CANCEL, false, HomeView.this::closeSheet));
                buttons.add(new Button(REPLACE, true, this::submit, () -> !saving));
            } else {
                if (replacePath != null) {
                    replacePath = null;
                    replaceData = null;
                    replaceMessage = null;
                    showPasteButtons();
                }
                error = result.message() != null ? result.message() : FAILED;
            }
        }

        @Override
        void closed() {
            if (saving) {
                abandoned = true;
                host.cancelTransfer();
            }
        }
    }

    private final class SharingSheet extends Sheet {
        private static final int ROW = 12;
        private static final long MESSAGE_MS = 4000;

        private SharingStateClientMessage.@Nullable State state;
        private final EditBox password;
        private final Button set;
        private boolean adding;
        private int scroll;
        private int rows;
        private int listY;
        private int switchY;
        private int fieldY;
        private int infoY;
        private List<FormattedCharSequence> switchLines = List.of();
        private List<FormattedCharSequence> info = List.of();
        private List<FormattedCharSequence> addHelp = List.of();
        private @Nullable Component message;
        private boolean messageError;
        private long messageAt;

        SharingSheet() {
            password = field(SHARING_PASSWORD_HINT, ComputerSharing.MAX_PASSWORD, "");
            set = new Button(SHARING_SET, false, this::setPassword, () -> !password.getValue().isEmpty());
            showButtons();
            send(SharingUpdateServerMessage.Action.GET, "");
        }

        private void send(SharingUpdateServerMessage.Action action, String value) {
            ClientNetworking.sendToServer(new SharingUpdateServerMessage(host.menu(), action, value));
        }

        void update(SharingStateClientMessage.State state) {
            this.state = state;
            var text = state.message();
            if (text != null) {
                message = text;
                messageError = state.error();
                messageAt = Util.getMillis();
            }
            showButtons();
        }

        private void showButtons() {
            buttons.clear();
            if (adding) {
                buttons.add(new Button(CommonComponents.GUI_BACK, true, () -> showAdding(false)));
                return;
            }
            var current = state;
            if (current != null && current.hasPassword()) {
                buttons.add(new Button(SHARING_REMOVE_PASSWORD, false, () -> send(SharingUpdateServerMessage.Action.SET_PASSWORD, "")));
            }
            buttons.add(new Button(SHARING_ADD, false, () -> {
                showAdding(true);
                send(SharingUpdateServerMessage.Action.GET, "");
            }));
            buttons.add(new Button(CommonComponents.GUI_DONE, true, HomeView.this::closeSheet));
        }

        private void showAdding(boolean adding) {
            this.adding = adding;
            scroll = 0;
            showButtons();
        }

        private void setPassword() {
            var value = password.getValue();
            if (value.isEmpty()) return;
            send(SharingUpdateServerMessage.Action.SET_PASSWORD, value);
            password.setValue("");
        }

        private List<SharingStateClientMessage.Person> people() {
            var current = state;
            if (current == null) return List.of();
            return adding ? current.others() : current.friends();
        }

        private boolean showingMessage() {
            return message != null && Util.getMillis() - messageAt < MESSAGE_MS;
        }

        private Component infoText() {
            var shown = message;
            if (shown != null && showingMessage()) return shown;
            var current = state;
            if (current == null) return SHARING_LOADING;
            return current.hasPassword() ? Component.translatable("gui.computercraft.sharing.has_password", current.viewers()) : SHARING_NO_PASSWORD;
        }

        @Override
        Component title() {
            return adding ? SHARING_ADD_TITLE : SHARING_TITLE;
        }

        @Override
        void layout(int areaW, int areaH) {
            sw = Math.min(280, areaW - 12);
            sh = areaH - (STATUS_H + 1) - 6;
            sx = getX() + (areaW - sw) / 2;
            sy = getY() + STATUS_H + 1;
            var listBottom = sy + sh - 9 - buttonsHeight(sw) - 4;

            if (adding) {
                addHelp = wrap(SHARING_ADD_HELP, sw - 18, 3);
                listY = sy + 20 + addHelp.size() * 10 + 4;
            } else {
                switchY = sy + 21;
                switchLines = wrap(SHARING_OPEN, sw - 18 - 28, 2);
                fieldY = switchY + Math.max(12, switchLines.size() * 10) + 6;
                set.x = sx + sw - 8 - set.w;
                set.y = fieldY;
                password.setX(sx + 13);
                password.setY(fieldY + 4);
                password.setWidth(set.x - 4 - 5 - (sx + 13));
                infoY = fieldY + 16 + 4;
                info = wrap(infoText(), sw - 18, 2);
                listY = infoY + Math.max(1, info.size()) * 10 + 6 + 11;
            }
            rows = Math.max(0, (listBottom - listY) / ROW);
            scroll = Math.max(0, Math.min(scroll, people().size() - rows));
            placeButtons(sy + sh - 16 - 8);
        }

        @Override
        void queueContent(int mx, int my) {
            if (!adding) {
                var current = state;
                queueSwitch(sx + sw - 8 - 22, switchY, current != null && current.open());
                glass.panel(sx + 8, fieldY, set.x - 4 - (sx + 8), 16, HomeGlass.PILL, new HomeGlass.Style(0x8C000000, 0.6f, false, false));
                set.queue(mx, my);
            }
            if (rows <= 0) return;
            glass.shape(sx + 6, listY - 2, sw - 12, rows * ROW + 4, HomeGlass.SMALL, 0x40000000);
            var list = people();
            for (var i = 0; i < rows; i++) {
                var index = scroll + i;
                if (index >= list.size()) break;
                var ry = listY + i * ROW;
                if (mx >= sx + 6 && mx < sx + sw - 6 && my >= ry && my < ry + ROW) {
                    glass.shape(sx + 7, ry, sw - 14, ROW, HomeGlass.SMALL, 0x26FFFFFF);
                }
            }
        }

        @Override
        void renderContent(GuiGraphics graphics, int mx, int my, float partialTick) {
            if (adding) {
                drawLines(graphics, addHelp, sx + 9, sy + 20, TEXT_DIM);
            } else {
                drawLines(graphics, switchLines, sx + 9, switchY + 2, TEXT_DIM);
                if (password.getValue().isEmpty()) graphics.drawString(font, SHARING_PASSWORD_HINT, password.getX(), password.getY(), TEXT_FAINT, false);
                password.render(graphics, mx, my, partialTick);
                set.text(graphics);
                var colour = showingMessage() ? (messageError ? TEXT_ERROR : TEXT) : TEXT_FAINT;
                drawLines(graphics, info, sx + 9, infoY, colour);
                if (rows > 0) graphics.drawString(font, SHARING_FRIENDS, sx + 9, listY - 13, TEXT, false);
            }
            if (rows <= 0) return;

            var list = people();
            var remove = SHARING_REMOVE.getString();
            var removeW = font.width(remove);
            for (var i = 0; i < rows; i++) {
                var index = scroll + i;
                if (index >= list.size()) break;
                var person = list.get(index);
                var ry = listY + i * ROW + 2;
                var room = sw - 22;
                if (!adding) {
                    var hot = mx >= sx + sw - 13 - removeW && mx < sx + sw - 6 && my >= ry - 2 && my < ry - 2 + ROW;
                    graphics.drawString(font, remove, sx + sw - 11 - removeW, ry, hot ? TEXT_ERROR : TEXT_FAINT, false);
                    room -= removeW + 8;
                }
                var name = person.online() || adding ? person.name() : Component.translatable("gui.computercraft.sharing.friend.away", person.name()).getString();
                if (font.width(name) > room) name = font.plainSubstrByWidth(name, room - font.width("..")) + "..";
                graphics.drawString(font, name, sx + 11, ry, person.online() ? TEXT : TEXT_FAINT, false);
            }

            if (list.isEmpty() && state != null) {
                drawLines(graphics, wrap(adding ? SHARING_ADD_NONE : SHARING_NO_FRIENDS, sw - 22, Math.max(1, rows)), sx + 11, listY + 2, TEXT_FAINT);
            }
            if (list.size() > rows) {
                var trackH = rows * ROW;
                var barH = Math.max(6, trackH * rows / list.size());
                var barY = listY + (trackH - barH) * scroll / Math.max(1, list.size() - rows);
                graphics.fill(sx + sw - 9, barY, sx + sw - 7, barY + barH, 0x80FFFFFF);
            }
        }

        @Override
        boolean contentClicked(double mx, double my, int button) {
            if (!adding) {
                if (set.contains(mx, my)) {
                    if (set.isEnabled()) {
                        click();
                        setPassword();
                    }
                    return true;
                }
                if (password.mouseClicked(mx, my, button)) return true;
                if (mx >= sx + 8 && mx < sx + sw - 8 && my >= switchY - 2 && my < switchY + Math.max(14, switchLines.size() * 10 + 2)) {
                    var current = state;
                    if (current != null) {
                        click();
                        send(SharingUpdateServerMessage.Action.SET_OPEN, Boolean.toString(!current.open()));
                    }
                    return true;
                }
            }
            if (rows <= 0 || mx < sx + 6 || mx >= sx + sw - 6 || my < listY || my >= listY + rows * ROW) return false;

            var list = people();
            var index = scroll + (int) ((my - listY) / ROW);
            if (index < 0 || index >= list.size()) return false;
            var person = list.get(index);
            if (adding) {
                click();
                send(SharingUpdateServerMessage.Action.ADD_FRIEND, person.id().toString());
                showAdding(false);
            } else if (mx >= sx + sw - 13 - font.width(SHARING_REMOVE.getString())) {
                click();
                send(SharingUpdateServerMessage.Action.REMOVE_FRIEND, person.id().toString());
            }
            return true;
        }

        @Override
        boolean contentKey(int key, int scancode, int modifiers) {
            return !adding && password.keyPressed(key, scancode, modifiers);
        }

        @Override
        boolean charTyped(char c, int modifiers) {
            return !adding && password.charTyped(c, modifiers);
        }

        @Override
        boolean scrolled(double delta) {
            var size = people().size();
            if (size > rows) scroll = Math.max(0, Math.min(size - rows, scroll + (delta < 0 ? 1 : -1)));
            return true;
        }

        @Override
        void tick() {
            password.tick();
        }

        @Override
        void submit() {
            if (!adding) setPassword();
        }
    }

    private final class FilesSheet extends Sheet {
        private static final int ROW = 11;

        private String path = "";
        private List<ComputerFiles.Entry> entries = List.of();
        private boolean loading = true;
        private int selected = -1;
        private int scroll;
        private int rows;
        private int listY;
        private @Nullable Component status;
        private long lastClick;
        private int lastClickRow = -1;
        private final Deque<Path> imports = new ArrayDeque<>();

        private @Nullable String replacePath;
        private byte @Nullable [] replaceData;
        private @Nullable Component replaceMessage;
        private boolean writing;
        private boolean abandoned;

        FilesSheet() {
            showBrowseButtons();
            request("");
        }

        private void showBrowseButtons() {
            buttons.clear();
            if (!host.menu().isReadOnly()) buttons.add(new Button(FILES_IMPORT, false, this::pickImport, () -> !writing));
            buttons.add(new Button(FILES_EXPORT, false, this::exportSelected, this::canExport));
            buttons.add(new Button(FILES_FOLDER, false, host::openExportFolder));
            buttons.add(new Button(CommonComponents.GUI_DONE, true, HomeView.this::closeSheet));
        }

        private boolean canExport() {
            var entry = selectedEntry();
            return entry != null && !entry.directory();
        }

        private void request(String newPath) {
            loading = true;
            host.listFiles(newPath, this::onList);
        }

        private void onList(String listed, List<ComputerFiles.Entry> list, @Nullable Component error) {
            loading = false;
            if (error != null) {
                status = error;
                return;
            }
            var changedFolder = !listed.equals(path);
            path = listed;
            var sorted = new ArrayList<>(list);
            sorted.sort(Comparator.comparing((ComputerFiles.Entry e) -> !e.directory()).thenComparing(e -> e.name(), String.CASE_INSENSITIVE_ORDER));
            entries = sorted;
            if (changedFolder) {
                selected = -1;
                scroll = 0;
            } else if (selected >= rowCount()) {
                selected = rowCount() - 1;
            }
        }

        private int rowCount() {
            return entries.size() + (path.isEmpty() ? 0 : 1);
        }

        private boolean isUpRow(int row) {
            return !path.isEmpty() && row == 0;
        }

        private ComputerFiles.@Nullable Entry entryAt(int row) {
            var index = row - (path.isEmpty() ? 0 : 1);
            return index >= 0 && index < entries.size() ? entries.get(index) : null;
        }

        private ComputerFiles.@Nullable Entry selectedEntry() {
            return selected >= 0 ? entryAt(selected) : null;
        }

        private String child(String name) {
            return path.isEmpty() ? name : path + "/" + name;
        }

        @Override
        Component title() {
            return replacePath != null ? REPLACE_TITLE : FILES_TITLE;
        }

        @Override
        void layout(int areaW, int areaH) {
            sw = Math.min(300, areaW - 12);
            sh = areaH - (STATUS_H + 1) - 6;
            sx = getX() + (areaW - sw) / 2;
            sy = getY() + STATUS_H + 1;

            listY = sy + 21;
            var listBottom = sy + sh - 9 - buttonsHeight(sw) - 4 - 11;
            rows = Math.max(1, (listBottom - listY) / ROW);
            scroll = Math.max(0, Math.min(scroll, rowCount() - rows));
            placeButtons(sy + sh - 16 - 8);
        }

        @Override
        void queueContent(int mx, int my) {
            if (replacePath != null) return;
            glass.shape(sx + 6, listY - 2, sw - 12, rows * ROW + 4, HomeGlass.SMALL, 0x40000000);
            for (var i = 0; i < rows; i++) {
                var row = scroll + i;
                if (row >= rowCount()) break;
                var ry = listY + i * ROW;
                var hot = mx >= sx + 6 && mx < sx + sw - 6 && my >= ry && my < ry + ROW;
                if (row == selected) {
                    glass.shape(sx + 7, ry, sw - 14, ROW, HomeGlass.SMALL, 0x59F0B43C);
                } else if (hot) {
                    glass.shape(sx + 7, ry, sw - 14, ROW, HomeGlass.SMALL, 0x26FFFFFF);
                }
            }
        }

        @Override
        void renderContent(GuiGraphics graphics, int mx, int my, float partialTick) {
            if (replacePath != null) {
                var message = replaceMessage != null ? replaceMessage : Component.empty();
                var lines = new ArrayList<>(wrap(message, sw - 18, 2));
                lines.addAll(wrap(REPLACE_QUESTION, sw - 18, 1));
                drawLines(graphics, lines, sx + 9, sy + 20, TEXT_DIM);
                return;
            }

            var titleW = font.width(FILES_TITLE);
            var where = "/" + path;
            var room = sw - 18 - titleW - 8;
            if (font.width(where) > room) where = ".." + font.plainSubstrByWidth(new StringBuilder(where).reverse().toString(), room - font.width("..")).transform(t -> new StringBuilder(t).reverse().toString());
            graphics.drawString(font, where, sx + 9 + titleW + 8, sy + 8, TEXT_FAINT, false);

            for (var i = 0; i < rows; i++) {
                var row = scroll + i;
                if (row >= rowCount()) break;
                var ry = listY + i * ROW + 2;
                if (isUpRow(row)) {
                    graphics.drawString(font, "..", sx + 11, ry, 0x99CCFF, false);
                    continue;
                }
                var entry = entryAt(row);
                if (entry == null) continue;

                var size = entry.directory() ? "" : PasteToFileScreen.formatSize(entry.size());
                var nameRoom = sw - 26 - (size.isEmpty() ? 0 : font.width(size) + 8);
                var name = entry.directory() ? entry.name() + "/" : entry.name();
                if (font.width(name) > nameRoom) name = font.plainSubstrByWidth(name, nameRoom - font.width("..")) + "..";
                graphics.drawString(font, name, sx + 11, ry, entry.directory() ? 0x99CCFF : TEXT, false);
                if (!size.isEmpty()) graphics.drawString(font, size, sx + sw - 11 - font.width(size), ry, TEXT_FAINT, false);
            }

            if (rowCount() > rows) {
                var trackH = rows * ROW;
                var barH = Math.max(6, trackH * rows / rowCount());
                var barY = listY + (trackH - barH) * scroll / Math.max(1, rowCount() - rows);
                graphics.fill(sx + sw - 9, barY, sx + sw - 7, barY + barH, 0x80FFFFFF);
            }

            Component line;
            if (status != null) {
                line = status;
            } else if (loading) {
                line = FILES_LOADING;
            } else if (entries.isEmpty()) {
                line = FILES_EMPTY;
            } else {
                line = selectedEntry() != null ? FILES_HELP : FILES_DROP;
            }
            var text = line.getString();
            if (font.width(text) > sw - 18) text = font.plainSubstrByWidth(text, sw - 18 - font.width("..")) + "..";
            graphics.drawString(font, text, sx + 9, listY + rows * ROW + 4, status != null ? TEXT_DIM : TEXT_FAINT, false);
        }

        @Override
        boolean contentClicked(double mx, double my, int button) {
            if (replacePath != null) return false;
            if (mx < sx + 6 || mx >= sx + sw - 6 || my < listY || my >= listY + rows * ROW) return false;

            var row = scroll + (int) ((my - listY) / ROW);
            if (row >= rowCount()) return false;
            selected = row;

            var now = Util.getMillis();
            if (button == 0 && lastClickRow == row && now - lastClick < 400) {
                openRow(row);
                lastClickRow = -1;
            } else {
                lastClick = now;
                lastClickRow = row;
            }
            return true;
        }

        private void openRow(int row) {
            if (isUpRow(row)) {
                goUp();
                return;
            }
            var entry = entryAt(row);
            if (entry == null) return;
            if (entry.directory()) {
                status = null;
                request(child(entry.name()));
            } else {
                var paint = entry.name().endsWith(".nfp") && host.menu().getFamily() != ComputerFamily.NORMAL;
                returnToTerminal = false;
                closeSheet();
                if (paint) {
                    host.launch("paint " + HomeApps.quote("/" + child(entry.name())));
                } else {
                    host.openQuill(child(entry.name()));
                }
            }
        }

        private void goUp() {
            if (path.isEmpty()) return;
            var slash = path.lastIndexOf('/');
            status = null;
            request(slash < 0 ? "" : path.substring(0, slash));
        }

        @Override
        boolean contentKey(int key, int scancode, int modifiers) {
            if (replacePath != null) return false;
            switch (key) {
                case GLFW.GLFW_KEY_UP -> select(selected <= 0 ? 0 : selected - 1);
                case GLFW.GLFW_KEY_DOWN -> select(Math.min(rowCount() - 1, selected + 1));
                case GLFW.GLFW_KEY_BACKSPACE -> goUp();
                default -> {
                    return false;
                }
            }
            return true;
        }

        private void select(int row) {
            if (rowCount() == 0) return;
            selected = Math.max(0, row);
            if (selected < scroll) scroll = selected;
            if (selected >= scroll + rows) scroll = selected - rows + 1;
        }

        @Override
        boolean scrolled(double delta) {
            if (rowCount() > rows) scroll = Math.max(0, Math.min(rowCount() - rows, scroll + (delta < 0 ? 1 : -1)));
            return true;
        }

        @Override
        void submit() {
            if (replacePath != null) {
                replace();
            } else if (selected >= 0) {
                openRow(selected);
            }
        }

        @Override
        void closed() {
            imports.clear();
            if (writing) {
                abandoned = true;
                host.cancelTransfer();
            }
        }

        private void exportSelected() {
            var entry = selectedEntry();
            if (entry == null || entry.directory()) return;
            if (host.isExporting()) {
                status = FILES_BUSY;
                return;
            }
            var file = child(entry.name());
            status = Component.translatable("gui.computercraft.files.exporting", "/" + file);
            host.exportFile(file, outcome -> status = outcome.message());
        }

        private void pickImport() {
            var result = TinyFileDialogs.tinyfd_openFileDialog(FILES_IMPORT.getString(), null, null, null, true);
            if (result == null || result.isEmpty()) return;
            var files = new ArrayList<Path>();
            for (var file : result.split("\\|", -1)) {
                if (!file.isEmpty()) files.add(Path.of(file));
            }
            importFiles(files);
        }

        void importFiles(List<Path> files) {
            for (var file : files) {
                if (Files.isRegularFile(file)) imports.add(file);
            }
            if (!writing && replacePath == null) importNext();
        }

        private void importNext() {
            while (true) {
                var file = imports.poll();
                if (file == null) {
                    request(path);
                    return;
                }

                byte[] data;
                try {
                    var size = Files.size(file);
                    var limit = host.menu().getUploadMaxSize();
                    if (size > limit) {
                        status = Component.translatable("gui.computercraft.transfer.too_large", limit);
                        continue;
                    }
                    data = Files.readAllBytes(file);
                } catch (IOException e) {
                    status = Component.literal(String.valueOf(e.getMessage()));
                    continue;
                }

                var name = file.getFileName();
                var target = child(name == null ? "imported" : name.toString());
                status = Component.translatable("gui.computercraft.files.importing", "/" + target);
                write(target, data, false);
                return;
            }
        }

        private void write(String target, byte[] data, boolean overwrite) {
            writing = true;
            host.writeFile(target, data, overwrite, result -> onWritten(target, data, result));
        }

        private void onWritten(String target, byte[] data, ClientTransfers.Result result) {
            writing = false;
            if (abandoned) return;
            if (sheet != this) {
                host.onWriteResult(target, data, result);
                return;
            }

            if (result.status() == TransferStatus.EXISTS) {
                replacePath = target;
                replaceData = data;
                replaceMessage = result.message();
                buttons.clear();
                buttons.add(new Button(FILES_SKIP, false, this::skip));
                buttons.add(new Button(REPLACE, true, this::replace, () -> !writing));
                return;
            }

            status = result.message() != null ? result.message() : FAILED;
            importNext();
        }

        private void replace() {
            var target = replacePath;
            var data = replaceData;
            if (target == null || data == null || writing) return;
            endReplace();
            write(target, data, true);
        }

        private void skip() {
            endReplace();
            importNext();
        }

        private void endReplace() {
            replacePath = null;
            replaceData = null;
            replaceMessage = null;
            showBrowseButtons();
        }
    }
}
