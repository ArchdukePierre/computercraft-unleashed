// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class GuideScreen extends Screen {
    static final int BG_TOP = 0xFF1B232D;
    static final int BG_BOTTOM = 0xFF0B0F14;
    static final int PANEL = 0xEC121820;
    static final int BAR = 0xF0101419;
    static final int ACCENT = 0xFFE0A030;
    static final int PROGRAM = 0xFF4FC3F7;
    static final int WARNING = 0xFFE05A4F;
    static final int TEXT = 0xFFE8ECF0;
    static final int DIM = 0xFF8B98A6;
    static final int CODE = 0xFFFFD27A;
    static final int HEADER = 30;
    static final int FOOTER = 46;

    private final @Nullable Screen parent;
    private final List<GuideScene> scenes;
    private int index;
    private final GuideView view = new GuideView();

    private float time;
    private boolean paused;
    private long lastNanos = -1;
    private boolean snap = true;

    private float userYaw;
    private float userPitch;
    private float zoomFactor = 1;
    private boolean dragging;
    private long lastClick;
    private double hoverX;
    private double hoverY;
    private long hoverSince;

    private final List<Button> buttons = new ArrayList<>();

    private enum Icon { BACK, REPLAY, NEXT, CLOSE }

    private record Button(int x, int y, int w, int h, Component tip, Runnable action) {
        boolean inside(double mx, double my) {
            return mx >= x && my >= y && mx < x + w && my < y + h;
        }
    }

    public GuideScreen(List<GuideScene> scenes, int start, @Nullable Screen parent) {
        super(Component.translatable("gui.computercraft.guide.title"));
        this.scenes = scenes;
        this.index = Mth.clamp(start, 0, scenes.size() - 1);
        this.parent = parent;
    }

    GuideScene scene() {
        return scenes.get(index);
    }

    public void seek(float ticks, boolean pause) {
        time = Mth.clamp(ticks, 0, scene().length);
        paused = pause;
        snap = true;
    }

    public int[] stepStarts() {
        return scene().steps.stream().mapToInt(GuideScene.Step::start).toArray();
    }

    public void showScene(int i) {
        index = Mth.clamp(i, 0, scenes.size() - 1);
        view.reset();
        userYaw = 0;
        userPitch = 0;
        zoomFactor = 1;
        seek(0, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    private int currentStep() {
        var steps = scene().steps;
        var current = 0;
        for (var i = 0; i < steps.size(); i++) {
            if (time >= steps.get(i).start()) current = i;
        }
        return current;
    }

    private void previous() {
        var steps = scene().steps;
        var current = currentStep();
        var target = time - steps.get(current).start() > 15 || current == 0 ? current : current - 1;
        if (current == 0 && time - steps.get(0).start() <= 15 && index > 0) {
            showScene(index - 1);
            return;
        }
        seek(steps.get(target).start(), false);
    }

    private void next() {
        var steps = scene().steps;
        var current = currentStep();
        if (current + 1 < steps.size()) {
            seek(steps.get(current + 1).start(), false);
        } else if (index + 1 < scenes.size()) {
            showScene(index + 1);
        } else {
            seek(scene().length, true);
        }
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        switch (key) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> previous();
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> next();
            case GLFW.GLFW_KEY_R -> seek(0, false);
            case GLFW.GLFW_KEY_SPACE -> {
                if (time >= scene().length) seek(0, false);
                else paused = !paused;
            }
            default -> {
                return super.keyPressed(key, scanCode, modifiers);
            }
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            for (var b : buttons) {
                if (b.inside(mx, my)) {
                    b.action().run();
                    return true;
                }
            }
            if (my >= height - FOOTER + 18 && my <= height - FOOTER + 36 && mx >= 12 && mx <= trackRight()) {
                seekTrack(mx);
                return true;
            }
            var now = System.currentTimeMillis();
            if (now - lastClick < 300 && my > HEADER && my < height - FOOTER) {
                userYaw = 0;
                userPitch = 0;
                zoomFactor = 1;
            }
            lastClick = now;
            dragging = my > HEADER && my < height - FOOTER;
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging && button == 0) {
            userYaw += (float) dx * 0.6f;
            userPitch = Mth.clamp(userPitch + (float) dy * 0.5f, -45, 55);
            return true;
        }
        if (button == 0 && my >= height - FOOTER + 18 && my <= height - FOOTER + 36) {
            seekTrack(mx);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        zoomFactor = Mth.clamp(zoomFactor * (float) Math.pow(1.12, delta), 0.35f, 5f);
        return true;
    }

    private int trackRight() {
        return width - 150;
    }

    private void seekTrack(double mx) {
        var p = Mth.clamp((mx - 12) / (trackRight() - 12), 0, 1);
        seek((float) (p * scene().length), paused);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        var now = System.nanoTime();
        var dt = lastNanos < 0 ? 0 : Math.min(5, (now - lastNanos) / 50_000_000f);
        lastNanos = now;
        var scene = scene();
        if (!paused && time < scene.length) time = Math.min(scene.length, time + dt);

        graphics.fillGradient(0, 0, width, height, BG_TOP, BG_BOTTOM);

        var frame = scene.frameAt(time);
        view.yaw = frame.yaw + userYaw;
        view.pitch = Mth.clamp(frame.pitch + userPitch, 4, 89);
        var sceneWidth = width - column() - 24;
        var area = new float[]{ sceneWidth * 0.92f, (height - HEADER - FOOTER) * 0.86f };
        var fit = view.fit(view.bounds(scene, frame), area[0], area[1]);
        var k = snap ? 1 : 1 - (float) Math.exp(-dt * 0.22);
        snap = false;
        view.zoom = Mth.lerp(k, view.zoom, fit[0] * zoomFactor);
        view.centreX = Mth.lerp(k, view.centreX, fit[1]);
        view.centreY = Mth.lerp(k, view.centreY, fit[2]);
        view.centreZ = Mth.lerp(k, view.centreZ, fit[3]);
        view.screenX = 8 + sceneWidth / 2f;
        view.screenY = HEADER + (height - HEADER - FOOTER) / 2f;

        view.render(graphics, scene, frame, time - (float) Math.floor(time));
        drawOverlays(graphics, frame);
        drawHeader(graphics, mouseX, mouseY);
        drawFooter(graphics, mouseX, mouseY);
        drawHover(graphics, scene, frame, mouseX, mouseY);
    }

    private void drawHover(GuiGraphics graphics, GuideScene scene, GuideScene.Frame frame, int mx, int my) {
        if (mx != hoverX || my != hoverY) {
            hoverX = mx;
            hoverY = my;
            hoverSince = System.currentTimeMillis();
        }
        if (dragging || my < HEADER || my > height - FOOTER) return;
        if (System.currentTimeMillis() - hoverSince < 350) return;
        for (var b : buttons) {
            if (b.inside(mx, my)) return;
        }
        var pos = view.pick(scene, frame, mx, my);
        if (pos == null) return;
        var shown = frame.blocks.get(pos);
        if (shown == null) return;
        graphics.renderTooltip(font, shown.state.getBlock().getName(), mx, my);
    }

    private void drawHeader(GuiGraphics graphics, int mx, int my) {
        var scene = scene();
        graphics.fill(0, 0, width, HEADER, BAR);
        graphics.fill(0, HEADER - 1, width, HEADER, 0x40FFFFFF);
        if (!scene.items.isEmpty()) graphics.renderItem(scene.items.get(0), 8, 7);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(30, 5, 0);
        pose.scale(0.75f, 0.75f, 1);
        graphics.drawString(font, Component.translatable("gui.computercraft.guide.heading"), 0, 0, DIM, false);
        pose.popPose();
        graphics.drawString(font, scene.title, 30, 15, TEXT, false);

        buttons.clear();
        var x = width - 8;
        var all = Component.translatable("gui.computercraft.guide.index");
        var allWidth = font.width(all) + 12;
        x -= allWidth;
        addButton(graphics, x, 8, allWidth, 15, all.getString(), null, all, () -> {
            if (minecraft != null) minecraft.setScreen(new GuideIndexScreen(this));
        }, mx, my, false);
        if (scenes.size() > 1) {
            x -= 8;
            for (var i = scenes.size() - 1; i >= 0; i--) {
                x -= 17;
                var target = i;
                addButton(graphics, x, 8, 15, 15, Integer.toString(i + 1), null, scenes.get(i).title, () -> showScene(target), mx, my, i == index);
            }
        }
    }

    private void drawFooter(GuiGraphics graphics, int mx, int my) {
        var scene = scene();
        var top = height - FOOTER;
        graphics.fill(0, top, width, height, BAR);
        graphics.fill(0, top, width, top + 1, 0x40FFFFFF);

        var steps = scene.steps;
        var current = currentStep();
        var room = width - 24;
        if (paused && time < scene.length) {
            var p = Component.translatable("gui.computercraft.guide.paused");
            var pw = font.width(p);
            graphics.drawString(font, p, width - 12 - pw, top + 6, ACCENT, false);
            room -= pw + 16;
        }
        var label = Component.translatable("gui.computercraft.guide.step", current + 1, steps.size())
            .withStyle(s -> s.withColor(DIM & 0xFFFFFF))
            .append(Component.literal("  "))
            .append(steps.get(current).title().copy().withStyle(s -> s.withColor(TEXT & 0xFFFFFF)));
        var lines = font.split(label, room);
        if (!lines.isEmpty()) graphics.drawString(font, lines.get(0), 12, top + 6, DIM, false);

        var left = 12;
        var right = trackRight();
        var y = top + 25;
        for (var i = 0; i < steps.size(); i++) {
            var s0 = steps.get(i).start();
            var s1 = i + 1 < steps.size() ? steps.get(i + 1).start() : scene.length;
            var x0 = left + (int) ((right - left) * (s0 / (float) scene.length));
            var x1 = left + (int) ((right - left) * (s1 / (float) scene.length)) - 2;
            graphics.fill(x0, y, x1, y + 4, i == current ? 0x60FFFFFF : 0x30FFFFFF);
            var filled = Mth.clamp((time - s0) / (float) (s1 - s0), 0, 1);
            if (filled > 0) graphics.fill(x0, y, x0 + (int) ((x1 - x0) * filled), y + 4, ACCENT);
        }
        var head = left + (int) ((right - left) * (time / scene.length));
        graphics.fill(head - 1, y - 3, head + 1, y + 7, TEXT);

        var bx = width - 136;
        var by = top + 18;
        addButton(graphics, bx, by, 28, 18, null, Icon.BACK, Component.translatable("gui.computercraft.guide.back"), this::previous, mx, my, false);
        addButton(graphics, bx + 32, by, 28, 18, null, Icon.REPLAY, Component.translatable("gui.computercraft.guide.replay"), () -> seek(0, false), mx, my, false);
        var atEnd = time >= scene.length && index + 1 < scenes.size();
        addButton(graphics, bx + 64, by, 28, 18, null, Icon.NEXT, Component.translatable(atEnd ? "gui.computercraft.guide.next_scene" : "gui.computercraft.guide.next"), this::next, mx, my, atEnd);
        addButton(graphics, bx + 96, by, 28, 18, null, Icon.CLOSE, Component.translatable("gui.computercraft.guide.close"), this::onClose, mx, my, false);
    }

    private void addButton(GuiGraphics graphics, int x, int y, int w, int h, @Nullable String text, @Nullable Icon icon, Component tip, Runnable action, int mx, int my, boolean lit) {
        var button = new Button(x, y, w, h, tip, action);
        buttons.add(button);
        var hover = button.inside(mx, my);
        graphics.fill(x, y, x + w, y + h, lit ? 0xFF5A4118 : hover ? 0xFF2C3744 : 0xFF1C242E);
        graphics.fill(x, y, x + w, y + 1, lit ? ACCENT : 0x50FFFFFF);
        var colour = lit ? ACCENT : TEXT;
        if (icon != null) drawIcon(graphics, icon, x + w / 2, y + h / 2, colour);
        if (text != null) graphics.drawCenteredString(font, text, x + w / 2, y + (h - 8) / 2, colour);
        if (hover) graphics.renderTooltip(font, tip, mx, my);
    }

    private static void drawIcon(GuiGraphics graphics, Icon icon, int cx, int cy, int colour) {
        switch (icon) {
            case BACK -> {
                graphics.fill(cx - 4, cy - 4, cx - 3, cy + 5, colour);
                for (var i = 0; i <= 4; i++) graphics.fill(cx - 2 + i, cy - i, cx - 1 + i, cy + i + 1, colour);
            }
            case NEXT -> {
                graphics.fill(cx + 4, cy - 4, cx + 5, cy + 5, colour);
                for (var i = 0; i <= 4; i++) graphics.fill(cx + 2 - i, cy - i, cx + 3 - i, cy + i + 1, colour);
            }
            case REPLAY -> {
                var r = 4.2f;
                var ox = cx + 0.5f;
                var oy = cy + 0.5f;
                var px = 0f;
                var py = 0f;
                for (var a = 0; a <= 12; a++) {
                    var angle = Math.toRadians(-50 + a * 24);
                    var x = ox + r * (float) Math.cos(angle);
                    var y = oy + r * (float) Math.sin(angle);
                    if (a > 0) drawLine(graphics, px, py, x, y, colour);
                    px = x;
                    py = y;
                }
                var tipX = ox + r * (float) Math.cos(Math.toRadians(-50));
                var tipY = oy + r * (float) Math.sin(Math.toRadians(-50));
                drawLine(graphics, tipX, tipY, tipX - 3.2f, tipY - 0.6f, colour);
                drawLine(graphics, tipX, tipY, tipX + 0.4f, tipY - 3.2f, colour);
            }
            case CLOSE -> {
                drawLine(graphics, cx - 3.5f, cy - 3.5f, cx + 4.5f, cy + 4.5f, colour);
                drawLine(graphics, cx - 3.5f, cy + 4.5f, cx + 4.5f, cy - 3.5f, colour);
            }
        }
    }

    private int column() {
        return Mth.clamp(width * 36 / 100, 120, 200);
    }

    private record Card(@Nullable Vector3f anchor, int colour, boolean terminal, List<FormattedCharSequence> lines, float alpha) {
        int height() {
            return lines.size() * 10 + 8;
        }
    }

    private void drawOverlays(GuiGraphics graphics, GuideScene.Frame frame) {
        for (var overlay : frame.overlays) {
            var alpha = Mth.clamp(overlay.age(time) / 6f, 0, 1);
            if (overlay instanceof GuideScene.Flow flow) {
                drawFlow(graphics, flow, alpha);
            } else if (overlay instanceof GuideScene.Measure measure) {
                drawMeasure(graphics, measure, alpha);
            }
        }

        var w = column();
        var x = width - 8 - w;
        var pinned = new ArrayList<Card>();
        var anchored = new ArrayList<Card>();
        for (var overlay : frame.overlays) {
            var alpha = Mth.clamp(overlay.age(time) / 6f, 0, 1);
            if (overlay instanceof GuideScene.Text text) {
                var card = card(text, w, alpha);
                (card.anchor() == null ? pinned : anchored).add(card);
            } else if (overlay instanceof GuideScene.Terminal terminal) {
                anchored.add(card(terminal, w, alpha));
            }
        }
        anchored.sort(Comparator.comparingDouble(c -> Objects.requireNonNull(c.anchor()).y));

        var y = HEADER + 6;
        for (var card : pinned) {
            drawCard(graphics, card, x, y, w);
            y += card.height() + 4;
        }
        var ys = new int[anchored.size()];
        var next = y;
        for (var i = 0; i < ys.length; i++) {
            var card = anchored.get(i);
            ys[i] = Math.max(next, (int) Objects.requireNonNull(card.anchor()).y - card.height() / 2);
            next = ys[i] + card.height() + 4;
        }
        var limit = height - FOOTER - 6;
        for (var i = ys.length - 1; i >= 0; i--) {
            ys[i] = Math.min(ys[i], limit - anchored.get(i).height());
            limit = ys[i] - 4;
        }
        for (var i = 0; i < ys.length; i++) {
            ys[i] = Math.max(ys[i], i == 0 ? y : ys[i - 1] + anchored.get(i - 1).height() + 4);
            drawCard(graphics, anchored.get(i), x, ys[i], w);
        }

        var labels = new ArrayList<int[]>();
        for (var overlay : frame.overlays) {
            var alpha = Mth.clamp(overlay.age(time) / 6f, 0, 1);
            if (overlay instanceof GuideScene.Use use) {
                drawUse(graphics, use, alpha);
            } else if (overlay instanceof GuideScene.Label tag) {
                drawLabel(graphics, tag, alpha, labels);
            }
        }
    }

    private static int withAlpha(int colour, float alpha) {
        return ((int) ((colour >>> 24) * alpha) << 24) | (colour & 0xFFFFFF);
    }

    static Component styled(Component text, int base) {
        var raw = text.getString();
        MutableComponent out = Component.empty();
        var code = false;
        for (var part : raw.split("`", -1)) {
            if (!part.isEmpty()) out.append(Component.literal(part).withStyle(Style.EMPTY.withColor(TextColor.fromRgb((code ? CODE : base) & 0xFFFFFF))));
            code = !code;
        }
        return out;
    }

    private Card card(GuideScene.Text text, int w, float alpha) {
        var colour = switch (text.kind) {
            case NOTE -> ACCENT;
            case PROGRAM -> PROGRAM;
            case WARNING -> WARNING;
        };
        List<FormattedCharSequence> lines = new ArrayList<>();
        if (text.kind == GuideScene.Kind.PROGRAM) {
            lines.add(Component.translatable("gui.computercraft.guide.program").withStyle(s -> s.withColor(PROGRAM & 0xFFFFFF)).getVisualOrderText());
        }
        lines.addAll(font.split(styled(text.text, TEXT), w - 14));
        return new Card(text.at == null ? null : view.project(text.at), colour, false, lines, alpha);
    }

    private Card card(GuideScene.Terminal terminal, int w, float alpha) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (var line : terminal.lines) {
            var styledLine = line.startsWith("> ")
                ? Component.literal("> ").withStyle(s -> s.withColor(0xFFFF55)).append(Component.literal(line.substring(2)).withStyle(s -> s.withColor(0xF0F0F0)))
                : Component.literal(line).withStyle(s -> s.withColor(0xF0F0F0));
            lines.addAll(font.split(styledLine, w - 12));
        }
        return new Card(view.project(terminal.at), 0xFFB0B0B0, true, lines, alpha);
    }

    private void drawCard(GuiGraphics graphics, Card card, int x, int y, int w) {
        var alpha = card.alpha();
        var h = card.height();
        var anchor = card.anchor();
        if (anchor != null) {
            var sideY = Mth.clamp((int) anchor.y, y + 4, y + h - 4);
            drawLine(graphics, anchor.x, anchor.y, x, sideY, withAlpha(card.colour(), alpha * 0.9f));
            graphics.fill((int) anchor.x - 2, (int) anchor.y - 2, (int) anchor.x + 2, (int) anchor.y + 2, withAlpha(card.colour(), alpha));
        }
        if (card.terminal()) {
            graphics.fill(x - 1, y - 1, x + w + 1, y + h + 1, withAlpha(0xFF6E6E6E, alpha));
            graphics.fill(x, y, x + w, y + h, withAlpha(0xFF0E0E0E, alpha));
        } else {
            graphics.fill(x, y, x + w, y + h, withAlpha(PANEL, alpha));
            graphics.fill(x, y, x + 2, y + h, withAlpha(card.colour(), alpha));
        }
        var ty = y + 5;
        for (var line : card.lines()) {
            graphics.drawString(font, line, x + (card.terminal() ? 6 : 8), ty, withAlpha(TEXT, Math.max(alpha, 0.05f)), false);
            ty += 10;
        }
    }

    private void drawUse(GuiGraphics graphics, GuideScene.Use use, float alpha) {
        var anchor = view.project(use.at);
        var bob = (float) Math.sin(use.age(time) / 5.0) * 1.5f;
        var ix = (int) anchor.x + 10;
        var iy = Mth.clamp((int) (anchor.y - 34 + bob), HEADER + 6, height - FOOTER - 22);
        drawLine(graphics, anchor.x, anchor.y, ix + 8, iy + 16, withAlpha(TEXT, alpha * 0.7f));
        graphics.fill(ix - 3, iy - 3, ix + 19, iy + 19, withAlpha(PANEL, alpha));
        graphics.fill(ix - 3, iy - 3, ix + 19, iy - 2, withAlpha(ACCENT, alpha));
        graphics.renderItem(use.item, ix, iy);
        var label = use.action;
        var lw = font.width(label) + 8;
        graphics.fill(ix + 22, iy + 2, ix + 22 + lw, iy + 14, withAlpha(PANEL, alpha));
        graphics.drawString(font, label, ix + 26, iy + 4, withAlpha(CODE, Math.max(alpha, 0.05f)), false);
    }

    private void drawLabel(GuiGraphics graphics, GuideScene.Label tag, float alpha, List<int[]> placed) {
        var p = view.project(tag.at);
        var w = font.width(tag.text) + 8;
        var x = (int) p.x - w / 2;
        var anchorY = (int) p.y - 6;
        var y = anchorY;
        for (var tries = 0; tries < 9; tries++) {
            var offset = ((tries + 1) / 2) * 13 * (tries % 2 == 1 ? -1 : 1);
            var at = anchorY + offset;
            var free = true;
            for (var r : placed) {
                if (x < r[0] + r[2] && r[0] < x + w && at < r[1] + r[3] + 1 && r[1] < at + 13) {
                    free = false;
                    break;
                }
            }
            if (free) {
                y = at;
                break;
            }
        }
        placed.add(new int[]{ x, y, w, 12 });
        if (y != anchorY) drawLine(graphics, p.x, p.y, p.x, y < anchorY ? y + 12 : y, withAlpha(0xFFFFFFFF, alpha * 0.6f));
        graphics.fill(x, y, x + w, y + 12, withAlpha(0xD8000000, alpha));
        graphics.drawString(font, tag.text, x + 4, y + 2, withAlpha(TEXT, Math.max(alpha, 0.05f)), false);
    }

    private void drawMeasure(GuiGraphics graphics, GuideScene.Measure measure, float alpha) {
        var a = view.project(measure.from);
        var b = view.project(measure.to);
        var colour = withAlpha(ACCENT, alpha);
        drawLine(graphics, a.x, a.y, b.x, b.y, colour);
        var dx = b.x - a.x;
        var dy = b.y - a.y;
        var len = Math.max(1, Mth.sqrt(dx * dx + dy * dy));
        var nx = -dy / len * 4;
        var ny = dx / len * 4;
        drawLine(graphics, a.x - nx, a.y - ny, a.x + nx, a.y + ny, colour);
        drawLine(graphics, b.x - nx, b.y - ny, b.x + nx, b.y + ny, colour);
        var w = font.width(measure.text) + 8;
        var mx = (int) ((a.x + b.x) / 2 + nx * 2.5f);
        var my = (int) ((a.y + b.y) / 2 + ny * 2.5f);
        graphics.fill(mx - w / 2, my - 6, mx + w / 2, my + 6, withAlpha(0xE0000000, alpha));
        graphics.drawString(font, measure.text, mx - w / 2 + 4, my - 4, withAlpha(ACCENT, Math.max(alpha, 0.05f)), false);
    }

    private void drawFlow(GuiGraphics graphics, GuideScene.Flow flow, float alpha) {
        if (flow.path.size() < 2) return;
        var points = new ArrayList<Vector3f>();
        for (Vec3 p : flow.path) points.add(view.project(p));
        var lengths = new float[points.size()];
        var total = 0f;
        for (var i = 1; i < points.size(); i++) {
            var a = points.get(i - 1);
            var b = points.get(i);
            total += Mth.sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y));
            lengths[i] = total;
        }
        if (total < 1) return;
        for (var i = 1; i < points.size(); i++) {
            var a = points.get(i - 1);
            var b = points.get(i);
            drawLine(graphics, a.x, a.y, b.x, b.y, withAlpha(flow.colour, alpha * 0.28f));
        }
        var spacing = 16f;
        var offset = (flow.age(time) * 2.2f) % spacing;
        for (var d = offset; d < total; d += spacing) {
            var seg = 1;
            while (seg < points.size() - 1 && lengths[seg] < d) seg++;
            var a = points.get(seg - 1);
            var b = points.get(seg);
            var segLen = Math.max(0.001f, lengths[seg] - lengths[seg - 1]);
            var f = (d - lengths[seg - 1]) / segLen;
            var x = Mth.lerp(f, a.x, b.x);
            var y = Mth.lerp(f, a.y, b.y);
            graphics.fill((int) x - 2, (int) y - 2, (int) x + 2, (int) y + 2, withAlpha(flow.colour, alpha));
        }
    }

    static void drawLine(GuiGraphics graphics, float x0, float y0, float x1, float y1, int colour) {
        var dx = x1 - x0;
        var dy = y1 - y0;
        var len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 0.01f) return;
        var nx = -dy / len * 0.5f;
        var ny = dx / len * 0.5f;
        var matrix = graphics.pose().last().pose();
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        int a = colour >>> 24;
        int r = colour >> 16 & 0xFF;
        int g = colour >> 8 & 0xFF;
        int b = colour & 0xFF;
        buffer.vertex(matrix, x0 + nx, y0 + ny, 0).color(r, g, b, a).endVertex();
        buffer.vertex(matrix, x1 + nx, y1 + ny, 0).color(r, g, b, a).endVertex();
        buffer.vertex(matrix, x1 - nx, y1 - ny, 0).color(r, g, b, a).endVertex();
        buffer.vertex(matrix, x0 - nx, y0 - ny, 0).color(r, g, b, a).endVertex();
        graphics.flush();
    }
}
