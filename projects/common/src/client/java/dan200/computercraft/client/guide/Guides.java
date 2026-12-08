// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide;

import com.mojang.blaze3d.platform.InputConstants;
import dan200.computercraft.client.guide.scenes.GuideContent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Guides {
    public static final KeyMapping KEY = new KeyMapping("key.computercraft.guide", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.computercraft");

    private static final int HOLD = 12;

    private static @Nullable List<GuideScene> all;
    private static final Map<Item, List<GuideScene>> BY_ITEM = new HashMap<>();

    private static @Nullable Item hovered;
    private static long hoveredAt;
    private static int held;

    private Guides() {
    }

    private static List<GuideScene> load() {
        var scenes = all;
        if (scenes != null) return scenes;
        var list = new ArrayList<GuideScene>();
        GuideContent.register(list::add);
        for (var scene : list) {
            for (var stack : scene.items) BY_ITEM.computeIfAbsent(stack.getItem(), k -> new ArrayList<>()).add(scene);
        }
        all = Collections.unmodifiableList(list);
        return all;
    }

    public static List<GuideScene> all() {
        return load();
    }

    public static List<GuideScene> forItem(Item item) {
        load();
        return BY_ITEM.getOrDefault(item, List.of());
    }

    public static boolean has(Item item) {
        return !forItem(item).isEmpty();
    }

    public static void open(Item item, @Nullable Screen parent) {
        var scenes = forItem(item);
        if (scenes.isEmpty()) return;
        Minecraft.getInstance().setScreen(new GuideScreen(scenes, 0, parent));
    }

    public static void onTooltip(ItemStack stack, List<Component> lines) {
        if (stack.isEmpty() || !has(stack.getItem())) return;
        hovered = stack.getItem();
        hoveredAt = System.currentTimeMillis();
        var line = Component.translatable("gui.computercraft.guide.hold", KEY.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.GOLD))
            .withStyle(ChatFormatting.GRAY);
        if (held > 0) {
            var bar = new StringBuilder();
            var filled = Math.min(10, held * 10 / HOLD);
            line.append(Component.literal("  "));
            for (var i = 0; i < 10; i++) bar.append('|');
            line.append(Component.literal(bar.substring(0, filled)).withStyle(ChatFormatting.GOLD));
            line.append(Component.literal(bar.substring(filled)).withStyle(ChatFormatting.DARK_GRAY));
        }
        lines.add(line);
    }

    public static void onTick() {
        var minecraft = Minecraft.getInstance();
        var item = hovered;
        if (minecraft.screen == null || minecraft.screen instanceof GuideScreen || item == null
            || System.currentTimeMillis() - hoveredAt > 150 || !isKeyDown(minecraft)) {
            held = 0;
            return;
        }
        if (++held >= HOLD) {
            held = 0;
            hovered = null;
            open(item, minecraft.screen);
        }
    }

    private static boolean isKeyDown(Minecraft minecraft) {
        var key = InputConstants.getKey(KEY.saveString());
        if (key.equals(InputConstants.UNKNOWN)) return false;
        var window = minecraft.getWindow().getWindow();
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        }
        return InputConstants.isKeyDown(window, key.getValue());
    }
}
