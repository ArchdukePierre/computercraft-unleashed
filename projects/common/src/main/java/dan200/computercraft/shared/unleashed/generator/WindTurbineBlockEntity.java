// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.generator;

import dan200.computercraft.annotations.ForgeOverride;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.shared.unleashed.MachineBlockEntity;
import dan200.computercraft.shared.unleashed.MachinePeripheral;
import dan200.computercraft.shared.unleashed.PowerBlocks;
import dan200.computercraft.shared.unleashed.PowerRegistry;
import dan200.computercraft.shared.unleashed.advancement.UnleashedTrigger;
import dan200.computercraft.shared.unleashed.energy.EnergyBuffer;
import dan200.computercraft.shared.unleashed.energy.EnergyHelper;
import dan200.computercraft.shared.unleashed.energy.EnergyNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * A wind turbine, built to the proportions of a real one. The nacelle sits on a tower of Wind Turbine Tower blocks, and
 * everything is sized from the hub's height above the tower's foot, as real turbines are: each blade is 0.55 times the
 * hub height, the nacelle and hub about 0.04 times it. A tower of 48 blocks carries a rotor 54 blocks across. A tower
 * built 3 by 3 is a wide round tube, and the nacelle is drawn at least big enough for the rotor to clear it.
 * <p>
 * Power grows with the area the blades sweep: two FE a tick per square block of blade length at the rated wind of
 * 12 m/s, and a big rotor turns slowly (about 800 / blade length RPM at full power, as real ones do). The wind grows
 * with height above the ground, as real wind does, and is stronger on high ground and in rain, and gusts hard in
 * thunderstorms; blocks in front of the rotor steal it, and any block in the blades' path jams it.
 * <p>
 * A program releases the brake and sets the blade pitch: 0 catches all the wind, 90 feathers the blades. Past 1.3
 * times its rated speed the rotor overspeeds and its blades take damage; once fully damaged it stops until someone uses a
 * turbine blade on it. In a storm a program must feather the blades.
 */
public class WindTurbineBlockEntity extends MachineBlockEntity implements EnergyNode {
    public static final int MAX_TOWER = 48;
    public static final double BLADE_PER_HEIGHT = 0.55;
    public static final double NACELLE_PER_HEIGHT = 0.04;
    public static final double MIN_SCALE = 1.5;
    public static final double WIDE_SCALE = 6.5;
    public static final double RATED_WIND = 12;
    public static final double BASE_WIND = 6.5;
    public static final double SHEAR = 0.2;
    public static final double OVERSPEED = 1.3;

    private final EnergyBuffer energy = new EnergyBuffer(600_000, 0, 8_192);
    private final Peripheral peripheral = new Peripheral();
    private volatile double pitch = 90;
    private volatile boolean brake = true;
    private volatile double rpm;
    private volatile double wind;
    private volatile double obstruction;
    private volatile boolean jammed;
    private volatile double damage;
    private volatile int output;
    private volatile int tower;
    private volatile boolean wide;
    private double syncedRpm = -1;
    private int syncedTower = -1;
    private boolean syncedWide;
    private int stormTicks;
    private long lastDamageEvent;
    private boolean scanned;

    public float angle;
    public float lastAngle;

    public WindTurbineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static double hubHeight(int tower) {
        return Math.min(tower, MAX_TOWER) + 1;
    }

    public static double bladeLength(int tower) {
        return Math.max(1.5, BLADE_PER_HEIGHT * hubHeight(tower));
    }

    public static double nacelleScale(int tower, boolean wide) {
        var scale = Math.max(MIN_SCALE, NACELLE_PER_HEIGHT * hubHeight(tower) / 0.5);
        return wide ? Math.max(WIDE_SCALE, scale) : scale;
    }

    public static int ratedPower(int tower) {
        var blade = bladeLength(tower);
        return (int) Math.max(20, Math.round(2 * blade * blade));
    }

    public static double meanWind(double aboveGround, int ground, int seaLevel) {
        var shear = Math.pow(Math.max(0.5, aboveGround) / 10.0, SHEAR);
        var altitude = Mth.clamp(1 + (ground - seaLevel) / 120.0, 0.6, 1.5);
        return BASE_WIND * shear * altitude;
    }

    public static double ratedSpeed(int tower) {
        return Math.min(60, 800 / bladeLength(tower));
    }

    public static Vec3 hubOffset(int tower, boolean wide) {
        var scale = nacelleScale(tower, wide);
        return new Vec3(0.5, 0.5 * scale, 0.5 + (-1.5 / 16 - 0.5) * scale);
    }

    public Direction facing() {
        var state = getBlockState();
        return state.hasProperty(PowerBlocks.FACING) ? state.getValue(PowerBlocks.FACING) : Direction.NORTH;
    }

    public double rpm() {
        return rpm;
    }

    public int tower() {
        return tower;
    }

    public boolean wide() {
        return wide;
    }

    @ForgeOverride
    public AABB getRenderBoundingBox() {
        var reach = bladeLength(tower) + 2 * nacelleScale(tower, wide);
        var centre = Vec3.atLowerCornerOf(getBlockPos()).add(0.5, hubOffset(tower, wide).y, 0.5);
        return new AABB(centre.x - reach, centre.y - reach, centre.z - reach, centre.x + reach, centre.y + reach, centre.z + reach);
    }

    public void clientTick() {
        lastAngle = angle;
        angle = (float) ((angle + rpm * 360.0 / 60.0 / 20.0) % 360.0);
    }

    @Override
    protected void serverTick(ServerLevel level) {
        var time = level.getGameTime();
        if (!scanned || (time + getBlockPos().asLong()) % 100 == 0) scan(level);

        var pos = getBlockPos();
        var mean = meanWind(tower + hubOffset(tower, wide).y, pos.getY() - tower, level.getSeaLevel());
        var weather = 1 + 0.3 * level.getRainLevel(1) + 0.5 * level.getThunderLevel(1);
        var swell = 1 + 0.2 * Math.sin((time + pos.asLong() % 1000) / 600.0);
        var gust = level.getThunderLevel(1) > 0.5 ? 1 + 0.4 * Math.max(0, Math.sin(time / 37.0) * Math.sin(time / 11.0)) : 1;
        var hasSky = level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling();
        wind = hasSky ? mean * weather * swell * gust * (1 - obstruction) : 0;

        var rated = ratedPower(tower);
        var ratedRpm = ratedSpeed(tower);
        var fraction = rpm / ratedRpm;
        var broken = damage >= 1;
        if (brake || broken || jammed) {
            fraction *= 0.9;
            if (fraction < 0.002) fraction = 0;
            output = 0;
        } else {
            var capture = Math.cos(Math.toRadians(pitch));
            var input = rated * Math.pow(wind / RATED_WIND, 3) * capture * capture;
            var pull = Math.min(1.25 * rated, rated * fraction * fraction);
            var squared = fraction * fraction + (input - pull - 0.02 * rated * fraction) / rated / 200.0;
            fraction = Math.sqrt(Math.max(0, squared));
            output = (int) Math.round(pull);
            if (output > 0) energy.generate(output);
        }
        rpm = fraction * ratedRpm;
        EnergyHelper.pushAll(level, pos, this, energy.maxExtract());

        if (fraction > OVERSPEED && !broken) {
            damage = Math.min(1, damage + (fraction - OVERSPEED) * 0.01);
            if (time - lastDamageEvent >= 20) {
                lastDamageEvent = time;
                peripheral.queueEvent("turbine_damaged", damage);
            }
            stormTicks = 0;
            setChanged();
        } else if (level.isThundering() && output > 0) {
            if (++stormTicks == 1200) UnleashedTrigger.award(level, this, "storm");
        }
        if (output > 0) {
            UnleashedTrigger.award(level, this, "wind");
            if (tower >= 40) UnleashedTrigger.award(level, this, "giant_wind");
        }

        if (Math.abs(rpm - syncedRpm) > Math.max(0.2, 0.02 * ratedRpm) || (rpm == 0 && syncedRpm != 0) || tower != syncedTower || wide != syncedWide) {
            syncedRpm = rpm;
            syncedTower = tower;
            syncedWide = wide;
            level.sendBlockUpdated(pos, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private void scan(ServerLevel level) {
        scanned = true;
        var pos = getBlockPos();

        var count = 0;
        var towerBlock = PowerRegistry.Blocks.WIND_TURBINE_TOWER.get();
        while (count < MAX_TOWER && level.getBlockState(pos.below(count + 1)).is(towerBlock)) count++;

        var isWide = count > 0;
        var top = pos.below();
        for (var dx = -1; dx <= 1 && isWide; dx++) {
            for (var dz = -1; dz <= 1 && isWide; dz++) {
                if ((dx != 0 || dz != 0) && !level.getBlockState(top.offset(dx, 0, dz)).is(towerBlock)) isWide = false;
            }
        }
        if (count != this.tower || isWide != this.wide) {
            this.tower = count;
            this.wide = isWide;
            setChanged();
        }

        var facing = facing();
        var side = facing.getClockWise();
        var hub = hubOffset(count, isWide);
        var out = 0.5 - hub.z;
        var centre = Vec3.atLowerCornerOf(pos).add(0.5, hub.y, 0.5).add(facing.getStepX() * out, 0, facing.getStepZ() * out);
        var blade = bladeLength(count);
        var blocked = discBlocked(level, pos, centre, side, blade);
        jammed = blocked;

        var cursor = new BlockPos.MutableBlockPos();
        var solid = 0;
        var looked = 0;
        for (var d = 1; d <= 4; d++) {
            var ahead = blade * d / 4.0 + 1;
            for (var a = -1; a <= 1; a++) {
                for (var b = -1; b <= 1; b++) {
                    cursor.set(
                        centre.x + facing.getStepX() * ahead + side.getStepX() * a * blade * 0.6,
                        centre.y + b * blade * 0.6,
                        centre.z + facing.getStepZ() * ahead + side.getStepZ() * a * blade * 0.6
                    );
                    looked++;
                    if (level.isLoaded(cursor) && !level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty()) solid++;
                }
            }
        }
        obstruction = blocked ? 1 : Math.min(1, solid / (double) looked * 1.5);
    }

    private static boolean discBlocked(ServerLevel level, BlockPos self, Vec3 centre, Direction side, double radius) {
        var reach = (int) Math.ceil(radius);
        var cursor = new BlockPos.MutableBlockPos();
        for (var up = -reach; up <= reach; up++) {
            for (var across = -reach; across <= reach; across++) {
                if (across * across + up * up > radius * radius) continue;
                cursor.set(centre.x + side.getStepX() * across, centre.y + up, centre.z + side.getStepZ() * across);
                if (cursor.equals(self) || !level.isLoaded(cursor)) continue;
                if (!level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty()) return true;
            }
        }
        return false;
    }

    public boolean repair() {
        if (damage <= 0) return false;
        damage = 0;
        setChanged();
        return true;
    }

    @Override
    public EnergyBuffer energy() {
        return energy;
    }

    @Override
    public boolean acceptsEnergy(@Nullable Direction side) {
        return false;
    }

    @Override
    public boolean providesEnergy(@Nullable Direction side) {
        return side != facing();
    }

    @Override
    public IPeripheral peripheral() {
        return peripheral;
    }

    @Override
    public List<Component> status() {
        return List.of(
            Component.translatable("gui.computercraft.unleashed.wind.speed", String.format(Locale.ROOT, "%.1f", wind), String.format(Locale.ROOT, "%.1f", rpm)),
            Component.translatable("gui.computercraft.unleashed.wind.size", tower, String.format(Locale.ROOT, "%.1f", bladeLength(tower)), ratedPower(tower)),
            Component.translatable(damage >= 1 ? "gui.computercraft.unleashed.wind.broken" : jammed ? "gui.computercraft.unleashed.wind.jammed" : brake ? "gui.computercraft.unleashed.wind.braked" : "gui.computercraft.unleashed.wind.pitch",
                String.format(Locale.ROOT, "%.0f", pitch)),
            Component.translatable("gui.computercraft.unleashed.output", output)
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        energy.save(tag);
        tag.putDouble("Pitch", pitch);
        tag.putBoolean("Brake", brake);
        tag.putDouble("Rpm", rpm);
        tag.putDouble("Damage", damage);
        tag.putInt("Tower", tower);
        tag.putBoolean("Wide", wide);
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        energy.load(tag);
        pitch = tag.contains("Pitch") ? Mth.clamp(tag.getDouble("Pitch"), 0, 90) : 90;
        brake = !tag.contains("Brake") || tag.getBoolean("Brake");
        rpm = Math.max(0, tag.getDouble("Rpm"));
        damage = Mth.clamp(tag.getDouble("Damage"), 0, 1);
        tower = Mth.clamp(tag.getInt("Tower"), 0, MAX_TOWER);
        wide = tag.getBoolean("Wide");
    }

    @Override
    public CompoundTag getUpdateTag() {
        var tag = super.getUpdateTag();
        tag.putDouble("Rpm", rpm);
        tag.putInt("Tower", tower);
        tag.putBoolean("Wide", wide);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * A wind turbine makes energy from the wind. Its size, and so its power, comes from the tower it stands on. A
     * program releases the brake, sets the blade pitch, and feathers the blades in storms so the rotor never overspeeds.
     *
     * @cc.module wind_turbine
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(WindTurbineBlockEntity.this);
        }

        @Override
        public String getType() {
            return "wind_turbine";
        }

        /**
         * The wind reaching the rotor.
         *
         * @return Metres per second.
         */
        @LuaFunction
        public double getWindSpeed() {
            return wind;
        }

        /**
         * The rotor's speed. Above 1.3 times its rated speed the blades take damage.
         *
         * @return RPM.
         */
        @LuaFunction
        public double getRotorSpeed() {
            return rpm;
        }

        /**
         * The rotor's speed at full power. Big rotors turn slowly.
         *
         * @return RPM.
         */
        @LuaFunction
        public double getRatedSpeed() {
            return ratedSpeed(tower);
        }

        /**
         * The power at the rated wind (12 m/s) with the blades catching it all.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public int getRatedPower() {
            return ratedPower(tower);
        }

        /**
         * How long each blade is: 0.55 times the hub's height above the foot of its tower.
         *
         * @return Blocks.
         */
        @LuaFunction
        public double getBladeLength() {
            return bladeLength(tower);
        }

        /**
         * The blade pitch.
         *
         * @return Degrees: 0 catches all the wind, 90 none.
         */
        @LuaFunction
        public double getPitch() {
            return pitch;
        }

        /**
         * Set the blade pitch.
         *
         * @param degrees From 0 (catch all the wind) to 90 (feathered).
         * @throws LuaException If the pitch is out of range.
         */
        @LuaFunction
        public void setPitch(double degrees) throws LuaException {
            if (!(degrees >= 0 && degrees <= 90)) throw new LuaException("Pitch must be between 0 and 90");
            pitch = degrees;
            setChanged();
        }

        /**
         * Whether the brake is on.
         *
         * @return Whether it is.
         */
        @LuaFunction
        public boolean getBrake() {
            return brake;
        }

        /**
         * Put the brake on or take it off. Turbines are placed with it on.
         *
         * @param on Whether the brake is on.
         */
        @LuaFunction
        public void setBrake(boolean on) {
            brake = on;
            setChanged();
        }

        /**
         * The energy made in the last tick.
         *
         * @return FE per tick.
         */
        @LuaFunction
        public int getOutput() {
            return output;
        }

        /**
         * How damaged the blades are.
         *
         * @return From 0 to 1 (broken).
         */
        @LuaFunction
        public double getDamage() {
            return damage;
        }

        /**
         * Whether the blades are broken. Use a turbine blade on the turbine to mend them.
         *
         * @return Whether they are.
         */
        @LuaFunction
        public boolean isBroken() {
            return damage >= 1;
        }

        /**
         * How much of the wind blocks in front of the rotor take (1 if a block is in the blades' path).
         *
         * @return From 0 to 1.
         */
        @LuaFunction
        public double getObstruction() {
            return obstruction;
        }

        /**
         * The energy waiting in the turbine.
         *
         * @return The energy, in FE.
         */
        @LuaFunction
        public long getEnergy() {
            return energy.stored();
        }

        /**
         * The most energy the turbine holds.
         *
         * @return The capacity, in FE.
         */
        @LuaFunction
        public long getEnergyCapacity() {
            return energy.capacity();
        }
    }
}
