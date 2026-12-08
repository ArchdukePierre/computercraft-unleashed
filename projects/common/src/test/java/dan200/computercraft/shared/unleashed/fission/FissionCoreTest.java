// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.fission;

import org.junit.jupiter.api.Test;

import java.util.function.DoubleUnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class FissionCoreTest {
    private static final double ROD_SPEED = FissionReactorBlockEntity.ROD_SPEED;

    private static final class Rig {
        final FissionCore core = new FissionCore();
        double rods = 1;

        void run(int ticks, double fuel, int graphite, int water, DoubleUnaryOperator target) {
            for (var i = 0; i < ticks; i++) {
                var goal = target.applyAsDouble(rods);
                rods += Math.max(-ROD_SPEED, Math.min(ROD_SPEED, goal - rods));
                core.tick(new FissionCore.Inputs(fuel, graphite, water, rods));
            }
        }

        double hold(double power, double current) {
            var next = current + (core.power() - power) * 0.02;
            if (core.fuelTemperature() > 1100) next += 0.05;
            return Math.max(0, Math.min(1, next));
        }
    }

    @Test
    public void fullyInsertedRodsAlwaysShutItDown() {
        var rig = new Rig();
        rig.run(400, 9, 8, 18, r -> 1);
        assertTrue(rig.core.reactivity() < -0.01, "reactivity " + rig.core.reactivity());
        assertTrue(rig.core.power() < 1e-3, "power " + rig.core.power());
    }

    @Test
    public void aControllerHoldsNinetyPercent() {
        var rig = new Rig();
        rig.run(36_000, 9, 8, 8, r -> rig.hold(0.9, r));
        assertEquals(0.9, rig.core.power(), 0.03);
        assertTrue(rig.core.fuelTemperature() < FissionReactorBlockEntity.ALARM_TEMPERATURE, "fuel at " + rig.core.fuelTemperature());
        assertTrue(rig.core.steam() > 800, "steam " + rig.core.steam());
    }

    @Test
    public void xenonPeaksAfterAShutdown() {
        var rig = new Rig();
        rig.run(36_000, 9, 8, 8, r -> rig.hold(0.9, r));
        var running = rig.core.xenon();
        rig.run(3_000, 9, 8, 8, r -> 1);
        assertTrue(rig.core.xenon() > running * 1.5, "xenon " + rig.core.xenon() + " was " + running);
    }

    @Test
    public void pullingEveryRodRunsAway() {
        var rig = new Rig();
        var peak = 0.0;
        for (var i = 0; i < 400; i++) {
            rig.run(1, 9, 8, 8, r -> 0);
            peak = Math.max(peak, rig.core.fuelTemperature());
        }
        assertTrue(peak > FissionReactorBlockEntity.MELTDOWN_TEMPERATURE, "peak " + peak);
    }

    @Test
    public void fewRodsCannotBePushedFarPastFullPower() {
        var rig = new Rig();
        rig.run(4_000, 2, 8, 8, r -> 0);
        assertTrue(rig.core.power() < 1.5, "power " + rig.core.power());
        assertTrue(rig.core.fuelTemperature() < FissionReactorBlockEntity.MELTDOWN_TEMPERATURE, "fuel at " + rig.core.fuelTemperature());
    }

    @Test
    public void noFuelNoPower() {
        var rig = new Rig();
        rig.run(400, 0, 8, 8, r -> 0);
        assertTrue(rig.core.power() < 1e-3, "power " + rig.core.power());
    }
}
