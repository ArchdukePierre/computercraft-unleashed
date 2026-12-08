#include <cc>
#include <iostream>

int main() {
    auto b = cc::boiler::find();
    if (!b) return 1;
    b->set_burn_rate(0.5);
    auto fuel = b->get_fuel();
    std::cout << b->name() << " " << b->get_temperature() << " " << b->get_steam_rate() << " " << b->get_burn_rate()
              << " " << b->get_water_sources() << " " << b->get_lava_sources() << " " << fuel.has_value() << " "
              << fuel->name << " " << fuel->count << " " << b->get_burn_time() << "\n";
    std::cout << cc::boiler::wrap("turbine_0").has_value() << " " << cc::boiler::find_all().size() << "\n";

    auto t = cc::steam_turbine::find();
    t->set_valve(0.8);
    t->set_load(0.65);
    bool reset = t->reset();
    std::cout << t->get_rotor_speed() << " " << t->get_steam_rate() << " " << t->get_valve() << " " << t->get_load()
              << " " << t->get_efficiency() << " " << t->get_output() << " " << t->is_tripped() << " " << reset << " "
              << t->get_energy() << " " << t->get_energy_capacity() << "\n";

    auto w = cc::wind_turbine::find();
    w->set_pitch(45);
    w->set_brake(true);
    std::cout << w->get_wind_speed() << " " << w->get_rotor_speed() << " " << w->get_pitch() << " " << w->get_brake()
              << " " << w->get_output() << " " << w->get_damage() << " " << w->is_broken() << " "
              << w->get_obstruction() << " " << w->get_energy() << " " << w->get_energy_capacity() << "\n";
    std::cout << w->get_blade_length() << " " << w->get_rated_speed() << " " << w->get_rated_power() << " "
              << w->blade_length() << " " << w->rated_speed() << " " << w->rated_power() << "\n";

    auto h = cc::hydro_turbine::find();
    h->set_gate(1);
    std::cout << h->get_flow() << " " << h->get_gate() << " " << h->get_output() << " " << h->get_energy() << " "
              << h->get_energy_capacity() << "\n";

    auto f = cc::fission_reactor::find();
    f->set_control_rods(0.5);
    f->scram();
    std::cout << f->get_control_rods() << " " << f->get_power() << " " << f->get_reactivity() << " "
              << f->get_temperature() << " " << f->get_max_temperature() << " " << f->get_steam_rate() << " "
              << f->get_xenon() << "\n";
    auto rods = f->get_fuel();
    std::cout << f->get_fuel_rods() << " " << rods.size() << " " << rods[0].slot << " " << rods[0].burnup << " "
              << rods[1].slot << " " << rods[1].burnup << " " << f->get_coolant() << " " << f->get_moderators() << " "
              << f->get_shielding() << " " << f->get_radiation() << "\n";

    auto r = cc::rtg::find();
    std::cout << r->name() << " " << r->get_output() << " " << r->get_fuel_rods() << " " << r->get_fuel_left() << " "
              << r->get_energy() << " " << r->get_energy_capacity() << "\n";

    auto bb = cc::battery_bank::find();
    bb->set_mode("charge");
    std::cout << bb->get_energy() << " " << bb->get_energy_capacity() << " " << bb->get_fill() << " "
              << bb->get_input_rate() << " " << bb->get_output_rate() << " " << bb->get_mode() << "\n";

    auto g = cc::grid_interface::find();
    auto devs = g->get_devices();
    std::cout << devs.size() << " " << devs[0].name << " " << devs[0].type << " " << devs[1].name << " "
              << devs[1].type << " " << g->get_supply() << " " << g->get_demand() << " " << g->get_transfer() << " "
              << g->get_stored() << " " << g->get_storage_capacity() << " " << g->get_limit() << " "
              << g->is_powered() << " " << g->get_cable_count() << "\n";

    // The lamps are on the grid: found through the grid interface by their names, lamp_0 and lamp_1.
    auto lamps = cc::lamp::find_all();
    for (auto& l : lamps) {
        l.set_brightness(12);
        l.set_on(true);
    }
    auto l = cc::lamp::find();
    l->set_colour(0xFFAA00);
    l->set_color(0x00FFFF);
    std::cout << lamps.size() << " " << l->name() << " " << cc::lamp::wrap("lamp_1").name() << " "
              << cc::lamp::wrap("grid_0").has_value() << " " << l->is_on() << " " << l->get_brightness() << " "
              << l->get_colour() << " " << l->get_color() << " " << l->is_powered() << " " << l->is_lit() << " "
              << l->get_kind() << " " << l->get_power_use() << "\n";

    auto ms = cc::machine::find_all();
    std::cout << ms.size() << " " << ms[0].name() << " " << ms[1].name() << " " << ms[2].name() << " "
              << cc::machine::wrap("crusher_0").has_value() << " " << cc::machine::wrap("lamp_0").has_value() << "\n";
    auto m = cc::machine::find();
    auto [ok, why] = m->start(16);
    std::cout << ok << " " << why.empty() << " " << m->is_running() << " " << m->get_remaining().value_or(-1) << " "
              << m->get_progress() << " " << m->get_made() << " " << m->get_energy_use() << " " << m->get_energy()
              << " " << m->get_energy_capacity() << "\n";
    auto rec = m->get_recipe();
    auto items = m->get_items();
    std::cout << rec->inputs.size() << " " << rec->inputs[0].name << " " << rec->inputs[0].count << " "
              << rec->output.name << " " << rec->output.count << " " << rec->energy << " " << rec->time << " "
              << items.size() << " " << items[0].slot << " " << items[0].name << " " << items[0].count << "\n";
    m->stop();
    auto c = cc::machine::wrap("crusher_0");
    auto [cok, cwhy] = c->start();
    std::cout << cok << " " << cwhy << " " << c->is_running() << " " << c->get_remaining().has_value() << " "
              << c->get_recipe().has_value() << " " << c->get_items().size() << "\n";

    auto cf = cc::centrifuge::find();
    cf->set_speed(1500);
    auto started = cf->start(2);
    std::cout << started.first << " " << cf->get_speed() << " " << cf->get_target_speed() << " "
              << cf->get_vibration() << " " << cf->is_crashed() << " " << cf->is_running() << " "
              << cf->get_remaining().value_or(-1) << " " << cf->get_progress() << " " << cf->get_made() << " "
              << cf->get_energy_use() << "\n";
    auto crec = cf->get_recipe();
    auto citems = cf->get_items();
    std::cout << crec->inputs[0].name << " " << crec->inputs[0].count << " " << crec->output.name << " "
              << crec->energy << " " << crec->time << " " << citems.size() << " " << citems[0].name << " "
              << citems[0].count << " " << cf->get_energy() << " " << cf->get_energy_capacity() << "\n";
    auto [fixed, reason] = cf->repair();
    cf->stop();
    std::cout << fixed << " " << reason << "\n";

    for (int i = 0; i < 6; i++) {
        cc::event ev = cc::pull_event();
        if (ev.name == "turbine_damaged") std::cout << "damaged " << ev.side << " " << ev.damage << "\n";
        else if (ev.name == "machine_done") std::cout << "done " << ev.side << " " << ev.made << " " << ev.reason << "\n";
        else if (ev.name == "centrifuge_crash") std::cout << "crash " << ev.side << " " << ev.damage << " " << ev.made << "\n";
        else std::cout << ev.name << " " << ev.side << " " << ev.reason << "\n";
    }
    return 0;
}
