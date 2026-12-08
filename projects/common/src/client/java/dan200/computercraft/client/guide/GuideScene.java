// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class GuideScene {
    static final int PLACE_TICKS = 8;

    final String id;
    final Component title;
    final List<ItemStack> items;
    final int width;
    final int depth;
    final BlockState floor;
    final float yaw;
    final float pitch;
    final List<Step> steps;
    final List<Event> events;
    final int length;

    private GuideScene(Builder b) {
        id = b.id;
        title = b.title;
        items = List.copyOf(b.items);
        width = b.width;
        depth = b.depth;
        floor = b.floor;
        yaw = b.yaw;
        pitch = b.pitch;
        steps = List.copyOf(b.steps);
        events = List.copyOf(b.events);
        length = Math.max(1, b.cursor);
    }

    public String id() {
        return id;
    }

    public Component title() {
        return title;
    }

    public List<ItemStack> items() {
        return items;
    }

    public int length() {
        return length;
    }

    public static Builder create(String id, String title, ItemLike... items) {
        return new Builder(id, title, items);
    }

    record Step(Component title, int start) {
    }

    static final class Shown {
        BlockState state;
        float appear = 1;
        float vanish;
        int tint = -1;
        @Nullable CompoundTag entity;
        double angle;
        double spinRpm;
        float spinFrom;

        Shown(BlockState state) {
            this.state = state;
        }
    }

    static final class Frame {
        final Map<BlockPos, Shown> blocks = new LinkedHashMap<>();
        final List<Overlay> overlays = new ArrayList<>();
        float yaw;
        float pitch;
        int width;
        int depth;
    }

    Frame frameAt(float t) {
        var frame = new Frame();
        frame.yaw = yaw;
        frame.pitch = pitch;
        frame.width = width;
        frame.depth = depth;
        for (var event : events) {
            if (event.start > t) break;
            event.apply(frame, t);
        }
        for (var shown : frame.blocks.values()) {
            shown.angle += shown.spinRpm * 6 * (t - shown.spinFrom) / 20;
        }
        return frame;
    }

    static float ease(float p) {
        var q = 1 - Mth.clamp(p, 0, 1);
        return 1 - q * q * q;
    }

    abstract static class Event {
        final int start;

        Event(int start) {
            this.start = start;
        }

        abstract void apply(Frame frame, float t);
    }

    private static final class Place extends Event {
        private final List<BlockPos> positions;
        private final BlockState state;
        private final float stagger;

        Place(int start, List<BlockPos> positions, BlockState state, float stagger) {
            super(start);
            this.positions = positions;
            this.state = state;
            this.stagger = stagger;
        }

        @Override
        void apply(Frame frame, float t) {
            for (var i = 0; i < positions.size(); i++) {
                var at = start + i * stagger;
                if (t < at) break;
                var shown = new Shown(state);
                var old = frame.blocks.get(positions.get(i));
                if (old != null && old.state.getBlock() == state.getBlock()) {
                    shown.entity = old.entity;
                    shown.angle = old.angle;
                    shown.spinRpm = old.spinRpm;
                    shown.spinFrom = old.spinFrom;
                    shown.tint = old.tint;
                }
                shown.appear = (t - at) / PLACE_TICKS;
                frame.blocks.remove(positions.get(i));
                frame.blocks.put(positions.get(i), shown);
            }
        }
    }

    private static final class Remove extends Event {
        private final List<BlockPos> positions;
        private final float stagger;

        Remove(int start, List<BlockPos> positions, float stagger) {
            super(start);
            this.positions = positions;
            this.stagger = stagger;
        }

        @Override
        void apply(Frame frame, float t) {
            for (var i = 0; i < positions.size(); i++) {
                var at = start + i * stagger;
                if (t < at) break;
                var p = (t - at) / PLACE_TICKS;
                if (p >= 1) {
                    frame.blocks.remove(positions.get(i));
                } else {
                    var shown = frame.blocks.get(positions.get(i));
                    if (shown != null) shown.vanish = p;
                }
            }
        }
    }

    private static final class Change extends Event {
        private final List<BlockPos> positions;
        private final @Nullable BlockState state;
        private final int tint;
        private final @Nullable CompoundTag entity;

        Change(int start, List<BlockPos> positions, @Nullable BlockState state, int tint, @Nullable CompoundTag entity) {
            super(start);
            this.positions = positions;
            this.state = state;
            this.tint = tint;
            this.entity = entity;
        }

        @Override
        void apply(Frame frame, float t) {
            for (var pos : positions) {
                var shown = frame.blocks.get(pos);
                if (shown == null) continue;
                if (state != null) shown.state = state;
                if (tint != -2) shown.tint = tint;
                if (entity != null) {
                    var merged = shown.entity == null ? new CompoundTag() : shown.entity.copy();
                    merged.merge(entity);
                    shown.entity = merged;
                }
            }
        }
    }

    private static final class Spin extends Event {
        private final BlockPos pos;
        private final double rpm;

        Spin(int start, BlockPos pos, double rpm) {
            super(start);
            this.pos = pos;
            this.rpm = rpm;
        }

        @Override
        void apply(Frame frame, float t) {
            var shown = frame.blocks.get(pos);
            if (shown == null) return;
            shown.angle += shown.spinRpm * 6 * (start - shown.spinFrom) / 20;
            shown.spinFrom = start;
            shown.spinRpm = rpm;
        }
    }

    private static final class Resize extends Event {
        private final int width;
        private final int depth;

        Resize(int start, int width, int depth) {
            super(start);
            this.width = width;
            this.depth = depth;
        }

        @Override
        void apply(Frame frame, float t) {
            frame.width = width;
            frame.depth = depth;
        }
    }

    private static final class Turn extends Event {
        private final float yaw;
        private final float pitch;
        private final int ticks;

        Turn(int start, float yaw, float pitch, int ticks) {
            super(start);
            this.yaw = yaw;
            this.pitch = pitch;
            this.ticks = ticks;
        }

        @Override
        void apply(Frame frame, float t) {
            var p = ease((t - start) / Math.max(1, ticks));
            frame.yaw = Mth.lerp(p, frame.yaw, yaw);
            frame.pitch = Mth.lerp(p, frame.pitch, pitch);
        }
    }

    abstract static class Overlay extends Event {
        int end = -1;

        Overlay(int start) {
            super(start);
        }

        @Override
        void apply(Frame frame, float t) {
            if (end < 0 || t < end) frame.overlays.add(this);
        }

        float age(float t) {
            return t - start;
        }
    }

    enum Kind {
        NOTE,
        PROGRAM,
        WARNING,
    }

    static final class Text extends Overlay {
        final Component text;
        final @Nullable Vec3 at;
        final Kind kind;

        Text(int start, Component text, @Nullable Vec3 at, Kind kind) {
            super(start);
            this.text = text;
            this.at = at;
            this.kind = kind;
        }
    }

    static final class Highlight extends Overlay {
        final BlockPos from;
        final BlockPos to;
        final int colour;

        Highlight(int start, BlockPos from, BlockPos to, int colour) {
            super(start);
            this.from = from;
            this.to = to;
            this.colour = colour;
        }
    }

    static final class Flow extends Overlay {
        final List<Vec3> path;
        final int colour;

        Flow(int start, List<Vec3> path, int colour) {
            super(start);
            this.path = path;
            this.colour = colour;
        }
    }

    static final class Use extends Overlay {
        final ItemStack item;
        final Component action;
        final Vec3 at;

        Use(int start, ItemStack item, Component action, Vec3 at) {
            super(start);
            this.item = item;
            this.action = action;
            this.at = at;
        }
    }

    static final class Label extends Overlay {
        final Component text;
        final Vec3 at;

        Label(int start, Component text, Vec3 at) {
            super(start);
            this.text = text;
            this.at = at;
        }
    }

    static final class Measure extends Overlay {
        final Vec3 from;
        final Vec3 to;
        final Component text;

        Measure(int start, Vec3 from, Vec3 to, Component text) {
            super(start);
            this.from = from;
            this.to = to;
            this.text = text;
        }
    }

    static final class Terminal extends Overlay {
        final List<String> lines;
        final Vec3 at;

        Terminal(int start, List<String> lines, Vec3 at) {
            super(start);
            this.lines = lines;
            this.at = at;
        }
    }

    static final class Water extends Overlay {
        final BlockPos from;
        final BlockPos to;
        final boolean flowing;

        Water(int start, BlockPos from, BlockPos to, boolean flowing) {
            super(start);
            this.from = from;
            this.to = to;
            this.flowing = flowing;
        }
    }

    public static final int POWER = 0xFFE0A030;
    public static final int DATA = 0xFF4FC3F7;
    public static final int STEAM = 0xFFE8EEF2;
    public static final int GOOD = 0xFF7CCB5B;
    public static final int BAD = 0xFFE05A4F;
    public static final int FOCUS = 0xFFFFFFFF;

    public static final class Builder {
        private final String id;
        private final Component title;
        private final List<ItemStack> items = new ArrayList<>();
        private final List<Step> steps = new ArrayList<>();
        private final List<Event> events = new ArrayList<>();
        private final List<Overlay> open = new ArrayList<>();
        private int width = 5;
        private int depth = 5;
        private BlockState floor = Blocks.SMOOTH_STONE.defaultBlockState();
        private float yaw = -35;
        private float pitch = 30;
        private int cursor;
        private int texts;

        private Builder(String id, String title, ItemLike... items) {
            this.id = id;
            this.title = Component.translatableWithFallback(key("title"), title);
            for (var item : items) this.items.add(new ItemStack(item));
        }

        private String key(String part) {
            return "guide.computercraft." + id.replace('/', '.') + "." + part;
        }

        private Component translate(String english) {
            return Component.translatableWithFallback(key(Integer.toString(++texts)), english);
        }

        public Builder floor(int width, int depth) {
            this.width = width;
            this.depth = depth;
            return this;
        }

        public Builder floor(int width, int depth, BlockState block) {
            floor = block;
            return floor(width, depth);
        }

        public Builder resize(int width, int depth) {
            events.add(new Resize(cursor, width, depth));
            return this;
        }

        public Builder view(float yaw, float pitch) {
            this.yaw = yaw;
            this.pitch = pitch;
            return this;
        }

        public Builder turn(float yaw, float pitch, int ticks) {
            events.add(new Turn(cursor, yaw, pitch, ticks));
            return this;
        }

        public Builder step(String title) {
            hide();
            if (!steps.isEmpty() && cursor == steps.get(steps.size() - 1).start()) wait(1);
            steps.add(new Step(Component.translatableWithFallback(key("step" + (steps.size() + 1)), title), cursor));
            return this;
        }

        public Builder wait(int ticks) {
            cursor += ticks;
            return this;
        }

        public Builder hide() {
            for (var overlay : open) {
                if (overlay.end < 0) overlay.end = cursor;
            }
            open.clear();
            return this;
        }

        public Builder place(BlockState state, BlockPos... positions) {
            return place(state, Arrays.asList(positions));
        }

        public Builder place(BlockState state, List<BlockPos> positions) {
            var stagger = positions.size() <= 1 ? 0 : Math.min(3f, 30f / positions.size());
            events.add(new Place(cursor, List.copyOf(positions), state, stagger));
            return wait(Math.round(stagger * (positions.size() - 1)) + PLACE_TICKS);
        }

        public Builder placeEach(List<BlockPos> positions, List<BlockState> states) {
            var stagger = positions.size() <= 1 ? 0 : Math.min(3f, 30f / positions.size());
            for (var i = 0; i < positions.size(); i++) {
                events.add(new Place(cursor + Math.round(i * stagger), List.of(positions.get(i)), states.get(i), 0));
            }
            return wait(Math.round(stagger * (positions.size() - 1)) + PLACE_TICKS);
        }

        public Builder placeTogether(BlockState state, List<BlockPos> positions) {
            events.add(new Place(cursor, List.copyOf(positions), state, 0));
            return wait(PLACE_TICKS);
        }

        public Builder remove(BlockPos... positions) {
            return remove(Arrays.asList(positions));
        }

        public Builder remove(List<BlockPos> positions) {
            var stagger = positions.size() <= 1 ? 0 : Math.min(2f, 20f / positions.size());
            events.add(new Remove(cursor, List.copyOf(positions), stagger));
            return wait(Math.round(stagger * (positions.size() - 1)) + PLACE_TICKS);
        }

        public Builder set(BlockState state, BlockPos... positions) {
            events.add(new Change(cursor, List.of(positions), state, -2, null));
            return this;
        }

        public Builder tint(int rgb, BlockPos... positions) {
            events.add(new Change(cursor, List.of(positions), null, rgb, null));
            return this;
        }

        public Builder data(BlockPos pos, CompoundTag data) {
            events.add(new Change(cursor, List.of(pos), null, -2, data));
            return this;
        }

        public Builder spin(BlockPos pos, double rpm) {
            events.add(new Spin(cursor, pos, rpm));
            return this;
        }

        private <T extends Overlay> T open(T overlay) {
            events.add(overlay);
            open.add(overlay);
            return overlay;
        }

        public Builder text(String text, double x, double y, double z) {
            open(new Text(cursor, translate(text), new Vec3(x, y, z), Kind.NOTE));
            return this;
        }

        public Builder text(String text) {
            open(new Text(cursor, translate(text), null, Kind.NOTE));
            return this;
        }

        public Builder program(String text, double x, double y, double z) {
            open(new Text(cursor, translate(text), new Vec3(x, y, z), Kind.PROGRAM));
            return this;
        }

        public Builder warn(String text, double x, double y, double z) {
            open(new Text(cursor, translate(text), new Vec3(x, y, z), Kind.WARNING));
            return this;
        }

        public Builder highlight(BlockPos from, BlockPos to, int colour) {
            open(new Highlight(cursor, from, to, colour));
            return this;
        }

        public Builder highlight(BlockPos pos) {
            return highlight(pos, pos, FOCUS);
        }

        public Builder flow(int colour, BlockPos... path) {
            var points = new ArrayList<Vec3>();
            for (var pos : path) points.add(Vec3.atCenterOf(pos));
            open(new Flow(cursor, points, colour));
            return this;
        }

        public Builder use(ItemLike item, String action, double x, double y, double z) {
            open(new Use(cursor, new ItemStack(item), translate(action), new Vec3(x, y, z)));
            return this;
        }

        public Builder label(String text, double x, double y, double z) {
            open(new Label(cursor, translate(text), new Vec3(x, y, z)));
            return this;
        }

        public Builder measure(Vec3 from, Vec3 to, String text) {
            open(new Measure(cursor, from, to, translate(text)));
            return this;
        }

        public Builder terminal(double x, double y, double z, String... lines) {
            open(new Terminal(cursor, List.of(lines), new Vec3(x, y, z)));
            return this;
        }

        public Builder water(BlockPos from, BlockPos to, boolean flowing) {
            events.add(new Water(cursor, from, to, flowing));
            return this;
        }

        public GuideScene build() {
            if (steps.isEmpty()) throw new IllegalStateException("Scene " + id + " has no steps");
            wait(20);
            hide();
            events.sort((a, b) -> Integer.compare(a.start, b.start));
            return new GuideScene(this);
        }
    }

    public static List<BlockPos> box(int x0, int y0, int z0, int x1, int y1, int z1) {
        var out = new ArrayList<BlockPos>();
        for (var y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
            for (var z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                for (var x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) out.add(new BlockPos(x, y, z));
            }
        }
        return out;
    }

    public static List<BlockPos> column(int x, int z, int bottom, int top) {
        return box(x, bottom, z, x, top, z);
    }

    public static BlockPos at(int x, int y, int z) {
        return new BlockPos(x, y, z);
    }
}
