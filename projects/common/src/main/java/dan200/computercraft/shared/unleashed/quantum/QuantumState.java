// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.quantum;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.random.RandomGenerator;

public final class QuantumState {
    public static final int MAX_QUBITS = 12;
    private static final double SQRT_HALF = Math.sqrt(0.5);

    private int qubits;
    private double[] re;
    private double[] im;

    public QuantumState(int qubits) {
        reset(qubits);
    }

    public void reset(int qubits) {
        if (qubits < 1 || qubits > MAX_QUBITS) throw new IllegalArgumentException("Qubits must be between 1 and " + MAX_QUBITS);
        this.qubits = qubits;
        re = new double[1 << qubits];
        im = new double[1 << qubits];
        re[0] = 1;
    }

    public int qubits() {
        return qubits;
    }

    private void check(int q) {
        if (q < 0 || q >= qubits) throw new IllegalArgumentException("Qubit " + q + " is out of range (0 to " + (qubits - 1) + ")");
    }

    private void apply(int q, double are, double aim, double bre, double bim, double cre, double cim, double dre, double dim) {
        check(q);
        var bit = 1 << q;
        for (var i = 0; i < re.length; i++) {
            if ((i & bit) != 0) continue;
            var j = i | bit;
            double r0 = re[i], i0 = im[i], r1 = re[j], i1 = im[j];
            re[i] = are * r0 - aim * i0 + bre * r1 - bim * i1;
            im[i] = are * i0 + aim * r0 + bre * i1 + bim * r1;
            re[j] = cre * r0 - cim * i0 + dre * r1 - dim * i1;
            im[j] = cre * i0 + cim * r0 + dre * i1 + dim * r1;
        }
    }

    public void h(int q) {
        apply(q, SQRT_HALF, 0, SQRT_HALF, 0, SQRT_HALF, 0, -SQRT_HALF, 0);
    }

    public void x(int q) {
        apply(q, 0, 0, 1, 0, 1, 0, 0, 0);
    }

    public void y(int q) {
        apply(q, 0, 0, 0, -1, 0, 1, 0, 0);
    }

    public void z(int q) {
        apply(q, 1, 0, 0, 0, 0, 0, -1, 0);
    }

    public void phase(int q, double angle) {
        apply(q, 1, 0, 0, 0, 0, 0, Math.cos(angle), Math.sin(angle));
    }

    public void s(int q) {
        phase(q, Math.PI / 2);
    }

    public void sdg(int q) {
        phase(q, -Math.PI / 2);
    }

    public void t(int q) {
        phase(q, Math.PI / 4);
    }

    public void tdg(int q) {
        phase(q, -Math.PI / 4);
    }

    public void rx(int q, double angle) {
        double c = Math.cos(angle / 2), s = Math.sin(angle / 2);
        apply(q, c, 0, 0, -s, 0, -s, c, 0);
    }

    public void ry(int q, double angle) {
        double c = Math.cos(angle / 2), s = Math.sin(angle / 2);
        apply(q, c, 0, -s, 0, s, 0, c, 0);
    }

    public void rz(int q, double angle) {
        double c = Math.cos(angle / 2), s = Math.sin(angle / 2);
        apply(q, c, -s, 0, 0, 0, 0, c, s);
    }

    public void cnot(int control, int target) {
        check(control);
        check(target);
        if (control == target) throw new IllegalArgumentException("Control and target must differ");
        int cb = 1 << control, tb = 1 << target;
        for (var i = 0; i < re.length; i++) {
            if ((i & cb) == 0 || (i & tb) != 0) continue;
            var j = i | tb;
            swapAmplitudes(i, j);
        }
    }

    public void cz(int a, int b) {
        check(a);
        check(b);
        if (a == b) throw new IllegalArgumentException("The two qubits must differ");
        var mask = (1 << a) | (1 << b);
        for (var i = 0; i < re.length; i++) {
            if ((i & mask) == mask) {
                re[i] = -re[i];
                im[i] = -im[i];
            }
        }
    }

    public void swap(int a, int b) {
        check(a);
        check(b);
        if (a == b) return;
        int ab = 1 << a, bb = 1 << b;
        for (var i = 0; i < re.length; i++) {
            if ((i & ab) != 0 && (i & bb) == 0) swapAmplitudes(i, (i & ~ab) | bb);
        }
    }

    public void toffoli(int c1, int c2, int target) {
        check(c1);
        check(c2);
        check(target);
        if (c1 == c2 || c1 == target || c2 == target) throw new IllegalArgumentException("The three qubits must differ");
        int mask = (1 << c1) | (1 << c2), tb = 1 << target;
        for (var i = 0; i < re.length; i++) {
            if ((i & mask) != mask || (i & tb) != 0) continue;
            swapAmplitudes(i, i | tb);
        }
    }

    private void swapAmplitudes(int i, int j) {
        double r = re[i], m = im[i];
        re[i] = re[j];
        im[i] = im[j];
        re[j] = r;
        im[j] = m;
    }

    public double probabilityOfOne(int q) {
        check(q);
        var bit = 1 << q;
        var p = 0.0;
        for (var i = 0; i < re.length; i++) {
            if ((i & bit) != 0) p += re[i] * re[i] + im[i] * im[i];
        }
        return Math.min(1, p);
    }

    public int measure(int q, RandomGenerator random) {
        var p1 = probabilityOfOne(q);
        var result = random.nextDouble() < p1 ? 1 : 0;
        var bit = 1 << q;
        var keep = result == 1 ? p1 : 1 - p1;
        var scale = keep <= 0 ? 0 : 1 / Math.sqrt(keep);
        for (var i = 0; i < re.length; i++) {
            if (((i & bit) != 0) == (result == 1)) {
                re[i] *= scale;
                im[i] *= scale;
            } else {
                re[i] = 0;
                im[i] = 0;
            }
        }
        return result;
    }

    public String measureAll(RandomGenerator random) {
        var out = new StringBuilder(qubits);
        for (var q = 0; q < qubits; q++) out.append(measure(q, random));
        return out.toString();
    }

    public double[] probabilities() {
        var out = new double[re.length];
        for (var i = 0; i < re.length; i++) out[i] = re[i] * re[i] + im[i] * im[i];
        return out;
    }

    public double[] real() {
        return re.clone();
    }

    public double[] imaginary() {
        return im.clone();
    }

    public Result run(String circuit, RandomGenerator random, int maxGates) {
        var measurements = new ArrayList<Object>();
        var gates = 0;
        var lineNumber = 0;
        for (var rawLine : circuit.split("[;\\n]", -1)) {
            lineNumber++;
            var line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("//")) continue;
            var parts = line.toLowerCase(Locale.ROOT).split("\\s+");
            if (++gates > maxGates) throw new IllegalArgumentException("Too many gates (the limit is " + maxGates + ")");
            try {
                switch (parts[0]) {
                    case "h" -> h(qubit(parts, 1));
                    case "x" -> x(qubit(parts, 1));
                    case "y" -> y(qubit(parts, 1));
                    case "z" -> z(qubit(parts, 1));
                    case "s" -> s(qubit(parts, 1));
                    case "sdg" -> sdg(qubit(parts, 1));
                    case "t" -> t(qubit(parts, 1));
                    case "tdg" -> tdg(qubit(parts, 1));
                    case "rx" -> rx(qubit(parts, 1), angle(parts, 2));
                    case "ry" -> ry(qubit(parts, 1), angle(parts, 2));
                    case "rz" -> rz(qubit(parts, 1), angle(parts, 2));
                    case "phase", "p" -> phase(qubit(parts, 1), angle(parts, 2));
                    case "cx", "cnot" -> cnot(qubit(parts, 1), qubit(parts, 2));
                    case "cz" -> cz(qubit(parts, 1), qubit(parts, 2));
                    case "swap" -> swap(qubit(parts, 1), qubit(parts, 2));
                    case "ccx", "toffoli" -> toffoli(qubit(parts, 1), qubit(parts, 2), qubit(parts, 3));
                    case "measure", "m" -> {
                        if (parts.length > 1) {
                            measurements.add(measure(qubit(parts, 1), random));
                        } else {
                            measurements.add(measureAll(random));
                        }
                    }
                    case "reset" -> reset(parts.length > 1 ? Integer.parseInt(parts[1]) : qubits);
                    default -> throw new IllegalArgumentException("Unknown gate '" + parts[0] + "'");
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Line " + lineNumber + ": a number is wrong in '" + line + "'");
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Line " + lineNumber + ": " + e.getMessage());
            }
        }
        return new Result(measurements, gates);
    }

    public record Result(List<Object> measurements, int gates) {
    }

    private static int qubit(String[] parts, int index) {
        if (index >= parts.length) throw new IllegalArgumentException("'" + parts[0] + "' needs more qubits");
        return Integer.parseInt(parts[index]);
    }

    private static double angle(String[] parts, int index) {
        if (index >= parts.length) throw new IllegalArgumentException("'" + parts[0] + "' needs an angle");
        var text = parts[index];
        return switch (text) {
            case "pi" -> Math.PI;
            case "pi/2" -> Math.PI / 2;
            case "pi/4" -> Math.PI / 4;
            case "-pi" -> -Math.PI;
            case "-pi/2" -> -Math.PI / 2;
            case "-pi/4" -> -Math.PI / 4;
            default -> Double.parseDouble(text);
        };
    }
}
