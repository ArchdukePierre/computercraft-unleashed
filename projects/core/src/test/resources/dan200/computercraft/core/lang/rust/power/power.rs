use cc::{BatteryBank, Boiler, Centrifuge, Event, FissionReactor, GridInterface, HydroTurbine, Lamp, Machine, Rtg, SteamTurbine, WindTurbine};

fn main() {
    let boiler = Boiler::find().unwrap();
    boiler.set_burn_rate(0.5);
    println!("{} {} {} {} {} {}", boiler.name(), boiler.temperature(), boiler.steam_rate(), boiler.burn_rate(), boiler.water_sources(), boiler.lava_sources());
    println!("{} {:?}", boiler.burn_time(), boiler.fuel());

    let turbine = SteamTurbine::find().unwrap();
    turbine.set_valve(1.0);
    turbine.set_load(0.08);
    println!("{} {} {} {} {} {}", turbine.rotor_speed(), turbine.steam_rate(), turbine.valve(), turbine.load(), turbine.efficiency(), turbine.output());
    println!("{} {} {} {}", turbine.is_tripped(), turbine.reset(), turbine.energy(), turbine.energy_capacity());

    let wind = WindTurbine::find().unwrap();
    wind.set_brake(false);
    wind.set_pitch(35.0);
    println!("{} {} {} {} {}", wind.wind_speed(), wind.rotor_speed(), wind.pitch(), wind.brake(), wind.output());
    println!("{} {} {} {} {}", wind.damage(), wind.is_broken(), wind.obstruction(), wind.energy(), wind.energy_capacity());
    println!("{} {} {}", wind.blade_length(), wind.rated_speed(), wind.rated_power());

    let hydro = HydroTurbine::find().unwrap();
    hydro.set_gate(0.75);
    println!("{} {} {} {} {}", hydro.flow(), hydro.gate(), hydro.output(), hydro.energy(), hydro.energy_capacity());

    let reactor = FissionReactor::find().unwrap();
    reactor.set_control_rods(0.4);
    println!("{} {} {} {} {}", reactor.control_rods(), reactor.power(), reactor.reactivity(), reactor.temperature(), reactor.max_temperature());
    println!("{} {} {} {} {} {} {}", reactor.steam_rate(), reactor.xenon(), reactor.fuel_rods(), reactor.coolant(), reactor.moderators(), reactor.shielding(), reactor.radiation());
    println!("{:?}", reactor.fuel());
    reactor.scram();

    let rtg = Rtg::find().unwrap();
    println!("{} {} {} {} {}", rtg.output(), rtg.fuel_rods(), rtg.fuel_left(), rtg.energy(), rtg.energy_capacity());

    let bank = BatteryBank::find().unwrap();
    bank.set_mode("discharge");
    println!("{} {} {} {} {} {}", bank.energy(), bank.energy_capacity(), bank.fill(), bank.input_rate(), bank.output_rate(), bank.mode());

    let grid = GridInterface::find().unwrap();
    println!("{} {} {} {} {} {} {} {}", grid.supply(), grid.demand(), grid.transfer(), grid.stored(), grid.storage_capacity(), grid.limit(), grid.is_powered(), grid.cable_count());
    println!("{:?}", grid.devices());

    // Lamps on the grid show up under their grid names, like lamp_0.
    let lamps = Lamp::find_all();
    println!("{} lamps, first {}", lamps.len(), lamps[0].name());
    let lamp = Lamp::wrap("lamp_0").unwrap();
    lamp.set_on(true);
    lamp.set_brightness(12);
    lamp.set_colour(0xFF8800);
    lamp.set_color(0x00FF00);
    println!("{} {} {} {} {} {} {} {}", lamp.is_on(), lamp.brightness(), lamp.colour(), lamp.color(), lamp.is_powered(), lamp.is_lit(), lamp.kind(), lamp.power_use());

    // A machine is found by "machine" or by its own type alone.
    let machines = Machine::find_all();
    println!("{} machines", machines.len());
    for m in machines.iter() {
        println!("{}", m.name());
    }
    let crusher = Machine::wrap("crusher_0").unwrap();
    println!("{:?}", crusher.start(Some(16)));
    println!("{} {:?} {} {} {} {} {}", crusher.is_running(), crusher.remaining(), crusher.progress(), crusher.made(), crusher.energy_use(), crusher.energy(), crusher.energy_capacity());
    println!("{:?}", crusher.recipe());
    println!("{:?}", crusher.items());
    crusher.stop();

    let spin = Centrifuge::find().unwrap();
    spin.set_speed(1600.0);
    println!("{} {} {} {} {:?}", spin.speed(), spin.target_speed(), spin.vibration(), spin.is_crashed(), spin.repair());
    println!("{:?} {:?}", spin.start(None), spin.remaining());

    for _ in 0..6 {
        let e = cc::pull_event();
        match &e {
            Event::TurbineTrip { side, reason } => println!("trip {} {}", side, reason),
            Event::TurbineDamaged { side, damage } => println!("damaged {} {}", side, damage),
            Event::ReactorAlarm { side, reason } => println!("alarm {} {}", side, reason),
            Event::ReactorScram { side, reason } => println!("scram {} {}", side, reason),
            Event::MachineDone { side, made, reason } => println!("done {} {} {}", side, made, reason),
            Event::CentrifugeCrash { side } => println!("crash {}", side),
            _ => println!("{} {:?}", e.name(), e),
        }
    }
}
