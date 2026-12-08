// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.physics;

import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.unleashed.MachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import dan200.computercraft.shared.unleashed.energy.EnergyBuffer;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A field generator: a sphere of force around the block that a program shapes. It pulls things in, pushes them away,
 * lifts them, slows them almost to a stop, or keeps them out. By default it moves items and mobs, never players; a
 * program can include players. The energy it uses grows with the cube of the radius.
 */
public class FieldGeneratorBlockEntity extends MachineBlockEntity implements EnergyNode {
    public static final int MAX_RADIUS = 8;

    /**
     * What the field does.
     */
    public enum Mode {
        OFF, ATTRACT, REPEL, LEVITATE, STASIS, BARRIER;

        String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final EnergyBuffer energy = new EnergyBuffer(1_000_000, 20_000, 0);
    private final Peripheral peripheral = new Peripheral();

    private volatile Mode mode = Mode.OFF;
    private volatile int radius = 4;
    private volatile double strength = 0.5;
    private volatile boolean items = true;
    private volatile boolean mobs = true;
    private volatile boolean players = false;
    private volatile boolean active;

    public FieldGeneratorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static long cost(int radius, double strength) {
        return (long) Math.ceil(radius * radius * radius * strength * 2);
    }

    @Override
    protected void serverTick(ServerLevel level) {
        var currentMode = mode;
        if (currentMode == Mode.OFF) {
            setActive(false);
            return;
        }
        if (level.getGameTime() % 2 != 0) return;

        var r = radius;
        var power = strength;
        if (!energy.spend(cost(r, power) * 2)) {
            if (active) peripheral.queueEvent("field_failed", "no_power");
            setActive(false);
            return;
        }
        setActive(true);

        var center = Vec3.atCenterOf(getBlockPos());
        var box = new AABB(center, center).inflate(r);
        for (var entity : level.getEntities((Entity) null, box, this::affects)) {
            var offset = entity.position().add(0, entity.getBbHeight() / 2, 0).subtract(center);
            var distance = offset.length();
            if (distance > r || distance < 0.01) continue;
            apply(entity, currentMode, offset.scale(1 / distance), distance, r, power);
        }

        if (level.getGameTime() % 10 == 0) shell(level, center, r);
    }

    private boolean affects(Entity entity) {
        if (entity instanceof Player player) return players && !player.isSpectator() && !player.getAbilities().flying;
        if (entity instanceof ItemEntity || entity instanceof ExperienceOrb) return items;
        if (entity instanceof Projectile) return mode == Mode.BARRIER || mode == Mode.STASIS || mobs;
        return mobs && entity.isPushable();
    }

    private static void apply(Entity entity, Mode mode, Vec3 outward, double distance, int radius, double strength) {
        var motion = entity.getDeltaMovement();
        switch (mode) {
            case ATTRACT -> motion = motion.add(outward.scale(-0.08 * strength));
            case REPEL -> motion = motion.add(outward.scale(0.12 * strength));
            case LEVITATE -> {
                motion = new Vec3(motion.x * 0.9, Math.max(motion.y, 0.08 + 0.18 * strength), motion.z * 0.9);
                entity.resetFallDistance();
            }
            case STASIS -> {
                motion = motion.scale(1 - 0.8 * strength);
                entity.resetFallDistance();
            }
            case BARRIER -> {
                var push = 0.25 * strength * (1.2 - distance / radius);
                motion = motion.add(outward.scale(Math.max(0.05, push)));
            }
            default -> {
                return;
            }
        }
        entity.setDeltaMovement(motion);
        entity.hasImpulse = true;
        if (entity instanceof Player) entity.hurtMarked = true;
    }

    private void shell(ServerLevel level, Vec3 center, int r) {
        var random = level.getRandom();
        for (var i = 0; i < 10; i++) {
            var theta = Math.acos(2 * random.nextDouble() - 1);
            var phi = random.nextDouble() * Math.PI * 2;
            level.sendParticles(ParticleTypes.REVERSE_PORTAL,
                center.x + r * Math.sin(theta) * Math.cos(phi), center.y + r * Math.cos(theta), center.z + r * Math.sin(theta) * Math.sin(phi),
                1, 0, 0, 0, 0);
        }
    }

    private void setActive(boolean on) {
        if (on && !active && getLevel() instanceof ServerLevel level) UnleashedTrigger.award(level, this, "field_generator");
        active = on;
        showState(FieldGeneratorBlock.ACTIVE, on);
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
        return List.of(
            Component.translatable("gui.computercraft.unleashed.field.mode", mode.id(), radius, Math.round(strength * 100)),
            Component.translatable("gui.computercraft.unleashed.field.cost", cost(radius, strength)),
            Component.translatable("gui.computercraft.unleashed.stored", EnergyHelper.format(energy.stored()), EnergyHelper.format(energy.capacity()))
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        energy.save(tag);
        tag.putString("Mode", mode.id());
        tag.putInt("Radius", radius);
        tag.putDouble("Strength", strength);
        tag.putBoolean("Items", items);
        tag.putBoolean("Mobs", mobs);
        tag.putBoolean("Players", players);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        energy.load(tag);
        mode = Mode.OFF;
        for (var m : Mode.values()) {
            if (m.id().equals(tag.getString("Mode"))) mode = m;
        }
        if (tag.contains("Radius")) radius = Math.max(1, Math.min(MAX_RADIUS, tag.getInt("Radius")));
        if (tag.contains("Strength")) strength = Math.max(0, Math.min(1, tag.getDouble("Strength")));
        if (tag.contains("Items")) items = tag.getBoolean("Items");
        if (tag.contains("Mobs")) mobs = tag.getBoolean("Mobs");
        players = tag.getBoolean("Players");
    }

    /**
     * A field generator: a sphere of force around the block. Modes: "off", "attract", "repel", "levitate", "stasis"
     * and "barrier". It moves items and mobs; players only if {@link #setTargets} says so. A {@code field_failed}
     * event comes when it runs out of energy.
     *
     * @cc.module field_generator
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(FieldGeneratorBlockEntity.this);
        }

        @Override
        public String getType() {
            return "field_generator";
        }

        /**
         * Set what the field does.
         *
         * @param name "off", "attract", "repel", "levitate", "stasis" or "barrier".
         * @throws LuaException If the mode is not one of these.
         */
        @LuaFunction
        public void setMode(String name) throws LuaException {
            for (var m : Mode.values()) {
                if (m.id().equals(name.toLowerCase(Locale.ROOT))) {
                    mode = m;
                    setChanged();
                    return;
                }
            }
            throw new LuaException("Unknown mode '" + name + "'");
        }

        /**
         * What the field does.
         *
         * @return The mode.
         */
        @LuaFunction
        public String getMode() {
            return mode.id();
        }

        /**
         * Set the field's radius.
         *
         * @param blocks From 1 to 8.
         * @throws LuaException If it is out of range.
         */
        @LuaFunction
        public void setRadius(int blocks) throws LuaException {
            if (blocks < 1 || blocks > MAX_RADIUS) throw new LuaException("Radius must be between 1 and " + MAX_RADIUS);
            radius = blocks;
            setChanged();
        }

        /**
         * The field's radius.
         *
         * @return Blocks.
         */
        @LuaFunction
        public int getRadius() {
            return radius;
        }

        /**
         * Set the field's strength.
         *
         * @param value From 0 to 1.
         */
        @LuaFunction
        public void setStrength(double value) {
            strength = Double.isNaN(value) ? 0 : Math.max(0, Math.min(1, value));
            setChanged();
        }

        /**
         * The field's strength.
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getStrength() {
            return strength;
        }

        /**
         * Choose what the field moves.
         *
         * @param moveItems   Dropped items and experience.
         * @param moveMobs    Mobs and animals.
         * @param movePlayers Players.
         */
        @LuaFunction
        public void setTargets(boolean moveItems, boolean moveMobs, boolean movePlayers) {
            items = moveItems;
            mobs = moveMobs;
            players = movePlayers;
            setChanged();
        }

        /**
         * What the field moves.
         *
         * @return A table with {@code items}, {@code mobs} and {@code players}.
         */
        @LuaFunction
        public Map<String, Boolean> getTargets() {
            return Map.of("items", items, "mobs", mobs, "players", players);
        }

        /**
         * Whether the field is up (on, and powered).
         *
         * @return Whether it is.
         */
        @LuaFunction
        public boolean isActive() {
            return active;
        }

        /**
         * The energy the field uses at its radius and strength.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public long getCost() {
            return cost(radius, strength);
        }

        /**
         * The things inside the field's radius that it would move.
         *
         * @return A list of tables with {@code name}, {@code type}, {@code x}, {@code y}, {@code z} and
         * {@code distance}, relative to the generator.
         */
        @LuaFunction(mainThread = true)
        public List<Map<String, Object>> getEntities() {
            var out = new ArrayList<Map<String, Object>>();
            if (!(getLevel() instanceof ServerLevel level)) return out;
            var center = Vec3.atCenterOf(getBlockPos());
            var r = radius;
            for (var entity : level.getEntities((Entity) null, new AABB(center, center).inflate(r), FieldGeneratorBlockEntity.this::affects)) {
                var offset = entity.position().subtract(center);
                if (offset.length() > r) continue;
                var info = new HashMap<String, Object>();
                info.put("name", entity.getName().getString());
                info.put("type", BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
                info.put("x", offset.x);
                info.put("y", offset.y);
                info.put("z", offset.z);
                info.put("distance", offset.length());
                out.add(info);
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
         * The most energy the generator holds.
         *
         * @return The capacity, in FE.
         */
        @LuaFunction
        public long getEnergyCapacity() {
            return energy.capacity();
        }
    }
}
