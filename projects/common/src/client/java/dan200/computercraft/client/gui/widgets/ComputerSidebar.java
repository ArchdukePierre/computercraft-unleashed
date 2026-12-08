// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.widgets;

import dan200.computercraft.client.gui.ClientComputerActions;
import dan200.computercraft.client.gui.GuiSprites;
import dan200.computercraft.client.gui.widgets.DynamicImageButton.HintedMessage;
import dan200.computercraft.client.render.SpriteRenderer;
import dan200.computercraft.shared.computer.inventory.AbstractComputerMenu;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Registers buttons to interact with a computer.
 */
public final class ComputerSidebar {
    public static final Component TURN_ON = Component.translatable("gui.computercraft.tooltip.turn_on");
    public static final Component SHUT_DOWN_MSG = Component.translatable("gui.computercraft.tooltip.turn_off");
    public static final Component SHUT_DOWN_KEY = Component.translatable("gui.computercraft.tooltip.turn_off.key");
    public static final Component TERMINATE_MSG = Component.translatable("gui.computercraft.tooltip.terminate");
    public static final Component TERMINATE_KEY = Component.translatable("gui.computercraft.tooltip.terminate.key");

    private static final int ICON_WIDTH = 12;
    private static final int ICON_HEIGHT = 12;
    private static final int ICON_MARGIN = 2;

    private static final int CORNERS_BORDER = 3;
    private static final int FULL_BORDER = CORNERS_BORDER + ICON_MARGIN;

    public static final Component PASTE_FILE_MSG = Component.translatable("gui.computercraft.tooltip.paste_file");
    public static final Component PASTE_FILE_KEY = Component.translatable("gui.computercraft.tooltip.paste_file.key");
    public static final Component FILES_MSG = Component.translatable("gui.computercraft.tooltip.files");
    public static final Component FILES_KEY = Component.translatable("gui.computercraft.tooltip.files.key");

    public static final Component HOME_MSG = Component.translatable("gui.computercraft.tooltip.home");
    public static final Component HOME_KEY = Component.translatable("gui.computercraft.tooltip.home.key");
    public static final Component TERMINAL_MSG = Component.translatable("gui.computercraft.tooltip.terminal");
    public static final Component TERMINAL_KEY = Component.translatable("gui.computercraft.tooltip.terminal.key");

    private static final int TEX_HEIGHT = 14;

    private ComputerSidebar() {
    }

    public static void addButtons(BooleanSupplier isOn, ClientComputerActions actions, Consumer<AbstractWidget> add, int x, int y) {
        addButtons(isOn, actions, () -> {
        }, () -> {
        }, null, () -> false, add, x, y);
    }

    public static void addButtons(
        BooleanSupplier isOn, ClientComputerActions actions, Runnable pasteToFile, Runnable openFiles,
        @Nullable Runnable toggleHome, BooleanSupplier homeShown, Consumer<AbstractWidget> add, int x, int y
    ) {
        x += CORNERS_BORDER + 1;
        y += CORNERS_BORDER + ICON_MARGIN;

        if (toggleHome != null) {
            var toHome = new HintedMessage(HOME_MSG, HOME_KEY);
            var toTerminal = new HintedMessage(TERMINAL_MSG, TERMINAL_KEY);
            add.accept(new DynamicImageButton(
                x, y, ICON_WIDTH, ICON_HEIGHT,
                h -> homeShown.getAsBoolean() ? GuiSprites.TERMINAL.get(h) : GuiSprites.HOME.get(h),
                b -> toggleHome.run(),
                () -> homeShown.getAsBoolean() ? toTerminal : toHome
            ));
            y += ICON_HEIGHT + ICON_MARGIN * 2;
        }

        var turnOn = new HintedMessage(TURN_ON, (Component) null);
        var turnOff = new HintedMessage(SHUT_DOWN_MSG, SHUT_DOWN_KEY);
        add.accept(new DynamicImageButton(
            x, y, ICON_WIDTH, ICON_HEIGHT,
            h -> isOn.getAsBoolean() ? GuiSprites.TURNED_ON.get(h) : GuiSprites.TURNED_OFF.get(h),
            b -> toggleComputer(isOn, actions),
            () -> isOn.getAsBoolean() ? turnOff : turnOn
        ));

        y += ICON_HEIGHT + ICON_MARGIN * 2;

        add.accept(new DynamicImageButton(
            x, y, ICON_WIDTH, ICON_HEIGHT,
            GuiSprites.TERMINATE::get,
            b -> actions.terminate(),
            new HintedMessage(TERMINATE_MSG, TERMINATE_KEY)
        ));

        y += ICON_HEIGHT + ICON_MARGIN * 2;
        add.accept(new DynamicImageButton(
            x, y, ICON_WIDTH, ICON_HEIGHT,
            GuiSprites.PASTE_FILE::get,
            b -> pasteToFile.run(),
            new HintedMessage(PASTE_FILE_MSG, PASTE_FILE_KEY)
        ));

        y += ICON_HEIGHT + ICON_MARGIN * 2;
        add.accept(new DynamicImageButton(
            x, y, ICON_WIDTH, ICON_HEIGHT,
            GuiSprites.FILES::get,
            b -> openFiles.run(),
            new HintedMessage(FILES_MSG, FILES_KEY)
        ));
    }

    public static void renderBackground(SpriteRenderer renderer, GuiSprites.ComputerTextures textures, int x, int y) {
        renderBackground(renderer, textures, x, y, 4);
    }

    public static void renderBackground(SpriteRenderer renderer, GuiSprites.ComputerTextures textures, int x, int y, int buttons) {
        var texture = textures.sidebar();
        if (texture == null) throw new NullPointerException(textures + " has no sidebar texture");
        var sprite = GuiSprites.get(texture);

        var height = (ICON_HEIGHT + ICON_MARGIN * 2) * buttons + CORNERS_BORDER * 2;
        renderer.blitVerticalSliced(sprite, x, y, AbstractComputerMenu.SIDEBAR_WIDTH, height, FULL_BORDER, FULL_BORDER, TEX_HEIGHT);
    }

    private static void toggleComputer(BooleanSupplier isOn, ClientComputerActions actions) {
        if (isOn.getAsBoolean()) {
            actions.shutdown();
        } else {
            actions.turnOn();
        }
    }
}
