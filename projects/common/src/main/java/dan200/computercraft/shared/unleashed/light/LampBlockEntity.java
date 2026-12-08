// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.light;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.computer.core.ServerContext;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import dan200.computercraft.shared.unleashed.grid.GridDevice;
import dan200.computercraft.shared.unleashed.grid.GridLamp;
import dan200.computercraft.shared.unleashed.grid.GridNetworks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A lamp's state: switched on or off, its brightness and colour (set by a program) and whether its grid has power. It
 * never ticks. A program's changes are applied at the start of the next server tick, all at once, so a program can
 * drive hundreds of lamps (or a wall of light panels as a screen) without waiting a tick per lamp.
 */
public final class LampBlockEntity extends BlockEntity implements GridLamp, GridDevice {
    private static final ConcurrentLinkedQueue<LampBlockEntity> PENDING = new ConcurrentLinkedQueue<>();

    private final Peripheral peripheral = new Peripheral();
    private final AtomicBoolean queued = new AtomicBoolean();
    private volatile boolean on;
    private volatile int brightness = 15;
    private volatile int colour = -1;
    private volatile boolean powered;
    private int shownColour = -1;
    private int gridId = -1;
    private @Nullable UUID placedBy;

    public LampBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static void flushPending() {
        LampBlockEntity lamp;
        while ((lamp = PENDING.poll()) != null) {
            lamp.queued.set(false);
            if (!lamp.isRemoved()) lamp.refresh();
        }
    }

    public static void reset() {
        PENDING.clear();
    }

    private void queue() {
        if (queued.compareAndSet(false, true)) PENDING.add(this);
    }

    public LampKind kind() {
        return getBlockState().getBlock() instanceof LampBlock lamp ? lamp.kind() : LampKind.LIGHT_BULB;
    }

    public int colour() {
        var colour = this.colour;
        return colour < 0 ? kind().defaultColour() : colour;
    }

    private int lightNow() {
        return on && powered ? brightness : 0;
    }

    private void refresh() {
        var level = getLevel();
        if (level == null || level.isClientSide) return;
        var state = getBlockState();
        if (state.getBlock() instanceof LampBlock lamp) lamp.showLight(level, getBlockPos(), state, lightNow());
        var colour = colour();
        if (colour != shownColour) {
            shownColour = colour;
            setChanged();
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
        if (lightNow() > 0 && level instanceof ServerLevel server) {
            var player = placedBy == null ? null : server.getServer().getPlayerList().getPlayer(placedBy);
            if (player != null) {
                UnleashedTrigger.award(player, "lamp");
                if (kind() == LampKind.CHANDELIER) UnleashedTrigger.award(player, "chandelier");
            }
        }
    }

    @Override
    public int gridDemand() {
        return on ? kind().use(brightness) : 0;
    }

    @Override
    public void setGridPowered(boolean powered) {
        if (isRemoved()) return;
        this.powered = powered;
        refresh();
    }

    @Override
    public @Nullable BlockPos mountPos() {
        var state = getBlockState();
        if (!(state.getBlock() instanceof LampBlock lamp)) return null;
        var side = lamp.mountSide(state);
        return side == null ? null : getBlockPos().relative(side);
    }

    @Override
    public IPeripheral gridPeripheral() {
        return peripheral;
    }

    @Override
    public String gridName(ServerLevel level) {
        if (gridId < 0) {
            gridId = ServerContext.get(level.getServer()).getNextId("peripheral.lamp");
            setChanged();
        }
        return "lamp_" + gridId;
    }

    public void setPlacedBy(UUID player) {
        placedBy = player;
        setChanged();
    }

    List<Component> status() {
        var state = on ? (powered ? "on" : "unpowered") : "off";
        return List.of(
            Component.translatable("gui.computercraft.unleashed.lamp." + state),
            Component.translatable("gui.computercraft.unleashed.lamp.settings", brightness, String.format(Locale.ROOT, "#%06X", colour())),
            Component.translatable("gui.computercraft.unleashed.lamp.use", kind().use(brightness))
        );
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        GridNetworks.changed(getLevel(), getBlockPos());
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        GridNetworks.changed(getLevel(), getBlockPos());
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putBoolean("On", on);
        tag.putInt("Brightness", brightness);
        if (colour >= 0) tag.putInt("Colour", colour);
        if (gridId >= 0) tag.putInt("GridId", gridId);
        if (placedBy != null) tag.putUUID("PlacedBy", placedBy);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        on = tag.getBoolean("On");
        brightness = tag.contains("Brightness") ? Math.max(0, Math.min(15, tag.getInt("Brightness"))) : 15;
        colour = tag.contains("Colour") ? tag.getInt("Colour") & 0xFFFFFF : -1;
        gridId = tag.contains("GridId") ? tag.getInt("GridId") : -1;
        placedBy = tag.hasUUID("PlacedBy") ? tag.getUUID("PlacedBy") : null;
        shownColour = colour();

        var level = getLevel();
        if (level != null && level.isClientSide) level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 0);
    }

    @Override
    public CompoundTag getUpdateTag() {
        var tag = super.getUpdateTag();
        if (colour >= 0) tag.putInt("Colour", colour);
        tag.putInt("Brightness", brightness);
        tag.putBoolean("On", on);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * A lamp. Turn it on, set its brightness and its colour. It lights only while its grid has power. Changes made by a
     * program show at the start of the next tick, all together.
     *
     * @cc.module lamp
     */
    public final class Peripheral implements IPeripheral {
        @Override
        public String getType() {
            return "lamp";
        }

        /**
         * Switch the lamp on or off.
         *
         * @param on Whether it is on.
         */
        @LuaFunction
        public void setOn(boolean on) {
            LampBlockEntity.this.on = on;
            setChanged();
            queue();
        }

        /**
         * Whether the lamp is switched on (it may still be dark if its grid has no power).
         *
         * @return Whether it is on.
         */
        @LuaFunction
        public boolean isOn() {
            return on;
        }

        /**
         * Set how bright the lamp is.
         *
         * @param brightness From 0 (dark) to 15 (full).
         * @throws LuaException If the brightness is out of range.
         */
        @LuaFunction
        public void setBrightness(int brightness) throws LuaException {
            if (brightness < 0 || brightness > 15) throw new LuaException("Brightness must be between 0 and 15");
            LampBlockEntity.this.brightness = brightness;
            setChanged();
            queue();
        }

        /**
         * How bright the lamp is set to be.
         *
         * @return From 0 to 15.
         */
        @LuaFunction
        public int getBrightness() {
            return brightness;
        }

        /**
         * Set the lamp's colour: the glowing part takes it. (The light it gives stays white.)
         *
         * @param colour The colour, as 0xRRGGBB.
         */
        @LuaFunction({ "setColour", "setColor" })
        public void setColour(int colour) {
            LampBlockEntity.this.colour = colour & 0xFFFFFF;
            setChanged();
            queue();
        }

        /**
         * The lamp's colour.
         *
         * @return The colour, as 0xRRGGBB.
         */
        @LuaFunction({ "getColour", "getColor" })
        public int getColour() {
            return colour();
        }

        /**
         * Whether the lamp's grid has power for it.
         *
         * @return Whether it does.
         */
        @LuaFunction
        public boolean isPowered() {
            return powered;
        }

        /**
         * Whether the lamp is giving light: on, powered and brighter than 0.
         *
         * @return Whether it is lit.
         */
        @LuaFunction
        public boolean isLit() {
            return lightNow() > 0;
        }

        /**
         * The kind of lamp.
         *
         * @return One of {@code light_bulb}, {@code table_lamp}, {@code floor_lamp}, {@code ceiling_lamp},
         * {@code chandelier}, {@code wall_lamp} or {@code light_panel}.
         */
        @LuaFunction
        public String getKind() {
            return kind().id();
        }

        /**
         * The energy the lamp uses while lit, at its brightness now.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public int getPowerUse() {
            return kind().use(brightness);
        }

        @Override
        public Object getTarget() {
            return LampBlockEntity.this;
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return other == this;
        }
    }
}
