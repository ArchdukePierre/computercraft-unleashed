// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui;

import dan200.computercraft.client.gui.transfer.ClientExports;
import dan200.computercraft.shared.computer.transfer.ComputerFiles;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

public final class FileBrowserScreen extends Screen implements ComputerChildScreen {
    private static final Logger LOG = LoggerFactory.getLogger(FileBrowserScreen.class);

    private static final Component TITLE = Component.translatable("gui.computercraft.files");
    private static final Component UP = Component.translatable("gui.computercraft.files.up");
    private static final Component REFRESH = Component.translatable("gui.computercraft.files.refresh");
    private static final Component EXPORT = Component.translatable("gui.computercraft.files.export");
    private static final Component IMPORT = Component.translatable("gui.computercraft.files.import");
    private static final Component OPEN_FOLDER = Component.translatable("gui.computercraft.files.open_folder");
    private static final Component LOADING = Component.translatable("gui.computercraft.files.loading");
    private static final Component DROP_HINT = Component.translatable("gui.computercraft.files.drop_hint");

    private static final int ROW_HEIGHT = 12;

    private final AbstractComputerScreen<?> parent;
    private final Deque<Path> importQueue = new ArrayDeque<>();
    private String path = "";
    private int computerId = -1;
    private List<ComputerFiles.Entry> entries = List.of();
    private @Nullable Component status = LOADING;
    private @Nullable FileList list;
    private @Nullable Button exportButton;
    private @Nullable Button upButton;

    FileBrowserScreen(AbstractComputerScreen<?> parent) {
        super(TITLE);
        this.parent = parent;
    }

    @Override
    public Screen getParentScreen() {
        return parent;
    }

    @Override
    protected void init() {
        super.init();

        var list = this.list = new FileList(minecraft(), width, height, 32, height - 56, ROW_HEIGHT);
        list.setEntries(entries);
        addRenderableWidget(list);

        var buttonWidth = 70;
        var gap = 4;
        var total = buttonWidth * 6 + gap * 5;
        var x = (width - total) / 2;
        var y = height - 28;

        upButton = addRenderableWidget(Button.builder(UP, b -> goUp()).bounds(x, y, buttonWidth, 20).build());
        x += buttonWidth + gap;
        addRenderableWidget(Button.builder(REFRESH, b -> request(path)).bounds(x, y, buttonWidth, 20).build());
        x += buttonWidth + gap;
        exportButton = addRenderableWidget(Button.builder(EXPORT, b -> exportSelected()).bounds(x, y, buttonWidth, 20).build());
        x += buttonWidth + gap;
        addRenderableWidget(Button.builder(IMPORT, b -> pickImport()).bounds(x, y, buttonWidth, 20).build()).active = !parent.getMenu().isReadOnly();
        x += buttonWidth + gap;
        addRenderableWidget(Button.builder(OPEN_FOLDER, b -> openExportFolder()).bounds(x, y, buttonWidth, 20).build());
        x += buttonWidth + gap;
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, b -> onClose()).bounds(x, y, buttonWidth, 20).build());

        updateButtons();
        if (entries.isEmpty()) request(path);
    }

    void request(String newPath) {
        status = LOADING;
        parent.requestList(newPath, this::onList);
    }

    void onList(int computerId, String path, List<ComputerFiles.Entry> entries, @Nullable Component error) {
        this.computerId = computerId;
        if (error != null) {
            status = error;
            return;
        }

        this.path = path;
        this.entries = entries;
        status = entries.isEmpty() ? Component.translatable("gui.computercraft.files.empty") : null;
        if (list != null) list.setEntries(entries);
        updateButtons();
    }

    void onExport(ClientExports.Outcome outcome) {
        status = outcome.message();
    }

    void onImportResult(Component message) {
        status = message;
        request(path);
        startNextImport();
    }

    private void goUp() {
        if (path.isEmpty()) return;
        var slash = path.lastIndexOf('/');
        request(slash < 0 ? "" : path.substring(0, slash));
    }

    private void open(ComputerFiles.Entry entry) {
        if (entry.directory()) request(child(entry.name()));
    }

    private String child(String name) {
        return path.isEmpty() ? name : path + "/" + name;
    }

    private void exportSelected() {
        var selected = list == null ? null : list.getSelected();
        if (selected == null || selected.entry.directory()) return;

        var exports = parent.getExports();
        if (exports.isBusy()) return;

        var file = child(selected.entry.name());
        status = Component.translatable("gui.computercraft.files.exporting", "/" + file);
        parent.requestExport(file, false, this::onExport);
    }

    private void openExportFolder() {
        var folder = ClientExports.exportFolder(computerId);
        try {
            Files.createDirectories(folder);
        } catch (IOException e) {
            LOG.warn("Cannot create {}", folder, e);
        }
        Util.getPlatform().openFile(folder.toFile());
    }

    private void pickImport() {
        var result = TinyFileDialogs.tinyfd_openFileDialog(IMPORT.getString(), null, null, null, true);
        if (result == null || result.isEmpty()) return;
        for (var file : result.split("\\|", -1)) {
            if (!file.isEmpty()) importQueue.add(Path.of(file));
        }
        startNextImport();
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        for (var file : files) {
            if (Files.isRegularFile(file)) importQueue.add(file);
        }
        startNextImport();
    }

    private void startNextImport() {
        while (true) {
            var file = importQueue.poll();
            if (file == null) return;

            byte[] data;
            try {
                var size = Files.size(file);
                if (size > parent.getMenu().getUploadMaxSize()) {
                    status = Component.translatable("gui.computercraft.transfer.too_large", parent.getMenu().getUploadMaxSize());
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
            parent.importFile(target, data, this);
            return;
        }
    }

    private void updateButtons() {
        if (upButton != null) upButton.active = !path.isEmpty();
        if (exportButton != null) {
            var selected = list == null ? null : list.getSelected();
            exportButton.active = selected != null && !selected.entry.directory();
        }
    }

    @Override
    public void tick() {
        super.tick();
        parent.childTick();
        updateButtons();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft().setScreen(parent);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTicks);
        graphics.drawCenteredString(font, title, width / 2, 6, 0xFFFFFF);
        graphics.drawCenteredString(font, Component.literal("/" + path), width / 2, 18, 0xA0A0A0);

        var line = status != null ? status : DROP_HINT;
        graphics.drawCenteredString(font, line, width / 2, height - 44, 0xE0E0E0);
    }

    private Minecraft minecraft() {
        var minecraft = this.minecraft;
        if (minecraft == null) throw new IllegalStateException("Screen is not open");
        return minecraft;
    }

    private final class FileList extends ObjectSelectionList<FileList.Row> {
        FileList(Minecraft minecraft, int width, int height, int top, int bottom, int rowHeight) {
            super(minecraft, width, height, top, bottom, rowHeight);
        }

        void setEntries(List<ComputerFiles.Entry> entries) {
            clearEntries();
            for (var entry : entries) addEntry(new Row(entry));
            setScrollAmount(0);
        }

        @Override
        public int getRowWidth() {
            return Math.min(320, width - 40);
        }

        @Override
        protected int getScrollbarPosition() {
            return width / 2 + getRowWidth() / 2 + 6;
        }

        private final class Row extends ObjectSelectionList.Entry<Row> {
            final ComputerFiles.Entry entry;
            private long lastClick;

            Row(ComputerFiles.Entry entry) {
                this.entry = entry;
            }

            @Override
            public void render(GuiGraphics graphics, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovering, float partialTick) {
                var name = entry.directory() ? entry.name() + "/" : entry.name();
                graphics.drawString(font, name, left + 2, top + 1, entry.directory() ? 0x99CCFF : 0xFFFFFF);
                if (!entry.directory()) {
                    var size = PasteToFileScreen.formatSize(entry.size());
                    graphics.drawString(font, size, left + width - font.width(size) - 4, top + 1, 0xA0A0A0);
                }
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                if (button != 0) return false;
                setSelected(this);
                var now = Util.getMillis();
                if (now - lastClick < 250) open(entry);
                lastClick = now;
                return true;
            }

            @Override
            public Component getNarration() {
                return Component.literal(entry.name());
            }
        }
    }
}
