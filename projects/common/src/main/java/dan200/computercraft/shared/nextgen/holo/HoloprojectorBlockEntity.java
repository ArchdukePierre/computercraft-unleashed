// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.nextgen.holo;

import dan200.computercraft.api.peripheral.IComputerAccess;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.computer.terminal.NetworkedTerminal;
import dan200.computercraft.shared.computer.terminal.TerminalState;
import dan200.computercraft.shared.network.client.HoloprojectorClientMessage;
import dan200.computercraft.shared.network.server.ServerNetworking;
import dan200.computercraft.shared.util.TickScheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public class HoloprojectorBlockEntity extends BlockEntity {
    public static final int DEFAULT_WIDTH = 39;
    public static final int DEFAULT_HEIGHT = 13;
    public static final int MAX_WIDTH = 82;
    public static final int MAX_HEIGHT = 40;

    private final TickScheduler.Token tickToken = new TickScheduler.Token(this);
    private final HoloprojectorPeripheral peripheral = new HoloprojectorPeripheral(this);
    private final AtomicBoolean changed = new AtomicBoolean();
    private final Set<IComputerAccess> computers = ConcurrentHashMap.newKeySet();

    private int width = DEFAULT_WIDTH;
    private int height = DEFAULT_HEIGHT;
    private volatile float scale = 1.0f;
    private volatile float opacity = 0.85f;
    private @Nullable NetworkedTerminal terminal;

    private @Nullable NetworkedTerminal clientTerminal;
    private float clientScale = 1.0f;
    private float clientOpacity = 0.85f;

    public HoloprojectorBlockEntity(BlockEntityType<? extends HoloprojectorBlockEntity> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    synchronized NetworkedTerminal getTerminal() {
        var terminal = this.terminal;
        if (terminal == null) terminal = this.terminal = new NetworkedTerminal(width, height, true, this::markChanged);
        return terminal;
    }

    void markChanged() {
        if (!changed.getAndSet(true)) TickScheduler.schedule(tickToken);
    }

    synchronized void setSize(int width, int height) {
        this.width = Mth.clamp(width, 1, MAX_WIDTH);
        this.height = Mth.clamp(height, 1, MAX_HEIGHT);
        getTerminal().resize(this.width, this.height);
        markChanged();
    }

    void setScale(float scale) {
        this.scale = Mth.clamp(scale, 0.25f, 4.0f);
        markChanged();
    }

    float getScale() {
        return scale;
    }

    void setOpacity(float opacity) {
        this.opacity = Mth.clamp(opacity, 0.1f, 1.0f);
        markChanged();
    }

    float getOpacity() {
        return opacity;
    }

    void attach(IComputerAccess computer) {
        computers.add(computer);
        TickScheduler.schedule(tickToken);
    }

    void detach(IComputerAccess computer) {
        computers.remove(computer);
        TickScheduler.schedule(tickToken);
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        TickScheduler.schedule(tickToken);
    }

    void blockTick() {
        if (!(getLevel() instanceof ServerLevel level)) return;

        var on = !computers.isEmpty();
        if (getBlockState().getValue(HoloprojectorBlock.ON) != on) {
            level.setBlockAndUpdate(getBlockPos(), getBlockState().setValue(HoloprojectorBlock.ON, on));
        }

        if (changed.getAndSet(false)) {
            setChanged();
            ServerNetworking.sendToAllTracking(createMessage(), level.getChunkAt(getBlockPos()));
        }
    }

    public void sendTo(ServerPlayer player) {
        ServerNetworking.sendToPlayer(createMessage(), player);
    }

    private HoloprojectorClientMessage createMessage() {
        return new HoloprojectorClientMessage(getBlockPos(), terminal == null ? null : TerminalState.create(terminal), scale, opacity);
    }

    public void readClient(@Nullable TerminalState state, float scale, float opacity) {
        this.clientScale = scale;
        this.clientOpacity = opacity;
        if (state == null || state.isDelta()) {
            clientTerminal = null;
        } else if (clientTerminal == null) {
            clientTerminal = state.create();
        } else {
            state.apply(clientTerminal);
        }
    }

    public @Nullable NetworkedTerminal getClientTerminal() {
        return clientTerminal;
    }

    public float getClientScale() {
        return clientScale;
    }

    public float getClientOpacity() {
        return clientOpacity;
    }

    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Width")) width = Mth.clamp(tag.getInt("Width"), 1, MAX_WIDTH);
        if (tag.contains("Height")) height = Mth.clamp(tag.getInt("Height"), 1, MAX_HEIGHT);
        if (tag.contains("Scale")) scale = Mth.clamp(tag.getFloat("Scale"), 0.25f, 4.0f);
        if (tag.contains("Opacity")) opacity = Mth.clamp(tag.getFloat("Opacity"), 0.1f, 1.0f);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Width", width);
        tag.putInt("Height", height);
        tag.putFloat("Scale", scale);
        tag.putFloat("Opacity", opacity);
    }
}
