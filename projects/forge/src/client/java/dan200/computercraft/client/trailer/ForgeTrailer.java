// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.trailer;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.shared.computer.blocks.AbstractComputerBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

@Mod.EventBusSubscriber(modid = ComputerCraftAPI.MOD_ID, value = Dist.CLIENT)
public final class ForgeTrailer {
    private static final Logger LOG = LoggerFactory.getLogger(ForgeTrailer.class);
    private static final Path DIR = FMLPaths.GAMEDIR.get().resolve("mainframe_trailer");
    private static final boolean ENABLED = Files.exists(DIR.resolve("commands.txt"));
    private static final Properties SETTINGS = new Properties();
    private static final int FPS = 60;

    static {
        if (ENABLED) {
            try (var in = Files.newBufferedReader(DIR.resolve("trailer.properties"))) {
                SETTINGS.load(in);
            } catch (IOException e) {
                LOG.warn("No trailer.properties, using defaults");
            }
        }
    }

    private ForgeTrailer() {
    }

    private static String setting(String key, String fallback) {
        return java.util.Objects.requireNonNullElse(SETTINGS.getProperty(key), fallback);
    }

    private static int setting(String key, int fallback) {
        var value = SETTINGS.getProperty(key);
        return value == null ? fallback : Integer.parseInt(value);
    }

    private static boolean openedWorld = false;
    private static boolean spectating = false;

    @SubscribeEvent
    public static void onScreen(ScreenEvent.Init.Post event) {
        if (!ENABLED) return;
        var screen = event.getScreen();
        note("screen " + screen.getClass().getSimpleName());
        if (openedWorld || !(screen instanceof TitleScreen || screen instanceof AccessibilityOnboardingScreen)) return;
        openedWorld = true;
        var mc = Minecraft.getInstance();
        var o = mc.options;
        o.pauseOnLostFocus = false;
        o.bobView().set(false);
        o.fovEffectScale().set(0.0);
        o.screenEffectScale().set(0.0);
        o.framerateLimit().set(FPS);
        o.enableVsync().set(false);
        o.renderDistance().set(setting("renderDistance", 16));
        o.fov().set(setting("fov", 70));
        for (var source : SoundSource.values()) o.getSoundSourceOptionInstance(source).set(0.0);
        o.save();

        var window = mc.getWindow().getWindow();
        GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
        GLFW.glfwSetWindowSize(window, setting("width", 1920), setting("height", 1080));
        GLFW.glfwSetWindowPos(window, setting("x", 0), setting("y", 0));

        var level = setting("world", "");
        if (!level.isEmpty() && mc.getLevelSource().levelExists(level)) {
            mc.createWorldOpenFlows().loadLevel(screen, level);
        }
    }

    private interface Step {
        default boolean tick() {
            return false;
        }

        default boolean frame(long now) {
            return false;
        }
    }

    private static int linesRead = 0;
    private static final ArrayDeque<String> queue = new ArrayDeque<>();
    private static @Nullable Step current;
    private static int commandIndex = 0;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ENABLED || event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        mc.getToasts().clear();
        var player = mc.player;
        if (player == null) return;
        if (!spectating) {
            spectating = true;
            runCommand("gamemode spectator");
        }
        player.getAbilities().flying = true;
        player.setDeltaMovement(Vec3.ZERO);

        readCommands();
        while (true) {
            if (current == null) current = nextStep();
            if (current == null) break;
            if (!current.tick()) break;
            finish("done");
        }
    }

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (!ENABLED) return;
        if (event.phase == TickEvent.Phase.START) {
            var now = clock();
            applyCamera(now);
            if (current != null && current.frame(now)) finish("done");
        } else {
            onFrameRendered();
        }
    }

    private static void readCommands() {
        List<String> lines;
        try {
            lines = Files.readAllLines(DIR.resolve("commands.txt"), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return;
        }
        while (linesRead < lines.size()) {
            var line = lines.get(linesRead++).trim();
            if (!line.isEmpty() && !line.startsWith("#")) queue.add(line);
        }
    }

    private static @Nullable Step nextStep() {
        var line = queue.poll();
        if (line == null) return null;
        commandIndex++;
        status("start", line);
        try {
            return parse(line);
        } catch (RuntimeException e) {
            LOG.error("Trailer command failed: {}", line, e);
            status("error", line + ": " + e);
            return null;
        }
    }

    private static void finish(String state) {
        current = null;
        status(state, "");
    }

    private static void status(String state, String detail) {
        var text = commandIndex + " " + state + " " + detail + "\n";
        try {
            Files.writeString(DIR.resolve("status.txt"), text, StandardCharsets.UTF_8);
            Files.writeString(DIR.resolve("log.txt"), System.currentTimeMillis() + " " + text, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            LOG.warn("Cannot write trailer status", e);
        }
    }

    private static void note(String text) {
        LOG.info("Trailer: {}", text);
        try {
            Files.writeString(DIR.resolve("notes.txt"), text + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
        } catch (IOException e) {
            LOG.warn("Cannot write trailer note", e);
        }
    }

    private static Step once(Runnable action) {
        return new Step() {
            @Override
            public boolean tick() {
                action.run();
                return true;
            }
        };
    }

    private static Direction face(String name) {
        return java.util.Objects.requireNonNullElse(Direction.byName(name), Direction.NORTH);
    }

    private static BlockPos pos(String[] a) {
        return new BlockPos(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]));
    }

    private static Step parse(String line) {
        var space = line.indexOf(' ');
        var word = space < 0 ? line : line.substring(0, space);
        var rest = space < 0 ? "" : line.substring(space + 1);
        var a = rest.isEmpty() ? new String[0] : rest.trim().split("\\s+");
        var mc = Minecraft.getInstance();
        switch (word) {
            case "cmd":
                return once(() -> runCommand(rest));
            case "wait": {
                var nanos = (long) (Double.parseDouble(a[0]) * 1e9);
                return new Step() {
                    long until = 0;

                    @Override
                    public boolean frame(long now) {
                        if (until == 0) until = now + nanos;
                        return now >= until;
                    }
                };
            }
            case "waitchunks":
                return new Step() {
                    int stable = 0, waited = 0;

                    @Override
                    public boolean tick() {
                        waited++;
                        var r = mc.levelRenderer;
                        var player = mc.player;
                        var ok = player != null && r.isChunkCompiled(player.blockPosition()) && r.hasRenderedAllChunks();
                        stable = ok ? stable + 1 : 0;
                        return (stable > 60 && waited > 80) || waited > 20 * 90;
                    }
                };
            case "cam":
                return once(() -> {
                    pose = new double[]{ Double.parseDouble(a[0]), Double.parseDouble(a[1]), Double.parseDouble(a[2]),
                        Double.parseDouble(a[3]), Double.parseDouble(a[4]) };
                    path = null;
                });
            case "path":
                return startPath(a);
            case "fov":
                return once(() -> mc.options.fov().set(Integer.parseInt(a[0])));
            case "hud":
                return once(() -> mc.options.hideGui = a[0].equals("off"));
            case "place":
                return once(() -> serverUse(pos(a), a[3], face(a.length > 4 ? a[4] : "north"), false));
            case "useitem":
                return once(() -> serverUse(pos(a), null, face(a.length > 3 ? a[3] : "north"), a.length > 4 && a[4].equals("sneak")));
            case "file":
                return once(() -> writeFile(pos(a), a[3], a[4]));
            case "launch":
                return once(() -> computer(pos(a), c -> c.queueEvent("home_launch", new Object[]{ String.join(" ", Arrays.copyOfRange(a, 3, a.length)) })));
            case "power":
                return once(() -> computer(pos(a), c -> {
                    if (a.length > 3 && a[3].equals("reboot")) c.reboot(); else c.turnOn();
                }));
            case "capture":
                return once(() -> startCapture(a[0]));
            case "endcapture":
                return once(ForgeTrailer::stopCapture);
            case "still":
                return new Step() {
                    boolean asked = false;

                    @Override
                    public boolean frame(long now) {
                        if (!asked) {
                            asked = true;
                            stillName = a[0];
                            return false;
                        }
                        return stillName == null;
                    }
                };
            case "report":
                return once(() -> {
                    var p = mc.player;
                    if (p == null) return;
                    note(String.format("report pos %.2f %.2f %.2f yaw %.1f pitch %.1f fps %d", p.getX(), p.getEyeY(), p.getZ(), p.getYRot(), p.getXRot(), mc.getFps()));
                });
            case "quit":
                return once(() -> {
                    stopCapture();
                    mc.stop();
                });
            default:
                throw new IllegalArgumentException("Unknown command " + word);
        }
    }

    private static void runCommand(String command) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return;
        server.execute(() -> {
            var player = server.getPlayerList().getPlayers().stream().findFirst().orElse(null);
            if (player == null) return;
            server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command);
        });
    }

    private static void serverUse(BlockPos pos, @Nullable String item, Direction facing, boolean sneak) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return;
        server.execute(() -> {
            var player = server.getPlayerList().getPlayers().stream().findFirst().orElse(null);
            if (player == null) return;
            var level = server.overworld();
            if (item != null) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(new ResourceLocation(item))));
            }
            var mode = player.gameMode.getGameModeForPlayer();
            if (mode == GameType.SPECTATOR) player.setGameMode(GameType.CREATIVE);
            player.setYRot(facing.getOpposite().toYRot());
            player.setYHeadRot(player.getYRot());
            player.setXRot(0);
            player.setShiftKeyDown(sneak || item != null);
            var hit = item != null
                ? new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, 0.5, 0), Direction.UP, pos.below(), false)
                : new BlockHitResult(Vec3.atCenterOf(pos).relative(facing, 0.5), facing, pos, false);
            var result = player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            player.setShiftKeyDown(false);
            if (mode == GameType.SPECTATOR) player.setGameMode(GameType.SPECTATOR);
            if (!result.consumesAction()) note("use at " + pos.toShortString() + ": " + result);
        });
    }

    private static void computer(BlockPos pos, java.util.function.Consumer<dan200.computercraft.shared.computer.core.ServerComputer> action) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return;
        server.execute(() -> {
            if (server.overworld().getBlockEntity(pos) instanceof AbstractComputerBlockEntity be) action.accept(be.createServerComputer());
        });
    }

    private static void writeFile(BlockPos pos, String path, String local) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return;
        String text;
        try {
            text = Files.readString(DIR.resolve(local), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            note("cannot read " + local);
            return;
        }
        server.execute(() -> {
            if (!(server.overworld().getBlockEntity(pos) instanceof AbstractComputerBlockEntity be)) return;
            var id = be.createServerComputer().getID();
            var target = server.getWorldPath(LevelResource.ROOT).resolve("computercraft/computer/" + id + "/" + path);
            try {
                Files.createDirectories(java.util.Objects.requireNonNull(target.getParent()));
                Files.writeString(target, text, StandardCharsets.UTF_8);
            } catch (IOException e) {
                note("cannot write " + target);
            }
        });
    }

    private static double @Nullable [] pose;
    private static @Nullable CameraPath path;

    private static final class CameraPath {
        final List<double[]> keys;
        final long nanos;
        final String ease;
        long start = 0;

        CameraPath(List<double[]> keys, long nanos, String ease) {
            this.keys = keys;
            this.nanos = nanos;
            this.ease = ease;
        }
    }

    private static Step startPath(String[] a) {
        var seconds = Double.parseDouble(a[0]);
        var ease = a[1];
        var keys = new ArrayList<double[]>();
        Double lastYaw = null;
        for (var i = 2; i < a.length; i++) {
            var v = Arrays.stream(a[i].split(",")).mapToDouble(Double::parseDouble).toArray();
            var yaw = v[3];
            if (lastYaw != null) {
                while (yaw - lastYaw > 180) yaw -= 360;
                while (yaw - lastYaw < -180) yaw += 360;
            }
            lastYaw = yaw;
            keys.add(new double[]{ v[0], v[1], v[2], yaw, v[4] });
        }
        var p = new CameraPath(keys, (long) (seconds * 1e9), ease);
        return new Step() {
            @Override
            public boolean tick() {
                if (path != p) {
                    path = p;
                    pose = keys.get(0);
                }
                return false;
            }

            @Override
            public boolean frame(long now) {
                return path == p && p.start != 0 && now - p.start >= p.nanos;
            }
        };
    }

    private static double ease(double t, String kind) {
        return switch (kind) {
            case "inout" -> t * t * (3 - 2 * t);
            case "in" -> t * t;
            case "out" -> 1 - (1 - t) * (1 - t);
            case "sine" -> 0.5 - 0.5 * Math.cos(Math.PI * t);
            case "smoother" -> t * t * t * (t * (t * 6 - 15) + 10);
            default -> t;
        };
    }

    private static double catmull(double p0, double p1, double p2, double p3, double t) {
        var t2 = t * t;
        var t3 = t2 * t;
        return 0.5 * (2 * p1 + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 + (-p0 + 3 * p1 - 3 * p2 + p3) * t3);
    }

    private static double[] sample(List<double[]> keys, double u) {
        if (keys.size() == 1) return keys.get(0);
        var segments = keys.size() - 1;
        var f = Math.min(Math.max(u, 0), 1) * segments;
        var i = Math.min((int) f, segments - 1);
        var t = f - i;
        var k0 = keys.get(Math.max(i - 1, 0));
        var k1 = keys.get(i);
        var k2 = keys.get(i + 1);
        var k3 = keys.get(Math.min(i + 2, segments));
        var out = new double[5];
        for (var c = 0; c < 5; c++) out[c] = catmull(k0[c], k1[c], k2[c], k3[c], t);
        return out;
    }

    private static void applyCamera(long now) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        var target = pose;
        var active = path;
        if (active != null) {
            if (active.start == 0) active.start = now;
            var t = Math.min(1.0, (now - active.start) / (double) active.nanos);
            target = pose = sample(active.keys, ease(t, active.ease));
        }
        if (target == null) return;
        var x = target[0];
        var y = target[1] - player.getEyeHeight();
        var z = target[2];
        player.setPos(x, y, z);
        player.xo = player.xOld = x;
        player.yo = player.yOld = y;
        player.zo = player.zOld = z;
        var yaw = (float) target[3];
        var pitch = (float) target[4];
        player.setYRot(yaw);
        player.yRotO = yaw;
        player.setXRot(pitch);
        player.xRotO = pitch;
        player.yHeadRot = player.yHeadRotO = yaw;
        player.yBodyRot = player.yBodyRotO = yaw;
        player.setDeltaMovement(Vec3.ZERO);
    }

    private static boolean recording = false;
    private static String captureName = "";
    private static @Nullable Process process;
    private static @Nullable Thread writer;
    private static long frameIndex = 0;
    private static long virtualBase = 0;
    private static long nanoOffset = 0;
    private static int recWidth, recHeight;
    private static int[] pbos = new int[0];
    private static int pboIndex = 0;
    private static boolean pboPending = false;
    private static @Nullable String stillName;
    private static final ByteBuffer EMPTY = ByteBuffer.allocateDirect(0);
    private static final LinkedBlockingQueue<ByteBuffer> pool = new LinkedBlockingQueue<>();
    private static final LinkedBlockingQueue<ByteBuffer> frames = new LinkedBlockingQueue<>(8);
    private static long lastFrame = 0;
    private static final List<Double> frameTimes = new ArrayList<>();

    private static String ffmpeg() {
        return setting("ffmpeg", "ffmpeg");
    }

    private static long clock() {
        return recording ? virtualBase + frameIndex * 1_000_000_000L / FPS : System.nanoTime() + nanoOffset;
    }

    private static void startCapture(String name) {
        stopCapture();
        var target = Minecraft.getInstance().getMainRenderTarget();
        recWidth = target.width;
        recHeight = target.height;
        var out = DIR.resolve("captures/" + name + ".mkv");
        try {
            Files.createDirectories(java.util.Objects.requireNonNull(out.getParent()));
            process = new ProcessBuilder(ffmpeg(), "-hide_banner", "-y", "-f", "rawvideo", "-pix_fmt", "bgr0", "-s", recWidth + "x" + recHeight,
                "-framerate", Integer.toString(FPS), "-i", "-", "-vf", "vflip,format=gbrp", "-c:v", "hevc_nvenc", "-preset", "p2",
                "-tune", "hq", "-rc", "vbr", "-cq", "14", "-b:v", "0", "-g", Integer.toString(FPS), out.toString())
                .redirectErrorStream(true).redirectOutput(DIR.resolve("captures/" + name + ".log").toFile()).start();
        } catch (IOException e) {
            note("cannot start ffmpeg: " + e);
            return;
        }
        var size = recWidth * recHeight * 4;
        pool.clear();
        frames.clear();
        for (var i = 0; i < 10; i++) pool.add(ByteBuffer.allocateDirect(size));
        WritableByteChannel channel = Channels.newChannel(new java.io.BufferedOutputStream(process.getOutputStream(), 1 << 20));
        writer = new Thread(() -> {
            try {
                while (true) {
                    var buffer = frames.take();
                    if (buffer == EMPTY) break;
                    while (buffer.hasRemaining()) channel.write(buffer);
                    buffer.clear();
                    pool.add(buffer);
                }
                channel.close();
            } catch (Exception e) {
                LOG.error("Trailer frame writer failed", e);
            }
        }, "Trailer frame writer");
        writer.setDaemon(true);
        writer.start();

        pbos = new int[]{ GL15.glGenBuffers(), GL15.glGenBuffers() };
        for (var pbo : pbos) {
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo);
            GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, size, GL15.GL_STREAM_READ);
        }
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        pboIndex = 0;
        pboPending = false;
        frameTimes.clear();
        lastFrame = 0;
        frameIndex = 0;
        virtualBase = clock();
        captureName = name;
        recording = true;
    }

    private static void collect(int pbo) {
        var size = recWidth * recHeight * 4;
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo);
        var mapped = GL15.glMapBuffer(GL21.GL_PIXEL_PACK_BUFFER, GL15.GL_READ_ONLY, size, null);
        if (mapped != null) {
            try {
                var buffer = pool.take();
                buffer.clear();
                buffer.put(mapped);
                buffer.flip();
                frames.put(buffer);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        GL15.glUnmapBuffer(GL21.GL_PIXEL_PACK_BUFFER);
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
    }

    private static void onFrameRendered() {
        var mc = Minecraft.getInstance();
        if (stillName != null) {
            var name = stillName;
            stillName = null;
            saveStill(name);
        }
        if (!recording) return;
        var target = mc.getMainRenderTarget();
        if (target.width != recWidth || target.height != recHeight) {
            note("capture " + captureName + " stopped: the window changed size");
            stopCapture();
            return;
        }
        var now = System.nanoTime();
        if (lastFrame != 0) frameTimes.add((now - lastFrame) / 1e6);
        lastFrame = now;

        var previous = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target.frameBufferId);
        var cur = pboIndex;
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbos[cur]);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
        GL11.glReadPixels(0, 0, recWidth, recHeight, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, 0L);
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previous);
        if (pboPending) collect(pbos[1 - cur]);
        pboPending = true;
        pboIndex = 1 - cur;
        frameIndex++;
    }

    private static void stopCapture() {
        if (!recording) return;
        if (pboPending) collect(pbos[1 - pboIndex]);
        pboPending = false;
        var end = clock();
        recording = false;
        nanoOffset = end - System.nanoTime();
        try {
            frames.put(EMPTY);
            if (writer != null) writer.join(20_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        writer = null;
        GL15.glDeleteBuffers(pbos);
        pbos = new int[0];
        var p = process;
        process = null;
        try {
            if (p != null && !p.waitFor(30, TimeUnit.SECONDS)) p.destroy();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        pool.clear();
        if (!frameTimes.isEmpty()) {
            var sorted = new ArrayList<>(frameTimes);
            sorted.sort(null);
            var over = frameTimes.stream().filter(t -> t > 20.0).count();
            note(String.format("capture %s frames %d median %.2f ms p99 %.2f ms worst %.2f ms over20ms %d", captureName, frameIndex,
                sorted.get(sorted.size() / 2), sorted.get(sorted.size() * 99 / 100), sorted.get(sorted.size() - 1), over));
        }
    }

    private static void saveStill(String name) {
        var target = Minecraft.getInstance().getMainRenderTarget();
        var w = target.width;
        var h = target.height;
        var buffer = ByteBuffer.allocateDirect(w * h * 4);
        var previous = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, target.frameBufferId);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
        GL11.glReadPixels(0, 0, w, h, GL12.GL_BGRA, GL11.GL_UNSIGNED_BYTE, buffer);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, previous);
        var out = DIR.resolve("stills/" + name + ".png");
        try {
            Files.createDirectories(java.util.Objects.requireNonNull(out.getParent()));
            var p = new ProcessBuilder(ffmpeg(), "-hide_banner", "-y", "-f", "rawvideo", "-pix_fmt", "bgr0", "-s", w + "x" + h, "-i", "-",
                "-vf", "vflip", "-frames:v", "1", "-update", "1", out.toString())
                .redirectErrorStream(true).redirectOutput(DIR.resolve("stills/" + name + ".log").toFile()).start();
            var t = new Thread(() -> {
                try (var ch = Channels.newChannel(p.getOutputStream())) {
                    while (buffer.hasRemaining()) ch.write(buffer);
                } catch (IOException e) {
                    LOG.warn("Still failed", e);
                }
            }, "Trailer still");
            t.start();
        } catch (IOException e) {
            note("cannot save still: " + e);
        }
    }
}
