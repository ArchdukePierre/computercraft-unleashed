// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.code;

import dan200.computercraft.client.gui.AbstractComputerScreen;
import dan200.computercraft.client.gui.ComputerChildScreen;
import dan200.computercraft.client.gui.KeyConverter;
import dan200.computercraft.client.gui.code.QuillWorkspace.OpenFile;
import dan200.computercraft.client.gui.transfer.ClientExports;
import dan200.computercraft.client.gui.transfer.ClientTransfers;
import dan200.computercraft.client.gui.widgets.TerminalWidget;
import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lua.LuaSyntax;
import dan200.computercraft.shared.computer.transfer.FileBrowser;
import dan200.computercraft.shared.computer.transfer.ServerTransfers;
import dan200.computercraft.shared.computer.transfer.TransferStatus;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

public final class QuillScreen extends Screen implements ComputerChildScreen {
    enum Focus {
        EDITOR,
        EXPLORER,
        FIND,
        REPLACE,
        TERMINAL,
    }

    private static final int TITLE_H = 20;
    private static final int ACTIVITY_W = 26;
    private static final int TAB_H = 20;
    private static final int STATUS_H = 16;
    private static final int PANEL_HEADER = 16;
    private static final int MIN_EDITOR_H = 100;
    private static final int DIVIDER = 3;

    private static final ItemStack ICON_QUILL = new ItemStack(Items.WRITABLE_BOOK);
    private static final ItemStack ICON_EXPLORER = new ItemStack(Items.CHEST);
    private static final ItemStack ICON_SEARCH = new ItemStack(Items.SPYGLASS);
    private static final ItemStack ICON_TERMINAL = new ItemStack(Items.COMMAND_BLOCK);
    private static final ItemStack ICON_HELP = new ItemStack(Items.KNOWLEDGE_BOOK);

    private static int zoomSetting;

    private final AbstractComputerScreen<?> parent;
    private final QuillWorkspace workspace;
    private final QuillCanvas canvas = new QuillCanvas();
    private final QuillEditorView editor;
    private final QuillExplorer explorer;
    private @Nullable TerminalWidget terminal;
    private @Nullable String openOnStart;

    private Focus focus = Focus.EDITOR;
    private int zoom = 2;
    private int vw;
    private int vh;
    private int tabScroll;
    private boolean draggingDivider;
    private boolean terminalMouseDown;

    private int sidebarW;
    private int editorX;
    private int editorY;
    private int editorH;
    private int panelY;
    private int panelH;

    private @Nullable Dialog dialog;
    private @Nullable ContextMenu menu;
    private @Nullable String message;
    private boolean messageError;
    private long messageUntil;
    private @Nullable String tooltip;

    @SuppressWarnings("ArrayRecordComponent")
    private record WriteJob(String path, byte[] data, boolean overwrite, Consumer<ClientTransfers.Result> callback) {
    }

    private final Deque<WriteJob> writes = new ArrayDeque<>();
    private boolean writeRunning;

    public QuillScreen(AbstractComputerScreen<?> parent, @Nullable String path) {
        super(Component.translatable("gui.computercraft.quill.title"));
        this.parent = parent;
        workspace = QuillWorkspace.forComputer(parent.getMenu().getComputerId());
        editor = new QuillEditorView(this);
        explorer = new QuillExplorer(this, workspace);
        openOnStart = path;
    }

    AbstractComputerScreen<?> parent() {
        return parent;
    }

    Font font() {
        return font;
    }

    Focus focus() {
        return focus;
    }

    String text(String key, Object... args) {
        return Component.translatable("gui.computercraft.quill." + key, args).getString();
    }

    boolean readOnly() {
        return parent.getMenu().isReadOnly();
    }

    private boolean refuseWatching() {
        if (!readOnly()) return false;
        showError(text("message.watching"));
        return true;
    }

    void tooltip(String text) {
        tooltip = text;
    }

    void showMessage(String text) {
        message = text;
        messageError = false;
        messageUntil = Util.getMillis() + 4000;
    }

    private void showError(String text) {
        message = text;
        messageError = true;
        messageUntil = Util.getMillis() + 6000;
    }

    void focusEditor() {
        setFocus(Focus.EDITOR);
    }

    void focusExplorer() {
        setFocus(Focus.EXPLORER);
    }

    void focusFind(boolean replace) {
        setFocus(replace ? Focus.REPLACE : Focus.FIND);
    }

    private void setFocus(Focus focus) {
        if (this.focus == Focus.TERMINAL && focus != Focus.TERMINAL && terminal != null) terminal.setFocused(false);
        this.focus = focus;
        if (focus == Focus.TERMINAL && terminal != null) terminal.setFocused(true);
    }

    static void drawCentred(GuiGraphics graphics, Font font, String text, int x, int y, int colour) {
        graphics.drawString(font, text, x - font.width(text) / 2, y, colour, false);
    }

    @Override
    public Screen getParentScreen() {
        return parent;
    }

    public void openFile(String path) {
        openFile(path, true);
    }

    public @Nullable String fileText(String path) {
        var index = workspace.indexOf(path);
        if (index < 0) return null;
        var file = workspace.files.get(index);
        return file.loading ? null : file.document.getText();
    }

    public int problemLine() {
        var file = workspace.activeFile();
        var problem = file == null ? null : file.problem;
        return problem == null ? 0 : problem.line();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        super.init();
        var window = minecraft().getWindow();
        zoom = zoomSetting > 0 ? zoomSetting : autoZoom(window.getHeight());
        vw = Math.max(200, window.getWidth() / zoom);
        vh = Math.max(150, window.getHeight() / zoom);
        layout();
        explorer.ensureLoaded();
        for (var file : workspace.files) file.document.setReadOnly(readOnly());
        editor.setFile(workspace.activeFile());

        var path = openOnStart;
        if (path != null) {
            openOnStart = null;
            openFile(path, true);
        }
    }

    private static int autoZoom(int windowHeight) {
        if (windowHeight >= 2000) return 4;
        if (windowHeight >= 1300) return 3;
        if (windowHeight >= 700) return 2;
        return 1;
    }

    private void zoomBy(int delta) {
        zoomSetting = delta == 0 ? 0 : Math.max(1, Math.min(6, zoom + delta));
        init();
        showMessage(text("zoom", zoom));
    }

    private int terminalWidth() {
        return TerminalWidget.getWidth(parent.getTerminalData().getWidth());
    }

    private int terminalHeight() {
        return TerminalWidget.getHeight(parent.getTerminalData().getHeight());
    }

    private boolean canShowPanel() {
        var available = vh - TITLE_H - STATUS_H - TAB_H - (terminalHeight() + PANEL_HEADER + 4);
        return available >= MIN_EDITOR_H && vw - editorX >= terminalWidth() + 12;
    }

    private void layout() {
        var bottom = vh - STATUS_H;
        sidebarW = workspace.sidebar ? Math.max(100, Math.min(vw / 2, workspace.sidebarWidth)) : 0;
        editorX = ACTIVITY_W + (workspace.sidebar ? sidebarW + DIVIDER : 0);
        var editorW = vw - editorX;

        var showPanel = workspace.panel && canShowPanel();
        panelH = showPanel ? terminalHeight() + PANEL_HEADER + 4 : 0;
        panelY = bottom - panelH;
        editorY = TITLE_H + TAB_H;
        editorH = panelY - editorY;

        explorer.layout(ACTIVITY_W, TITLE_H, sidebarW, bottom - TITLE_H);
        editor.layout(editorX, editorY, editorW, editorH);

        if (showPanel) {
            var tx = editorX + 6;
            var ty = panelY + PANEL_HEADER + 2;
            var current = terminal;
            if (current == null || current.getX() != tx || current.getY() != ty) {
                if (current != null) current.setFocused(false);
                var widget = terminal = new TerminalWidget(parent.getTerminalData(), parent.getComputerInput(), parent.getComputerActions(), tx, ty);
                if (focus == Focus.TERMINAL) widget.setFocused(true);
            }
        } else {
            if (terminal != null) terminal.setFocused(false);
            terminal = null;
            if (focus == Focus.TERMINAL) focus = Focus.EDITOR;
        }
    }

    private double toVirtualX(double guiX) {
        return guiX * minecraft().getWindow().getGuiScale() / zoom;
    }

    private double toVirtualY(double guiY) {
        return guiY * minecraft().getWindow().getGuiScale() / zoom;
    }

    void openFile(String path, boolean focusEditor) {
        var existing = workspace.indexOf(path);
        if (existing >= 0) {
            activate(existing);
            if (focusEditor) setFocus(Focus.EDITOR);
            return;
        }

        var size = explorer.sizeOf(path);
        if (size > ClientExports.MAX_IN_MEMORY) {
            showError(text("message.too_large", "/" + path));
            return;
        }

        var file = new OpenFile(path);
        file.document.setReadOnly(readOnly());
        workspace.files.add(file);
        activate(workspace.files.size() - 1);
        if (focusEditor) setFocus(Focus.EDITOR);
        parent.requestExport(path, true, outcome -> loaded(file, outcome));
    }

    private void loaded(OpenFile file, ClientExports.Outcome outcome) {
        var data = outcome.data();
        if (outcome.success() && data != null) {
            file.load(data);
            if (workspace.activeFile() == file) editor.scrollToCursor();
        } else {
            file.loading = false;
            file.error = outcome.message();
        }
    }

    private void activate(int index) {
        if (index < 0 || index >= workspace.files.size()) return;
        workspace.active = index;
        var file = workspace.files.get(index);
        editor.setFile(file);
        explorer.select(file.path);
        revealTab(index);
    }

    private void revealTab(int index) {
        var x = 0;
        for (var i = 0; i < index; i++) x += tabWidth(workspace.files.get(i));
        var width = tabWidth(workspace.files.get(index));
        var room = vw - editorX;
        if (x < tabScroll) tabScroll = x;
        if (x + width > tabScroll + room) tabScroll = x + width - room;
    }

    private void closeTab(int index, boolean ask) {
        if (index < 0 || index >= workspace.files.size()) return;
        var file = workspace.files.get(index);
        if (ask && file.document.isDirty() && !file.loading) {
            dialog = new ChoiceDialog(text("dialog.save.title", file.name()), text("dialog.save.message"), List.of(
                new Choice(CommonComponents.GUI_CANCEL.getString(), false, () -> dialog = null),
                new Choice(text("dialog.dont_save"), false, () -> {
                    dialog = null;
                    closeTab(workspace.files.indexOf(file), false);
                }),
                new Choice(text("dialog.save"), true, () -> {
                    dialog = null;
                    save(file, () -> closeTab(workspace.files.indexOf(file), false));
                })
            ));
            return;
        }

        workspace.files.remove(index);
        if (workspace.active >= workspace.files.size()) workspace.active = workspace.files.size() - 1;
        if (workspace.active > index) workspace.active--;
        editor.setFile(workspace.activeFile());
        if (workspace.active >= 0) revealTab(workspace.active);
    }

    void save(OpenFile file, @Nullable Runnable then) {
        if (file.loading || file.error != null || refuseWatching()) return;
        file.saving = true;
        var version = file.document.version();
        write(file.path, file.bytes(), true, result -> {
            file.saving = false;
            if (result.status() == TransferStatus.DONE) {
                file.document.markSavedAt(version);
                showMessage(text("message.saved", "/" + file.path));
                if (then != null) then.run();
            } else {
                var reason = result.message() != null ? result.message().getString() : "";
                showError(text("message.save_failed", "/" + file.path, reason));
            }
        });
    }

    private void write(String path, byte[] data, boolean overwrite, Consumer<ClientTransfers.Result> callback) {
        writes.add(new WriteJob(path, data, overwrite, callback));
        pumpWrites();
    }

    private void pumpWrites() {
        if (writeRunning) return;
        var job = writes.poll();
        if (job == null) return;
        writeRunning = true;
        parent.writeFile(job.path(), job.data(), job.overwrite(), result -> {
            writeRunning = false;
            job.callback().accept(result);
            pumpWrites();
        });
    }

    private void saveAll() {
        for (var file : workspace.files) {
            if (file.document.isDirty()) save(file, null);
        }
    }

    private void run() {
        if (refuseWatching()) return;
        var file = workspace.activeFile();
        if (file == null || file.loading || file.error != null) {
            showError(text("message.open_first"));
            return;
        }
        if (file.document.isDirty()) {
            save(file, () -> launch(file));
        } else {
            launch(file);
        }
    }

    private void launch(OpenFile file) {
        parent.launch(quote("/" + file.path));
        if (canShowPanel()) {
            workspace.panel = true;
            layout();
            setFocus(Focus.TERMINAL);
            showMessage(text("message.running", "/" + file.path));
        } else {
            onClose();
        }
    }

    private void stop() {
        if (refuseWatching()) return;
        parent.getComputerActions().terminate();
        showMessage(text("message.stopped"));
    }

    void newFile(String folder) {
        if (refuseWatching()) return;
        dialog = new InputDialog(text("dialog.new_file"), text("dialog.name_hint"), "", name -> {
            var path = cleanPath(QuillExplorer.child(folder, name));
            if (path == null) {
                showError(text("message.bad_name", name));
                return;
            }
            write(path, new byte[0], false, result -> {
                if (result.status() == TransferStatus.DONE || result.status() == TransferStatus.EXISTS) {
                    explorer.load(QuillExplorer.parentOf(path));
                    if (result.status() == TransferStatus.EXISTS) {
                        showMessage(text("message.exists", "/" + path));
                        openFile(path, true);
                        return;
                    }
                    var file = new OpenFile(path);
                    file.loading = false;
                    file.document.setText("");
                    workspace.files.add(file);
                    activate(workspace.files.size() - 1);
                    setFocus(Focus.EDITOR);
                } else {
                    showError(result.message() != null ? result.message().getString() : text("message.failed"));
                }
            });
        });
    }

    void newFolder(String folder) {
        if (refuseWatching()) return;
        dialog = new InputDialog(text("dialog.new_folder"), text("dialog.name_hint"), "", name -> {
            var path = cleanPath(QuillExplorer.child(folder, name));
            if (path == null) {
                showError(text("message.bad_name", name));
                return;
            }
            change(FileBrowser.Action.MAKE_DIRECTORY, path, "", () -> {
                workspace.expanded.add(path);
                explorer.load(path);
                explorer.select(path);
            });
        });
    }

    void rename(String path) {
        if (refuseWatching()) return;
        var name = path.substring(path.lastIndexOf('/') + 1);
        dialog = new InputDialog(text("dialog.rename"), text("dialog.name_hint"), name, newName -> {
            var target = cleanPath(QuillExplorer.child(QuillExplorer.parentOf(path), newName));
            if (target == null || target.equals(path)) return;
            change(FileBrowser.Action.MOVE, path, target, () -> {
                for (var file : workspace.files) {
                    if (file.path.equals(path)) {
                        file.path = target;
                    } else if (file.path.startsWith(path + "/")) {
                        file.path = target + file.path.substring(path.length());
                    }
                }
                var wasOpen = workspace.expanded.contains(path);
                explorer.forget(path);
                if (wasOpen) {
                    workspace.expanded.add(target);
                    explorer.load(target);
                }
                explorer.select(target);
            });
        });
    }

    void delete(String path, boolean directory) {
        if (refuseWatching()) return;
        dialog = new ChoiceDialog(text("dialog.delete.title", "/" + path), text(directory ? "dialog.delete.folder" : "dialog.delete.message"), List.of(
            new Choice(CommonComponents.GUI_CANCEL.getString(), false, () -> dialog = null),
            new Choice(text("dialog.delete"), true, () -> {
                dialog = null;
                change(FileBrowser.Action.DELETE, path, "", () -> {
                    for (var i = workspace.files.size() - 1; i >= 0; i--) {
                        var file = workspace.files.get(i);
                        if (file.path.equals(path) || file.path.startsWith(path + "/")) closeTab(i, false);
                    }
                    explorer.forget(path);
                });
            })
        ));
    }

    private void change(FileBrowser.Action action, String path, String target, Runnable onDone) {
        parent.requestFileChange(action, path, target, (computerId, folder, entries, error) -> {
            if (error != null) {
                showError(error.getString());
                return;
            }
            explorer.listed(folder, entries, null);
            onDone.run();
        });
    }

    private static String quote(String argument) {
        return argument.indexOf(' ') >= 0 || argument.indexOf('\t') >= 0 ? "\"" + argument + "\"" : argument;
    }

    static @Nullable String cleanPath(String path) {
        var clean = path.replace('\\', '/').strip();
        while (clean.startsWith("/")) clean = clean.substring(1);
        while (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);
        if (clean.isEmpty() || clean.contains("//") || clean.length() > ServerTransfers.MAX_PATH) return null;
        for (var part : clean.split("/", -1)) {
            if (part.isBlank() || part.equals(".") || part.equals("..")) return null;
        }
        for (var i = 0; i < clean.length(); i++) {
            var c = clean.charAt(i);
            if (c < ' ' || "\"*:<>?|".indexOf(c) >= 0) return null;
        }
        return clean;
    }

    @Override
    public void tick() {
        super.tick();
        parent.childTick();
        editor.tick();
        if (terminal != null) terminal.update();
        checkSyntax();
    }

    private void checkSyntax() {
        var file = workspace.activeFile();
        if (file == null || file.loading || file.error != null) return;
        var language = file.language();
        if (language == null) return;
        var compiler = language.compiler();
        if (language != CodeLanguage.LUA && compiler == null) return;
        var version = file.document.version();
        if (version == file.checkedVersion) return;

        var now = Util.getMillis();
        if (file.checkDue == 0) {
            file.checkDue = now + (language == CodeLanguage.LUA ? 350 : 700);
            return;
        }
        if (now < file.checkDue) return;

        file.checkDue = 0;
        file.checkedVersion = version;
        if (language == CodeLanguage.LUA) {
            var bytes = file.bytes();
            file.problem = bytes.length > 400_000 ? null : LuaSyntax.check(bytes);
            return;
        }

        var text = file.document.getText();
        if (text.length() > 400_000 || compiler == null) {
            file.problem = null;
            return;
        }
        Languages.checkAsync(compiler, text).thenAccept(diagnostics -> {
            LuaSyntax.Problem problem = null;
            try {
                var errors = 0;
                for (var diagnostic : diagnostics) {
                    if (!diagnostic.isError()) continue;
                    errors++;
                    if (problem == null) problem = new LuaSyntax.Problem(diagnostic.line(), diagnostic.message());
                }
                if (problem != null && errors > 1) {
                    problem = new LuaSyntax.Problem(problem.line(), problem.message() + " (and " + (errors - 1) + " more)");
                }
            } catch (RuntimeException e) {
                problem = null;
            }
            var result = problem;
            minecraft().execute(() -> {
                if (file.document.version() == version) file.problem = result;
            });
        });
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        var minecraft = minecraft();
        var window = minecraft.getWindow();
        var scale = (float) (zoom / window.getGuiScale());
        graphics.pose().pushPose();
        graphics.pose().scale(scale, scale, 1);

        var mx = (int) (minecraft.mouseHandler.xpos() / zoom);
        var my = (int) (minecraft.mouseHandler.ypos() / zoom);
        tooltip = null;
        var blocked = dialog != null || menu != null;
        var hx = blocked ? Integer.MIN_VALUE : mx;
        var hy = blocked ? Integer.MIN_VALUE : my;

        graphics.fill(0, 0, vw, vh, QuillTheme.EDITOR);
        renderTitleBar(graphics, hx, hy);
        renderActivityBar(graphics, hx, hy);
        if (workspace.sidebar) {
            explorer.render(graphics, hx, hy, focus == Focus.EXPLORER, zoom, window.getHeight());
            var dx = ACTIVITY_W + sidebarW;
            var hot = draggingDivider || (hx >= dx && hx < dx + DIVIDER && hy >= TITLE_H && hy < vh - STATUS_H);
            graphics.fill(dx, TITLE_H, dx + DIVIDER, vh - STATUS_H, hot ? QuillTheme.ACCENT_DIM : QuillTheme.BORDER);
        }
        renderTabs(graphics, hx, hy);
        editor.render(graphics, canvas, hx, hy, focus == Focus.EDITOR || focus == Focus.FIND || focus == Focus.REPLACE, zoom, window.getHeight());
        if (panelH > 0) renderPanel(graphics, hx, hy, partialTick);
        renderStatusBar(graphics);

        if (!blocked && tooltip == null) {
            var problem = editor.problemAt(mx, my);
            if (problem != null) tooltip = problem;
        }

        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 300);
        var openMenu = menu;
        if (openMenu != null) openMenu.render(graphics, mx, my);
        var openDialog = dialog;
        if (openDialog != null) {
            graphics.fill(0, 0, vw, vh, QuillTheme.DIM);
            openDialog.render(graphics, mx, my);
        }
        var tip = tooltip;
        if (tip != null && !blocked) renderTooltip(graphics, tip, mx, my);
        graphics.pose().popPose();

        graphics.pose().popPose();
    }

    private int[] titleButton(int index) {
        return switch (index) {
            case 0 -> new int[]{ vw - 22, 2, 20, 16 };
            case 1 -> new int[]{ vw - 22 - 4 - 46, 2, 46, 16 };
            default -> new int[]{ vw - 22 - 4 - 46 - 4 - 42, 2, 42, 16 };
        };
    }

    private static boolean inside(int[] rect, double mx, double my) {
        return mx >= rect[0] && my >= rect[1] && mx < rect[0] + rect[2] && my < rect[1] + rect[3];
    }

    private void renderTitleBar(GuiGraphics graphics, int mx, int my) {
        graphics.fill(0, 0, vw, TITLE_H, QuillTheme.TITLE_BAR);
        graphics.fill(0, TITLE_H - 1, vw, TITLE_H, QuillTheme.BORDER);
        graphics.renderItem(ICON_QUILL, 4, 2);
        graphics.drawString(font, title, 24, 6, QuillTheme.TEXT, false);

        var menu = parent.getMenu();
        var label = menu.getLabel();
        var name = label != null ? label : Component.translatable("gui.computercraft.home.unnamed", menu.getComputerId()).getString();
        var file = workspace.activeFile();
        var context = file == null ? name : name + "   /" + file.path;
        var room = titleButton(2)[0] - 10 - (24 + font.width(title) + 12);
        if (font.width(context) > room) context = font.plainSubstrByWidth(context, Math.max(0, room - font.width(".."))) + "..";
        graphics.drawString(font, context, 24 + font.width(title) + 12, 6, QuillTheme.TEXT_DIM, false);

        var run = titleButton(2);
        var runHot = inside(run, mx, my);
        graphics.fill(run[0], run[1], run[0] + run[2], run[1] + run[3], runHot ? QuillTheme.BUTTON_HOVER : QuillTheme.BUTTON);
        QuillCanvas.icon(graphics, QuillCanvas.ICON_RUN, run[0] + 6, run[1] + 4, 0xFF7FD493);
        graphics.drawString(font, text("run"), run[0] + 16, run[1] + 4, QuillTheme.TEXT, false);
        if (runHot) tooltip = text("run.tooltip");

        var stop = titleButton(1);
        var stopHot = inside(stop, mx, my);
        graphics.fill(stop[0], stop[1], stop[0] + stop[2], stop[1] + stop[3], stopHot ? QuillTheme.BUTTON_HOVER : QuillTheme.BUTTON);
        QuillCanvas.icon(graphics, QuillCanvas.ICON_STOP, stop[0] + 6, stop[1] + 4, 0xFFFF7A7A);
        graphics.drawString(font, text("stop"), stop[0] + 16, stop[1] + 4, QuillTheme.TEXT, false);
        if (stopHot) tooltip = text("stop.tooltip");

        var close = titleButton(0);
        var closeHot = inside(close, mx, my);
        if (closeHot) {
            graphics.fill(close[0], close[1], close[0] + close[2], close[1] + close[3], 0xFFB33A3A);
            tooltip = text("close.tooltip");
        }
        QuillCanvas.icon(graphics, QuillCanvas.ICON_CLOSE, close[0] + 7, close[1] + 5, QuillTheme.TEXT);
    }

    private static final int ACTIVITY_EXPLORER = 0;
    private static final int ACTIVITY_SEARCH = 1;
    private static final int ACTIVITY_TERMINAL = 2;
    private static final int ACTIVITY_HELP = 3;

    private int activityY(int index) {
        return index == ACTIVITY_HELP ? vh - STATUS_H - 24 : TITLE_H + 4 + index * 24;
    }

    private void renderActivityBar(GuiGraphics graphics, int mx, int my) {
        graphics.fill(0, TITLE_H, ACTIVITY_W, vh - STATUS_H, QuillTheme.ACTIVITY_BAR);
        ItemStack[] icons = { ICON_EXPLORER, ICON_SEARCH, ICON_TERMINAL, ICON_HELP };
        String[] tips = { "activity.explorer", "activity.search", "activity.terminal", "activity.help" };
        boolean[] on = { workspace.sidebar, editor.findOpen(), panelH > 0, dialog instanceof HelpDialog };
        for (var i = 0; i < icons.length; i++) {
            var iy = activityY(i);
            var hot = mx >= 0 && mx < ACTIVITY_W && my >= iy && my < iy + 22;
            if (hot) {
                graphics.fill(0, iy, ACTIVITY_W, iy + 22, QuillTheme.HOVER);
                tooltip = text(tips[i]);
            }
            if (on[i]) graphics.fill(0, iy, 2, iy + 22, QuillTheme.ACCENT);
            graphics.renderItem(icons[i], 5, iy + 3);
        }
    }

    private int tabWidth(OpenFile file) {
        return Math.max(70, Math.min(170, font.width(file.name()) + 34));
    }

    private void renderTabs(GuiGraphics graphics, int mx, int my) {
        var top = TITLE_H;
        graphics.fill(editorX, top, vw, top + TAB_H, QuillTheme.TAB_BAR);
        var total = 0;
        for (var file : workspace.files) total += tabWidth(file);
        tabScroll = Math.max(0, Math.min(tabScroll, Math.max(0, total - (vw - editorX))));

        var window = minecraft().getWindow();
        QuillCanvas.scissor(graphics, zoom, window.getHeight(), editorX, top, vw - editorX, TAB_H);
        var tx = editorX - tabScroll;
        for (var i = 0; i < workspace.files.size(); i++) {
            var file = workspace.files.get(i);
            var tw = tabWidth(file);
            var active = i == workspace.active;
            var hot = mx >= tx && mx < tx + tw && my >= top && my < top + TAB_H;
            graphics.fill(tx, top, tx + tw, top + TAB_H, active ? QuillTheme.EDITOR : hot ? 0xFF202128 : QuillTheme.TAB);
            if (active) graphics.fill(tx, top, tx + tw, top + 2, QuillTheme.ACCENT);
            graphics.fill(tx + tw - 1, top, tx + tw, top + TAB_H, QuillTheme.BORDER);

            QuillCanvas.icon(graphics, QuillCanvas.ICON_FILE, tx + 6, top + 6, QuillExplorer.fileColour(file.name()));
            var name = file.name();
            var room = tw - 34;
            if (font.width(name) > room) name = font.plainSubstrByWidth(name, Math.max(0, room - font.width(".."))) + "..";
            graphics.drawString(font, name, tx + 18, top + 6, active ? QuillTheme.TEXT : QuillTheme.TEXT_DIM, false);

            var cx = tx + tw - 15;
            var closeHot = mx >= cx - 2 && mx < cx + 11 && my >= top + 3 && my < top + 17;
            if (file.document.isDirty() && !closeHot) {
                QuillCanvas.icon(graphics, QuillCanvas.ICON_DOT, cx + 2, top + 8, QuillTheme.ACCENT);
            } else if (hot || active) {
                if (closeHot) {
                    graphics.fill(cx - 2, top + 3, cx + 11, top + 17, QuillTheme.BUTTON_HOVER);
                    tooltip = text("tab.close");
                }
                QuillCanvas.icon(graphics, QuillCanvas.ICON_CLOSE, cx + 1, top + 7, QuillTheme.TEXT_DIM);
            }
            tx += tw;
        }
        QuillCanvas.endScissor(graphics);
        graphics.fill(editorX, top + TAB_H - 1, vw, top + TAB_H, QuillTheme.BORDER);
    }

    private void renderPanel(GuiGraphics graphics, int mx, int my, float partialTick) {
        var bottom = vh - STATUS_H;
        graphics.fill(editorX, panelY, vw, bottom, QuillTheme.PANEL);
        graphics.fill(editorX, panelY, vw, panelY + 1, QuillTheme.BORDER);
        graphics.drawString(font, text("panel.terminal"), editorX + 8, panelY + 4, focus == Focus.TERMINAL ? QuillTheme.TEXT : QuillTheme.TEXT_DIM, false);
        var hintX = editorX + 8 + font.width(text("panel.terminal")) + 10;
        graphics.drawString(font, text("panel.hint"), hintX, panelY + 4, QuillTheme.TEXT_FAINT, false);

        var cx = vw - 18;
        var closeHot = mx >= cx - 3 && mx < cx + 10 && my >= panelY + 1 && my < panelY + 15;
        if (closeHot) {
            graphics.fill(cx - 3, panelY + 1, cx + 10, panelY + 15, QuillTheme.BUTTON_HOVER);
            tooltip = text("panel.close");
        }
        QuillCanvas.icon(graphics, QuillCanvas.ICON_CLOSE, cx, panelY + 4, QuillTheme.TEXT_DIM);

        var widget = terminal;
        if (widget != null) {
            widget.render(graphics, mx, my, partialTick);
            if (focus == Focus.TERMINAL) {
                QuillCanvas.outline(graphics, widget.getX() - 1, widget.getY() - 1, widget.getWidth() + 2, widget.getHeight() + 2, QuillTheme.ACCENT_DIM);
            }
            if (!parent.getMenu().isOn()) {
                drawCentred(graphics, font, text("panel.off"), widget.getX() + widget.getWidth() / 2, widget.getY() + widget.getHeight() / 2 - 4, QuillTheme.TEXT_DIM);
            }
        }
    }

    private void renderStatusBar(GuiGraphics graphics) {
        var top = vh - STATUS_H;
        graphics.fill(0, top, vw, vh, QuillTheme.STATUS_BAR);
        var file = workspace.activeFile();

        var left = new StringBuilder();
        var unsaved = 0;
        for (var open : workspace.files) {
            if (open.document.isDirty()) unsaved++;
        }
        if (readOnly()) {
            left.append(text("status.read_only"));
        } else {
            left.append(unsaved == 0 ? text("status.saved") : text("status.unsaved", unsaved));
        }
        var x = 8;
        graphics.drawString(font, left.toString(), x, top + 4, QuillTheme.TEXT_ON_STATUS, false);
        x += font.width(left.toString()) + 14;

        if (file != null && !file.loading && file.language() != null && (file.isLua() || file.language().compiler() != null)) {
            var problem = file.problem;
            var problemText = problem == null ? text("status.no_problems") : text("status.problem", problem.line());
            if (problem != null) QuillCanvas.icon(graphics, QuillCanvas.ICON_DOT, x, top + 6, QuillTheme.ERROR);
            graphics.drawString(font, problemText, x + (problem != null ? 8 : 0), top + 4, problem == null ? QuillTheme.TEXT_ON_STATUS : 0xFFFFB3B3, false);
            x += font.width(problemText) + 22;
        }

        var right = new ArrayList<String>();
        if (file != null && !file.loading && file.error == null) {
            var cursor = file.document.cursor();
            right.add(text("status.position", cursor.line() + 1, file.document.visualColumn(cursor.line(), cursor.column()) + 1));
            right.add(file.document.usesTabs() ? text("status.tabs") : text("status.spaces", file.document.indentUnit().length()));
            right.add(file.encoding.label);
            var language = file.language();
            right.add(language == null ? text("status.text") : language == CodeLanguage.LUA ? text("status.lua") : language.displayName());
        }
        var rx = vw - 8;
        for (var i = right.size() - 1; i >= 0; i--) {
            var item = right.get(i);
            rx -= font.width(item);
            graphics.drawString(font, item, rx, top + 4, QuillTheme.TEXT_ON_STATUS, false);
            rx -= 14;
        }

        var note = message;
        if (note != null && Util.getMillis() < messageUntil) {
            var room = rx - x - 8;
            var shown = font.width(note) > room ? font.plainSubstrByWidth(note, Math.max(0, room - font.width(".."))) + ".." : note;
            graphics.drawString(font, shown, x, top + 4, messageError ? 0xFFFFB3B3 : QuillTheme.ACCENT, false);
        }
    }

    private void renderTooltip(GuiGraphics graphics, String text, int mx, int my) {
        var lines = font.split(Component.literal(text), 220);
        var w = 0;
        for (var line : lines) w = Math.max(w, font.width(line));
        var h = lines.size() * 10 + 6;
        var tx = Math.min(mx + 10, vw - w - 12);
        var ty = my + 14 + h > vh ? my - h - 4 : my + 14;
        graphics.fill(tx, ty, tx + w + 10, ty + h, QuillTheme.MENU);
        QuillCanvas.outline(graphics, tx, ty, w + 10, h, QuillTheme.MENU_BORDER);
        for (var i = 0; i < lines.size(); i++) graphics.drawString(font, lines.get(i), tx + 5, ty + 4 + i * 10, QuillTheme.TEXT, false);
    }

    private record MenuItem(String label, String shortcut, @Nullable Runnable action) {
    }

    private final class ContextMenu {
        private final List<MenuItem> items;
        private final int x;
        private final int y;
        private final int w;
        private final int h;

        ContextMenu(double mx, double my, List<MenuItem> items) {
            this.items = items;
            var width = 90;
            for (var item : items) width = Math.max(width, font.width(item.label()) + font.width(item.shortcut()) + 34);
            var height = 4;
            for (var item : items) height += item.label().isEmpty() ? 5 : 13;
            w = width;
            h = height;
            x = (int) Math.min(mx, vw - w - 2);
            y = (int) (my + h > vh ? Math.max(0, my - h) : my);
        }

        void render(GuiGraphics graphics, int mx, int my) {
            graphics.fill(x, y, x + w, y + h, QuillTheme.MENU);
            QuillCanvas.outline(graphics, x, y, w, h, QuillTheme.MENU_BORDER);
            var iy = y + 2;
            for (var item : items) {
                if (item.label().isEmpty()) {
                    graphics.fill(x + 6, iy + 2, x + w - 6, iy + 3, QuillTheme.MENU_BORDER);
                    iy += 5;
                    continue;
                }
                var enabled = item.action() != null;
                var hot = enabled && mx >= x && mx < x + w && my >= iy && my < iy + 13;
                if (hot) graphics.fill(x + 1, iy, x + w - 1, iy + 13, QuillTheme.ROW_SELECTED);
                graphics.drawString(font, item.label(), x + 10, iy + 3, enabled ? QuillTheme.TEXT : QuillTheme.TEXT_FAINT, false);
                if (!item.shortcut().isEmpty()) {
                    graphics.drawString(font, item.shortcut(), x + w - 8 - font.width(item.shortcut()), iy + 3, QuillTheme.TEXT_FAINT, false);
                }
                iy += 13;
            }
        }

        void click(double mx, double my) {
            menu = null;
            if (mx < x || my < y || mx >= x + w || my >= y + h) return;
            var iy = y + 2;
            for (var item : items) {
                var height = item.label().isEmpty() ? 5 : 13;
                if (my >= iy && my < iy + height) {
                    var action = item.action();
                    if (action != null) action.run();
                    return;
                }
                iy += height;
            }
        }
    }

    void editorContextMenu(double mx, double my) {
        var file = workspace.activeFile();
        if (file == null) return;
        var document = file.document;
        menu = new ContextMenu(mx, my, List.of(
            new MenuItem(text("menu.cut"), "Ctrl+X", () -> editor.clipboardAction(0)),
            new MenuItem(text("menu.copy"), "Ctrl+C", () -> editor.clipboardAction(1)),
            new MenuItem(text("menu.paste"), "Ctrl+V", () -> editor.clipboardAction(2)),
            new MenuItem("", "", null),
            new MenuItem(text("menu.select_all"), "Ctrl+A", document::selectAll),
            new MenuItem(text("menu.comment"), "Ctrl+/", document::toggleComment),
            new MenuItem(text("menu.find"), "Ctrl+F", () -> editor.openFind(false)),
            new MenuItem("", "", null),
            new MenuItem(text("run"), "F5", this::run)
        ));
        setFocus(Focus.EDITOR);
    }

    void explorerContextMenu(double mx, double my, QuillExplorer.@Nullable Row row) {
        var items = new ArrayList<MenuItem>();
        if (row != null && !row.directory()) {
            items.add(new MenuItem(text("menu.open"), "", () -> openFile(row.path(), true)));
            var rowLanguage = CodeLanguage.forName(row.name());
            if (rowLanguage == CodeLanguage.LUA || (rowLanguage != null && rowLanguage.compiler() != null)) {
                items.add(new MenuItem(text("run"), "", () -> {
                    openFile(row.path(), true);
                    var index = workspace.indexOf(row.path());
                    if (index >= 0) launch(workspace.files.get(index));
                }));
            }
            items.add(new MenuItem("", "", null));
        }
        var folder = row == null ? "" : row.directory() ? row.path() : QuillExplorer.parentOf(row.path());
        items.add(new MenuItem(text("menu.new_file"), "Ctrl+N", () -> newFile(folder)));
        items.add(new MenuItem(text("menu.new_folder"), "", () -> newFolder(folder)));
        if (row != null) {
            items.add(new MenuItem("", "", null));
            items.add(new MenuItem(text("menu.rename"), "F2", () -> rename(row.path())));
            items.add(new MenuItem(text("menu.delete"), "Delete", () -> delete(row.path(), row.directory())));
        }
        items.add(new MenuItem("", "", null));
        items.add(new MenuItem(text("explorer.refresh"), "", explorer::refresh));
        menu = new ContextMenu(mx, my, items);
    }

    private abstract class Dialog {
        final String title;
        int dx;
        int dy;
        int dw;
        int dh;

        Dialog(String title) {
            this.title = title;
        }

        abstract int contentHeight();

        void renderContent(GuiGraphics graphics, int mx, int my, int top) {
        }

        abstract List<Choice> choices();

        boolean keyPressed(int key, int scancode) {
            return false;
        }

        boolean charTyped(char c) {
            return false;
        }

        void clickedContent(double mx, double my) {
        }

        void submit() {
            var choices = choices();
            for (var choice : choices) {
                if (choice.primary()) {
                    choice.action().run();
                    return;
                }
            }
        }

        int preferredWidth() {
            return 300;
        }

        final void layoutBox() {
            dw = Math.min(vw - 20, Math.max(300, preferredWidth()));
            dh = 24 + contentHeight() + 28;
            dx = (vw - dw) / 2;
            dy = Math.max(10, (vh - dh) / 3);
        }

        private int buttonX(int index) {
            var choices = choices();
            var x = dx + dw - 8;
            for (var i = choices.size() - 1; i >= index; i--) x -= buttonWidth(choices.get(i)) + (i == choices.size() - 1 ? 0 : 6);
            return x;
        }

        private int buttonWidth(Choice choice) {
            return Math.max(56, font.width(choice.label()) + 16);
        }

        final void render(GuiGraphics graphics, int mx, int my) {
            layoutBox();
            graphics.fill(dx, dy, dx + dw, dy + dh, QuillTheme.MENU);
            QuillCanvas.outline(graphics, dx, dy, dw, dh, QuillTheme.MENU_BORDER);
            graphics.fill(dx, dy, dx + dw, dy + 2, QuillTheme.ACCENT);
            graphics.drawString(font, title, dx + 10, dy + 10, QuillTheme.TEXT, false);
            renderContent(graphics, mx, my, dy + 24);

            var choices = choices();
            var by = dy + dh - 22;
            for (var i = 0; i < choices.size(); i++) {
                var choice = choices.get(i);
                var bx = buttonX(i);
                var bw = buttonWidth(choice);
                var hot = mx >= bx && mx < bx + bw && my >= by && my < by + 16;
                var colour = choice.primary() ? (hot ? 0xFFF0C25A : QuillTheme.ACCENT) : hot ? QuillTheme.BUTTON_HOVER : QuillTheme.BUTTON;
                graphics.fill(bx, by, bx + bw, by + 16, colour);
                drawCentred(graphics, font, choice.label(), bx + bw / 2, by + 4, choice.primary() ? 0xFF1A1405 : QuillTheme.TEXT);
            }
        }

        final void mouseClicked(double mx, double my) {
            layoutBox();
            if (mx < dx || my < dy || mx >= dx + dw || my >= dy + dh) return;
            var choices = choices();
            var by = dy + dh - 22;
            for (var i = 0; i < choices.size(); i++) {
                var bx = buttonX(i);
                if (mx >= bx && mx < bx + buttonWidth(choices.get(i)) && my >= by && my < by + 16) {
                    choices.get(i).action().run();
                    return;
                }
            }
            clickedContent(mx, my);
        }
    }

    private record Choice(String label, boolean primary, Runnable action) {
    }

    private final class InputDialog extends Dialog {
        private final String hint;
        private final QuillField field = new QuillField(ServerTransfers.MAX_PATH);
        private final Consumer<String> onConfirm;

        InputDialog(String title, String hint, String initial, Consumer<String> onConfirm) {
            super(title);
            this.hint = hint;
            this.onConfirm = onConfirm;
            field.setText(initial);
            var dot = initial.lastIndexOf('.');
            field.select(0, dot > 0 ? dot : initial.length());
        }

        @Override
        int contentHeight() {
            return 20;
        }

        @Override
        void renderContent(GuiGraphics graphics, int mx, int my, int top) {
            graphics.fill(dx + 10, top, dx + dw - 10, top + 16, QuillTheme.INPUT);
            field.render(graphics, font, dx + 14, top + 4, dw - 28, true, hint);
        }

        @Override
        List<Choice> choices() {
            return List.of(
                new Choice(CommonComponents.GUI_CANCEL.getString(), false, () -> dialog = null),
                new Choice(text("dialog.ok"), true, this::confirm)
            );
        }

        private void confirm() {
            var value = field.text().strip();
            dialog = null;
            if (!value.isEmpty()) onConfirm.accept(value);
        }

        @Override
        boolean keyPressed(int key, int scancode) {
            return field.keyPressed(key, scancode);
        }

        @Override
        boolean charTyped(char c) {
            return field.charTyped(c);
        }

        @Override
        void clickedContent(double mx, double my) {
            field.click(font, dx + 14, mx, Screen.hasShiftDown());
        }
    }

    private final class ChoiceDialog extends Dialog {
        private final List<FormattedCharSequence> lines;
        private final List<Choice> choices;

        ChoiceDialog(String title, String message, List<Choice> choices) {
            super(title);
            lines = font.split(Component.literal(message), Math.min(vw - 20, 300) - 20);
            this.choices = choices;
        }

        @Override
        int contentHeight() {
            return lines.size() * 10 + 4;
        }

        @Override
        void renderContent(GuiGraphics graphics, int mx, int my, int top) {
            for (var i = 0; i < lines.size(); i++) graphics.drawString(font, lines.get(i), dx + 10, top + i * 10, QuillTheme.TEXT_DIM, false);
        }

        @Override
        List<Choice> choices() {
            return choices;
        }
    }

    private final class HelpDialog extends Dialog {
        private static final String[][] KEYS = {
            { "Ctrl+S", "help.save" }, { "Ctrl+Shift+S", "help.save_all" }, { "F5 / Shift+F5", "help.run" },
            { "Ctrl+N", "help.new" }, { "Ctrl+W", "help.close" }, { "Ctrl+Tab", "help.tabs" },
            { "Ctrl+F / Ctrl+H", "help.find" }, { "Ctrl+G", "help.goto" }, { "Ctrl+D", "help.next_word" },
            { "Ctrl+/", "help.comment" }, { "Alt+Up / Down", "help.move" }, { "Shift+Alt+Up / Down", "help.copy" },
            { "Ctrl+Shift+K", "help.delete_line" }, { "Ctrl+Space", "help.suggest" }, { "Ctrl+B", "help.sidebar" },
            { "Ctrl+`", "help.terminal" }, { "Ctrl+= / Ctrl+-", "help.zoom" }, { "Esc", "help.escape" },
        };

        HelpDialog() {
            super(text("help.title"));
        }

        @Override
        int preferredWidth() {
            var keyWidth = 0;
            var labelWidth = 0;
            for (var key : KEYS) {
                keyWidth = Math.max(keyWidth, font.width(key[0]));
                labelWidth = Math.max(labelWidth, font.width(text(key[1])));
            }
            return keyWidth + labelWidth + 30;
        }

        @Override
        int contentHeight() {
            return KEYS.length * 10 + 2;
        }

        @Override
        void renderContent(GuiGraphics graphics, int mx, int my, int top) {
            var keyWidth = 0;
            for (var key : KEYS) keyWidth = Math.max(keyWidth, font.width(key[0]));
            for (var i = 0; i < KEYS.length; i++) {
                graphics.drawString(font, KEYS[i][0], dx + 10, top + i * 10, QuillTheme.ACCENT, false);
                graphics.drawString(font, text(KEYS[i][1]), dx + 18 + keyWidth, top + i * 10, QuillTheme.TEXT_DIM, false);
            }
        }

        @Override
        List<Choice> choices() {
            return List.of(new Choice(CommonComponents.GUI_DONE.getString(), true, () -> dialog = null));
        }
    }

    private void goToLine() {
        var file = workspace.activeFile();
        if (file == null || file.loading) return;
        dialog = new InputDialog(text("dialog.goto"), text("dialog.goto.hint", file.document.lineCount()), "", value -> {
            try {
                editor.goToLine(Integer.parseInt(value.strip()) - 1);
                setFocus(Focus.EDITOR);
            } catch (NumberFormatException e) {
                showError(text("message.not_a_number", value));
            }
        });
    }

    @Override
    public boolean mouseClicked(double guiX, double guiY, int button) {
        var mx = toVirtualX(guiX);
        var my = toVirtualY(guiY);

        var openMenu = menu;
        if (openMenu != null) {
            openMenu.click(mx, my);
            return true;
        }
        var openDialog = dialog;
        if (openDialog != null) {
            openDialog.mouseClicked(mx, my);
            return true;
        }

        if (my < TITLE_H) {
            if (inside(titleButton(0), mx, my)) {
                onClose();
            } else if (inside(titleButton(1), mx, my)) {
                stop();
            } else if (inside(titleButton(2), mx, my)) {
                run();
            }
            return true;
        }

        if (mx < ACTIVITY_W && my < vh - STATUS_H) {
            for (var i = 0; i < 4; i++) {
                var iy = activityY(i);
                if (my < iy || my >= iy + 22) continue;
                switch (i) {
                    case ACTIVITY_EXPLORER -> toggleSidebar();
                    case ACTIVITY_SEARCH -> {
                        if (editor.findOpen()) {
                            editor.closeFind();
                            setFocus(Focus.EDITOR);
                        } else {
                            editor.openFind(false);
                        }
                    }
                    case ACTIVITY_TERMINAL -> toggleTerminal();
                    default -> dialog = new HelpDialog();
                }
                return true;
            }
            return true;
        }

        if (workspace.sidebar) {
            var dx = ACTIVITY_W + sidebarW;
            if (mx >= dx && mx < dx + DIVIDER && my < vh - STATUS_H) {
                draggingDivider = true;
                return true;
            }
            if (explorer.mouseClicked(mx, my, button)) return true;
        }

        if (my >= TITLE_H && my < TITLE_H + TAB_H && mx >= editorX) {
            clickTabs(mx, button);
            return true;
        }

        var widget = terminal;
        if (panelH > 0 && my >= panelY && my < vh - STATUS_H && mx >= editorX) {
            var cx = vw - 18;
            if (mx >= cx - 3 && mx < cx + 10 && my >= panelY + 1 && my < panelY + 15) {
                toggleTerminal();
                return true;
            }
            setFocus(Focus.TERMINAL);
            if (widget != null) {
                widget.mouseClicked(mx, my, button);
                terminalMouseDown = true;
            }
            return true;
        }

        if (editor.contains(mx, my)) {
            if (!editor.findContains(mx, my)) setFocus(Focus.EDITOR);
            editor.mouseClicked(mx, my, button);
            return true;
        }
        return false;
    }

    private void clickTabs(double mx, int button) {
        var tx = editorX - tabScroll;
        for (var i = 0; i < workspace.files.size(); i++) {
            var tw = tabWidth(workspace.files.get(i));
            if (mx >= tx && mx < tx + tw) {
                var cx = tx + tw - 15;
                if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE || (button == 0 && mx >= cx - 2 && mx < cx + 11)) {
                    closeTab(i, true);
                } else if (button == 0) {
                    activate(i);
                    setFocus(Focus.EDITOR);
                }
                return;
            }
            tx += tw;
        }
    }

    @Override
    public boolean mouseDragged(double guiX, double guiY, int button, double dragX, double dragY) {
        var mx = toVirtualX(guiX);
        var my = toVirtualY(guiY);
        if (draggingDivider) {
            workspace.sidebarWidth = (int) Math.max(100, Math.min(vw / 2.0, mx - ACTIVITY_W));
            layout();
            return true;
        }
        var widget = terminal;
        if (terminalMouseDown && widget != null) {
            widget.mouseDragged(mx, my, button, dragX, dragY);
            return true;
        }
        editor.mouseDragged(mx, my);
        return true;
    }

    @Override
    public boolean mouseReleased(double guiX, double guiY, int button) {
        var mx = toVirtualX(guiX);
        var my = toVirtualY(guiY);
        draggingDivider = false;
        editor.mouseReleased();
        var widget = terminal;
        if (terminalMouseDown && widget != null) widget.mouseReleased(mx, my, button);
        terminalMouseDown = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double guiX, double guiY, double delta) {
        var mx = toVirtualX(guiX);
        var my = toVirtualY(guiY);
        if (dialog != null || menu != null) return true;
        if (my >= TITLE_H && my < TITLE_H + TAB_H && mx >= editorX) {
            tabScroll = Math.max(0, tabScroll - (int) Math.signum(delta) * 30);
            return true;
        }
        if (workspace.sidebar && explorer.mouseScrolled(mx, my, delta)) return true;
        var widget = terminal;
        if (panelH > 0 && widget != null && my >= panelY) {
            widget.mouseScrolled(mx, my, delta);
            return true;
        }
        return editor.mouseScrolled(mx, my, delta);
    }

    private void toggleSidebar() {
        workspace.sidebar = !workspace.sidebar;
        if (!workspace.sidebar && focus == Focus.EXPLORER) setFocus(Focus.EDITOR);
        layout();
    }

    private void toggleTerminal() {
        if (panelH > 0) {
            workspace.panel = false;
            layout();
            setFocus(Focus.EDITOR);
            return;
        }
        if (!canShowPanel()) {
            showError(text("message.no_room"));
            return;
        }
        workspace.panel = true;
        layout();
        setFocus(Focus.TERMINAL);
    }

    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        var ctrl = hasControlDown();
        var shift = hasShiftDown();
        var actual = KeyConverter.physicalToActual(key, scancode);

        var openDialog = dialog;
        if (openDialog != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                dialog = null;
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                openDialog.submit();
            } else {
                openDialog.keyPressed(key, scancode);
            }
            return true;
        }
        if (menu != null) {
            menu = null;
            if (key == GLFW.GLFW_KEY_ESCAPE) return true;
        }

        var widget = terminal;
        if (focus == Focus.TERMINAL && widget != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                setFocus(Focus.EDITOR);
                return true;
            }
            if (ctrl && key == GLFW.GLFW_KEY_GRAVE_ACCENT) {
                toggleTerminal();
                return true;
            }
            return widget.keyPressed(key, scancode, modifiers);
        }

        if (key == GLFW.GLFW_KEY_F5) {
            if (shift) {
                stop();
            } else {
                run();
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_F1) {
            dialog = new HelpDialog();
            return true;
        }
        if (key == GLFW.GLFW_KEY_F3) {
            if (!editor.findOpen()) editor.openFind(false);
            editor.findNext(!shift);
            return true;
        }

        if (ctrl && !hasAltDown()) {
            switch (actual) {
                case GLFW.GLFW_KEY_S -> {
                    if (shift) {
                        saveAll();
                    } else {
                        var file = workspace.activeFile();
                        if (file != null) save(file, null);
                    }
                    return true;
                }
                case GLFW.GLFW_KEY_W -> {
                    closeTab(workspace.active, true);
                    return true;
                }
                case GLFW.GLFW_KEY_TAB -> {
                    if (!workspace.files.isEmpty()) activate(Math.floorMod(workspace.active + (shift ? -1 : 1), workspace.files.size()));
                    return true;
                }
                case GLFW.GLFW_KEY_PAGE_DOWN, GLFW.GLFW_KEY_PAGE_UP -> {
                    if (!workspace.files.isEmpty()) {
                        activate(Math.floorMod(workspace.active + (actual == GLFW.GLFW_KEY_PAGE_DOWN ? 1 : -1), workspace.files.size()));
                    }
                    return true;
                }
                case GLFW.GLFW_KEY_N -> {
                    newFile(explorer.targetFolder());
                    return true;
                }
                case GLFW.GLFW_KEY_B -> {
                    toggleSidebar();
                    return true;
                }
                case GLFW.GLFW_KEY_GRAVE_ACCENT -> {
                    toggleTerminal();
                    return true;
                }
                case GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> {
                    zoomBy(1);
                    return true;
                }
                case GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> {
                    zoomBy(-1);
                    return true;
                }
                case GLFW.GLFW_KEY_0 -> {
                    zoomBy(0);
                    return true;
                }
                case GLFW.GLFW_KEY_F -> {
                    editor.openFind(false);
                    return true;
                }
                case GLFW.GLFW_KEY_H -> {
                    editor.openFind(true);
                    return true;
                }
                case GLFW.GLFW_KEY_G -> {
                    goToLine();
                    return true;
                }
                default -> {
                }
            }
        }

        switch (focus) {
            case FIND, REPLACE -> {
                if (key == GLFW.GLFW_KEY_ESCAPE) {
                    editor.closeFind();
                    setFocus(Focus.EDITOR);
                    return true;
                }
                editor.findKeyPressed(key, scancode, focus == Focus.REPLACE);
                return true;
            }
            case EXPLORER -> {
                if (key == GLFW.GLFW_KEY_ESCAPE) {
                    setFocus(Focus.EDITOR);
                    return true;
                }
                if (explorer.keyPressed(key)) return true;
            }
            default -> {
                if (editor.keyPressed(key, scancode)) return true;
            }
        }

        if (key == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scancode, int modifiers) {
        var widget = terminal;
        if (focus == Focus.TERMINAL && widget != null) return widget.keyReleased(key, scancode, modifiers);
        return true;
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        var openDialog = dialog;
        if (openDialog != null) return openDialog.charTyped(c);
        if (menu != null) return true;
        var widget = terminal;
        return switch (focus) {
            case TERMINAL -> widget != null && widget.charTyped(c, modifiers);
            case FIND -> editor.findCharTyped(c, false);
            case REPLACE -> editor.findCharTyped(c, true);
            case EXPLORER -> true;
            case EDITOR -> editor.charTyped(c, modifiers);
        };
    }

    @Override
    public void onClose() {
        if (terminal != null) terminal.setFocused(false);
        minecraft().setScreen(parent);
    }

    @Override
    public void removed() {
        if (terminal != null) terminal.setFocused(false);
        super.removed();
    }

    private net.minecraft.client.Minecraft minecraft() {
        var minecraft = this.minecraft;
        if (minecraft == null) throw new IllegalStateException("Screen is not open");
        return minecraft;
    }
}
