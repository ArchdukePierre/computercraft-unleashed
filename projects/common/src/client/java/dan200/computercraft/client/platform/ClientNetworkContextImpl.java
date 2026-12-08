// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.platform;

import com.google.auto.service.AutoService;
import dan200.computercraft.client.AnalyzerHud;
import dan200.computercraft.client.ArHud;
import dan200.computercraft.client.ClientTableFormatter;
import dan200.computercraft.client.gui.AbstractComputerScreen;
import dan200.computercraft.client.gui.ComputerPasswordScreen;
import dan200.computercraft.client.gui.OptionScreen;
import dan200.computercraft.client.network.ClientNetworking;
import dan200.computercraft.client.pocket.ClientPocketComputers;
import dan200.computercraft.client.render.HoloprojectorRenderer;
import dan200.computercraft.client.sound.SpeakerManager;
import dan200.computercraft.shared.command.text.TableBuilder;
import dan200.computercraft.shared.computer.core.ComputerState;
import dan200.computercraft.shared.computer.inventory.AbstractComputerMenu;
import dan200.computercraft.shared.computer.menu.ComputerMenu;
import dan200.computercraft.shared.computer.terminal.TerminalState;
import dan200.computercraft.shared.computer.transfer.ComputerFiles;
import dan200.computercraft.shared.computer.transfer.TransferStatus;
import dan200.computercraft.shared.computer.upload.UploadResult;
import dan200.computercraft.shared.config.Config;
import dan200.computercraft.shared.network.client.ClientNetworkContext;
import dan200.computercraft.shared.network.client.SharingStateClientMessage;
import dan200.computercraft.shared.network.server.MonitorResyncServerMessage;
import dan200.computercraft.shared.network.server.TerminalResyncServerMessage;
import dan200.computercraft.shared.nextgen.holo.HoloprojectorBlockEntity;
import dan200.computercraft.shared.peripheral.monitor.MonitorBlockEntity;
import dan200.computercraft.shared.peripheral.speaker.EncodedAudio;
import dan200.computercraft.shared.peripheral.speaker.SpeakerPosition;
import dan200.computercraft.shared.unleashed.ar.ArElement;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The client-side implementation of {@link ClientNetworkContext}.
 */
@AutoService(ClientNetworkContext.class)
public final class ClientNetworkContextImpl implements ClientNetworkContext {
    @Override
    public void handleChatTable(TableBuilder table) {
        ClientTableFormatter.INSTANCE.display(table);
    }

    @Override
    public void handleComputerTerminal(int containerId, TerminalState terminal) {
        Player player = Minecraft.getInstance().player;
        if (player == null || player.containerMenu.containerId != containerId) return;

        if (player.containerMenu instanceof AbstractComputerMenu menu) {
            if (!menu.applyTerminal(terminal)) ClientNetworking.sendToServer(new TerminalResyncServerMessage(menu));
        } else if (player.containerMenu instanceof ComputerMenu menu) {
            menu.updateTerminal(terminal);
        }
    }

    @Override
    public void handleMonitorData(BlockPos pos, @Nullable TerminalState terminal) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;

        var te = player.level().getBlockEntity(pos);
        if (!(te instanceof MonitorBlockEntity monitor)) return;

        if (!monitor.read(terminal)) {
            var now = Util.getMillis();
            var last = monitorResyncs.getOrDefault(pos, 0L);
            if (now - last > 1000) {
                monitorResyncs.put(pos.immutable(), now);
                if (monitorResyncs.size() > 256) monitorResyncs.clear();
                ClientNetworking.sendToServer(new MonitorResyncServerMessage(pos));
            }
        }
    }

    private final Map<BlockPos, Long> monitorResyncs = new HashMap<>();

    @Override
    public void handleTransferStatus(int containerId, int transferId, TransferStatus status, int received, @Nullable Component message) {
        var screen = computerScreen(containerId);
        if (screen != null) screen.onTransferStatus(transferId, status, received, message);
    }

    @Override
    public void handleClipboard(int containerId, String text) {
        if (!Config.clipboardFromComputers) return;
        var screen = computerScreen(containerId);
        if (screen != null) screen.onClipboard(text);
    }

    @Override
    public void handleComputerLabel(int containerId, @Nullable String label) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.containerMenu.containerId == containerId && player.containerMenu instanceof AbstractComputerMenu menu) {
            menu.setLabel(label);
        }
    }

    @Override
    public void handleFileList(int containerId, int computerId, int requestId, String path, List<ComputerFiles.Entry> entries, @Nullable Component error) {
        var screen = computerScreen(containerId);
        if (screen != null) screen.onFileList(computerId, requestId, path, entries, error);
    }

    @Override
    public void handleFileExport(int containerId, int computerId, int exportId, String path, int totalSize, int offset, byte[] data, @Nullable Component error) {
        var screen = computerScreen(containerId);
        if (screen != null) screen.onFileExport(computerId, exportId, path, totalSize, offset, data, error);
    }

    @Override
    public void handleHoloprojector(BlockPos pos, @Nullable TerminalState state, float scale, float opacity) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        if (player.level().getBlockEntity(pos) instanceof HoloprojectorBlockEntity projector) {
            HoloprojectorRenderer.forget(pos);
            projector.readClient(state, scale, opacity);
        } else {
            HoloprojectorRenderer.holdUntilLoaded(pos.immutable(), state, scale, opacity);
        }
    }

    @Override
    public void handleAnalyzerPackets(List<String> lines, int dropped, boolean stopped) {
        AnalyzerHud.add(lines, dropped, stopped);
    }

    @Override
    public void handleArOverlay(UUID controller, boolean visible, List<ArElement> elements) {
        ArHud.update(controller, visible, elements);
    }

    @Override
    public void handleComputerPassword(BlockPos pos, Component name, @Nullable Component error) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof ComputerPasswordScreen screen && screen.pos().equals(pos)) {
            screen.refused(error);
        } else {
            minecraft.setScreen(new ComputerPasswordScreen(pos, name, error));
        }
    }

    @Override
    public void handleSharingState(int containerId, SharingStateClientMessage.State state) {
        var screen = computerScreen(containerId);
        if (screen != null) screen.onSharingState(state);
    }

    private static @Nullable AbstractComputerScreen<?> computerScreen(int containerId) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.screen == null) return null;
        var screen = OptionScreen.unwrap(minecraft.screen);
        return screen instanceof AbstractComputerScreen<?> computer && computer.getMenu().containerId == containerId ? computer : null;
    }

    @Override
    public void handlePlayRecord(BlockPos pos, @Nullable SoundEvent sound, @Nullable String name) {
        var mc = Minecraft.getInstance();
        ClientPlatformHelper.get().playStreamingMusic(pos, sound);
        if (name != null) mc.gui.setNowPlaying(Component.literal(name));
    }

    @Override
    public void handlePocketComputerData(UUID instanceId, ComputerState state, int lightState, @Nullable TerminalState terminal) {
        ClientPocketComputers.setState(instanceId, state, lightState, terminal);
    }

    @Override
    public void handlePocketComputerDeleted(UUID instanceId) {
        ClientPocketComputers.remove(instanceId);
    }

    @Override
    public void handleSpeakerAudio(UUID source, SpeakerPosition.Message position, float volume, EncodedAudio buffer) {
        SpeakerManager.getSound(source).playAudio(reifyPosition(position), volume, buffer);
    }

    @Override
    public void handleSpeakerMove(UUID source, SpeakerPosition.Message position) {
        SpeakerManager.moveSound(source, reifyPosition(position));
    }

    @Override
    public void handleSpeakerPlay(UUID source, SpeakerPosition.Message position, ResourceLocation sound, float volume, float pitch) {
        SpeakerManager.getSound(source).playSound(reifyPosition(position), sound, volume, pitch);
    }

    @Override
    public void handleSpeakerStop(UUID source) {
        SpeakerManager.stopSound(source);
    }

    @Override
    public void handleUploadResult(int containerId, UploadResult result, @Nullable Component errorMessage) {
        var minecraft = Minecraft.getInstance();

        var screen = OptionScreen.unwrap(minecraft.screen);
        if (screen instanceof AbstractComputerScreen<?> && ((AbstractComputerScreen<?>) screen).getMenu().containerId == containerId) {
            ((AbstractComputerScreen<?>) screen).uploadResult(result, errorMessage);
        }
    }

    private static SpeakerPosition reifyPosition(SpeakerPosition.Message pos) {
        var minecraft = Minecraft.getInstance();
        Level level = minecraft.level;
        if (level != null && !level.dimension().location().equals(pos.level())) level = null;

        return new SpeakerPosition(
            level, pos.position(),
            level != null && pos.entity().isPresent() ? level.getEntity(pos.entity().getAsInt()) : null
        );
    }
}
