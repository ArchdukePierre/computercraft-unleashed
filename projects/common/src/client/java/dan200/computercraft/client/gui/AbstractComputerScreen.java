// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dan200.computercraft.client.gui;

import dan200.computercraft.client.gui.code.QuillScreen;
import dan200.computercraft.client.gui.home.HomePreferences;
import dan200.computercraft.client.gui.home.HomeView;
import dan200.computercraft.client.gui.transfer.ClientExports;
import dan200.computercraft.client.gui.transfer.ClientTransfers;
import dan200.computercraft.client.gui.widgets.ComputerSidebar;
import dan200.computercraft.client.gui.widgets.DynamicImageButton;
import dan200.computercraft.client.gui.widgets.TerminalWidget;
import dan200.computercraft.client.network.ClientNetworking;
import dan200.computercraft.core.input.UserComputerInput;
import dan200.computercraft.core.terminal.Terminal;
import dan200.computercraft.core.util.Nullability;
import dan200.computercraft.shared.computer.core.ComputerFamily;
import dan200.computercraft.shared.computer.inventory.AbstractComputerMenu;
import dan200.computercraft.shared.computer.transfer.ComputerFiles;
import dan200.computercraft.shared.computer.transfer.FileBrowser;
import dan200.computercraft.shared.computer.transfer.ServerTransfers;
import dan200.computercraft.shared.computer.transfer.TransferKind;
import dan200.computercraft.shared.computer.transfer.TransferStatus;
import dan200.computercraft.shared.computer.upload.FileUpload;
import dan200.computercraft.shared.computer.upload.UploadResult;
import dan200.computercraft.shared.config.Config;
import dan200.computercraft.shared.network.client.SharingStateClientMessage;
import dan200.computercraft.shared.network.server.ComputerLabelServerMessage;
import dan200.computercraft.shared.network.server.FileBrowseServerMessage;
import dan200.computercraft.shared.network.server.HomeLaunchServerMessage;
import dan200.computercraft.shared.network.server.UploadFileMessage;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static dan200.computercraft.core.util.Nullability.assertNonNull;

/**
 * The base class of all screens with a computer terminal (i.e. {@link ComputerScreen}). This works with
 * {@link AbstractComputerMenu} to handle the common behaviour such as the terminal, input and file uploading.
 *
 * @param <T> The concrete type of the associated menu.
 */
public abstract class AbstractComputerScreen<T extends AbstractComputerMenu> extends AbstractContainerScreen<T> {
    private static final Logger LOG = LoggerFactory.getLogger(AbstractComputerScreen.class);

    private static final Component OK = Component.translatable("gui.ok");

    public static final Component NAME_TOO_LONG = Component.translatable("gui.computercraft.upload.failed.name_too_long");
    public static final Component UPLOAD_CORRUPTED = Component.translatable("gui.computercraft.upload.failed.corrupted");
    public static final Component CANNOT_COMPUTE_CHECKSUM = Component.translatable("gui.computercraft.upload.failed.generic", "Cannot compute checksum");
    public static final Component TOO_MANY_FILES = Component.translatable("gui.computercraft.upload.failed.too_many_files");

    public static final Component NO_RESPONSE_TITLE = Component.translatable("gui.computercraft.upload.no_response");
    private static final Component WATCHING = Component.translatable("gui.computercraft.sharing.watching.title");
    private static final Component WATCHING_BADGE = Component.translatable("gui.computercraft.sharing.badge");
    public static final Component NO_RESPONSE_MSG = Component.translatable("gui.computercraft.upload.no_response.msg",
        Component.literal("import").withStyle(ChatFormatting.DARK_GRAY));

    protected @Nullable TerminalWidget terminal;
    protected Terminal terminalData;
    protected final ComputerFamily family;
    protected final UserComputerInput computerInput;
    protected final ClientComputerActions computerActions;

    protected final int sidebarYOffset;

    private long uploadNagDeadline = Long.MAX_VALUE;
    private final int uploadMaxSize;
    private final ItemStack displayStack;

    private final ClientTransfers transfers;
    private final ClientExports exports = new ClientExports();
    private @Nullable FileBrowserScreen fileBrowser;

    protected @Nullable HomeView home;
    private HomePreferences.View view = HomePreferences.View.TERMINAL;
    private boolean homeChecked;

    private @Nullable String pendingLaunch;
    private int pendingTicks;
    private int pendingOnTicks;

    private final Deque<FileTask> fileQueue = new ArrayDeque<>();
    private @Nullable FileTask fileInFlight;
    private int fileTaskTick;
    private int ticks;

    private int nextRequestId = 1;

    private sealed interface FileTask permits ListTask, ExportTask {
    }

    private record ListTask(int id, FileBrowser.Action action, String path, String target, FileListCallback callback) implements FileTask {
    }

    private record ExportTask(String path, boolean toMemory, Consumer<ClientExports.Outcome> callback) implements FileTask {
    }

    @FunctionalInterface
    public interface FileListCallback {
        void onList(int computerId, String path, List<ComputerFiles.Entry> entries, @Nullable Component error);
    }

    public AbstractComputerScreen(T container, Inventory player, Component title, int sidebarYOffset) {
        super(container, player, title);
        terminalData = container.getTerminal();
        family = container.getFamily();
        displayStack = container.getDisplayStack();
        uploadMaxSize = container.getUploadMaxSize();
        transfers = new ClientTransfers(menu);
        computerInput = new UserComputerInput(new ClientComputerInput(menu, transfers), menu.getTerminal());
        computerActions = new ClientComputerActions(menu, this::refuseWatching);
        this.sidebarYOffset = sidebarYOffset;
    }

    public ClientTransfers getTransfers() {
        return transfers;
    }

    public ClientExports getExports() {
        return exports;
    }

    protected abstract TerminalWidget createTerminal();

    protected @Nullable HomeView createHome(TerminalWidget terminal) {
        return null;
    }

    protected final TerminalWidget getTerminal() {
        if (terminal == null) throw new IllegalStateException("Screen has not been initialised yet");
        return terminal;
    }

    @Override
    protected void init() {
        super.init();

        var terminal = this.terminal = addRenderableWidget(createTerminal());

        if (!homeChecked) {
            homeChecked = true;
            home = createHome(terminal);
            if (home != null) view = HomePreferences.initialView(menu.getComputerId(), menu.canManage());
        }
        var home = this.home;
        if (home != null) {
            home.setX(terminal.getX());
            home.setY(terminal.getY());
            addRenderableWidget(home);
        }

        ComputerSidebar.addButtons(
            menu::isOn, computerActions, this::openPasteToFile, this::openFiles,
            home == null ? null : this::toggleHome, () -> view == HomePreferences.View.HOME,
            this::addRenderableWidget, leftPos, topPos + sidebarYOffset
        );
        applyView();
        if (home != null && view == HomePreferences.View.HOME) home.onShown();
    }

    public Terminal getTerminalData() {
        return terminalData;
    }

    public UserComputerInput getComputerInput() {
        return computerInput;
    }

    public ClientComputerActions getComputerActions() {
        return computerActions;
    }

    public void writeFile(String path, byte[] data, boolean overwrite, Consumer<ClientTransfers.Result> callback) {
        transfers.startWriteFile(path, data, overwrite, callback);
    }

    public void openQuill(@Nullable String path) {
        if (!menu.canReadFiles()) {
            refuseOwnerOnly(Component.translatable("gui.computercraft.home.app.quill"));
            return;
        }
        minecraft().setScreen(new QuillScreen(this, path));
    }

    private void refuseWatching() {
        var watching = Component.translatable("gui.computercraft.sharing.watching");
        var home = this.home;
        if (home != null && view == HomePreferences.View.HOME) {
            home.showMessage(watching);
        } else {
            toast(WATCHING, watching);
        }
    }

    public void onSharingState(SharingStateClientMessage.State state) {
        var home = this.home;
        if (home != null) home.onSharingState(state);
    }

    private void refuseOwnerOnly(Component title) {
        var locked = Component.translatable("gui.computercraft.home.locked");
        var home = this.home;
        if (home != null && view == HomePreferences.View.HOME) {
            home.showMessage(locked);
        } else {
            toast(title, locked);
        }
    }

    public @Nullable HomeView getHomeView() {
        return home;
    }

    public boolean isHomeShown() {
        return home != null && view == HomePreferences.View.HOME;
    }

    public void showHome() {
        var home = this.home;
        if (home == null) return;
        view = HomePreferences.View.HOME;
        HomePreferences.remember(menu.getComputerId(), view);
        applyView();
        home.onShown();
    }

    public void showTerminal() {
        view = HomePreferences.View.TERMINAL;
        HomePreferences.remember(menu.getComputerId(), view);
        if (home != null) home.closeSheet();
        applyView();
    }

    private void toggleHome() {
        if (view == HomePreferences.View.HOME) {
            showTerminal();
        } else {
            showHome();
        }
    }

    private void applyView() {
        var terminal = getTerminal();
        var home = this.home;
        var showHome = home != null && view == HomePreferences.View.HOME;
        terminal.visible = terminal.active = !showHome;
        if (home != null) home.visible = home.active = showHome;
        setFocused(home != null && showHome ? home : terminal);
    }

    private GuiEventListener activeView() {
        var home = this.home;
        return home != null && view == HomePreferences.View.HOME ? home : getTerminal();
    }

    protected final HomeView.Host homeHost() {
        return new HomeView.Host() {
            @Override
            public AbstractComputerMenu menu() {
                return menu;
            }

            @Override
            public ClientComputerActions actions() {
                return computerActions;
            }

            @Override
            public void showTerminal() {
                AbstractComputerScreen.this.showTerminal();
            }

            @Override
            public boolean typeInTerminal(int key, int scancode, int modifiers) {
                AbstractComputerScreen.this.showTerminal();
                var terminal = getTerminal();
                if (hasShiftDown()) terminal.keyPressed(GLFW.GLFW_KEY_LEFT_SHIFT, 0, 0);
                if (hasControlDown()) terminal.keyPressed(GLFW.GLFW_KEY_LEFT_CONTROL, 0, 0);
                if (hasAltDown()) terminal.keyPressed(GLFW.GLFW_KEY_LEFT_ALT, 0, 0);
                return terminal.keyPressed(key, scancode, modifiers);
            }

            @Override
            public boolean typeCharInTerminal(char c, int modifiers) {
                AbstractComputerScreen.this.showTerminal();
                return getTerminal().charTyped(c, modifiers);
            }

            @Override
            public void openQuill(@Nullable String path) {
                AbstractComputerScreen.this.openQuill(path);
            }

            @Override
            public void cancelTransfer() {
                transfers.cancel();
            }

            @Override
            public void launch(String command) {
                AbstractComputerScreen.this.launch(command);
            }

            @Override
            public void listFiles(String path, HomeView.FileListCallback callback) {
                requestList(path, (id, listed, entries, error) -> callback.onList(listed, entries, error));
            }

            @Override
            public void rename(@Nullable String label) {
                ClientNetworking.sendToServer(new ComputerLabelServerMessage(menu, label));
            }

            @Override
            public String clipboard() {
                return minecraft().keyboardHandler.getClipboard();
            }

            @Override
            public void writeFile(String path, byte[] data, boolean overwrite, Consumer<ClientTransfers.Result> callback) {
                transfers.startWriteFile(path, data, overwrite, callback);
            }

            @Override
            public void onWriteResult(String path, byte[] data, ClientTransfers.Result result) {
                handleWriteResult(path, data, result);
            }

            @Override
            public boolean isExporting() {
                return exports.isBusy();
            }

            @Override
            public void exportFile(String path, Consumer<ClientExports.Outcome> callback) {
                requestExport(path, false, callback);
            }

            @Override
            public void openExportFolder() {
                var folder = ClientExports.exportFolder(menu.getComputerId());
                try {
                    Files.createDirectories(folder);
                } catch (IOException e) {
                    LOG.warn("Cannot create {}", folder, e);
                }
                Util.getPlatform().openFile(folder.toFile());
            }

            @Override
            public void toast(Component title, @Nullable Component message) {
                AbstractComputerScreen.this.toast(title, message);
            }
        };
    }

    public void launch(String command) {
        if (menu.isReadOnly()) {
            refuseWatching();
            return;
        }
        showTerminal();
        if (command.length() > HomeLaunchServerMessage.MAX_LENGTH) command = command.substring(0, HomeLaunchServerMessage.MAX_LENGTH);
        if (menu.isOn()) {
            ClientNetworking.sendToServer(new HomeLaunchServerMessage(menu, command));
            pendingLaunch = null;
        } else {
            computerActions.turnOn();
            pendingLaunch = command;
            pendingTicks = 0;
            pendingOnTicks = 0;
        }
    }

    private void tickPendingLaunch() {
        var command = pendingLaunch;
        if (command == null) return;
        if (menu.isOn()) {
            if (++pendingOnTicks >= 10) {
                pendingLaunch = null;
                ClientNetworking.sendToServer(new HomeLaunchServerMessage(menu, command));
            }
        } else if (++pendingTicks > 200) {
            pendingLaunch = null;
        }
    }

    public void requestList(String path, FileListCallback callback) {
        fileQueue.add(new ListTask(nextRequestId++, FileBrowser.Action.LIST, path, "", callback));
        pumpFiles();
    }

    public void requestFileChange(FileBrowser.Action action, String path, String target, FileListCallback callback) {
        fileQueue.add(new ListTask(nextRequestId++, action, path, target, callback));
        pumpFiles();
    }

    public void requestExport(String path, boolean toMemory, Consumer<ClientExports.Outcome> callback) {
        fileQueue.add(new ExportTask(path, toMemory, callback));
        pumpFiles();
    }

    private void pumpFiles() {
        var inFlight = fileInFlight;
        if (inFlight != null && ticks - fileTaskTick > 200) {
            fileInFlight = null;
            var timedOut = Component.translatable("gui.computercraft.transfer.timed_out");
            if (inFlight instanceof ListTask list) {
                list.callback().onList(menu.getComputerId(), list.path(), List.of(), timedOut);
            } else if (inFlight instanceof ExportTask export) {
                exports.cancel();
                export.callback().accept(new ClientExports.Outcome(false, timedOut, null));
            }
        }
        if (fileInFlight != null) return;

        while (true) {
            var next = fileQueue.poll();
            if (next == null) return;

            var tooLong = Component.translatable("gui.computercraft.transfer.path_too_long", ServerTransfers.MAX_PATH);
            if (next instanceof ListTask list) {
                if (list.path().length() > ServerTransfers.MAX_PATH || list.target().length() > ServerTransfers.MAX_PATH) {
                    list.callback().onList(menu.getComputerId(), list.path(), List.of(), tooLong);
                    continue;
                }
                fileInFlight = next;
                fileTaskTick = ticks;
                ClientNetworking.sendToServer(new FileBrowseServerMessage(menu, list.id(), list.action(), list.path(), list.target()));
            } else if (next instanceof ExportTask export) {
                if (export.path().length() > ServerTransfers.MAX_PATH) {
                    export.callback().accept(new ClientExports.Outcome(false, tooLong, null));
                    continue;
                }
                fileInFlight = next;
                fileTaskTick = ticks;
                exports.expect(export.path(), export.toMemory());
                ClientNetworking.sendToServer(new FileBrowseServerMessage(menu, FileBrowser.Action.EXPORT, export.path()));
            }
            return;
        }
    }

    public void childTick() {
        ticks++;
        tickPendingLaunch();
        if (fileInFlight != null || !fileQueue.isEmpty()) pumpFiles();
        transfers.tick();
    }

    @Override
    public void containerTick() {
        super.containerTick();
        ticks++;
        getTerminal().update();
        if (home != null) home.tick();
        tickPendingLaunch();
        if (fileInFlight != null || !fileQueue.isEmpty()) pumpFiles();
        transfers.tick();

        if (uploadNagDeadline != Long.MAX_VALUE && Util.getNanos() >= uploadNagDeadline) {
            new ItemToast(minecraft(), displayStack, NO_RESPONSE_TITLE, NO_RESPONSE_MSG, ItemToast.TRANSFER_NO_RESPONSE_TOKEN)
                .showOrReplace(minecraft().getToasts());
            uploadNagDeadline = Long.MAX_VALUE;
        }
    }

    @Override
    public boolean keyPressed(int key, int scancode, int modifiers) {
        var home = this.home;
        var homeDialog = home != null && view == HomePreferences.View.HOME && home.hasSheet();
        if (key == GLFW.GLFW_KEY_ESCAPE && home != null && homeDialog) {
            home.closeSheet();
            return true;
        }

        if (!homeDialog && KeyConverter.physicalToActual(key, scancode) == GLFW.GLFW_KEY_V && hasControlDown() && hasShiftDown() && !hasAltDown()) {
            openPasteToFile();
            return true;
        }

        // Forward the tab key to the terminal, rather than moving between controls.
        if (key == GLFW.GLFW_KEY_TAB && getFocused() != null && getFocused() == terminal) {
            return getFocused().keyPressed(key, scancode, modifiers);
        }

        return super.keyPressed(key, scancode, modifiers);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        var home = this.home;
        if (home != null && home.visible && home.isTracking()) {
            setDragging(false);
            return home.mouseReleased(x, y, button);
        }

        // Reimplement ContainerEventHandler.mouseReleased, as it's not called in vanilla (it is in Forge, but that
        // shouldn't matter).
        setDragging(false);
        var child = getChildAt(x, y);
        if (child.isPresent() && child.get().mouseReleased(x, y, button)) return true;

        return super.mouseReleased(x, y, button);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTicks);
        renderTransferProgress(graphics);
        if (menu.isReadOnly()) renderWatching(graphics);
        renderTooltip(graphics, mouseX, mouseY);
    }

    private void renderWatching(GuiGraphics graphics) {
        var label = WATCHING_BADGE;
        var w = font.width(label) + 10;
        var x = leftPos + (imageWidth - w) / 2;
        var y = topPos >= 14 ? topPos - 13 : topPos + imageHeight + 2;
        graphics.fill(x, y, x + w, y + 12, 0xD0101418);
        graphics.fill(x, y + 11, x + w, y + 12, 0xFFF0B43C);
        graphics.drawString(font, label, x + 5, y + 2, 0xF0B43C, false);
    }

    private void renderTransferProgress(GuiGraphics graphics) {
        var progress = transfers.progress();
        if (progress < 0) return;

        var label = Component.translatable(
            transfers.currentKind() == TransferKind.PASTE ? "gui.computercraft.transfer.progress.paste" : "gui.computercraft.transfer.progress.file",
            PasteToFileScreen.formatSize(transfers.currentSize()), (int) (progress * 100)
        );
        var x = leftPos;
        var y = topPos - 12;
        var width = Math.max(font.width(label) + 8, 80);
        graphics.fill(x, y, x + width, y + 11, 0xC0000000);
        graphics.fill(x, y + 10, x + (int) (width * progress), y + 11, 0xFF55AAFF);
        graphics.drawString(font, label, x + 4, y + 1, 0xFFFFFF);
    }

    public void openPasteToFile() {
        openPasteToFile(minecraft().keyboardHandler.getClipboard());
    }

    public void openPasteToFile(String text) {
        if (menu.isReadOnly()) {
            refuseWatching();
            return;
        }
        if (!menu.canManage()) {
            refuseOwnerOnly(Component.translatable("gui.computercraft.paste_to_file"));
            return;
        }
        var home = this.home;
        if (text.isEmpty()) {
            if (home != null && view == HomePreferences.View.HOME) {
                home.showMessage(Component.translatable("gui.computercraft.paste_to_file.empty"));
            } else {
                alert(Component.translatable("gui.computercraft.paste_to_file"), Component.translatable("gui.computercraft.paste_to_file.empty"));
            }
            return;
        }

        if (home != null) {
            var fromTerminal = view == HomePreferences.View.TERMINAL;
            showHome();
            home.openPaste(text, fromTerminal);
            return;
        }
        minecraft().setScreen(new PasteToFileScreen(this, text));
    }

    public void openFiles() {
        if (!menu.canReadFiles()) {
            refuseOwnerOnly(Component.translatable("gui.computercraft.files"));
            return;
        }
        var home = this.home;
        if (home != null) {
            var fromTerminal = view == HomePreferences.View.TERMINAL;
            showHome();
            home.openFiles(fromTerminal);
            return;
        }

        var browser = fileBrowser;
        if (browser == null) browser = fileBrowser = new FileBrowserScreen(this);
        minecraft().setScreen(browser);
    }

    public void writeFile(String path, byte[] data, boolean overwrite) {
        transfers.startWriteFile(path, data, overwrite, result -> handleWriteResult(path, data, result));
    }

    private void handleWriteResult(String path, byte[] data, ClientTransfers.Result result) {
        switch (result.status()) {
            case DONE -> toast(Component.translatable("gui.computercraft.paste_to_file"), result.message());
            case EXISTS -> confirmOverwrite(result.message(), () -> writeFile(path, data, true), this);
            default -> alert(Component.translatable("gui.computercraft.transfer.failed"), messageOrDefault(result.message()));
        }
    }

    void importFile(String path, byte[] data, FileBrowserScreen browser) {
        transfers.startWriteFile(path, data, false, result -> handleImport(path, data, browser, result));
    }

    private void handleImport(String path, byte[] data, FileBrowserScreen browser, ClientTransfers.Result result) {
        switch (result.status()) {
            case EXISTS -> confirmOverwrite(result.message(), () -> {
                minecraft().setScreen(browser);
                transfers.startWriteFile(path, data, true, r -> handleImport(path, data, browser, r));
            }, browser);
            default -> browser.onImportResult(messageOrDefault(result.message()));
        }
    }

    private void confirmOverwrite(@Nullable Component message, Runnable overwrite, Screen returnTo) {
        OptionScreen.show(minecraft(), Component.translatable("gui.computercraft.transfer.replace_title"), messageOrDefault(message), List.of(
            OptionScreen.newButton(Component.translatable("gui.computercraft.transfer.replace"), b -> {
                minecraft().setScreen(returnTo);
                overwrite.run();
            }),
            OptionScreen.newButton(CommonComponents.GUI_CANCEL, b -> minecraft().setScreen(returnTo))
        ), () -> minecraft().setScreen(returnTo));
    }

    public void onTransferStatus(int id, TransferStatus status, int received, @Nullable Component message) {
        var wasPaste = transfers.currentKind() == TransferKind.PASTE;
        transfers.onStatus(id, status, received, message);
        if (wasPaste && status == TransferStatus.FAILED) {
            alert(Component.translatable("gui.computercraft.transfer.failed"), messageOrDefault(message));
        }
    }

    public void onClipboard(String text) {
        minecraft().keyboardHandler.setClipboard(text);
    }

    public void onFileList(int computerId, int requestId, String path, List<ComputerFiles.Entry> entries, @Nullable Component error) {
        var task = fileInFlight;
        if (task instanceof ListTask list && list.id() == requestId) {
            fileInFlight = null;
            list.callback().onList(computerId, path, entries, error);
        }
        pumpFiles();
    }

    public void onFileExport(int computerId, int exportId, String path, int totalSize, int offset, byte[] data, @Nullable Component error) {
        var outcome = exports.onChunk(computerId, exportId, path, totalSize, offset, data, error);
        fileTaskTick = ticks;
        if (outcome == null) return;

        var task = fileInFlight;
        if (task instanceof ExportTask export) {
            fileInFlight = null;
            export.callback().accept(outcome);
            pumpFiles();
            if (export.toMemory()) return;
        } else if (fileBrowser != null) {
            fileBrowser.onExport(outcome);
        }
        toast(Component.translatable("gui.computercraft.files.export"), outcome.message());
    }

    private void toast(Component title, @Nullable Component message) {
        new ItemToast(minecraft(), displayStack, title, messageOrDefault(message), ItemToast.TRANSFER_NO_RESPONSE_TOKEN)
            .showOrReplace(minecraft().getToasts());
    }

    private static Component messageOrDefault(@Nullable Component message) {
        return message != null ? message : Component.translatable("gui.computercraft.transfer.failed");
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        var changed = super.mouseClicked(x, y, button);
        // Clicking the terminate/shutdown button steals focus, which means then pressing "enter" will click the button
        // again. Restore the focus to the terminal in these cases.
        if (getFocused() instanceof DynamicImageButton) setFocused(activeView());
        return changed;
    }

    @Override
    public void removed() {
        super.removed();
        if (home != null) home.close();
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double deltaX, double deltaY) {
        return (getFocused() != null && getFocused().mouseDragged(x, y, button, deltaX, deltaY))
            || super.mouseDragged(x, y, button, deltaX, deltaY);
    }

    @Override
    public void setFocused(@Nullable GuiEventListener listener) {
        // Don't clear and re-focus if we're already focused.
        if (listener != getFocused()) super.setFocused(listener);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // Skip rendering labels.
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (files.isEmpty()) return;
        if (menu.isReadOnly()) {
            refuseWatching();
            return;
        }

        var home = this.home;
        if (home != null && view == HomePreferences.View.HOME && home.onFilesDrop(files)) return;

        if (isHomeShown()) showTerminal();

        if (!menu.isOn()) {
            alert(UploadResult.FAILED_TITLE, UploadResult.COMPUTER_OFF_MSG);
            return;
        }

        long size = 0;

        List<FileUpload> toUpload = new ArrayList<>();
        for (var file : files) {
            // TODO: Recurse directories? If so, we probably want to shunt this off-thread.
            if (!Files.isRegularFile(file)) continue;

            try (var sbc = Files.newByteChannel(file)) {
                var fileSize = sbc.size();
                if (fileSize > uploadMaxSize || (size += fileSize) >= uploadMaxSize) {
                    alert(UploadResult.FAILED_TITLE, UploadResult.TOO_MUCH_MSG);
                    return;
                }

                var fileName = file.getFileName();
                var name = fileName == null ? "unknown" : fileName.toString();
                if (name.length() > UploadFileMessage.MAX_FILE_NAME) {
                    alert(UploadResult.FAILED_TITLE, NAME_TOO_LONG);
                    return;
                }

                var buffer = ByteBuffer.allocateDirect((int) fileSize);
                sbc.read(buffer);
                buffer.flip();

                var digest = FileUpload.getDigest(buffer);
                if (digest == null) {
                    alert(UploadResult.FAILED_TITLE, UPLOAD_CORRUPTED);
                    return;
                }

                toUpload.add(new FileUpload(name, buffer, digest));
            } catch (IOException e) {
                LOG.error("Failed uploading files", e);
                alert(UploadResult.FAILED_TITLE, CANNOT_COMPUTE_CHECKSUM);
            }
        }

        if (toUpload.size() > UploadFileMessage.MAX_FILES) {
            alert(UploadResult.FAILED_TITLE, TOO_MANY_FILES);
            return;
        }

        if (!toUpload.isEmpty()) UploadFileMessage.send(menu, toUpload, ClientNetworking::sendToServer);
    }

    public void uploadResult(UploadResult result, @Nullable Component message) {
        switch (result) {
            case QUEUED -> {
                if (Config.uploadNagDelay > 0) {
                    uploadNagDeadline = Util.getNanos() + TimeUnit.SECONDS.toNanos(Config.uploadNagDelay);
                }
            }
            case CONSUMED -> uploadNagDeadline = Long.MAX_VALUE;
            case ERROR -> alert(UploadResult.FAILED_TITLE, assertNonNull(message));
        }
    }

    private void alert(Component title, Component message) {
        OptionScreen.show(minecraft(), title, message,
            List.of(OptionScreen.newButton(OK, b -> minecraft().setScreen(this))),
            () -> minecraft().setScreen(this)
        );
    }

    private Minecraft minecraft() {
        return Nullability.assertNonNull(minecraft);
    }
}
