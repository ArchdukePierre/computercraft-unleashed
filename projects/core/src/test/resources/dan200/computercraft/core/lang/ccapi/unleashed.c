#include <stdio.h>
#include <string.h>
#include <cc.h>

int main(void) {
    char buf[64];
    cc_solar_panel sp;
    if (!solar_panel_find(&sp)) return 1;
    printf("%s %d %d %d %lld %lld\n", solar_panel_name(&sp), solar_panel_get_output(&sp), solar_panel_get_light(&sp),
        solar_panel_can_see_sky(&sp), solar_panel_get_energy(&sp), solar_panel_get_energy_capacity(&sp));
    cc_capacitor caps[4];
    printf("%d %d\n", solar_panel_wrap(&sp, "cap_0"), capacitor_find_all(caps, 4));

    cc_capacitor c;
    capacitor_wrap(&c, "cap_0");
    capacitor_set_output(&c, "north", true);
    cc_capacitor_outputs outs;
    capacitor_get_outputs(&c, &outs);
    printf("%.2f %lld %lld %d %d %d %d\n", capacitor_get_fill(&c), capacitor_get_input_rate(&c),
        capacitor_get_output_rate(&c), capacitor_get_output(&c, "north"), outs.north, outs.south, outs.west);

    cc_fusion_reactor f;
    fusion_reactor_find(&f);
    bool ok = fusion_reactor_ignite(&f, buf, sizeof buf);
    printf("%d %s %d %.1f %.2f %lld %d %.1f\n", ok, buf, fusion_reactor_is_ignited(&f),
        fusion_reactor_get_temperature(&f), fusion_reactor_get_stability(&f), fusion_reactor_get_fuel(&f),
        fusion_reactor_get_coils(&f), fusion_reactor_get_net_output(&f));
    fusion_reactor_set_field_strength(&f, 0.8);
    fusion_reactor_set_heating(&f, 0.5);
    fusion_reactor_set_injection_rate(&f, 0.25);
    fusion_reactor_scram(&f);

    cc_quantum_processor q;
    quantum_processor_find(&q);
    quantum_processor_reset(&q, 2);
    quantum_processor_h(&q, 0);
    quantum_processor_cnot(&q, 0, 1);
    quantum_processor_rx(&q, 1, 0.5);
    quantum_processor_toffoli(&q, 0, 1, 0);
    quantum_processor_measure_all(&q, buf, sizeof buf);
    double probs[8];
    int np = quantum_processor_get_probabilities(&q, probs, 8);
    printf("%d %d %s %d %.1f %.1f\n", quantum_processor_get_qubits(&q), quantum_processor_measure(&q, 0), buf, np,
        probs[0], probs[3]);
    cc_amplitude amps[4];
    int na = quantum_processor_get_amplitudes(&q, amps, 4);
    printf("%d %.4f %.4f %.4f\n", na, amps[0].re, amps[1].re, amps[1].im);
    cc_circuit_result res;
    quantum_processor_run(&q, "h 0; measure 0; cnot 0 1; measure all", &res);
    printf("%d %d %s %s %d\n", res.count, res.gates, res.measurements[0], res.measurements[1],
        quantum_processor_random(&q, 8));

    cc_quantum_link l;
    quantum_link_find(&l);
    cc_partner partner;
    if (quantum_link_get_partner(&l, &partner))
        printf("%d %d %d %d %s %d\n", quantum_link_is_linked(&l), partner.x, partner.y, partner.z, partner.dimension,
            quantum_link_send(&l, "open"));
    int moved = quantum_link_transfer_items(&l, 16, buf, sizeof buf);
    cc_item items[4];
    int ni = quantum_link_get_items(&l, items, 4);
    printf("%d %s %lld %d %d %s %d\n", moved, buf, quantum_link_transfer_energy(&l, 1000), ni, items[0].slot,
        items[0].name, items[0].count);

    cc_particle_collider pc;
    particle_collider_find(&pc);
    bool ring = particle_collider_is_ring_complete(&pc, buf, sizeof buf);
    printf("%d %s %d %.1f %.1f %lld %d\n", ring, buf, particle_collider_get_ring_length(&pc),
        particle_collider_get_max_energy(&pc), particle_collider_get_beam_energy(&pc),
        particle_collider_get_collision_cost(&pc), particle_collider_is_busy(&pc));
    particle_collider_set_beam_energy(&pc, 25);
    bool started = particle_collider_collide(&pc, NULL, 0);
    cc_collision last;
    if (particle_collider_get_last_collision(&pc, &last))
        printf("%d %.1f %s %s %d %d %s %.1f\n", started, last.energy, last.kind, last.product, last.consumed,
            last.particle_count, last.particles[0].name, last.particles[1].px);

    cc_field_generator fg;
    field_generator_find(&fg);
    field_generator_set_mode(&fg, "levitate");
    field_generator_set_radius(&fg, 4);
    field_generator_set_strength(&fg, 0.5);
    field_generator_set_targets(&fg, true, false, true);
    bool items_on, mobs_on, players_on;
    field_generator_get_targets(&fg, &items_on, &mobs_on, &players_on);
    field_generator_get_mode(&fg, buf, sizeof buf);
    printf("%s %d %.1f %d %d %d %d %lld\n", buf, field_generator_get_radius(&fg), field_generator_get_strength(&fg),
        items_on, mobs_on, players_on, field_generator_is_active(&fg), field_generator_get_cost(&fg));
    cc_entity ents[4];
    int ne = field_generator_get_entities(&fg, ents, 4);
    printf("%d %s %s %.1f %.1f %.1f %.1f\n", ne, ents[0].name, ents[0].type, ents[0].x, ents[0].y, ents[0].z,
        ents[0].distance);

    cc_ar_controller ar;
    ar_controller_find(&ar);
    ar_controller_clear(&ar);
    int id = ar_controller_add_text(&ar, 10, 20, "Power", 0x00FF00, 1.5);
    int bar = ar_controller_add_bar(&ar, 10, 32, 100, 6, 0.75, -1, -1);
    printf("%d %d %d %d\n", id, ar_controller_add_rect(&ar, 5, 5, 200, 50, 0x000000, 0.4),
        ar_controller_add_line(&ar, 0, 0, 479, 269, -1), bar);
    ar_controller_set_text(&ar, id, "Power 75%");
    ar_controller_set_value(&ar, bar, 0.5);
    ar_controller_set_colour(&ar, id, 0xFF0000);
    ar_controller_set_color(&ar, id, 0xFFFFFF);
    ar_controller_move(&ar, id, 12, 22);
    char players[4][64];
    int nplayers = ar_controller_get_players(&ar, players, 4);
    int w, h;
    ar_controller_get_size(&ar, &w, &h);
    printf("%d %d %d %s %s %d %d %d\n", ar_controller_remove(&ar, 2), ar_controller_is_visible(&ar), nplayers,
        players[0], players[1], w, h, ar_controller_get_element_count(&ar));
    ar_controller_set_visible(&ar, false);

    cc_event ev;
    for (int i = 0; i < 6; i++) {
        os_pull_event_typed(&ev);
        if (strcmp(ev.name, "fusion_ignited") == 0) printf("ignited %s\n", ev.side);
        else if (strcmp(ev.name, "fusion_quench") == 0 || strcmp(ev.name, "field_failed") == 0)
            printf("%s %s %s\n", ev.name, ev.side, ev.reason);
        else if (strcmp(ev.name, "fusion_low_fuel") == 0) printf("low fuel %s %lld\n", ev.side, ev.fuel);
        else if (strcmp(ev.name, "quantum_message") == 0) printf("message %s %s\n", ev.side, ev.message.s);
        else if (strcmp(ev.name, "collision") == 0)
            printf("collision %s %s %s %d %.1f\n", ev.side, ev.result.kind, ev.result.product,
                ev.result.particle_count, ev.result.particles[1].energy);
    }
    cc_event viewer = os_wait_event(NULL);
    printf("viewer %s %s %d\n", viewer.side, viewer.player, viewer.wearing);
    return 0;
}
