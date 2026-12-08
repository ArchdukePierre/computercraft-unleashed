#include <cc>
#include <iostream>

int main() {
    auto sp = cc::solar_panel::find();
    if (!sp) return 1;
    std::cout << sp->name() << " " << sp->get_output() << " " << sp->get_light() << " " << sp->can_see_sky() << " "
              << sp->get_energy() << " " << sp->get_energy_capacity() << "\n";
    std::cout << cc::solar_panel::wrap("cap_0").has_value() << " " << cc::capacitor::find_all().size() << "\n";

    auto c = cc::capacitor::wrap("cap_0");
    c->set_output("north", true);
    auto outs = c->get_outputs();
    std::cout << c->get_fill() << " " << c->get_input_rate() << " " << c->get_output_rate() << " "
              << c->get_output("north") << " " << outs.north << " " << outs.south << " " << outs.west << "\n";

    auto f = cc::fusion_reactor::find();
    auto [ok, why] = f->ignite();
    std::cout << ok << " " << why << " " << f->is_ignited() << " " << f->get_temperature() << " "
              << f->get_stability() << " " << f->get_fuel() << " " << f->get_coils() << " " << f->get_net_output()
              << "\n";
    f->set_field_strength(0.8);
    f->set_heating(0.5);
    f->set_injection_rate(0.25);
    f->scram();

    auto q = cc::quantum_processor::find();
    q->reset(2);
    q->h(0);
    q->cnot(0, 1);
    q->rx(1, 0.5);
    q->toffoli(0, 1, 0);
    auto probs = q->get_probabilities();
    std::cout << q->get_qubits() << " " << q->measure(0) << " " << q->measure_all() << " " << probs.size() << " "
              << probs[0] << " " << probs[3] << "\n";
    auto amps = q->get_amplitudes();
    std::cout << amps.size() << " " << amps[0].re << " " << amps[1].re << " " << amps[1].im << "\n";
    auto res = q->run("h 0; measure 0; cnot 0 1; measure all");
    std::cout << res.measurements.size() << " " << res.gates << " " << res.measurements[0] << " "
              << res.measurements[1] << " " << q->random(8) << "\n";

    auto l = cc::quantum_link::find();
    if (auto p = l->get_partner())
        std::cout << l->is_linked() << " " << p->x << " " << p->y << " " << p->z << " " << p->dimension << " "
                  << l->send("open") << "\n";
    auto [moved, reason] = l->transfer_items(16);
    auto items = l->get_items();
    std::cout << moved << " " << reason << " " << l->transfer_energy(1000) << " " << items.size() << " "
              << items[0].slot << " " << items[0].name << " " << items[0].count << "\n";

    auto pc = cc::particle_collider::find();
    auto [ring, problem] = pc->is_ring_complete();
    std::cout << ring << " " << problem << " " << pc->get_ring_length() << " " << pc->get_max_energy() << " "
              << pc->get_beam_energy() << " " << pc->get_collision_cost() << " " << pc->is_busy() << "\n";
    pc->set_beam_energy(25);
    auto started = pc->collide();
    if (auto last = pc->get_last_collision())
        std::cout << started.first << " " << last->energy << " " << last->kind << " " << last->product << " "
                  << last->consumed << " " << last->particles.size() << " " << last->particles[0].name << " "
                  << last->particles[1].px << "\n";

    auto fg = cc::field_generator::find();
    fg->set_mode("levitate");
    fg->set_radius(4);
    fg->set_strength(0.5);
    fg->set_targets(true, false, true);
    auto t = fg->get_targets();
    std::cout << fg->get_mode() << " " << fg->get_radius() << " " << fg->get_strength() << " " << t.items << " "
              << t.mobs << " " << t.players << " " << fg->is_active() << " " << fg->get_cost() << "\n";
    for (auto& e : fg->get_entities())
        std::cout << e.name << " " << e.type << " " << e.x << " " << e.y << " " << e.z << " " << e.distance << "\n";

    auto ar = cc::ar_controller::find();
    ar->clear();
    int id = ar->add_text(10, 20, "Power", 0x00FF00, 1.5);
    int bar = ar->add_bar(10, 32, 100, 6, 0.75);
    std::cout << id << " " << ar->add_rect(5, 5, 200, 50, 0x000000, 0.4) << " " << ar->add_line(0, 0, 479, 269) << " "
              << bar << "\n";
    ar->set_text(id, "Power 75%");
    ar->set_value(bar, 0.5);
    ar->set_colour(id, 0xFF0000);
    ar->set_color(id, 0xFFFFFF);
    ar->move(id, 12, 22);
    auto [w, h] = ar->get_size();
    auto players = ar->get_players();
    std::cout << ar->remove(2) << " " << ar->is_visible() << " " << players.size() << " " << players[0] << " "
              << players[1] << " " << w << " " << h << " " << ar->get_element_count() << "\n";
    ar->set_visible(false);

    for (int i = 0; i < 7; i++) {
        cc::event ev = cc::pull_event();
        if (ev.name == "fusion_ignited") std::cout << "ignited " << ev.side << "\n";
        else if (ev.name == "fusion_quench" || ev.name == "field_failed")
            std::cout << ev.name << " " << ev.side << " " << ev.reason << "\n";
        else if (ev.name == "fusion_low_fuel") std::cout << "low fuel " << ev.side << " " << ev.fuel << "\n";
        else if (ev.name == "quantum_message") std::cout << "message " << ev.side << " " << ev.message.string() << "\n";
        else if (ev.name == "collision")
            std::cout << "collision " << ev.side << " " << ev.result->kind << " " << ev.result->product << " "
                      << ev.result->particles.size() << " " << ev.result->particles[1].energy << "\n";
        else if (ev.name == "ar_viewer") std::cout << "viewer " << ev.side << " " << ev.player << " " << ev.wearing << "\n";
    }
    return 0;
}
