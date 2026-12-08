// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.fusion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class FusionPlasmaTest {
    private static final int TEN_MINUTES = 20 * 60 * 10;

    @ParameterizedTest
    @ValueSource(doubles = { 1.0, 0.85 })
    void aSimpleControllerHoldsASteadyBurn(double confinement) {
        var plasma = new FusionPlasma();
        plasma.ignite(0.6);
        for (var tick = 0; tick < TEN_MINUTES; tick++) {
            var field = FusionPlasma.clamp(plasma.requiredField(confinement) + 0.08, 0, 1);
            var heating = plasma.temperature() < 140 ? 1 : 0;
            var injection = plasma.density() < 0.55 ? 1 : 0.3;
            var quench = plasma.tick(field, heating, injection, 1, confinement);
            assertNull(quench, "Quenched at tick " + tick);
        }
        assertTrue(plasma.isBurning());
        assertTrue(plasma.output() > 12_000, "Output is " + plasma.output());
        assertEquals(1, plasma.stability(), 1e-9);
    }

    @Test
    void everythingAtFullQuenches() {
        var plasma = new FusionPlasma();
        plasma.ignite(1);
        FusionPlasma.Quench quench = null;
        for (var tick = 0; tick < 2000 && quench == null; tick++) quench = plasma.tick(1, 1, 1, 1, 1);
        assertEquals(FusionPlasma.Quench.UNSTABLE, quench);
        assertFalse(plasma.isBurning());
        assertEquals(0, plasma.output());
    }

    @Test
    void withoutFuelThePlasmaThinsOut() {
        var plasma = new FusionPlasma();
        plasma.ignite(1);
        FusionPlasma.Quench quench = null;
        for (var tick = 0; tick < 4000 && quench == null; tick++) quench = plasma.tick(1, 1, 0, 1, 1);
        assertEquals(FusionPlasma.Quench.THIN, quench);
    }

    @Test
    void anUnpaidFieldLosesThePlasma() {
        var plasma = new FusionPlasma();
        plasma.ignite(0.8);
        FusionPlasma.Quench quench = null;
        for (var tick = 0; tick < 4000 && quench == null; tick++) quench = plasma.tick(0.8, 1, 0.5, 0, 1);
        assertNotNull(quench);
        assertFalse(plasma.isBurning());
    }

    @Test
    void aColdPlasmaDoesNotTick() {
        var plasma = new FusionPlasma();
        assertNull(plasma.tick(1, 1, 1, 1, 1));
        assertFalse(plasma.isBurning());
        assertEquals(0, plasma.output());
    }

    @Test
    void restoreKeepsTheState() {
        var plasma = new FusionPlasma();
        plasma.restore(true, 140, 0.5, 0.7, 0.9);
        assertTrue(plasma.isBurning());
        assertEquals(140, plasma.temperature());
        assertEquals(0.5, plasma.density());
        assertEquals(0.7, plasma.field());
        assertEquals(0.9, plasma.stability());
    }
}
