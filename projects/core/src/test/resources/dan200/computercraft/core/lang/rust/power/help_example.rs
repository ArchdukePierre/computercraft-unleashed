use cc::{Lamp, SteamTurbine};

fn main() {
    // Every lamp this computer can reach (through a Grid Interface too) on at brightness 12.
    for lamp in Lamp::find_all() {
        lamp.set_brightness(12);
        lamp.set_on(true);
    }

    // Hold the steam turbine near 1800 RPM: more load slows the rotor, less lets it speed up.
    let turbine = SteamTurbine::find().expect("no steam turbine");
    turbine.set_valve(1.0);
    let mut load = 0.1;
    loop {
        if turbine.is_tripped() {
            turbine.reset();
        }
        let error = turbine.rotor_speed() - 1800.0;
        load += error * 0.00002;
        if load < 0.0 { load = 0.0; }
        if load > 1.0 { load = 1.0; }
        turbine.set_load(load);
        println!("{:.0} RPM, {} FE/t", turbine.rotor_speed(), turbine.output());
        cc::os::sleep(0.5);
    }
}
