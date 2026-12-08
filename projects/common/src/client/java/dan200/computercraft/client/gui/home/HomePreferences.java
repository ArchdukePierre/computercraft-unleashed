// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.home;

import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

public final class HomePreferences {
    private static final Logger LOG = LoggerFactory.getLogger(HomePreferences.class);
    private static final String START_ON_HOME = "start_on_home";

    public enum View {
        HOME,
        TERMINAL,
    }

    private static final Map<Integer, View> lastViews = new HashMap<>();
    private static @Nullable Boolean startOnHome;

    private HomePreferences() {
    }

    public static View initialView(int computerId, boolean canManage) {
        if (!startOnHome()) return View.TERMINAL;
        var last = computerId >= 0 ? lastViews.get(computerId) : null;
        if (last != null) return last;
        return canManage ? View.HOME : View.TERMINAL;
    }

    public static void remember(int computerId, View view) {
        if (computerId >= 0) lastViews.put(computerId, view);
    }

    public static boolean startOnHome() {
        var value = startOnHome;
        if (value == null) {
            value = true;
            try {
                var file = file();
                if (Files.isRegularFile(file)) {
                    var properties = new Properties();
                    try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                        properties.load(reader);
                    }
                    var stored = properties.getProperty(START_ON_HOME);
                    value = stored == null || !"false".equalsIgnoreCase(stored.strip());
                }
            } catch (IOException | IllegalArgumentException e) {
                LOG.warn("Cannot read the home screen settings", e);
            }
            startOnHome = value;
        }
        return value;
    }

    public static void setStartOnHome(boolean value) {
        startOnHome = value;
        if (!value) lastViews.clear();

        var properties = new Properties();
        properties.setProperty(START_ON_HOME, Boolean.toString(value));
        try {
            var file = file();
            var parent = file.getParent();
            if (parent != null) Files.createDirectories(parent);
            try (var writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                properties.store(writer, "ComputerCraft: Unleashed home screen");
            }
        } catch (IOException e) {
            LOG.warn("Cannot save the home screen settings", e);
        }
    }

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("computercraft").resolve("home_screen.properties");
    }
}
