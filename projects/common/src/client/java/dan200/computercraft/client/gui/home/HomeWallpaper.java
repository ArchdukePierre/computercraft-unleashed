// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.gui.home;

import com.mojang.blaze3d.platform.NativeImage;
import dan200.computercraft.api.ComputerCraftAPI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

final class HomeWallpaper implements AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(HomeWallpaper.class);
    private static final AtomicInteger NEXT_ID = new AtomicInteger();
    private static final java.util.ArrayDeque<Integer> FREE_IDS = new java.util.ArrayDeque<>();

    private static final int BLOCK = 16;
    private static final int BLUR_RADIUS = 3;
    private static final int BLUR_PASSES = 2;

    private final int width;
    private final int height;
    private final int ground;
    private final long seed;

    private final int[] image;
    private final int[] blurred;
    private final int[] scratch;

    private final DynamicTexture sharpTexture;
    private final DynamicTexture blurTexture;
    private final ResourceLocation sharpId;
    private final ResourceLocation blurId;

    private final int textureId;
    private int @Nullable [] terrain;
    private long terrainKey = Long.MIN_VALUE;
    private long lastKey = Long.MIN_VALUE;
    private boolean closed;

    HomeWallpaper(int width, int height, int ground, long seed) {
        this.width = width;
        this.height = height;
        this.ground = ground;
        this.seed = seed;

        image = new int[width * height];
        blurred = new int[width * height];
        scratch = new int[width * height];

        sharpTexture = new DynamicTexture(new NativeImage(NativeImage.Format.RGBA, width, height, false));
        blurTexture = new DynamicTexture(new NativeImage(NativeImage.Format.RGBA, width, height, false));
        var free = FREE_IDS.poll();
        var id = free != null ? free : NEXT_ID.getAndIncrement();
        textureId = id;
        sharpId = new ResourceLocation(ComputerCraftAPI.MOD_ID, "home/wallpaper_" + id);
        blurId = new ResourceLocation(ComputerCraftAPI.MOD_ID, "home/wallpaper_blur_" + id);
        var textures = Minecraft.getInstance().getTextureManager();
        textures.register(sharpId, sharpTexture);
        textures.register(blurId, blurTexture);
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    ResourceLocation sharp() {
        return sharpId;
    }

    ResourceLocation blurred() {
        return blurId;
    }

    boolean isClosed() {
        return closed;
    }

    void update(@Nullable ClientLevel level) {
        if (closed) return;

        var scene = Scene.of(level);
        var key = scene.key();
        if (key == lastKey) return;
        lastKey = key;

        if (terrain == null || scene.terrainKey() != terrainKey) {
            terrain = buildTerrain(scene);
            terrainKey = scene.terrainKey();
        }

        compose(scene, terrain);
        blur();
        upload(sharpTexture, image);
        upload(blurTexture, blurred);
    }

    float luminance(int x, int y, int w, int h) {
        long total = 0;
        var count = 0;
        for (var yy = Math.max(0, y); yy < Math.min(height, y + h); yy += 3) {
            for (var xx = Math.max(0, x); xx < Math.min(width, x + w); xx += 3) {
                var c = blurred[yy * width + xx];
                total += (((c >> 16) & 0xFF) * 299L + ((c >> 8) & 0xFF) * 587L + (c & 0xFF) * 114L) / 1000;
                count++;
            }
        }
        return count == 0 ? 0 : total / (count * 255.0f);
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        var textures = Minecraft.getInstance().getTextureManager();
        textures.release(sharpId);
        textures.release(blurId);
        sharpTexture.close();
        blurTexture.close();
        FREE_IDS.push(textureId);
    }

    private static void upload(DynamicTexture texture, int[] pixels) {
        var target = texture.getPixels();
        if (target == null) return;
        var w = target.getWidth();
        var h = target.getHeight();
        for (var y = 0; y < h; y++) {
            for (var x = 0; x < w; x++) {
                var c = pixels[y * w + x];
                target.setPixelRGBA(x, y, 0xFF000000 | ((c & 0xFF) << 16) | (c & 0xFF00) | ((c >> 16) & 0xFF));
            }
        }
        texture.upload();
    }

    private enum Place {
        OVERWORLD,
        NETHER,
        END,
    }

    private record Scene(Place place, int time, float rain, float thunder, long seconds, int moonPhase, int grass,
                         int foliage) {
        static Scene of(@Nullable ClientLevel level) {
            if (level == null) return new Scene(Place.OVERWORLD, 6000, 0, 0, 0, 0, 0x91BD59, 0x77AB2F);

            var dimension = level.dimension();
            var place = dimension == Level.NETHER ? Place.NETHER : dimension == Level.END ? Place.END : Place.OVERWORLD;

            var grass = 0x91BD59;
            var foliage = 0x77AB2F;
            var player = Minecraft.getInstance().player;
            if (player != null && place == Place.OVERWORLD) {
                var pos = player.blockPosition();
                grass = BiomeColors.getAverageGrassColor(level, pos);
                foliage = BiomeColors.getAverageFoliageColor(level, pos);
            }

            return new Scene(
                place, (int) Math.floorMod(level.getDayTime(), 24000L), level.getRainLevel(1), level.getThunderLevel(1),
                level.getGameTime() / 20, level.getMoonPhase(), grass & 0xFFFFFF, foliage & 0xFFFFFF
            );
        }

        long key() {
            return ((seconds * 31 + place.ordinal()) * 31 + terrainKey()) * 31 + (((long) (rain * 8)) * 7) + (long) (thunder * 8);
        }

        long terrainKey() {
            return ((long) place.ordinal() << 48) ^ ((long) grass << 24) ^ foliage;
        }

        float daylight() {
            if (place == Place.NETHER) return 0.4f;
            if (place == Place.END) return 0;
            if (time < 12000) return 1;
            if (time < 13500) return 1 - (time - 12000) / 1500.0f;
            if (time >= 22500) return (time - 22500) / 1500.0f;
            return 0;
        }
    }

    private static final int[] SKY_TIMES = { 0, 1500, 6000, 11000, 12300, 13300, 18000, 22700, 24000 };
    private static final int[] SKY_TOPS = {
        0x4A62AA, 0x6896F5, 0x70A0FF, 0x6896F5, 0x404A8C, 0x101634, 0x060918, 0x101634, 0x4A62AA,
    };
    private static final int[] SKY_HORIZONS = {
        0xECA66E, 0xB2D0FF, 0xBCD6FF, 0xB2D0FF, 0xF08C54, 0x282E5C, 0x141C3A, 0x282E5C, 0xECA66E,
    };

    private void compose(Scene scene, int[] terrain) {
        var day = scene.daylight();

        int top, horizon;
        switch (scene.place()) {
            case NETHER -> {
                top = 0x280808;
                horizon = 0x6E1E12;
            }
            case END -> {
                top = 0x0A0612;
                horizon = 0x281838;
            }
            default -> {
                var i = 0;
                while (i < SKY_TIMES.length - 2 && scene.time() >= SKY_TIMES[i + 1]) i++;
                var f = smooth((scene.time() - SKY_TIMES[i]) / (float) (SKY_TIMES[i + 1] - SKY_TIMES[i]));
                top = mix(SKY_TOPS[i], SKY_TOPS[i + 1], f);
                horizon = mix(SKY_HORIZONS[i], SKY_HORIZONS[i + 1], f);

                var storm = Math.max(scene.rain() * 0.55f, scene.thunder() * 0.8f);
                if (storm > 0) {
                    top = mix(top, darken(grey(top), 0.75f), storm);
                    horizon = mix(horizon, darken(grey(horizon), 0.8f), storm);
                }
            }
        }

        var skyBottom = Math.max(1, ground + 6);
        for (var y = 0; y < height; y++) {
            var f = (float) Math.pow(Math.min(1, y / (float) skyBottom), 1.4);
            var c = mix(top, horizon, f);
            var row = y * width;
            for (var x = 0; x < width; x++) image[row + x] = c;
        }

        var random = new Random(seed * 31 + 7);

        if (scene.place() == Place.NETHER) {
            for (var i = width * height / 300; i > 0; i--) {
                var x = random.nextInt(width);
                var y = random.nextInt(Math.max(1, ground));
                var twinkle = ((scene.seconds() + i) % 3) == 0 ? 0.35f : 0.75f;
                blend(x, y, 0xFF9A3C, twinkle * (0.3f + 0.7f * random.nextFloat()));
            }
        } else if (day < 1) {
            var starColour = scene.place() == Place.END ? 0xE8D8FF : 0xFFFFF0;
            for (var i = width * height / 260; i > 0; i--) {
                var x = random.nextInt(width);
                var y = random.nextInt(Math.max(1, (int) (ground * 0.85f)));
                var a = (1 - day) * (0.35f + 0.65f * random.nextFloat()) * (1 - scene.rain());
                blend(x, y, starColour, a);
            }
        }

        if (scene.place() == Place.OVERWORLD) {
            drawSunAndMoon(scene);
            drawClouds(scene, horizon, day);
        }

        drawHills(scene, horizon);

        float lr, lg, lb;
        switch (scene.place()) {
            case NETHER -> lr = lg = lb = 0.92f;
            case END -> {
                lr = 0.55f;
                lg = 0.5f;
                lb = 0.62f;
            }
            default -> {
                var light = (0.38f + 0.62f * day) * (1 - 0.25f * scene.rain());
                lr = light;
                lg = light;
                lb = Math.min(1, light * (day < 1 ? 1.08f : 1));
                var t = scene.time();
                var warm = t >= 11500 && t < 13000 ? 1 - Math.abs(t - 12250) / 750.0f
                    : t >= 23200 || t < 700 ? 1 - Math.abs(Math.floorMod(t + 800, 24000) - 800) / 800.0f : 0;
                if (warm > 0) {
                    lg *= 1 - 0.1f * warm;
                    lb *= 1 - 0.2f * warm;
                }
            }
        }

        for (var i = 0; i < image.length; i++) {
            var c = terrain[i];
            var a = c >>> 24;
            if (a == 0) continue;
            var lit = rgb(
                Math.min(255, (int) (((c >> 16) & 0xFF) * lr)),
                Math.min(255, (int) (((c >> 8) & 0xFF) * lg)),
                Math.min(255, (int) ((c & 0xFF) * lb))
            );
            image[i] = a == 255 ? lit : mix(image[i], lit, a / 255.0f);
        }
    }

    private void drawSunAndMoon(Scene scene) {
        var t = scene.time();
        var span = ground - 22;
        if (t < 12500 || t > 23500) {
            var tt = Math.floorMod(t + 500, 24000);
            var f = tt / 13000.0f;
            var cx = (int) (width * 0.08f + width * 0.84f * f);
            var cy = (int) (ground - 4 - Math.sin(f * Math.PI) * span);
            glow(cx, cy, 6, 0xFFF8C8, 9, 0.55f * (1 - scene.rain()));
            square(cx, cy, 6, 0xFFFCD6, 0xFFE26E);
        } else {
            var f = (t - 12500) / 11000.0f;
            var cx = (int) (width * 0.08f + width * 0.84f * f);
            var cy = (int) (ground - 4 - Math.sin(f * Math.PI) * span);
            glow(cx, cy, 5, 0xC8D7FF, 7, 0.45f * (1 - scene.rain()));
            square(cx, cy, 5, 0xE2E8F4, 0xC4CCDE);

            var phase = Math.floorMod(scene.moonPhase(), 8);
            if (phase != 0) {
                var shade = phase <= 4 ? phase * 10 / 4 : (8 - phase) * 10 / 4;
                for (var y = cy - 5; y < cy + 5; y++) {
                    for (var dx = 0; dx < shade; dx++) {
                        var x = phase <= 4 ? cx + 4 - dx : cx - 5 + dx;
                        if (inside(x, y)) image[y * width + x] = mix(image[y * width + x], 0x1A2038, 0.85f);
                    }
                }
            }
        }
    }

    private void drawClouds(Scene scene, int horizon, float day) {
        var random = new Random(seed * 13 + 5);
        var cloudColour = mix(mix(0xFFFFFF, horizon, 0.15f + (1 - day) * 0.6f), 0x9098A4, scene.rain() * 0.6f);
        for (var band = 0; band < 2; band++) {
            var y0 = (int) (ground * (band == 0 ? 0.2f : 0.42f));
            var thickness = 3 + band;
            var speed = band == 0 ? 0.6f : 1.0f;
            var period = 256;
            var pattern = new boolean[period];
            var x = 0;
            while (x < period) {
                x += 18 + random.nextInt(Math.max(1, (int) (60 * (1 - scene.rain() * 0.7f))));
                var length = 12 + random.nextInt(36);
                for (var i = 0; i < length && x + i < period; i++) pattern[x + i] = true;
                x += length;
            }

            var drift = (int) (scene.seconds() * speed) + band * 90;
            for (var px = 0; px < width; px++) {
                if (!pattern[Math.floorMod(px - drift, period)]) continue;
                for (var dy = 0; dy < thickness; dy++) {
                    var y = y0 + dy;
                    if (!inside(px, y)) continue;
                    var c = dy == thickness - 1 ? darken(cloudColour, 0.86f) : cloudColour;
                    image[y * width + px] = mix(image[y * width + px], c, 0.88f);
                }
            }
        }
    }

    private void drawHills(Scene scene, int horizon) {
        int far, near;
        switch (scene.place()) {
            case NETHER -> {
                far = mix(horizon, 0x460E0A, 0.4f);
                near = mix(horizon, 0x3C0A08, 0.7f);
            }
            case END -> {
                far = mix(horizon, 0x140C1E, 0.5f);
                near = mix(horizon, 0x0E0814, 0.75f);
            }
            default -> {
                far = mix(horizon, 0x608C6E, 0.3f);
                near = mix(horizon, 0x487846, 0.55f);
            }
        }

        if (scene.place() == Place.END) {
            var random = new Random(seed * 7 + 3);
            for (var i = 0; i < 4; i++) {
                var pw = 6 + random.nextInt(6);
                var px = random.nextInt(Math.max(1, width - pw));
                var ph = 24 + random.nextInt(Math.max(1, ground / 2));
                for (var y = Math.max(0, ground - ph); y < height; y++) {
                    for (var x = px; x < px + pw && x < width; x++) image[y * width + x] = i % 2 == 0 ? far : near;
                }
            }
            return;
        }

        hillLayer(new Random(seed * 7), ground - 26, 10, 4, 1, far);
        hillLayer(new Random(seed * 7 + 1), ground - 12, 8, 8, 2, near);
    }

    private void hillLayer(Random random, int base, int amplitude, int step, int rise, int colour) {
        var h = base;
        for (var x = 0; x < width; x += step) {
            h += (random.nextInt(5) - 2) * rise;
            h = Math.max(base - amplitude, Math.min(base + amplitude, h));
            for (var y = Math.max(0, h); y < height; y++) {
                for (var xx = x; xx < Math.min(width, x + step); xx++) image[y * width + xx] = colour;
            }
        }
    }

    private void square(int cx, int cy, int r, int core, int rim) {
        for (var y = cy - r; y < cy + r; y++) {
            for (var x = cx - r; x < cx + r; x++) {
                if (!inside(x, y)) continue;
                var edge = x == cx - r || x == cx + r - 1 || y == cy - r || y == cy + r - 1;
                image[y * width + x] = edge ? rim : core;
            }
        }
    }

    private void glow(int cx, int cy, int r, int colour, int extent, float strength) {
        if (strength <= 0) return;
        for (var y = cy - r - extent; y < cy + r + extent; y++) {
            for (var x = cx - r - extent; x < cx + r + extent; x++) {
                if (!inside(x, y)) continue;
                var d = Math.max(0, Math.max(Math.abs(x - cx + 0.5f) - r, Math.abs(y - cy + 0.5f) - r));
                var a = Math.max(0, 1 - d / extent);
                blend(x, y, colour, a * a * strength);
            }
        }
    }

    private boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    private void blend(int x, int y, int colour, float alpha) {
        if (!inside(x, y) || alpha <= 0) return;
        var i = y * width + x;
        image[i] = mix(image[i], colour, Math.min(1, alpha));
    }

    private int[] buildTerrain(Scene scene) {
        var layer = new int[width * height];
        var random = new Random(seed);

        Tile top, fill, trunk, canopy;
        Tile[] plants;
        switch (scene.place()) {
            case NETHER -> {
                top = Tile.load("crimson_nylium_side", 0x7B0000);
                fill = Tile.load("netherrack", 0x6F3534);
                trunk = Tile.load("crimson_stem", 0x5C1D31);
                canopy = Tile.load("nether_wart_block", 0x730303);
                plants = new Tile[]{ Tile.load("crimson_roots", 0x7E0A1F) };
            }
            case END -> {
                top = Tile.load("end_stone", 0xDBDE9E);
                fill = top;
                trunk = Tile.load("chorus_plant", 0x5D395D);
                canopy = Tile.load("chorus_flower", 0x977596);
                plants = new Tile[0];
            }
            default -> {
                top = Tile.load("grass_block_side", 0x866043).overlay(Tile.load("grass_block_side_overlay", 0x7F7F7F).tint(scene.grass()));
                fill = Tile.load("dirt", 0x866043);
                trunk = Tile.load("oak_log", 0x6B5434);
                canopy = Tile.load("oak_leaves", 0x7F7F7F).tint(scene.foliage());
                plants = new Tile[]{
                    Tile.load("poppy", 0xB4261E), Tile.load("dandelion", 0xF4D33D), Tile.load("cornflower", 0x4A6ADB),
                    Tile.load("grass", 0x7F7F7F).tint(scene.grass()),
                };
            }
        }

        var columns = width / BLOCK + 2;
        var heights = new int[columns];
        var h = 0;
        var run = 0;
        for (var i = 0; i < columns; i++) {
            if (run >= 2 && random.nextFloat() < 0.32f) {
                h = Math.max(-1, Math.min(1, h + (random.nextBoolean() ? 1 : -1)));
                run = 0;
            }
            heights[i] = h;
            run++;
        }

        var edge = Math.max(1, columns / 5);
        var leftTree = random.nextInt(edge + 1);
        var rightTree = columns - 1 - random.nextInt(edge + 1);

        for (var i = 0; i < columns; i++) {
            var x0 = i * BLOCK - BLOCK / 2;
            var y = ground - heights[i] * BLOCK;
            top.draw(layer, width, height, x0, y);
            for (var yy = y + BLOCK; yy < height; yy += BLOCK) fill.draw(layer, width, height, x0, yy);

            if (i == leftTree || i == rightTree) {
                if (scene.place() == Place.END) {
                    for (var k = 1; k <= 3; k++) trunk.draw(layer, width, height, x0, y - BLOCK * k);
                    canopy.draw(layer, width, height, x0, y - BLOCK * 4);
                } else {
                    trunk.draw(layer, width, height, x0, y - BLOCK);
                    trunk.draw(layer, width, height, x0, y - BLOCK * 2);
                    for (var dx = -1; dx <= 1; dx++) canopy.draw(layer, width, height, x0 + dx * BLOCK, y - BLOCK * 3);
                    canopy.draw(layer, width, height, x0, y - BLOCK * 4);
                }
            } else if (plants.length > 0 && random.nextFloat() < 0.35f) {
                plants[random.nextInt(plants.length)].draw(layer, width, height, x0, y - BLOCK);
            }
        }

        return layer;
    }

    private static final class Tile {
        private final int[] pixels;

        private Tile(int[] pixels) {
            this.pixels = pixels;
        }

        static Tile load(String name, int fallback) {
            var pixels = new int[BLOCK * BLOCK];
            var location = new ResourceLocation("minecraft", "textures/block/" + name + ".png");
            try {
                var resource = Minecraft.getInstance().getResourceManager().getResource(location);
                if (resource.isPresent()) {
                    try (var stream = resource.get().open(); var image = NativeImage.read(stream)) {
                        var w = image.getWidth();
                        var frame = Math.min(w, image.getHeight());
                        for (var y = 0; y < BLOCK; y++) {
                            for (var x = 0; x < BLOCK; x++) {
                                var abgr = image.getPixelRGBA(x * w / BLOCK, y * frame / BLOCK);
                                pixels[y * BLOCK + x] = (abgr & 0xFF00FF00) | ((abgr & 0xFF) << 16) | ((abgr >> 16) & 0xFF);
                            }
                        }
                        return new Tile(pixels);
                    }
                }
            } catch (IOException | RuntimeException e) {
                LOG.debug("Cannot read {} for the home screen", location, e);
            }

            Arrays.fill(pixels, 0xFF000000 | fallback);
            return new Tile(pixels);
        }

        Tile tint(int colour) {
            var out = new int[pixels.length];
            var r = (colour >> 16) & 0xFF;
            var g = (colour >> 8) & 0xFF;
            var b = colour & 0xFF;
            for (var i = 0; i < pixels.length; i++) {
                var c = pixels[i];
                out[i] = (c & 0xFF000000) | ((((c >> 16) & 0xFF) * r / 255) << 16) | ((((c >> 8) & 0xFF) * g / 255) << 8) | ((c & 0xFF) * b / 255);
            }
            return new Tile(out);
        }

        Tile overlay(Tile other) {
            var out = pixels.clone();
            for (var i = 0; i < out.length; i++) {
                var c = other.pixels[i];
                var a = c >>> 24;
                if (a == 0) continue;
                out[i] = (out[i] & 0xFF000000) | (mix(out[i], c, a / 255.0f) & 0xFFFFFF);
            }
            return new Tile(out);
        }

        void draw(int[] target, int width, int height, int x0, int y0) {
            for (var y = 0; y < BLOCK; y++) {
                var ty = y0 + y;
                if (ty < 0 || ty >= height) continue;
                for (var x = 0; x < BLOCK; x++) {
                    var tx = x0 + x;
                    if (tx < 0 || tx >= width) continue;
                    var c = pixels[y * BLOCK + x];
                    if ((c >>> 24) < 128) continue;
                    target[ty * width + tx] = 0xFF000000 | c;
                }
            }
        }
    }

    private void blur() {
        System.arraycopy(image, 0, blurred, 0, image.length);
        for (var pass = 0; pass < BLUR_PASSES; pass++) {
            boxBlur(blurred, scratch, width, height, BLUR_RADIUS, true);
            boxBlur(scratch, blurred, width, height, BLUR_RADIUS, false);
        }
    }

    private static void boxBlur(int[] src, int[] dst, int width, int height, int radius, boolean horizontal) {
        var lines = horizontal ? height : width;
        var length = horizontal ? width : height;
        var size = radius * 2 + 1;
        for (var line = 0; line < lines; line++) {
            int r = 0, g = 0, b = 0;
            for (var k = -radius; k <= radius; k++) {
                var c = src[index(line, clamp(k, length), horizontal, width)];
                r += (c >> 16) & 0xFF;
                g += (c >> 8) & 0xFF;
                b += c & 0xFF;
            }
            for (var i = 0; i < length; i++) {
                dst[index(line, i, horizontal, width)] = 0xFF000000 | ((r / size) << 16) | ((g / size) << 8) | (b / size);
                var add = src[index(line, clamp(i + radius + 1, length), horizontal, width)];
                var remove = src[index(line, clamp(i - radius, length), horizontal, width)];
                r += ((add >> 16) & 0xFF) - ((remove >> 16) & 0xFF);
                g += ((add >> 8) & 0xFF) - ((remove >> 8) & 0xFF);
                b += (add & 0xFF) - (remove & 0xFF);
            }
        }
    }

    private static int index(int line, int i, boolean horizontal, int width) {
        return horizontal ? line * width + i : i * width + line;
    }

    private static int clamp(int i, int length) {
        return i < 0 ? 0 : i >= length ? length - 1 : i;
    }

    static int rgb(int r, int g, int b) {
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static int mix(int a, int b, float t) {
        var ar = (a >> 16) & 0xFF;
        var ag = (a >> 8) & 0xFF;
        var ab = a & 0xFF;
        return rgb(
            (int) (ar + (((b >> 16) & 0xFF) - ar) * t + 0.5f),
            (int) (ag + (((b >> 8) & 0xFF) - ag) * t + 0.5f),
            (int) (ab + ((b & 0xFF) - ab) * t + 0.5f)
        );
    }

    private static int darken(int c, float f) {
        return rgb((int) (((c >> 16) & 0xFF) * f), (int) (((c >> 8) & 0xFF) * f), (int) ((c & 0xFF) * f));
    }

    private static int grey(int c) {
        var l = (((c >> 16) & 0xFF) * 3 + ((c >> 8) & 0xFF) * 6 + (c & 0xFF)) / 10;
        return rgb(l, l, l);
    }

    private static float smooth(float f) {
        f = Math.max(0, Math.min(1, f));
        return f * f * (3 - 2 * f);
    }
}
