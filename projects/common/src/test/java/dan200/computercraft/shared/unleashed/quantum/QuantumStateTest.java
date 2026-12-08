// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.quantum;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

class QuantumStateTest {
    private static final double EPSILON = 1e-9;

    @Test
    void startsInZero() {
        var state = new QuantumState(3);
        assertEquals(1, state.probabilities()[0], EPSILON);
        assertEquals("000", state.measureAll(new SplittableRandom(1)));
    }

    @Test
    void xFlipsAQubit() {
        var state = new QuantumState(1);
        state.x(0);
        assertEquals(1, state.probabilityOfOne(0), EPSILON);
        assertEquals(1, state.measure(0, new SplittableRandom(1)));
    }

    @Test
    void hadamardMakesAnEvenSuperposition() {
        var state = new QuantumState(1);
        state.h(0);
        assertEquals(0.5, state.probabilityOfOne(0), EPSILON);
        state.h(0);
        assertEquals(0, state.probabilityOfOne(0), EPSILON);
    }

    @Test
    void aBellPairIsCorrelated() {
        var state = new QuantumState(2);
        state.h(0);
        state.cnot(0, 1);
        var p = state.probabilities();
        assertEquals(0.5, p[0], EPSILON);
        assertEquals(0, p[1], EPSILON);
        assertEquals(0, p[2], EPSILON);
        assertEquals(0.5, p[3], EPSILON);

        var random = new SplittableRandom(42);
        var counts = new HashMap<String, Integer>();
        for (var i = 0; i < 400; i++) {
            var pair = new QuantumState(2);
            pair.h(0);
            pair.cnot(0, 1);
            counts.merge(pair.measureAll(random), 1, Integer::sum);
        }
        assertEquals(Set.of("00", "11"), counts.keySet());
        assertTrue(counts.get("00") > 150 && counts.get("11") > 150, "Counts " + counts);
    }

    @Test
    void measuringCollapsesThePair() {
        var random = new SplittableRandom(7);
        for (var i = 0; i < 50; i++) {
            var state = new QuantumState(2);
            state.h(0);
            state.cnot(0, 1);
            var first = state.measure(0, random);
            assertEquals(first, state.measure(1, random), "The second qubit always agrees with the first");
        }
    }

    @Test
    void groverFindsTheMarkedState() {
        var state = new QuantumState(2);
        state.h(0);
        state.h(1);
        state.cz(0, 1);
        state.h(0);
        state.h(1);
        state.x(0);
        state.x(1);
        state.cz(0, 1);
        state.x(0);
        state.x(1);
        state.h(0);
        state.h(1);
        assertEquals(1, state.probabilities()[3], EPSILON);
    }

    @Test
    void toffoliNeedsBothControls() {
        var state = new QuantumState(3);
        state.x(0);
        state.toffoli(0, 1, 2);
        assertEquals(0, state.probabilityOfOne(2), EPSILON);
        state.x(1);
        state.toffoli(0, 1, 2);
        assertEquals(1, state.probabilityOfOne(2), EPSILON);
    }

    @Test
    void rotationsByPiActLikeFlips() {
        var state = new QuantumState(1);
        state.rx(0, Math.PI);
        assertEquals(1, state.probabilityOfOne(0), EPSILON);
        state.ry(0, Math.PI);
        assertEquals(0, state.probabilityOfOne(0), EPSILON);
    }

    @Test
    void amplitudesStayNormalised() {
        var state = new QuantumState(4);
        state.h(0);
        state.rx(1, 0.3);
        state.ry(2, 1.1);
        state.cnot(0, 3);
        state.t(1);
        state.swap(2, 3);
        var total = 0.0;
        for (var p : state.probabilities()) total += p;
        assertEquals(1, total, EPSILON);
    }

    @Test
    void runsACircuit() {
        var state = new QuantumState(2);
        var result = state.run("h 0; cnot 0 1\n# a comment\nmeasure", new SplittableRandom(3), 100);
        assertEquals(3, result.gates());
        assertEquals(1, result.measurements().size());
        assertTrue(List.of("00", "11").contains(result.measurements().get(0)));
    }

    @Test
    void aBadCircuitSaysWhichLine() {
        var state = new QuantumState(2);
        var error = assertThrows(IllegalArgumentException.class, () -> state.run("h 0\nwobble 1", new SplittableRandom(1), 100));
        assertTrue(error.getMessage().startsWith("Line 2:"), error.getMessage());
    }

    @Test
    void theGateLimitHolds() {
        var state = new QuantumState(1);
        assertThrows(IllegalArgumentException.class, () -> state.run("h 0; h 0; h 0", new SplittableRandom(1), 2));
    }
}
