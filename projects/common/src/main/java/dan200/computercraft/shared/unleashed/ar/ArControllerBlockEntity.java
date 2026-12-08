// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.ar;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.network.client.ArOverlayClientMessage;
import dan200.computercraft.shared.network.server.ServerNetworking;
import dan200.computercraft.shared.unleashed.MachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.UnaryOperator;

/**
 * An AR controller: a computer draws on it, and everyone wearing an AR lens linked to it sees the drawing over their
 * view, anywhere on the server.
 * <p>
 * The drawing is a list of elements on a {@value #WIDTH} by {@value #HEIGHT} canvas. Each change bumps a version; at
 * most ten times a second the controller sends the whole list to each wearer whose copy is out of date, so a program
 * can change things as often as it likes without flooding the network.
 */
public class ArControllerBlockEntity extends MachineBlockEntity {
    public static final int WIDTH = 480;
    public static final int HEIGHT = 270;
    public static final int MAX_ELEMENTS = 256;

    private static final Map<UUID, ArControllerBlockEntity> LIVE = new ConcurrentHashMap<>();

    private UUID id = UUID.randomUUID();
    private final ConcurrentSkipListMap<Integer, ArElement> elements = new ConcurrentSkipListMap<>();
    private final AtomicInteger version = new AtomicInteger(1);
    private final AtomicInteger nextId = new AtomicInteger(1);
    private volatile boolean visible = true;
    private volatile List<String> viewers = List.of();

    private final IdentityHashMap<ServerPlayer, Integer> sent = new IdentityHashMap<>();
    private boolean registered;

    private final Peripheral peripheral = new Peripheral();

    public ArControllerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static void reset() {
        LIVE.clear();
    }

    public UUID getId() {
        return id;
    }

    private boolean isWearing(ServerPlayer player) {
        var head = player.getItemBySlot(EquipmentSlot.HEAD);
        return head.getItem() instanceof ArLensItem && id.equals(ArLensItem.getController(head));
    }

    @Override
    protected void serverTick(ServerLevel level) {
        if (!registered) {
            var other = LIVE.putIfAbsent(id, this);
            if (other != null && other != this && !other.isRemoved()) {
                id = UUID.randomUUID();
                LIVE.put(id, this);
                setChanged();
            }
            registered = true;
        }

        if (level.getGameTime() % 2 != 0) return;

        var current = version.get();
        var names = new ArrayList<String>();
        var seen = Collections.newSetFromMap(new IdentityHashMap<ServerPlayer, Boolean>());
        for (var player : level.getServer().getPlayerList().getPlayers()) {
            if (!isWearing(player)) continue;
            seen.add(player);
            names.add(player.getGameProfile().getName());
            var last = sent.get(player);
            if (last == null || last != current) {
                ServerNetworking.sendToPlayer(message(), player);
                sent.put(player, current);
            }
        }
        sent.keySet().retainAll(seen);

        if (!names.equals(viewers)) {
            var joined = new ArrayList<>(names);
            joined.removeAll(viewers);
            for (var name : joined) peripheral.queueEvent("ar_viewer", name, true);
            var left = new ArrayList<>(viewers);
            left.removeAll(names);
            for (var name : left) peripheral.queueEvent("ar_viewer", name, false);
            viewers = List.copyOf(names);
        }
        showState(ArControllerBlock.ON, !names.isEmpty());
    }

    private ArOverlayClientMessage message() {
        return new ArOverlayClientMessage(id, visible, List.copyOf(elements.values()));
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        LIVE.remove(id, this);
        registered = false;
        if (getLevel() instanceof ServerLevel level && level.getServer().isRunning() && !sent.isEmpty()) {
            var gone = new ArOverlayClientMessage(id, false, List.of());
            for (var player : sent.keySet()) ServerNetworking.sendToPlayer(gone, player);
        }
        sent.clear();
    }

    private void changed() {
        version.incrementAndGet();
    }

    private int add(ArElement element) throws LuaException {
        if (elements.size() >= MAX_ELEMENTS) throw new LuaException("Too many elements (at most " + MAX_ELEMENTS + "): clear some first");
        var key = nextId.getAndIncrement();
        elements.put(key, element);
        changed();
        return key;
    }

    private void update(int key, UnaryOperator<ArElement> change) throws LuaException {
        if (elements.computeIfPresent(key, (k, e) -> change.apply(e)) == null) throw new LuaException("No element " + key);
        changed();
    }

    private static int colour(Optional<Integer> colour, int fallback) {
        return colour.orElse(fallback) & 0xFFFFFF;
    }

    private static float clamp01(double value) {
        return Double.isNaN(value) ? 0 : (float) Math.max(0, Math.min(1, value));
    }

    private static String text(String text) {
        return text.length() > ArElement.MAX_TEXT ? text.substring(0, ArElement.MAX_TEXT) : text;
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        var names = viewers;
        return List.of(
            Component.translatable("gui.computercraft.unleashed.ar.elements", elements.size(), MAX_ELEMENTS),
            names.isEmpty()
                ? Component.translatable("gui.computercraft.unleashed.ar.nobody")
                : Component.translatable("gui.computercraft.unleashed.ar.viewers", String.join(", ", names))
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        tag.putUUID("Id", id);
        tag.putBoolean("Visible", visible);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        if (tag.hasUUID("Id")) id = tag.getUUID("Id");
        visible = !tag.contains("Visible") || tag.getBoolean("Visible");
    }

    /**
     * An AR controller: it draws over the view of everyone wearing an AR lens linked to it. Use a lens on the
     * controller to link it, then wear it.
     * <p>
     * The canvas is 480 by 270 units whatever the screen size, with 0, 0 at the top left. Colours are numbers like
     * {@code 0xFF5555}. Each {@code add} function returns an id for changing or removing that element later. An
     * {@code ar_viewer} event (name, wearing) comes when someone puts a linked lens on or takes it off.
     *
     * @cc.module ar_controller
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(ArControllerBlockEntity.this);
        }

        @Override
        public String getType() {
            return "ar_controller";
        }

        /**
         * Remove everything drawn.
         */
        @LuaFunction
        public void clear() {
            elements.clear();
            changed();
        }

        /**
         * Draw text.
         *
         * @param x      Its left edge.
         * @param y      Its top edge.
         * @param text   The text.
         * @param colour The colour, white if not given.
         * @param scale  The size, 1 if not given (1 is 9 units tall).
         * @return The element's id.
         * @throws LuaException If there are too many elements.
         */
        @LuaFunction
        public int addText(double x, double y, String text, Optional<Integer> colour, Optional<Double> scale) throws LuaException {
            var size = (float) Math.max(0.25, Math.min(8, scale.orElse(1.0)));
            return add(new ArElement(ArElement.Kind.TEXT, (float) x, (float) y, size, 0, colour(colour, 0xFFFFFF), 0, 0, 1, text(text)));
        }

        /**
         * Draw a filled rectangle.
         *
         * @param x      Its left edge.
         * @param y      Its top edge.
         * @param width  Its width.
         * @param height Its height.
         * @param colour The colour, black if not given.
         * @param alpha  The opacity from 0 to 1, 0.5 if not given.
         * @return The element's id.
         * @throws LuaException If there are too many elements.
         */
        @LuaFunction
        public int addRect(double x, double y, double width, double height, Optional<Integer> colour, Optional<Double> alpha) throws LuaException {
            return add(new ArElement(ArElement.Kind.RECT, (float) x, (float) y, (float) width, (float) height, colour(colour, 0), 0, 0, clamp01(alpha.orElse(0.5)), ""));
        }

        /**
         * Draw a line.
         *
         * @param x1     Where it starts, across.
         * @param y1     Where it starts, down.
         * @param x2     Where it ends, across.
         * @param y2     Where it ends, down.
         * @param colour The colour, white if not given.
         * @return The element's id.
         * @throws LuaException If there are too many elements.
         */
        @LuaFunction
        public int addLine(double x1, double y1, double x2, double y2, Optional<Integer> colour) throws LuaException {
            return add(new ArElement(ArElement.Kind.LINE, (float) x1, (float) y1, (float) x2, (float) y2, colour(colour, 0xFFFFFF), 0, 0, 1, ""));
        }

        /**
         * Draw a bar, filled from the left.
         *
         * @param x          Its left edge.
         * @param y          Its top edge.
         * @param width      Its width.
         * @param height     Its height.
         * @param value      How full it is, from 0 to 1.
         * @param colour     The fill colour, green if not given.
         * @param background The empty part's colour, dark grey if not given.
         * @return The element's id.
         * @throws LuaException If there are too many elements.
         */
        @LuaFunction
        public int addBar(double x, double y, double width, double height, double value, Optional<Integer> colour, Optional<Integer> background) throws LuaException {
            return add(new ArElement(ArElement.Kind.BAR, (float) x, (float) y, (float) width, (float) height,
                colour(colour, 0x55FF55), colour(background, 0x333333), clamp01(value), 1, ""));
        }

        /**
         * Change a text element's text.
         *
         * @param id   The element.
         * @param text The new text.
         * @throws LuaException If there is no such element.
         */
        @LuaFunction
        public void setText(int id, String text) throws LuaException {
            update(id, e -> e.withText(text(text)));
        }

        /**
         * Change how full a bar is.
         *
         * @param id    The element.
         * @param value From 0 to 1.
         * @throws LuaException If there is no such element.
         */
        @LuaFunction
        public void setValue(int id, double value) throws LuaException {
            update(id, e -> e.withValue(clamp01(value)));
        }

        /**
         * Change an element's colour.
         *
         * @param id     The element.
         * @param colour The colour, as 0xRRGGBB.
         * @throws LuaException If there is no such element.
         */
        @LuaFunction({ "setColour", "setColor" })
        public void setColour(int id, int colour) throws LuaException {
            update(id, e -> e.withColour(colour & 0xFFFFFF));
        }

        /**
         * Move an element. A line keeps its length and direction.
         *
         * @param id The element.
         * @param x  Its new left edge (or start, for a line).
         * @param y  Its new top edge.
         * @throws LuaException If there is no such element.
         */
        @LuaFunction
        public void move(int id, double x, double y) throws LuaException {
            update(id, e -> e.moved((float) x, (float) y));
        }

        /**
         * Remove one element.
         *
         * @param id The element.
         * @return Whether it existed.
         */
        @LuaFunction
        public boolean remove(int id) {
            var removed = elements.remove(id) != null;
            if (removed) changed();
            return removed;
        }

        /**
         * Show or hide everything without forgetting it.
         *
         * @param show Whether to show it.
         */
        @LuaFunction
        public void setVisible(boolean show) {
            if (visible == show) return;
            visible = show;
            changed();
            setChanged();
        }

        /**
         * Whether the drawing is shown.
         *
         * @return Whether it is.
         */
        @LuaFunction
        public boolean isVisible() {
            return visible;
        }

        /**
         * The players wearing a lens linked to this controller.
         *
         * @return Their names.
         */
        @LuaFunction
        public List<String> getPlayers() {
            return viewers;
        }

        /**
         * The size of the canvas.
         *
         * @return The width (480) and the height (270).
         * @cc.treturn number The width, 480.
         * @cc.treturn number The height, 270.
         */
        @LuaFunction
        public Object[] getSize() {
            return new Object[]{ WIDTH, HEIGHT };
        }

        /**
         * How many elements are drawn.
         *
         * @return The count, at most 256.
         */
        @LuaFunction
        public int getElementCount() {
            return elements.size();
        }
    }

    static void linked(ServerPlayer player) {
        UnleashedTrigger.award(player, "ar_lens");
    }
}
