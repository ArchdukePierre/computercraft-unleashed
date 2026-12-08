// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.fission;

import net.minecraft.nbt.CompoundTag;

public final class FissionCore {
    public static final double BETA = 0.0065;
    private static final double GENERATION_TIME = 0.0005;
    private static final double DECAY_CONSTANT = 0.08;
    private static final double SOURCE = 1e-7;
    private static final int SUBSTEPS = 10;
    private static final double TICK = 0.05;

    public static final double ROD_WORTH = 0.08;
    public static final double TEMPERATURE_COEFFICIENT = 3e-5;
    public static final double XENON_WORTH = 0.025;
    public static final double GRAPHITE_WORTH = 0.002;
    public static final double WATER_WORTH = 0.0005;
    public static final double STEAM_PER_ROD = 120;
    public static final double ROD_LIFE = 48_000;

    private static final double IODINE_DECAY = 1.0 / 6_000;
    private static final double XENON_DECAY = 1.0 / 9_600;
    private static final double XENON_BURN = 1.0 / 1_800;
    private static final double IODINE_YIELD = 0.95 * (XENON_DECAY + XENON_BURN);
    private static final double XENON_YIELD = 0.05 * (XENON_DECAY + XENON_BURN);

    private double power;
    private double precursors;
    private double temperature = 300;
    private double iodine;
    private double xenon;
    private double reactivity;
    private double steam;

    public record Inputs(double fuel, int graphite, int water, double rods) {
    }

    public void tick(Inputs in) {
        var excess = 0.045 * (in.fuel() / 9) - 0.012 + GRAPHITE_WORTH * Math.min(in.graphite(), 8) + WATER_WORTH * Math.min(in.water(), 26);
        if (in.fuel() <= 0) excess = -0.2;

        var dt = TICK / SUBSTEPS;
        for (var i = 0; i < SUBSTEPS; i++) {
            reactivity = excess - ROD_WORTH * in.rods() - TEMPERATURE_COEFFICIENT * (fuelTemperature() - 300) - XENON_WORTH * xenon;
            var dn = ((reactivity - BETA) / GENERATION_TIME) * power + DECAY_CONSTANT * precursors + SOURCE;
            var dc = (BETA / GENERATION_TIME) * power - DECAY_CONSTANT * precursors;
            power = Math.min(100, Math.max(0, power + dn * dt));
            precursors = Math.max(0, precursors + dc * dt);
        }

        var heat = power * STEAM_PER_ROD * in.fuel();
        steam = temperature > 373 ? 0.6 * in.water() * (temperature - 373) : 0;
        temperature += (heat - steam) / 2_000 - (temperature - 300) * 0.0001;
        temperature = Math.max(300, temperature);

        var n = Math.min(power, 5);
        iodine += IODINE_YIELD * n - IODINE_DECAY * iodine;
        xenon += XENON_YIELD * n + IODINE_DECAY * iodine - XENON_DECAY * xenon - XENON_BURN * n * xenon;
        xenon = Math.max(0, xenon);
    }

    public void quench() {
        power = 0;
        precursors = 0;
    }

    public double power() {
        return power;
    }

    public double coolantTemperature() {
        return temperature;
    }

    public double fuelTemperature() {
        return temperature + 300 * power;
    }

    public double reactivity() {
        return reactivity;
    }

    public double xenon() {
        return xenon;
    }

    public double steam() {
        return steam;
    }

    void setTemperature(double temperature) {
        this.temperature = temperature;
    }

    void setXenon(double xenon) {
        this.xenon = xenon;
    }

    public void save(CompoundTag tag) {
        tag.putDouble("Power", power);
        tag.putDouble("Precursors", precursors);
        tag.putDouble("Temperature", temperature);
        tag.putDouble("Iodine", iodine);
        tag.putDouble("Xenon", xenon);
    }

    public void load(CompoundTag tag) {
        power = Math.max(0, tag.getDouble("Power"));
        precursors = Math.max(0, tag.getDouble("Precursors"));
        temperature = tag.contains("Temperature") ? Math.max(300, tag.getDouble("Temperature")) : 300;
        iodine = Math.max(0, tag.getDouble("Iodine"));
        xenon = Math.max(0, tag.getDouble("Xenon"));
    }
}
