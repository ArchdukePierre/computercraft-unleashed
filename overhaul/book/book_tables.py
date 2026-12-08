ORES = [
    ["Tin", "y -16 to 112", "more in the middle", "9", "8", "stone", "Bronze (3 copper + 1 tin = 4). Tier 1."],
    ["Lead", "y -32 to 64", "more in the middle", "8", "9", "stone", "Lead plates: advanced casings, reactor shielding, RTGs."],
    ["Tungsten", "y -48 to 32", "more in the middle", "5", "6", "iron", "Filaments (bulbs), arc furnace electrodes, reinforced casings."],
    ["Lithium", "y -16 to 80", "even", "4", "7", "stone", "Battery banks, superconducting cable, D-T fusion fuel."],
    ["Uranium", "y -64 to 0", "more in the middle; half of exposed veins removed", "3", "4", "iron", "Enriched in a centrifuge for fuel rods. Radioactive."],
    ["Uranium (buried)", "y -64 to -16", "even; never touches air", "1 in 6 chunks", "8", "iron", "As above."],
]

TIERS = [
    ["1", "Bronze and steam", "copper, iron, tin, bronze; tungsten for lamps and the arc furnace", "Basic", "Boiler, steam turbine, hydro turbine, copper cable, grid interface, capacitor bank, electric furnace, crusher, arc furnace, lamps"],
    ["2", "Steel and silicon", "steel, silicon, graphite (arc furnace); lead", "Advanced", "Wind turbine and tower, photovoltaic panel, battery bank, centrifuge, RTG, field generator, AR controller and lens, light panel"],
    ["3", "The atom", "tungsten, steel, enriched uranium", "Reinforced", "Fission reactor, quantum processor, quantum link, particle collider, beam pipe"],
    ["4", "Fusion", "exotic matter (collider), lithium, superconducting cable", "Reinforced", "Field coils, fusion core"],
]

MACHINES = {
    "copper_cable": ("none", "1", "none", "carries power and data", "nothing"),
    "superconductor_cable": ("none", "4", "none", "carries power and data with no loss", "nothing"),
    "grid_interface": ("grid_interface", "1", "Basic", "none", "nothing"),
    "battery_bank": ("battery_bank", "2", "Advanced", "stores 16,000,000 FE", "nothing (mode auto)"),
    "capacitor_bank": ("capacitor", "1", "Basic", "stores 2,000,000 FE", "nothing"),
    "boiler": ("boiler", "1", "Basic", "40 mB steam a tick at full burn", "`setBurnRate`"),
    "steam_turbine": ("steam_turbine", "1", "Basic", "makes up to 1,250", "`setValve`, `setLoad`"),
    "hydro_turbine": ("hydro_turbine", "1", "Basic", "makes up to 36", "`setGate`"),
    "wind_turbine": ("wind_turbine", "2", "Advanced", "rated 20 to 1,453 by tower", "`setBrake(false)`, `setPitch`"),
    "photovoltaic_panel": ("solar_panel", "2", "none", "makes up to 40 in sun", "nothing"),
    "rtg": ("rtg", "2", "Advanced", "makes 10 per spent rod", "nothing"),
    "fission_reactor": ("fission_reactor", "3", "Reinforced", "about 2,700 through turbines", "`setControlRods`"),
    "fusion_core": ("fusion_reactor", "4", "Reinforced", "tens of thousands", "`setFieldStrength`, `ignite`"),
    "field_coil": ("none", "4", "Reinforced", "part of the fusion reactor", "nothing"),
    "electric_furnace": ("machine", "1", "Basic", "uses 32", "`start`"),
    "crusher": ("machine", "1", "Basic", "uses %s", "`start`"),
    "arc_furnace": ("machine", "1", "Basic", "uses %s", "`start`"),
    "centrifuge": ("centrifuge", "2", "Advanced", "uses %s", "`setSpeed`, `start`"),
    "light_bulb": ("lamp", "1", "none", "a little while lit", "`setOn(true)`"),
    "table_lamp": ("lamp", "1", "none", "a little while lit", "`setOn(true)`"),
    "floor_lamp": ("lamp", "1", "none", "a little while lit", "`setOn(true)`"),
    "ceiling_lamp": ("lamp", "1", "none", "a little while lit", "`setOn(true)`"),
    "chandelier": ("lamp", "1", "none", "a little while lit", "`setOn(true)`"),
    "wall_lamp": ("lamp", "1", "none", "a little while lit", "`setOn(true)`"),
    "light_panel": ("lamp", "2", "none", "a little while lit", "`setOn(true)`"),
}

ENERGY = [["Source", "Tier", "FE a tick", "Needs"],
          ["Hydro turbine", "1", "6 per flowing water block beside it, 12 for falling water; up to 36", "moving water"],
          ["Boiler and steam turbine", "1", "about 100 per boiler at full burn; a turbine takes up to 500 mB, 1,250 FE", "fuel and water"],
          ["Photovoltaic panel", "2", "up to 40 in full sun; a quarter more above y 128", "sky"],
          ["Wind turbine", "2", "under 10 on a short tower; over 1,000 on a 48-block giant", "wind, a tall tower"],
          ["RTG", "2", "10 per spent fuel rod, fading over five days", "depleted fuel rods"],
          ["Fission reactor", "3", "about 2,700 at full power, through steam turbines", "fuel rods, a program"],
          ["Fusion reactor", "4", "tens of thousands, after field and heating costs", "fuel cells, a program"]]

WIND = [["Tower blocks", "Blade", "Rotor", "Rated FE/t", "Rated RPM", "Clear day", "Rain"],
        ["8", "4.95", "9.9", "49", "60", "about 7", "about 16"],
        ["16", "9.35", "18.7", "175", "60", "about 39", "about 85"],
        ["24", "13.75", "27.5", "378", "58", "about 107", "about 234"],
        ["32", "18.15", "36.3", "659", "44", "about 221", "about 485"],
        ["40", "22.55", "45.1", "1,017", "35", "about 390", "about 860"],
        ["48", "26.95", "53.9", "1,453", "30", "about 620", "about 1,365"]]

NAMING = [["Language", "Written", "Device class"],
          ["Lua", "`turbine.getRotorSpeed()`", "`peripheral.find(\"wind_turbine\")`"],
          ["Python", "`turbine.get_rotor_speed()`", "`WindTurbine.find()`"],
          ["Ruby", "`turbine.get_rotor_speed`", "`WindTurbine.find`"],
          ["Rust", "`turbine.rotor_speed()`", "`WindTurbine::find()`"],
          ["Go", "`turbine.GetRotorSpeed()`", "`FindWindTurbine()` style constructors"],
          ["Java", "`turbine.getRotorSpeed()`", "`WindTurbine.find()`"],
          ["C#", "`turbine.GetRotorSpeed()`", "`WindTurbine.Find()`"],
          ["C", "`wind_turbine_get_rotor_speed(&t)`", "`wind_turbine_find(&t)`"],
          ["C++", "`turbine.get_rotor_speed()`", "`cc::WindTurbine::find()`"]]

FORK_EVENTS = {
    "fusion_ignited": "A fusion reactor's plasma lit.", "fusion_quench": "A fusion reactor's plasma went out.",
    "fusion_low_fuel": "A fusion reactor is running low on fuel.",
    "quantum_message": "A quantum link received a message from its partner.",
    "collision": "A particle collision finished. The collider's last collision says what it made.",
    "field_failed": "A field generator's field went down.", "ar_viewer": "A player put on or took off a lens linked to an AR controller.",
    "turbine_trip": "A steam turbine tripped and shut its valve.", "turbine_damaged": "A wind turbine's blades took damage.",
    "reactor_alarm": "A fission reactor passed its alarm temperature.", "reactor_scram": "A fission reactor shut itself down.",
    "machine_done": "A factory finished or stopped a batch: how many it made and why it stopped.",
    "centrifuge_crash": "A centrifuge's rotor crashed.",
}

RUST_TYPES = {"String": "string", "i32": "number", "i64": "number", "f64": "number", "bool": "boolean", "Value": "any"}

