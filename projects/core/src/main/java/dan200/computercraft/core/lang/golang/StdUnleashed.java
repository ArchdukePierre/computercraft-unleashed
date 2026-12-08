// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.golang;

import org.jspecify.annotations.Nullable;

final class StdUnleashed {
    private StdUnleashed() {
    }

    static @Nullable String source(String path) {
        var power = power(path);
        if (power != null) return power;
        return switch (path) {
            case "cc/solarpanel" -> StdDevices.device("solarpanel", "SolarPanel", "a solar panel", "solar_panel", "")
                + SOLAR + energy("SolarPanel");
            case "cc/capacitor" -> StdDevices.device("capacitor", "Capacitor", "a capacitor bank", "capacitor", "")
                + CAPACITOR + energy("Capacitor");
            case "cc/fusionreactor" -> StdDevices.device("fusionreactor", "FusionReactor", "a fusion reactor core",
                "fusion_reactor", "") + FUSION + energy("FusionReactor");
            case "cc/quantumprocessor" -> StdDevices.device("quantumprocessor", "QuantumProcessor",
                "a quantum processor", "quantum_processor", "") + PROCESSOR + energy("QuantumProcessor");
            case "cc/quantumlink" -> StdDevices.device("quantumlink", "QuantumLink", "a quantum link", "quantum_link", "")
                + LINK + energy("QuantumLink");
            case "cc/particlecollider" -> StdDevices.device("particlecollider", "ParticleCollider",
                "a particle collider", "particle_collider", "") + COLLIDER + energy("ParticleCollider");
            case "cc/fieldgenerator" -> StdDevices.device("fieldgenerator", "FieldGenerator", "a field generator",
                "field_generator", "") + FIELD + energy("FieldGenerator");
            case "cc/arcontroller" -> StdDevices.device("arcontroller", "ARController",
                "an AR controller (it draws over the view of players wearing a linked AR lens)", "ar_controller", "")
                + AR;
            default -> null;
        };
    }

    private static @Nullable String power(String path) {
        return switch (path) {
            case "cc/boiler" -> StdDevices.device("boiler", "Boiler", "a boiler", "boiler", "") + BOILER;
            case "cc/steamturbine" -> StdDevices.device("steamturbine", "SteamTurbine", "a steam turbine",
                "steam_turbine", "") + STEAM_TURBINE + energy("SteamTurbine");
            case "cc/windturbine" -> StdDevices.device("windturbine", "WindTurbine", "a wind turbine", "wind_turbine",
                "") + WIND_TURBINE + energy("WindTurbine");
            case "cc/hydroturbine" -> StdDevices.device("hydroturbine", "HydroTurbine", "a hydro turbine",
                "hydro_turbine", "") + HYDRO_TURBINE + energy("HydroTurbine");
            case "cc/fissionreactor" -> StdDevices.device("fissionreactor", "FissionReactor", "a fission reactor core",
                "fission_reactor", "") + FISSION;
            case "cc/rtg" -> StdDevices.device("rtg", "RTG", "a radioisotope thermoelectric generator", "rtg", "")
                + RTG + energy("RTG");
            case "cc/batterybank" -> StdDevices.device("batterybank", "BatteryBank", "a battery bank", "battery_bank",
                "") + BATTERY + energy("BatteryBank");
            case "cc/gridinterface" -> StdDevices.device("gridinterface", "GridInterface",
                "a grid interface (every machine and lamp on its power grid is a peripheral too)", "grid_interface", "")
                + GRID;
            case "cc/lamp" -> StdDevices.device("lamp", "Lamp",
                "a lamp (a light bulb, a table, floor, ceiling or wall lamp, a chandelier or a light panel)", "lamp", "")
                + LAMP;
            case "cc/machine" -> anyOf("machine", "Machine",
                "a factory machine (an electric furnace, a crusher, an arc furnace or a centrifuge)",
                "machine", "electric_furnace", "crusher", "arc_furnace") + MACHINE + machine("Machine")
                + energy("Machine");
            case "cc/centrifuge" -> StdDevices.device("centrifuge", "Centrifuge", "a centrifuge (a machine too)",
                "centrifuge", "", "\"cc/machine\"") + CENTRIFUGE + machine("Centrifuge") + energy("Centrifuge");
            default -> null;
        };
    }

    private static String anyOf(String pkg, String type, String what, String... kinds) {
        var names = new StringBuilder();
        var none = new StringBuilder();
        for (var kind : kinds) {
            if (!names.isEmpty()) {
                names.append(", ");
                none.append(" && ");
            }
            names.append('"').append(kind).append('"');
            none.append("!device.Has(name, \"").append(kind).append("\")");
        }
        return StdDevices.device(pkg, type, what, kinds[0], "")
            .replace("device.Names(\"" + kinds[0] + "\", \"\")", "device.NamesOf(" + names + ")")
            .replace("!device.Has(name, \"" + kinds[0] + "\")", none.toString());
    }

    private static String energy(String type) {
        return """
            // GetEnergy is the energy stored, in FE.
            func (d *T) GetEnergy() int { return device.Int(d.Call("getEnergy"), 0) }

            // GetEnergyCapacity is the most energy it holds, in FE.
            func (d *T) GetEnergyCapacity() int { return device.Int(d.Call("getEnergyCapacity"), 0) }

            """.replace("*T)", "*" + type + ")");
    }

    private static String machine(String type) {
        return """
            // Start starts the machine. It makes at most count items when a count is given, or else goes on until its
            // input runs out. When it cannot start, it is false and the string says why. A machine_done event comes
            // when the batch ends.
            func (d *T) Start(count ...int) (bool, string) {
                r := d.Call("start", device.Ints(count)...)
                return device.Bool(r, 0), device.String(r, 1)
            }

            // Stop stops the machine.
            func (d *T) Stop() { d.Call("stop") }

            // IsRunning reports whether the machine is working.
            func (d *T) IsRunning() bool { return device.Bool(d.Call("isRunning"), 0) }

            // GetRemaining is how many items are left to make, or -1 when there is no count (it goes on until its
            // input runs out).
            func (d *T) GetRemaining() int { return device.IntOr(d.Call("getRemaining"), 0, -1) }

            // GetProgress is how far the item being made is, from 0 to 1.
            func (d *T) GetProgress() float64 { return device.Float(d.Call("getProgress"), 0) }

            // GetRecipe is the recipe the machine is making, or nil when there is none.
            func (d *T) GetRecipe() *Recipe {
                r := d.Call("getRecipe")
                if len(r) == 0 {
                    return nil
                }
                m := device.Map(r[0])
                if m == nil {
                    return nil
                }
                item := func(v any) Item {
                    im := device.Map(v)
                    return Item{device.IntOf(im["slot"]), device.StringOf(im["name"]), device.IntOf(im["count"])}
                }
                rec := &Recipe{Output: item(m["output"]), Energy: device.IntOf(m["energy"]), Time: device.IntOf(m["time"])}
                l, _ := m["inputs"].([]any)
                for _, v := range l {
                    rec.Inputs = append(rec.Inputs, item(v))
                }
                return rec
            }

            // GetItems is every slot of the machine that is not empty.
            func (d *T) GetItems() []Item {
                var out []Item
                r := d.Call("getItems")
                if len(r) == 0 {
                    return out
                }
                l, _ := r[0].([]any)
                for _, v := range l {
                    if m := device.Map(v); m != nil {
                        out = append(out, Item{device.IntOf(m["slot"]), device.StringOf(m["name"]), device.IntOf(m["count"])})
                    }
                }
                return out
            }

            // GetMade is how many items the machine made in this batch.
            func (d *T) GetMade() int { return device.Int(d.Call("getMade"), 0) }

            // GetEnergyUse is the energy the machine uses while it works, in FE per tick.
            func (d *T) GetEnergyUse() int { return device.Int(d.Call("getEnergyUse"), 0) }

            """.replace("*T)", "*" + type + ")");
    }

    static final String COLLISION = """
        // Particle is one particle a collision left: its name, its momentum (Px, Py, Pz) and its energy, in TeV.
        type Particle struct {
            Name       string
            Px, Py, Pz float64
            Energy     float64
        }

        // Collision is what a particle collider's collision did. Kind is "elastic", "shower", "transmutation",
        // "exotic" or "no_target". Product is the item it made, or "" when it made none.
        type Collision struct {
            Energy    float64
            Kind      string
            Product   string
            Consumed  bool
            Particles []Particle
        }

        // FloatOf is a value as a number, or 0.
        func FloatOf(v any) float64 { return Float([]any{v}, 0) }

        // IntOf is a value as a whole number, or 0.
        func IntOf(v any) int { return Int([]any{v}, 0) }

        // BoolOf is a value as a bool: false unless it is true.
        func BoolOf(v any) bool { return Bool([]any{v}, 0) }

        // StringOf is a value as a string, or "" when it is not one.
        func StringOf(v any) string { return String([]any{v}, 0) }

        // ParseCollision reads a collision table, or is nil when v is not one.
        func ParseCollision(v any) *Collision {
            m := Map(v)
            if m == nil {
                return nil
            }
            c := &Collision{Energy: FloatOf(m["energy"]), Kind: StringOf(m["kind"]), Product: StringOf(m["product"]),
                Consumed: BoolOf(m["consumed"])}
            l, _ := m["particles"].([]any)
            for _, p := range l {
                if pm := Map(p); pm != nil {
                    c.Particles = append(c.Particles, Particle{StringOf(pm["name"]), FloatOf(pm["px"]), FloatOf(pm["py"]),
                        FloatOf(pm["pz"]), FloatOf(pm["energy"])})
                }
            }
            return c
        }

        """;

    private static final String SOLAR = """
        // GetOutput is the energy the panel makes now, in FE per tick.
        func (d *SolarPanel) GetOutput() int { return device.Int(d.Call("getOutput"), 0) }

        // GetLight is how bright the daylight on the panel is, from 0 (night or no sky) to 15.
        func (d *SolarPanel) GetLight() int { return device.Int(d.Call("getLight"), 0) }

        // CanSeeSky reports whether the panel can see the sky.
        func (d *SolarPanel) CanSeeSky() bool { return device.Bool(d.Call("canSeeSky"), 0) }

        """;

    private static final String CAPACITOR = """
        // GetFill is how full the bank is, from 0 to 1.
        func (d *Capacitor) GetFill() float64 { return device.Float(d.Call("getFill"), 0) }

        // GetInputRate is the energy coming in, in FE per tick (averaged over the last second).
        func (d *Capacitor) GetInputRate() int { return device.Int(d.Call("getInputRate"), 0) }

        // GetOutputRate is the energy going out, in FE per tick (averaged over the last second).
        func (d *Capacitor) GetOutputRate() int { return device.Int(d.Call("getOutputRate"), 0) }

        // SetOutput makes a side give energy out (on) or take it in (off). Sides are "north" ... "down", or "front",
        // "back", "left", "right", "top" and "bottom".
        func (d *Capacitor) SetOutput(side string, on bool) { d.Call("setOutput", side, on) }

        // GetOutput reports whether a side gives energy out.
        func (d *Capacitor) GetOutput(side string) bool { return device.Bool(d.Call("getOutput", side), 0) }

        // GetOutputs is every side ("north" ... "down") and whether it gives energy out.
        func (d *Capacitor) GetOutputs() map[string]bool {
            out := map[string]bool{}
            r := d.Call("getOutputs")
            if len(r) == 0 {
                return out
            }
            for side, on := range device.Map(r[0]) {
                out[side] = device.BoolOf(on)
            }
            return out
        }

        """;

    private static final String FUSION = """
        // Ignite starts the reactor. When it cannot, it is false and the string says why.
        func (d *FusionReactor) Ignite() (bool, string) {
            r := d.Call("ignite")
            return device.Bool(r, 0), device.String(r, 1)
        }

        // Scram shuts the reactor down at once.
        func (d *FusionReactor) Scram() { d.Call("scram") }

        func (d *FusionReactor) IsIgnited() bool { return device.Bool(d.Call("isIgnited"), 0) }

        // GetTemperature is the plasma's temperature in millions of kelvin. Fusion is best near 150.
        func (d *FusionReactor) GetTemperature() float64 { return device.Float(d.Call("getTemperature"), 0) }

        // GetDensity is the plasma's density, from 0 to 1.
        func (d *FusionReactor) GetDensity() float64 { return device.Float(d.Call("getDensity"), 0) }

        // GetFieldStrength is the confining field now, from 0 to 1.
        func (d *FusionReactor) GetFieldStrength() float64 { return device.Float(d.Call("getFieldStrength"), 0) }

        // GetFieldTarget is the field the coils are moving towards, from 0 to 1.
        func (d *FusionReactor) GetFieldTarget() float64 { return device.Float(d.Call("getFieldTarget"), 0) }

        // SetFieldStrength sets the field the coils move towards, from 0 to 1.
        func (d *FusionReactor) SetFieldStrength(value float64) { d.Call("setFieldStrength", value) }

        // GetRequiredField is the field the plasma needs now (above 1, no field can hold it).
        func (d *FusionReactor) GetRequiredField() float64 { return device.Float(d.Call("getRequiredField"), 0) }

        // GetStability is how stable the plasma is, from 0 to 1.
        func (d *FusionReactor) GetStability() float64 { return device.Float(d.Call("getStability"), 0) }

        // GetHeating is the heating power, from 0 to 1.
        func (d *FusionReactor) GetHeating() float64 { return device.Float(d.Call("getHeating"), 0) }

        // SetHeating sets the heating power, from 0 to 1.
        func (d *FusionReactor) SetHeating(value float64) { d.Call("setHeating", value) }

        // GetInjectionRate is how fast fuel goes in, from 0 to 1.
        func (d *FusionReactor) GetInjectionRate() float64 { return device.Float(d.Call("getInjectionRate"), 0) }

        // SetInjectionRate sets how fast fuel goes in, from 0 to 1.
        func (d *FusionReactor) SetInjectionRate(value float64) { d.Call("setInjectionRate", value) }

        // GetReactionRate is how fast the plasma fuses, from 0 to 1.
        func (d *FusionReactor) GetReactionRate() float64 { return device.Float(d.Call("getReactionRate"), 0) }

        // GetPowerOutput is the energy the plasma makes, in FE per tick.
        func (d *FusionReactor) GetPowerOutput() float64 { return device.Float(d.Call("getPowerOutput"), 0) }

        // GetNetOutput is the energy made less what the reactor uses, in FE per tick (below 0 while it starts up).
        func (d *FusionReactor) GetNetOutput() float64 { return device.Float(d.Call("getNetOutput"), 0) }

        // GetFuel is the fuel left, in units (a deuterium cell holds 1000).
        func (d *FusionReactor) GetFuel() int { return device.Int(d.Call("getFuel"), 0) }

        // GetCoils is how many field coils are around the core, from 0 to 8. Four are needed.
        func (d *FusionReactor) GetCoils() int { return device.Int(d.Call("getCoils"), 0) }

        """;

    private static final String PROCESSOR = """
        // Amplitude is one amplitude of the state: its real and imaginary parts.
        type Amplitude struct {
            Re, Im float64
        }

        // RunResult is what Run did: every measurement in order, as bits ("0" or "1" for one qubit, "0110" for all
        // of them, qubit 0 first), and how many gates ran.
        type RunResult struct {
            Measurements []string
            Gates        int
        }

        // Reset starts again with this many qubits (1 to 12), all 0.
        func (d *QuantumProcessor) Reset(qubits int) { d.Call("reset", qubits) }

        // GetQubits is how many qubits there are.
        func (d *QuantumProcessor) GetQubits() int { return device.Int(d.Call("getQubits"), 0) }

        func (d *QuantumProcessor) H(q int) { d.Call("h", q) }
        func (d *QuantumProcessor) X(q int) { d.Call("x", q) }
        func (d *QuantumProcessor) Y(q int) { d.Call("y", q) }
        func (d *QuantumProcessor) Z(q int) { d.Call("z", q) }
        func (d *QuantumProcessor) S(q int) { d.Call("s", q) }
        func (d *QuantumProcessor) T(q int) { d.Call("t", q) }

        // RX, RY and RZ turn a qubit by an angle in radians. Rx, Ry and Rz are the same.
        func (d *QuantumProcessor) RX(q int, angle float64) { d.Call("rx", q, angle) }
        func (d *QuantumProcessor) RY(q int, angle float64) { d.Call("ry", q, angle) }
        func (d *QuantumProcessor) RZ(q int, angle float64) { d.Call("rz", q, angle) }
        func (d *QuantumProcessor) Rx(q int, angle float64) { d.RX(q, angle) }
        func (d *QuantumProcessor) Ry(q int, angle float64) { d.RY(q, angle) }
        func (d *QuantumProcessor) Rz(q int, angle float64) { d.RZ(q, angle) }

        // CNOT flips target when control is 1. Cnot is the same.
        func (d *QuantumProcessor) CNOT(control, target int) { d.Call("cnot", control, target) }
        func (d *QuantumProcessor) Cnot(control, target int) { d.CNOT(control, target) }

        // CZ flips the phase when both qubits are 1. Cz is the same.
        func (d *QuantumProcessor) CZ(a, b int) { d.Call("cz", a, b) }
        func (d *QuantumProcessor) Cz(a, b int) { d.CZ(a, b) }

        func (d *QuantumProcessor) Swap(a, b int) { d.Call("swap", a, b) }

        // Toffoli flips target when a and b are both 1.
        func (d *QuantumProcessor) Toffoli(a, b, target int) { d.Call("toffoli", a, b, target) }

        // Measure measures a qubit: 0 or 1.
        func (d *QuantumProcessor) Measure(q int) int { return device.Int(d.Call("measure", q), 0) }

        // MeasureAll measures every qubit and gives the bits, qubit 0 first, such as "0110".
        func (d *QuantumProcessor) MeasureAll() string { return device.String(d.Call("measureAll"), 0) }

        // GetProbability is the chance that measuring the qubit gives 1.
        func (d *QuantumProcessor) GetProbability(q int) float64 {
            return device.Float(d.Call("getProbability", q), 0)
        }

        // GetProbabilities is the chance of every result, 2^n of them.
        func (d *QuantumProcessor) GetProbabilities() []float64 {
            var out []float64
            r := d.Call("getProbabilities")
            if len(r) == 0 {
                return out
            }
            l, _ := r[0].([]any)
            for _, v := range l {
                out = append(out, device.FloatOf(v))
            }
            return out
        }

        // GetAmplitudes is every amplitude of the state, 2^n of them.
        func (d *QuantumProcessor) GetAmplitudes() []Amplitude {
            var out []Amplitude
            r := d.Call("getAmplitudes")
            if len(r) == 0 {
                return out
            }
            l, _ := r[0].([]any)
            for _, v := range l {
                m := device.Map(v)
                out = append(out, Amplitude{device.FloatOf(m["re"]), device.FloatOf(m["im"])})
            }
            return out
        }

        // Run runs a circuit: one gate per line or separated by ";", such as "h 0; cnot 0 1; measure all".
        func (d *QuantumProcessor) Run(circuit string) RunResult {
            var res RunResult
            r := d.Call("run", circuit)
            if len(r) == 0 {
                return res
            }
            m := device.Map(r[0])
            res.Gates = device.IntOf(m["gates"])
            l, _ := m["measurements"].([]any)
            for _, v := range l {
                if s, ok := v.(string); ok {
                    res.Measurements = append(res.Measurements, s)
                } else if device.IntOf(v) == 1 {
                    res.Measurements = append(res.Measurements, "1")
                } else {
                    res.Measurements = append(res.Measurements, "0")
                }
            }
            return res
        }

        // Random is a number made of this many random bits (1 to 31), from 0 to 2^bits - 1.
        func (d *QuantumProcessor) Random(bits int) int { return device.Int(d.Call("random", bits), 0) }

        """;

    private static final String LINK = """
        // Partner is where the other link of the pair is.
        type Partner struct {
            X, Y, Z   int
            Dimension string
        }

        // Item is what a slot of the link holds.
        type Item struct {
            Slot  int
            Name  string
            Count int
        }

        // IsLinked reports whether the link has a partner.
        func (d *QuantumLink) IsLinked() bool { return device.Bool(d.Call("isLinked"), 0) }

        // GetPartner is where the partner is, or nil when there is none.
        func (d *QuantumLink) GetPartner() *Partner {
            r := d.Call("getPartner")
            if len(r) == 0 {
                return nil
            }
            m := device.Map(r[0])
            if m == nil {
                return nil
            }
            return &Partner{device.IntOf(m["x"]), device.IntOf(m["y"]), device.IntOf(m["z"]), device.StringOf(m["dimension"])}
        }

        // Send sends any value to the partner, which gets a quantum_message event. It is false when there is no
        // partner.
        func (d *QuantumLink) Send(message any) bool { return device.Bool(d.Call("send", message), 0) }

        // TransferItems moves items to the partner (at most limit when given) and returns how many moved. When none
        // moved, the string says why.
        func (d *QuantumLink) TransferItems(limit ...int) (int, string) {
            r := d.Call("transferItems", device.Ints(limit)...)
            return device.Int(r, 0), device.String(r, 1)
        }

        // TransferEnergy sends at most amount FE to the partner and returns how much arrived.
        func (d *QuantumLink) TransferEnergy(amount int) int { return device.Int(d.Call("transferEnergy", amount), 0) }

        // GetItems is every slot of the link that is not empty.
        func (d *QuantumLink) GetItems() []Item {
            var out []Item
            r := d.Call("getItems")
            if len(r) == 0 {
                return out
            }
            l, _ := r[0].([]any)
            for _, v := range l {
                if m := device.Map(v); m != nil {
                    out = append(out, Item{device.IntOf(m["slot"]), device.StringOf(m["name"]), device.IntOf(m["count"])})
                }
            }
            return out
        }

        """;

    private static final String COLLIDER = """
        // Collision is what a collision did (see cc/device). The collision event gives the same.
        type Collision = device.Collision

        // Particle is one particle a collision left.
        type Particle = device.Particle

        // IsRingComplete reports whether the ring of beam pipes is whole. When it is not, the string says why.
        func (d *ParticleCollider) IsRingComplete() (bool, string) {
            r := d.Call("isRingComplete")
            return device.Bool(r, 0), device.String(r, 1)
        }

        // GetRingLength is the length of the ring, or 0 when there is none.
        func (d *ParticleCollider) GetRingLength() int { return device.Int(d.Call("getRingLength"), 0) }

        // GetMaxEnergy is the most beam energy the ring can reach, in TeV.
        func (d *ParticleCollider) GetMaxEnergy() float64 { return device.Float(d.Call("getMaxEnergy"), 0) }

        // GetBeamEnergy is the beam energy, in TeV.
        func (d *ParticleCollider) GetBeamEnergy() float64 { return device.Float(d.Call("getBeamEnergy"), 0) }

        // SetBeamEnergy sets the beam energy, in TeV, up to GetMaxEnergy.
        func (d *ParticleCollider) SetBeamEnergy(tev float64) { d.Call("setBeamEnergy", tev) }

        // GetCollisionCost is the energy one collision costs at this beam energy, in FE.
        func (d *ParticleCollider) GetCollisionCost() int { return device.Int(d.Call("getCollisionCost"), 0) }

        // IsBusy reports whether a collision is spinning up.
        func (d *ParticleCollider) IsBusy() bool { return device.Bool(d.Call("isBusy"), 0) }

        // Collide starts a collision; a collision event comes when it is done. When it cannot start, it is false and
        // the string says why.
        func (d *ParticleCollider) Collide() (bool, string) {
            r := d.Call("collide")
            return device.Bool(r, 0), device.String(r, 1)
        }

        // GetLastCollision is what the last collision did, or nil when there has been none.
        func (d *ParticleCollider) GetLastCollision() *Collision {
            r := d.Call("getLastCollision")
            if len(r) == 0 {
                return nil
            }
            return device.ParseCollision(r[0])
        }

        """;

    private static final String FIELD = """
        // Targets is what a field generator moves.
        type Targets struct {
            Items, Mobs, Players bool
        }

        // Entity is something inside the field: its name and type, and where it is from the generator.
        type Entity struct {
            Name, Type string
            X, Y, Z    float64
            Distance   float64
        }

        // SetMode sets what the field does: "off", "attract", "repel", "levitate", "stasis" or "barrier".
        func (d *FieldGenerator) SetMode(mode string) { d.Call("setMode", mode) }

        // GetMode is what the field does.
        func (d *FieldGenerator) GetMode() string { return device.String(d.Call("getMode"), 0) }

        // SetRadius sets the size of the field, from 1 to 8 blocks.
        func (d *FieldGenerator) SetRadius(blocks int) { d.Call("setRadius", blocks) }

        // GetRadius is the size of the field, in blocks.
        func (d *FieldGenerator) GetRadius() int { return device.Int(d.Call("getRadius"), 0) }

        // SetStrength sets how strong the field is, from 0 to 1.
        func (d *FieldGenerator) SetStrength(value float64) { d.Call("setStrength", value) }

        // GetStrength is how strong the field is, from 0 to 1.
        func (d *FieldGenerator) GetStrength() float64 { return device.Float(d.Call("getStrength"), 0) }

        // SetTargets sets what the field moves: dropped items, mobs and players.
        func (d *FieldGenerator) SetTargets(items, mobs, players bool) { d.Call("setTargets", items, mobs, players) }

        // GetTargets is what the field moves.
        func (d *FieldGenerator) GetTargets() Targets {
            r := d.Call("getTargets")
            if len(r) == 0 {
                return Targets{}
            }
            m := device.Map(r[0])
            return Targets{device.BoolOf(m["items"]), device.BoolOf(m["mobs"]), device.BoolOf(m["players"])}
        }

        // IsActive reports whether the field is on.
        func (d *FieldGenerator) IsActive() bool { return device.Bool(d.Call("isActive"), 0) }

        // GetCost is the energy the field uses, in FE per tick.
        func (d *FieldGenerator) GetCost() int { return device.Int(d.Call("getCost"), 0) }

        // GetEntities is everything inside the field.
        func (d *FieldGenerator) GetEntities() []Entity {
            var out []Entity
            r := d.Call("getEntities")
            if len(r) == 0 {
                return out
            }
            l, _ := r[0].([]any)
            for _, v := range l {
                if m := device.Map(v); m != nil {
                    out = append(out, Entity{device.StringOf(m["name"]), device.StringOf(m["type"]), device.FloatOf(m["x"]),
                        device.FloatOf(m["y"]), device.FloatOf(m["z"]), device.FloatOf(m["distance"])})
                }
            }
            return out
        }

        """;

    private static final String AR = """
        // The canvas is 480 by 270. Colours are 0xRRGGBB numbers. The arguments after the required ones may be left
        // out: AddText(10, 10, "Hi") is white at scale 1.

        // Clear removes every element.
        func (d *ARController) Clear() { d.Call("clear") }

        // AddText adds text and returns its id. colourAndScale: a colour (white when left out), then a scale (1).
        func (d *ARController) AddText(x, y float64, text string, colourAndScale ...any) int {
            return device.Int(d.Call("addText", append([]any{x, y, device.Display(text)}, colourAndScale...)...), 0)
        }

        // AddRect adds a rectangle and returns its id. colourAndAlpha: a colour (black when left out), then an
        // opacity from 0 to 1 (0.5).
        func (d *ARController) AddRect(x, y, width, height float64, colourAndAlpha ...any) int {
            return device.Int(d.Call("addRect", append([]any{x, y, width, height}, colourAndAlpha...)...), 0)
        }

        // AddLine adds a line and returns its id, in a colour (white when left out).
        func (d *ARController) AddLine(x1, y1, x2, y2 float64, colour ...any) int {
            return device.Int(d.Call("addLine", append([]any{x1, y1, x2, y2}, colour...)...), 0)
        }

        // AddBar adds a bar filled to value (0 to 1) and returns its id. colourAndBackground: the fill colour (green
        // when left out), then the colour of the empty part (dark grey).
        func (d *ARController) AddBar(x, y, width, height, value float64, colourAndBackground ...any) int {
            return device.Int(d.Call("addBar", append([]any{x, y, width, height, value}, colourAndBackground...)...), 0)
        }

        // SetText changes the text of a text element.
        func (d *ARController) SetText(id int, text string) { d.Call("setText", id, device.Display(text)) }

        // SetValue changes how full a bar is, from 0 to 1.
        func (d *ARController) SetValue(id int, value float64) { d.Call("setValue", id, value) }

        // SetColour changes the colour of an element. SetColor is the same.
        func (d *ARController) SetColour(id, colour int) { d.Call("setColour", id, colour) }
        func (d *ARController) SetColor(id, colour int)  { d.SetColour(id, colour) }

        // Move moves an element (the start of a line) to x, y.
        func (d *ARController) Move(id int, x, y float64) { d.Call("move", id, x, y) }

        // Remove removes an element. It is false when there was no such element.
        func (d *ARController) Remove(id int) bool { return device.Bool(d.Call("remove", id), 0) }

        // SetVisible shows or hides the whole canvas.
        func (d *ARController) SetVisible(on bool) { d.Call("setVisible", on) }

        func (d *ARController) IsVisible() bool { return device.Bool(d.Call("isVisible"), 0) }

        // GetPlayers is the name of every player who sees the canvas.
        func (d *ARController) GetPlayers() []string {
            r := d.Call("getPlayers")
            if len(r) == 0 {
                return nil
            }
            return device.Strings(r[0])
        }

        // GetSize is the size of the canvas: 480 by 270.
        func (d *ARController) GetSize() (width, height int) {
            r := d.Call("getSize")
            return device.Int(r, 0), device.Int(r, 1)
        }

        // GetElementCount is how many elements there are (at most 256).
        func (d *ARController) GetElementCount() int { return device.Int(d.Call("getElementCount"), 0) }

        """;

    private static final String BOILER = """
        // Item is the fuel in a boiler's slot: its name ("minecraft:coal") and how many.
        type Item struct {
            Name  string
            Count int
        }

        // GetTemperature is the boiler's temperature, in degrees C.
        func (d *Boiler) GetTemperature() float64 { return device.Float(d.Call("getTemperature"), 0) }

        // GetSteamRate is the steam the boiler made last tick, in mB per tick.
        func (d *Boiler) GetSteamRate() int { return device.Int(d.Call("getSteamRate"), 0) }

        // GetBurnRate is how fast the boiler burns its fuel, from 0 (not burning) to 1.
        func (d *Boiler) GetBurnRate() float64 { return device.Float(d.Call("getBurnRate"), 0) }

        // SetBurnRate sets how fast the boiler burns its fuel, from 0 (not burning) to 1.
        func (d *Boiler) SetBurnRate(rate float64) { d.Call("setBurnRate", rate) }

        // GetWaterSources is how many water source blocks touch the boiler.
        func (d *Boiler) GetWaterSources() int { return device.Int(d.Call("getWaterSources"), 0) }

        // GetLavaSources is how many lava source blocks touch the boiler.
        func (d *Boiler) GetLavaSources() int { return device.Int(d.Call("getLavaSources"), 0) }

        // GetFuel is the fuel in the boiler's slot, or nil when it is empty.
        func (d *Boiler) GetFuel() *Item {
            r := d.Call("getFuel")
            if len(r) == 0 {
                return nil
            }
            m := device.Map(r[0])
            if m == nil {
                return nil
            }
            return &Item{device.StringOf(m["name"]), device.IntOf(m["count"])}
        }

        // GetBurnTime is how many ticks are left of the fuel burning now.
        func (d *Boiler) GetBurnTime() int { return device.Int(d.Call("getBurnTime"), 0) }

        """;

    private static final String STEAM_TURBINE = """
        // GetRotorSpeed is how fast the rotor turns, in RPM. The turbine works best at 1800 and trips at 2200.
        func (d *SteamTurbine) GetRotorSpeed() float64 { return device.Float(d.Call("getRotorSpeed"), 0) }

        // GetSteamRate is the steam going through the turbine, in mB per tick.
        func (d *SteamTurbine) GetSteamRate() int { return device.Int(d.Call("getSteamRate"), 0) }

        // GetValve is how far the steam valve is open, from 0 (shut) to 1.
        func (d *SteamTurbine) GetValve() float64 { return device.Float(d.Call("getValve"), 0) }

        // SetValve opens the steam valve, from 0 (shut) to 1.
        func (d *SteamTurbine) SetValve(value float64) { d.Call("setValve", value) }

        // GetLoad is the generator field, from 0 to 1. More load slows the rotor down.
        func (d *SteamTurbine) GetLoad() float64 { return device.Float(d.Call("getLoad"), 0) }

        // SetLoad sets the generator field, from 0 to 1. With too little load the rotor overspeeds and trips.
        func (d *SteamTurbine) SetLoad(value float64) { d.Call("setLoad", value) }

        // GetEfficiency is how well the turbine turns steam into energy, from 0 to 1.
        func (d *SteamTurbine) GetEfficiency() float64 { return device.Float(d.Call("getEfficiency"), 0) }

        // GetOutput is the energy the turbine makes, in FE per tick.
        func (d *SteamTurbine) GetOutput() int { return device.Int(d.Call("getOutput"), 0) }

        // IsTripped reports whether the turbine tripped (it overspeeded and stopped). Reset starts it again.
        func (d *SteamTurbine) IsTripped() bool { return device.Bool(d.Call("isTripped"), 0) }

        // Reset starts a tripped turbine again. It is false when it could not.
        func (d *SteamTurbine) Reset() bool { return device.Bool(d.Call("reset"), 0) }

        """;

    private static final String WIND_TURBINE = """
        // GetWindSpeed is the wind at the rotor, in m/s.
        func (d *WindTurbine) GetWindSpeed() float64 { return device.Float(d.Call("getWindSpeed"), 0) }

        // GetRotorSpeed is how fast the rotor turns, in RPM.
        func (d *WindTurbine) GetRotorSpeed() float64 { return device.Float(d.Call("getRotorSpeed"), 0) }

        // GetPitch is the angle of the blades, in degrees: 0 catches all the wind, 90 is feathered.
        func (d *WindTurbine) GetPitch() float64 { return device.Float(d.Call("getPitch"), 0) }

        // SetPitch sets the angle of the blades, in degrees: 0 catches all the wind, 90 is feathered.
        func (d *WindTurbine) SetPitch(degrees float64) { d.Call("setPitch", degrees) }

        // GetBrake reports whether the brake is on.
        func (d *WindTurbine) GetBrake() bool { return device.Bool(d.Call("getBrake"), 0) }

        // SetBrake puts the brake on or takes it off.
        func (d *WindTurbine) SetBrake(on bool) { d.Call("setBrake", on) }

        // GetOutput is the energy the turbine makes, in FE per tick.
        func (d *WindTurbine) GetOutput() int { return device.Int(d.Call("getOutput"), 0) }

        // GetDamage is how damaged the rotor is, from 0 to 1. At 1 it stops until it is repaired.
        func (d *WindTurbine) GetDamage() float64 { return device.Float(d.Call("getDamage"), 0) }

        // IsBroken reports whether the rotor is broken and stopped.
        func (d *WindTurbine) IsBroken() bool { return device.Bool(d.Call("isBroken"), 0) }

        // GetObstruction is how much of the wind the blocks near the rotor take, from 0 to 1.
        func (d *WindTurbine) GetObstruction() float64 { return device.Float(d.Call("getObstruction"), 0) }

        // GetBladeLength is how long the blades are, in blocks: a giant turbine's size comes from the tower under it.
        // BladeLength is the same.
        func (d *WindTurbine) GetBladeLength() float64 { return device.Float(d.Call("getBladeLength"), 0) }
        func (d *WindTurbine) BladeLength() float64    { return d.GetBladeLength() }

        // GetRatedSpeed is the rotor speed at full power, in RPM. Above 1.3 times it the blades are damaged.
        // RatedSpeed is the same.
        func (d *WindTurbine) GetRatedSpeed() float64 { return device.Float(d.Call("getRatedSpeed"), 0) }
        func (d *WindTurbine) RatedSpeed() float64    { return d.GetRatedSpeed() }

        // GetRatedPower is the energy the turbine makes in the rated wind of 12 m/s, in FE per tick. RatedPower is the
        // same.
        func (d *WindTurbine) GetRatedPower() int { return device.Int(d.Call("getRatedPower"), 0) }
        func (d *WindTurbine) RatedPower() int    { return d.GetRatedPower() }

        """;

    private static final String HYDRO_TURBINE = """
        // GetFlow is the water driving the turbine: the flowing water blocks beside it, with water falling on it
        // counting 2.
        func (d *HydroTurbine) GetFlow() int { return device.Int(d.Call("getFlow"), 0) }

        // GetGate is how far the water gate is open, from 0 (shut) to 1.
        func (d *HydroTurbine) GetGate() float64 { return device.Float(d.Call("getGate"), 0) }

        // SetGate opens the water gate, from 0 (shut) to 1.
        func (d *HydroTurbine) SetGate(value float64) { d.Call("setGate", value) }

        // GetOutput is the energy the turbine makes, in FE per tick.
        func (d *HydroTurbine) GetOutput() int { return device.Int(d.Call("getOutput"), 0) }

        """;

    private static final String FISSION = """
        // FuelRod is a fuel rod in the core: its slot, and how much of it has burnt up, from 0 to 1.
        type FuelRod struct {
            Slot   int
            Burnup float64
        }

        // GetControlRods is how far the control rods are in, from 0 (all out) to 1 (all in).
        func (d *FissionReactor) GetControlRods() float64 { return device.Float(d.Call("getControlRods"), 0) }

        // SetControlRods moves the control rods, from 0 (all out) to 1 (all in). Move them slowly: the power follows
        // within seconds.
        func (d *FissionReactor) SetControlRods(value float64) { d.Call("setControlRods", value) }

        // Scram drops every control rod in at once.
        func (d *FissionReactor) Scram() { d.Call("scram") }

        // GetPower is the reactor's power, as a fraction of full power.
        func (d *FissionReactor) GetPower() float64 { return device.Float(d.Call("getPower"), 0) }

        // GetReactivity is the reactivity: above 0 the power rises, below 0 it falls.
        func (d *FissionReactor) GetReactivity() float64 { return device.Float(d.Call("getReactivity"), 0) }

        // GetTemperature is the core's temperature, in kelvin.
        func (d *FissionReactor) GetTemperature() float64 { return device.Float(d.Call("getTemperature"), 0) }

        // GetMaxTemperature is the core's temperature limit, in kelvin: there it melts down, or SCRAMs itself when
        // meltdowns are off.
        func (d *FissionReactor) GetMaxTemperature() float64 {
            return device.Float(d.Call("getMaxTemperature"), 0)
        }

        // GetSteamRate is the steam the reactor makes, in mB per tick.
        func (d *FissionReactor) GetSteamRate() int { return device.Int(d.Call("getSteamRate"), 0) }

        // GetXenon is how much xenon poisons the core, relative to its level at full power: from 0 to about 2.5.
        func (d *FissionReactor) GetXenon() float64 { return device.Float(d.Call("getXenon"), 0) }

        // GetFuelRods is how many fuel rods are in the core.
        func (d *FissionReactor) GetFuelRods() int { return device.Int(d.Call("getFuelRods"), 0) }

        // GetFuel is every fuel rod in the core.
        func (d *FissionReactor) GetFuel() []FuelRod {
            var out []FuelRod
            r := d.Call("getFuel")
            if len(r) == 0 {
                return out
            }
            l, _ := r[0].([]any)
            for _, v := range l {
                if m := device.Map(v); m != nil {
                    out = append(out, FuelRod{device.IntOf(m["slot"]), device.FloatOf(m["burnup"])})
                }
            }
            return out
        }

        // GetCoolant is how many water source blocks are in the core's shell.
        func (d *FissionReactor) GetCoolant() int { return device.Int(d.Call("getCoolant"), 0) }

        // GetModerators is how many graphite blocks are in the core's shell.
        func (d *FissionReactor) GetModerators() int { return device.Int(d.Call("getModerators"), 0) }

        // GetShielding is how much of the core's shell shields it, from 0 to 1.
        func (d *FissionReactor) GetShielding() float64 { return device.Float(d.Call("getShielding"), 0) }

        // GetRadiation is how much radiation gets out, from 0 to 1.
        func (d *FissionReactor) GetRadiation() float64 { return device.Float(d.Call("getRadiation"), 0) }

        """;

    private static final String RTG = """
        // Rtg is the same type as RTG.
        type Rtg = RTG

        // GetOutput is the energy the RTG makes, in FE per tick.
        func (d *RTG) GetOutput() int { return device.Int(d.Call("getOutput"), 0) }

        // GetFuelRods is how many fuel rods it holds.
        func (d *RTG) GetFuelRods() int { return device.Int(d.Call("getFuelRods"), 0) }

        // GetFuelLeft is how much fuel is left, from 0 to 1.
        func (d *RTG) GetFuelLeft() float64 { return device.Float(d.Call("getFuelLeft"), 0) }

        """;

    private static final String BATTERY = """
        // GetFill is how full the bank is, from 0 to 1.
        func (d *BatteryBank) GetFill() float64 { return device.Float(d.Call("getFill"), 0) }

        // GetInputRate is the energy coming in, in FE per tick.
        func (d *BatteryBank) GetInputRate() int { return device.Int(d.Call("getInputRate"), 0) }

        // GetOutputRate is the energy going out, in FE per tick.
        func (d *BatteryBank) GetOutputRate() int { return device.Int(d.Call("getOutputRate"), 0) }

        // GetMode is what the bank does: "auto", "charge", "discharge" or "off".
        func (d *BatteryBank) GetMode() string { return device.String(d.Call("getMode"), 0) }

        // SetMode sets what the bank does: "auto" (it charges and discharges by itself), "charge", "discharge" or
        // "off".
        func (d *BatteryBank) SetMode(mode string) { d.Call("setMode", mode) }

        """;

    private static final String GRID = """
        // Device is a machine or lamp on the grid: its peripheral name ("lamp_0") and its type ("lamp").
        type Device struct {
            Name, Type string
        }

        // GetDevices is every machine and lamp on the grid. Each one is a peripheral too: lamp.Wrap(dev.Name).
        func (d *GridInterface) GetDevices() []Device {
            var out []Device
            r := d.Call("getDevices")
            if len(r) == 0 {
                return out
            }
            l, _ := r[0].([]any)
            for _, v := range l {
                if m := device.Map(v); m != nil {
                    out = append(out, Device{device.StringOf(m["name"]), device.StringOf(m["type"])})
                }
            }
            return out
        }

        // GetSupply is the energy the generators could give last tick, in FE per tick.
        func (d *GridInterface) GetSupply() int { return device.Int(d.Call("getSupply"), 0) }

        // GetDemand is the energy asked for, in FE per tick.
        func (d *GridInterface) GetDemand() int { return device.Int(d.Call("getDemand"), 0) }

        // GetTransfer is the energy moved, in FE per tick.
        func (d *GridInterface) GetTransfer() int { return device.Int(d.Call("getTransfer"), 0) }

        // GetStored is the energy in the grid's storage, in FE.
        func (d *GridInterface) GetStored() int { return device.Int(d.Call("getStored"), 0) }

        // GetStorageCapacity is the most energy the grid's storage holds, in FE.
        func (d *GridInterface) GetStorageCapacity() int { return device.Int(d.Call("getStorageCapacity"), 0) }

        // GetLimit is the most energy the cables carry, in FE per tick.
        func (d *GridInterface) GetLimit() int { return device.Int(d.Call("getLimit"), 0) }

        // IsPowered reports whether the grid's lamps have power.
        func (d *GridInterface) IsPowered() bool { return device.Bool(d.Call("isPowered"), 0) }

        // GetCableCount is how many cables the grid has.
        func (d *GridInterface) GetCableCount() int { return device.Int(d.Call("getCableCount"), 0) }

        """;

    private static final String LAMP = """
        // SetOn switches the lamp on or off.
        func (d *Lamp) SetOn(on bool) { d.Call("setOn", on) }

        // IsOn reports whether the lamp is switched on. It gives light when it has power too.
        func (d *Lamp) IsOn() bool { return device.Bool(d.Call("isOn"), 0) }

        // SetBrightness sets how bright the lamp is, from 0 to 15.
        func (d *Lamp) SetBrightness(level int) { d.Call("setBrightness", level) }

        // GetBrightness is how bright the lamp is, from 0 to 15.
        func (d *Lamp) GetBrightness() int { return device.Int(d.Call("getBrightness"), 0) }

        // SetColour tints the glowing part of the lamp, as 0xRRGGBB. The light itself stays white. SetColor is the
        // same.
        func (d *Lamp) SetColour(rgb int) { d.Call("setColour", rgb) }
        func (d *Lamp) SetColor(rgb int)  { d.SetColour(rgb) }

        // GetColour is the tint, as 0xRRGGBB. GetColor is the same.
        func (d *Lamp) GetColour() int { return device.Int(d.Call("getColour"), 0) }
        func (d *Lamp) GetColor() int  { return d.GetColour() }

        // IsPowered reports whether the lamp has power.
        func (d *Lamp) IsPowered() bool { return device.Bool(d.Call("isPowered"), 0) }

        // IsLit reports whether the lamp gives light: it is on and has power.
        func (d *Lamp) IsLit() bool { return device.Bool(d.Call("isLit"), 0) }

        // GetKind is the kind of lamp: "light_bulb", "table_lamp", "floor_lamp", "ceiling_lamp", "chandelier",
        // "wall_lamp" or "light_panel".
        func (d *Lamp) GetKind() string { return device.String(d.Call("getKind"), 0) }

        // GetPowerUse is the energy the lamp uses while it is lit, in FE per tick.
        func (d *Lamp) GetPowerUse() int { return device.Int(d.Call("getPowerUse"), 0) }

        """;

    private static final String MACHINE = """
        // Item is what a slot of a machine holds, or an item of a recipe (where Slot is 0).
        type Item struct {
            Slot  int
            Name  string
            Count int
        }

        // Recipe is what a machine makes: the items that go in, the item that comes out, and the energy (in FE) and
        // the time (in ticks) one takes.
        type Recipe struct {
            Inputs []Item
            Output Item
            Energy int
            Time   int
        }

        """;

    private static final String CENTRIFUGE = """
        // Item is what a slot holds, or an item of a recipe (see cc/machine).
        type Item = machine.Item

        // Recipe is what the centrifuge makes (see cc/machine).
        type Recipe = machine.Recipe

        // SetSpeed sets the speed the rotor runs up to, in RPM, from 0 to 2000. It separates above 1400, shakes near
        // 600 and 1200, and crashes above 1800.
        func (d *Centrifuge) SetSpeed(rpm float64) { d.Call("setSpeed", rpm) }

        // GetSpeed is how fast the rotor turns, in RPM.
        func (d *Centrifuge) GetSpeed() float64 { return device.Float(d.Call("getSpeed"), 0) }

        // GetTargetSpeed is the speed the rotor runs up to, in RPM.
        func (d *Centrifuge) GetTargetSpeed() float64 { return device.Float(d.Call("getTargetSpeed"), 0) }

        // GetVibration is how much the centrifuge shakes, from 0 to 1.
        func (d *Centrifuge) GetVibration() float64 { return device.Float(d.Call("getVibration"), 0) }

        // IsCrashed reports whether the rotor crashed. Repair mends it.
        func (d *Centrifuge) IsCrashed() bool { return device.Bool(d.Call("isCrashed"), 0) }

        // Repair mends a crashed centrifuge, using the steel plate in its slot. When it cannot, it is false and the
        // string says why.
        func (d *Centrifuge) Repair() (bool, string) {
            r := d.Call("repair")
            return device.Bool(r, 0), device.String(r, 1)
        }

        """;
}
