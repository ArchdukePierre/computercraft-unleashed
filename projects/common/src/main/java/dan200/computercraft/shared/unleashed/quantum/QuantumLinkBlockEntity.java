// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.quantum;

import dan200.computercraft.api.lua.IArguments;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.unleashed.ContainerMachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import dan200.computercraft.shared.unleashed.energy.EnergyBuffer;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A Quantum Link. With one crystal of an entangled pair in it, it reaches the Link holding the other crystal at once,
 * at any distance and in any dimension: it sends messages to the computers there, and moves items and energy over.
 * Both Links must be loaded.
 */
public class QuantumLinkBlockEntity extends ContainerMachineBlockEntity implements EnergyNode {
    public static final int CRYSTAL_SLOT = 0;
    private static final int BUFFER_SLOTS = 9;
    public static final int MESSAGE_COST = 50;
    public static final int ITEM_COST = 100;

    private final EnergyBuffer energy = new EnergyBuffer(500_000, 10_000, 0);
    private final Peripheral peripheral = new Peripheral();
    private @Nullable UUID registeredPair;

    public QuantumLinkBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, 1 + BUFFER_SLOTS);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot == CRYSTAL_SLOT) return stack.is(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get()) && EntangledCrystalItem.getPair(stack) != null;
        return !stack.is(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get());
    }

    @Override
    protected boolean canExtract(int slot) {
        return slot != CRYSTAL_SLOT;
    }

    @Override
    public int getMaxStackSize() {
        return 64;
    }

    private @Nullable UUID pair() {
        return EntangledCrystalItem.getPair(getItem(CRYSTAL_SLOT));
    }

    private void updateRegistration() {
        if (level == null || level.isClientSide) return;
        var pair = isRemoved() ? null : pair();
        if (java.util.Objects.equals(pair, registeredPair)) return;
        if (registeredPair != null) QuantumLinks.remove(registeredPair, this);
        registeredPair = pair;
        if (pair != null) QuantumLinks.add(pair, this);
    }

    @Override
    public void setChanged() {
        super.setChanged();
        updateRegistration();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        updateRegistration();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (registeredPair != null) QuantumLinks.remove(registeredPair, this);
        registeredPair = null;
    }

    @Override
    protected void serverTick(ServerLevel level) {
        if (registeredPair == null && pair() != null) updateRegistration();
        if (level.getGameTime() % 10 == 0) showState(QuantumLinkBlock.LINKED, pair() != null);
    }

    private @Nullable QuantumLinkBlockEntity partner() {
        var pair = registeredPair;
        return pair == null ? null : QuantumLinks.partner(pair, this);
    }

    private void maybeAwardCrossDimension(@Nullable QuantumLinkBlockEntity partner) {
        if (partner == null || !(getLevel() instanceof ServerLevel here) || partner.getLevel() == null) return;
        if (!here.dimension().equals(partner.getLevel().dimension())) {
            here.getServer().execute(() -> UnleashedTrigger.award(here, this, "quantum_link_cross_dimension"));
        }
    }

    @Override
    public EnergyBuffer energy() {
        return energy;
    }

    @Override
    public boolean acceptsEnergy(@Nullable Direction side) {
        return true;
    }

    @Override
    public boolean providesEnergy(@Nullable Direction side) {
        return false;
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        var pair = pair();
        var partner = partner();
        var lines = new ArrayList<Component>();
        lines.add(pair == null
            ? Component.translatable("gui.computercraft.unleashed.link.empty")
            : Component.translatable("gui.computercraft.unleashed.link.pair", pair.toString().substring(0, 8)));
        if (pair != null) {
            lines.add(partner == null
                ? Component.translatable("gui.computercraft.unleashed.link.no_partner")
                : Component.translatable("gui.computercraft.unleashed.link.partner", describe(partner)));
        }
        lines.add(Component.translatable("gui.computercraft.unleashed.stored", EnergyHelper.format(energy.stored()), EnergyHelper.format(energy.capacity())));
        return lines;
    }

    private static String describe(QuantumLinkBlockEntity link) {
        var pos = link.getBlockPos();
        var level = link.getLevel();
        var dimension = level == null ? "?" : level.dimension().location().toString();
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + " (" + dimension + ")";
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        saveItems(tag);
        energy.save(tag);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        loadItems(tag);
        energy.load(tag);
    }

    /**
     * A Quantum Link reaches the Link holding the other crystal of its entangled pair: messages arrive there at once
     * as {@code quantum_message} events, at any distance and in any dimension, and items and energy move over.
     *
     * @cc.module quantum_link
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(QuantumLinkBlockEntity.this);
        }

        @Override
        public String getType() {
            return "quantum_link";
        }

        /**
         * Whether a crystal is in the Link.
         *
         * @return Whether it is.
         */
        @LuaFunction
        public boolean isLinked() {
            return registeredPair != null;
        }

        /**
         * Where the partner Link is, if it is loaded.
         *
         * @return A table with {@code x}, {@code y}, {@code z} and {@code dimension}, or nil.
         */
        @LuaFunction
        public @Nullable Map<String, Object> getPartner() {
            var partner = partner();
            if (partner == null || partner.getLevel() == null) return null;
            var pos = partner.getBlockPos();
            return Map.of("x", pos.getX(), "y", pos.getY(), "z", pos.getZ(), "dimension", partner.getLevel().dimension().location().toString());
        }

        /**
         * Send a message to the computers at the partner Link. It arrives as a {@code quantum_message} event with the
         * name of the Link there and the message. Costs 50 FE.
         *
         * @param args The message: any value a modem can send.
         * @return Whether the partner was there to receive it.
         * @cc.tparam any message The message: any value a modem can send.
         * @throws LuaException If there is not enough energy.
         */
        @LuaFunction
        public boolean send(IArguments args) throws LuaException {
            var message = args.get(0);
            var partner = partner();
            if (partner == null) return false;
            if (!energy.spend(MESSAGE_COST)) throw new LuaException("Not enough energy: a message costs " + MESSAGE_COST + " FE");
            partner.peripheral.queueEvent("quantum_message", message);
            maybeAwardCrossDimension(partner);
            return true;
        }

        /**
         * Move items from this Link's slots to the partner Link's slots. Costs 100 FE per item.
         *
         * @param limit The most items to move, or nil for as many as fit.
         * @return How many items moved, and if none, why.
         * @cc.treturn number How many items moved.
         * @cc.treturn string|nil Why none moved.
         */
        @LuaFunction(mainThread = true)
        public MethodResult transferItems(java.util.Optional<Integer> limit) {
            var partner = partner();
            if (partner == null) return MethodResult.of(0, "No partner");
            var left = limit.orElse(Integer.MAX_VALUE);
            var moved = 0;
            for (var slot = 1; slot <= BUFFER_SLOTS && left > 0; slot++) {
                var stack = getItem(slot);
                if (stack.isEmpty()) continue;
                var affordable = (int) Math.min(stack.getCount(), energy.stored() / ITEM_COST);
                if (affordable <= 0) return MethodResult.of(moved, moved == 0 ? "Not enough energy" : null);
                var offer = stack.copyWithCount(Math.min(affordable, left));
                var rest = partner.insert(offer);
                var count = offer.getCount() - rest.getCount();
                if (count <= 0) continue;
                energy.spend((long) count * ITEM_COST);
                stack.shrink(count);
                moved += count;
                left -= count;
            }
            if (moved > 0) {
                setChanged();
                partner.setChanged();
                maybeAwardCrossDimension(partner);
            }
            return MethodResult.of(moved);
        }

        /**
         * Send energy to the partner Link. A tenth is lost on the way.
         *
         * @param amount The most energy to send, in FE.
         * @return How much arrived.
         */
        @LuaFunction(mainThread = true)
        public long transferEnergy(long amount) {
            var partner = partner();
            if (partner == null || amount <= 0) return 0;
            var send = Math.min(amount, energy.stored());
            var arrive = send * 9 / 10;
            var taken = partner.energy.generate(arrive);
            var cost = taken * 10 / 9;
            energy.spend(Math.min(cost, energy.stored()));
            return taken;
        }

        /**
         * The items waiting in the Link's slots.
         *
         * @return A list of tables with {@code slot}, {@code name} and {@code count}.
         */
        @LuaFunction(mainThread = true)
        public List<Map<String, Object>> getItems() {
            var out = new ArrayList<Map<String, Object>>();
            for (var slot = 1; slot <= BUFFER_SLOTS; slot++) {
                var stack = getItem(slot);
                if (stack.isEmpty()) continue;
                var item = new HashMap<String, Object>();
                item.put("slot", slot);
                item.put("name", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
                item.put("count", stack.getCount());
                out.add(item);
            }
            return out;
        }

        /**
         * The energy stored.
         *
         * @return The energy, in FE.
         */
        @LuaFunction
        public long getEnergy() {
            return energy.stored();
        }

        /**
         * The most energy the Link holds.
         *
         * @return The capacity, in FE.
         */
        @LuaFunction
        public long getEnergyCapacity() {
            return energy.capacity();
        }
    }

    private ItemStack insert(ItemStack stack) {
        var rest = stack.copy();
        for (var slot = 1; slot <= BUFFER_SLOTS && !rest.isEmpty(); slot++) {
            var here = getItem(slot);
            if (here.isEmpty()) {
                setItem(slot, rest);
                return ItemStack.EMPTY;
            }
            if (ItemStack.isSameItemSameTags(here, rest)) {
                var room = Math.min(here.getMaxStackSize(), getMaxStackSize()) - here.getCount();
                var move = Math.min(room, rest.getCount());
                if (move > 0) {
                    here.grow(move);
                    rest.shrink(move);
                }
            }
        }
        return rest;
    }
}
