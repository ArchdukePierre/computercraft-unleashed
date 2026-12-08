// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.quantum;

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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * A quantum processor: a real (simulated) quantum computer of up to twelve qubits, which computers drive gate by gate
 * or with whole circuits. Every gate costs a little energy.
 */
public class QuantumProcessorBlockEntity extends MachineBlockEntity implements EnergyNode {
    public static final int GATE_COST = 20;
    private static final int MAX_CIRCUIT = 10_000;

    private final EnergyBuffer energy = new EnergyBuffer(250_000, 4_000, 0);
    private final QuantumState state = new QuantumState(4);
    private final SecureRandom random = new SecureRandom();
    private final Peripheral peripheral = new Peripheral();
    private final AtomicLong gatesRun = new AtomicLong();
    private boolean circuitAwarded;

    public QuantumProcessorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState);
    }

    @Override
    protected void serverTick(ServerLevel level) {
        if (level.getGameTime() % 20 == 0) showState(QuantumProcessorBlock.ON, energy.stored() >= GATE_COST);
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
        int qubits;
        synchronized (state) {
            qubits = state.qubits();
        }
        return List.of(
            Component.translatable("gui.computercraft.unleashed.quantum.qubits", qubits, gatesRun.get()),
            Component.translatable("gui.computercraft.unleashed.stored", EnergyHelper.format(energy.stored()), EnergyHelper.format(energy.capacity()))
        );
    }

    @Override
    protected void saveMachine(CompoundTag tag) {
        energy.save(tag);
        tag.putLong("Gates", gatesRun.get());
    }

    @Override
    protected void loadMachine(CompoundTag tag) {
        energy.load(tag);
        gatesRun.set(tag.getLong("Gates"));
    }

    private void pay(int gates) throws LuaException {
        if (!energy.spend((long) gates * GATE_COST)) {
            throw new LuaException("Not enough energy: each gate costs " + GATE_COST + " FE");
        }
        gatesRun.addAndGet(gates);
    }

    private void awardCircuit() {
        if (circuitAwarded || !(getLevel() instanceof ServerLevel level)) return;
        circuitAwarded = true;
        level.getServer().execute(() -> UnleashedTrigger.award(level, this, "quantum_circuit"));
    }

    private interface Gate {
        void apply(QuantumState state);
    }

    private void gate(Gate gate) throws LuaException {
        synchronized (state) {
            pay(1);
            try {
                gate.apply(state);
            } catch (IllegalArgumentException e) {
                throw new LuaException(e.getMessage());
            }
        }
    }

    /**
     * A quantum processor: a quantum computer of up to twelve qubits. Qubits are numbered from 0. Gates act at once;
     * measuring a qubit gives 0 or 1 with the right probability and collapses the state. Each gate and measurement
     * costs 20 FE.
     *
     * @cc.module quantum_processor
     */
    public final class Peripheral extends MachinePeripheral {
        Peripheral() {
            super(QuantumProcessorBlockEntity.this);
        }

        @Override
        public String getType() {
            return "quantum_processor";
        }

        /**
         * Start again with fresh qubits, all 0.
         *
         * @param qubits How many qubits, from 1 to 12.
         * @throws LuaException If the number is out of range.
         */
        @LuaFunction
        public void reset(int qubits) throws LuaException {
            synchronized (state) {
                try {
                    state.reset(qubits);
                } catch (IllegalArgumentException e) {
                    throw new LuaException(e.getMessage());
                }
            }
        }

        /**
         * How many qubits there are.
         *
         * @return The number of qubits.
         */
        @LuaFunction
        public int getQubits() {
            synchronized (state) {
                return state.qubits();
            }
        }

        /**
         * Hadamard gate: puts a qubit in an equal superposition.
         *
         * @param qubit The qubit.
         * @throws LuaException If the qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public void h(int qubit) throws LuaException {
            gate(s -> s.h(qubit));
        }

        /**
         * Pauli X gate: flips a qubit.
         *
         * @param qubit The qubit.
         * @throws LuaException If the qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public void x(int qubit) throws LuaException {
            gate(s -> s.x(qubit));
        }

        /**
         * Pauli Y gate.
         *
         * @param qubit The qubit.
         * @throws LuaException If the qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public void y(int qubit) throws LuaException {
            gate(s -> s.y(qubit));
        }

        /**
         * Pauli Z gate: flips the phase of 1.
         *
         * @param qubit The qubit.
         * @throws LuaException If the qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public void z(int qubit) throws LuaException {
            gate(s -> s.z(qubit));
        }

        /**
         * S gate: a quarter turn of phase.
         *
         * @param qubit The qubit.
         * @throws LuaException If the qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public void s(int qubit) throws LuaException {
            gate(st -> st.s(qubit));
        }

        /**
         * T gate: an eighth turn of phase.
         *
         * @param qubit The qubit.
         * @throws LuaException If the qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public void t(int qubit) throws LuaException {
            gate(s -> s.t(qubit));
        }

        /**
         * Rotate a qubit about the X axis.
         *
         * @param qubit The qubit.
         * @param angle The angle in radians.
         * @throws LuaException If the qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public void rx(int qubit, double angle) throws LuaException {
            gate(s -> s.rx(qubit, angle));
        }

        /**
         * Rotate a qubit about the Y axis.
         *
         * @param qubit The qubit.
         * @param angle The angle in radians.
         * @throws LuaException If the qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public void ry(int qubit, double angle) throws LuaException {
            gate(s -> s.ry(qubit, angle));
        }

        /**
         * Rotate a qubit about the Z axis.
         *
         * @param qubit The qubit.
         * @param angle The angle in radians.
         * @throws LuaException If the qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public void rz(int qubit, double angle) throws LuaException {
            gate(s -> s.rz(qubit, angle));
        }

        /**
         * Controlled NOT: flips the target qubit where the control qubit is 1. Entangles them.
         *
         * @param control The control qubit.
         * @param target  The target qubit.
         * @throws LuaException If a qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public void cnot(int control, int target) throws LuaException {
            gate(s -> s.cnot(control, target));
        }

        /**
         * Controlled Z: flips the phase where both qubits are 1.
         *
         * @param a One qubit.
         * @param b The other.
         * @throws LuaException If a qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public void cz(int a, int b) throws LuaException {
            gate(s -> s.cz(a, b));
        }

        /**
         * Swap two qubits.
         *
         * @param a One qubit.
         * @param b The other.
         * @throws LuaException If a qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public void swap(int a, int b) throws LuaException {
            gate(s -> s.swap(a, b));
        }

        /**
         * Toffoli: flips the target where both controls are 1.
         *
         * @param a      The first control.
         * @param b      The second control.
         * @param target The target.
         * @throws LuaException If a qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public void toffoli(int a, int b, int target) throws LuaException {
            gate(s -> s.toffoli(a, b, target));
        }

        /**
         * Measure one qubit. The state collapses to match the result.
         *
         * @param qubit The qubit.
         * @return 0 or 1.
         * @throws LuaException If the qubit is out of range or there is not enough energy.
         */
        @LuaFunction
        public int measure(int qubit) throws LuaException {
            synchronized (state) {
                pay(1);
                try {
                    return state.measure(qubit, random);
                } catch (IllegalArgumentException e) {
                    throw new LuaException(e.getMessage());
                }
            }
        }

        /**
         * Measure every qubit.
         *
         * @return The results, qubit 0 first, such as "0110".
         * @throws LuaException If there is not enough energy.
         */
        @LuaFunction
        public String measureAll() throws LuaException {
            synchronized (state) {
                pay(state.qubits());
                return state.measureAll(random);
            }
        }

        /**
         * The chance that measuring a qubit gives 1. Free: a real quantum computer could not tell you this.
         *
         * @param qubit The qubit.
         * @return The probability, from 0 to 1.
         * @throws LuaException If the qubit is out of range.
         */
        @LuaFunction
        public double getProbability(int qubit) throws LuaException {
            synchronized (state) {
                try {
                    return state.probabilityOfOne(qubit);
                } catch (IllegalArgumentException e) {
                    throw new LuaException(e.getMessage());
                }
            }
        }

        /**
         * The chance of every basis state. Entry i + 1 is the state whose bit q is qubit q.
         *
         * @return A list of 2^n probabilities.
         */
        @LuaFunction
        public List<Double> getProbabilities() {
            synchronized (state) {
                var out = new ArrayList<Double>();
                for (var p : state.probabilities()) out.add(p);
                return out;
            }
        }

        /**
         * The amplitudes of the state, for drawing and teaching.
         *
         * @return A list of 2^n tables with {@code re} and {@code im}.
         */
        @LuaFunction
        public List<Map<String, Double>> getAmplitudes() {
            synchronized (state) {
                var re = state.real();
                var im = state.imaginary();
                var out = new ArrayList<Map<String, Double>>(re.length);
                for (var i = 0; i < re.length; i++) out.add(Map.of("re", re[i], "im", im[i]));
                return out;
            }
        }

        /**
         * Run a whole circuit written as text, such as {@code "h 0; cx 0 1; measure"}. One gate per line or between
         * semicolons: h x y z s sdg t tdg, rx ry rz phase (qubit then angle; pi, pi/2 and pi/4 work), cx cz swap,
         * ccx, measure (one qubit, or all), reset n. Lines starting with # or // are comments.
         *
         * @param circuit The circuit.
         * @return A table: {@code measurements} (in order) and {@code gates} (how many ran).
         * @throws LuaException If a line cannot be understood or there is not enough energy.
         */
        @LuaFunction
        public Map<String, Object> run(String circuit) throws LuaException {
            var lines = 0;
            for (var line : circuit.split("[;\\n]", -1)) {
                var trimmed = line.trim();
                if (!trimmed.isEmpty() && !trimmed.startsWith("#") && !trimmed.startsWith("//")) lines++;
            }
            if (lines > MAX_CIRCUIT) throw new LuaException("Too many gates (the limit is " + MAX_CIRCUIT + ")");
            synchronized (state) {
                pay(lines);
                QuantumState.Result result;
                try {
                    result = state.run(circuit, random, MAX_CIRCUIT);
                } catch (IllegalArgumentException e) {
                    throw new LuaException(e.getMessage());
                }
                awardCircuit();
                var out = new HashMap<String, Object>();
                out.put("measurements", result.measurements());
                out.put("gates", result.gates());
                return out;
            }
        }

        /**
         * A truly random whole number, made by measuring fresh qubits in superposition.
         *
         * @param bits How many random bits, from 1 to 31.
         * @return A number from 0 to 2^bits - 1.
         * @throws LuaException If bits is out of range or there is not enough energy.
         */
        @LuaFunction
        public long random(int bits) throws LuaException {
            if (bits < 1 || bits > 31) throw new LuaException("Bits must be between 1 and 31");
            synchronized (state) {
                pay(bits * 2);
                long value = 0;
                var bit = new QuantumState(1);
                for (var i = 0; i < bits; i++) {
                    bit.reset(1);
                    bit.h(0);
                    value = (value << 1) | bit.measure(0, random);
                }
                return value;
            }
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
         * The most energy the processor holds.
         *
         * @return The capacity, in FE.
         */
        @LuaFunction
        public long getEnergyCapacity() {
            return energy.capacity();
        }
    }
}
