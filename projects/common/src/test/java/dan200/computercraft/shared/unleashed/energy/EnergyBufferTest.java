// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.energy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EnergyBufferTest {
    @Test
    void receivingIsCappedByRateAndRoom() {
        var buffer = new EnergyBuffer(1000, 300, 200);
        assertEquals(300, buffer.receive(500, false));
        assertEquals(300, buffer.stored());
        assertEquals(300, buffer.receive(300, true), "Simulating takes nothing");
        assertEquals(300, buffer.stored());
        buffer.receive(300, false);
        buffer.receive(300, false);
        assertEquals(100, buffer.receive(300, false), "Only the room left");
        assertEquals(1000, buffer.stored());
    }

    @Test
    void extractingIsCappedByRateAndStore() {
        var buffer = new EnergyBuffer(1000, 1000, 200);
        buffer.receive(150, false);
        assertEquals(150, buffer.extract(500, false));
        assertEquals(0, buffer.stored());
        buffer.receive(1000, false);
        assertEquals(200, buffer.extract(500, false));
    }

    @Test
    void spendingIsAllOrNothing() {
        var buffer = new EnergyBuffer(1000, 1000, 0);
        buffer.receive(500, false);
        assertFalse(buffer.spend(600));
        assertEquals(500, buffer.stored());
        assertTrue(buffer.spend(500));
        assertEquals(0, buffer.stored());
    }

    @Test
    void generatingIgnoresTheInputRate() {
        var buffer = new EnergyBuffer(1000, 10, 10);
        assertEquals(800, buffer.generate(800));
        assertEquals(200, buffer.generate(800), "Only the room left");
    }

    @Test
    void theFormatIsShort() {
        assertEquals("950 FE", EnergyHelper.format(950));
        assertEquals("1.25M FE", EnergyHelper.format(1_250_000));
    }
}
