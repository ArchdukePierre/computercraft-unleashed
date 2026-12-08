// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.fusion;

import org.jspecify.annotations.Nullable;

public final class FusionPlasma {
    public static final double PEAK_OUTPUT = 50_000;
    public static final double FIELD_COST = 4_000;
    public static final double HEATING_COST = 3_000;
    public static final double FUEL_PER_TICK = 1.0;

    private static final double PEAK_TEMPERATURE = 150;
    private static final double PEAK_WIDTH = 80;
    private static final double FIELD_RAMP = 0.02;

    private double temperature;
    private double density;
    private double field;
    private double stability = 1;
    private double rate;
    private boolean burning;

    public enum Quench {
        UNSTABLE,
        COLD,
        THIN,
        SCRAM,
    }

    public void ignite(double fieldTarget) {
        temperature = 60;
        density = 0.15;
        field = clamp(fieldTarget, 0, 1);
        stability = 1;
        rate = 0;
        burning = true;
    }

    public void quench() {
        temperature = 0;
        density = 0;
        rate = 0;
        burning = false;
        stability = 1;
    }

    public double requiredField(double confinement) {
        return (0.15 + temperature / 400 + density * 0.25) / confinement;
    }

    public @Nullable Quench tick(double fieldTarget, double heating, double injection, double fieldPaid, double confinement) {
        if (!burning) return null;

        var target = clamp(fieldTarget, 0, 1) * clamp(fieldPaid, 0, 1);
        field += clamp(target - field, -FIELD_RAMP * 4, FIELD_RAMP);
        field = clamp(field, 0, 1);

        density += clamp(injection, 0, 1) * 0.02;
        var sigma = temperature < 10 ? 0 : Math.exp(-Math.pow((temperature - PEAK_TEMPERATURE) / PEAK_WIDTH, 2));
        rate = density * density * sigma;

        var held = field * confinement;
        temperature += clamp(heating, 0, 1) * 1.6 + rate * 6.0 - temperature * (0.010 + 0.035 * (1 - held));
        density -= density * (0.004 + 0.03 * (1 - held)) + rate * 0.012;
        temperature = Math.max(0, temperature);
        density = clamp(density, 0, 1);

        var margin = field - requiredField(confinement);
        stability = margin < 0 ? stability + margin * 0.08 : Math.min(1, stability + 0.005);

        if (stability <= 0) return lose(Quench.UNSTABLE);
        if (temperature < 5) return lose(Quench.COLD);
        if (density < 0.002) return lose(Quench.THIN);
        return null;
    }

    private Quench lose(Quench why) {
        quench();
        return why;
    }

    public double output() {
        return burning ? rate * PEAK_OUTPUT : 0;
    }

    public boolean isBurning() {
        return burning;
    }

    public double temperature() {
        return temperature;
    }

    public double density() {
        return density;
    }

    public double field() {
        return field;
    }

    public double stability() {
        return stability;
    }

    public double rate() {
        return rate;
    }

    public void restore(boolean burning, double temperature, double density, double field, double stability) {
        this.burning = burning;
        this.temperature = burning ? Math.max(0, temperature) : 0;
        this.density = burning ? clamp(density, 0, 1) : 0;
        this.field = clamp(field, 0, 1);
        this.stability = clamp(stability, 0, 1);
    }

    static double clamp(double value, double min, double max) {
        return Double.isNaN(value) ? min : Math.max(min, Math.min(max, value));
    }
}
