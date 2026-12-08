#include <stdio.h>
#include <string.h>
#include <cc.h>

int main(void) {
    char buf[64];
    cc_boiler b, other_boiler;
    if (!boiler_find(&b)) return 1;
    boiler_set_burn_rate(&b, 0.5);
    cc_item fuel;
    bool has_fuel = boiler_get_fuel(&b, &fuel);
    printf("%s %.1f %d %.1f %d %d %d %s %d %d\n", boiler_name(&b), boiler_get_temperature(&b),
        boiler_get_steam_rate(&b), boiler_get_burn_rate(&b), boiler_get_water_sources(&b),
        boiler_get_lava_sources(&b), has_fuel, fuel.name, fuel.count, boiler_get_burn_time(&b));
    cc_boiler boilers[4];
    printf("%d %d\n", boiler_wrap(&other_boiler, "turbine_0"), boiler_find_all(boilers, 4));

    cc_steam_turbine t;
    steam_turbine_find(&t);
    steam_turbine_set_valve(&t, 0.8);
    steam_turbine_set_load(&t, 0.65);
    bool reset = steam_turbine_reset(&t);
    printf("%.1f %d %.1f %.2f %.2f %lld %d %d %lld %lld\n", steam_turbine_get_rotor_speed(&t),
        steam_turbine_get_steam_rate(&t), steam_turbine_get_valve(&t), steam_turbine_get_load(&t),
        steam_turbine_get_efficiency(&t), steam_turbine_get_output(&t), steam_turbine_is_tripped(&t), reset,
        steam_turbine_get_energy(&t), steam_turbine_get_energy_capacity(&t));

    cc_wind_turbine w;
    wind_turbine_find(&w);
    wind_turbine_set_pitch(&w, 45);
    wind_turbine_set_brake(&w, true);
    printf("%.1f %.1f %.0f %d %lld %.2f %d %.1f %lld %lld\n", wind_turbine_get_wind_speed(&w),
        wind_turbine_get_rotor_speed(&w), wind_turbine_get_pitch(&w), wind_turbine_get_brake(&w),
        wind_turbine_get_output(&w), wind_turbine_get_damage(&w), wind_turbine_is_broken(&w),
        wind_turbine_get_obstruction(&w), wind_turbine_get_energy(&w), wind_turbine_get_energy_capacity(&w));
    printf("%.1f %.1f %lld\n", wind_turbine_get_blade_length(&w), wind_turbine_get_rated_speed(&w),
        wind_turbine_get_rated_power(&w));

    cc_hydro_turbine h;
    hydro_turbine_find(&h);
    hydro_turbine_set_gate(&h, 1);
    printf("%d %.1f %lld %lld %lld\n", hydro_turbine_get_flow(&h), hydro_turbine_get_gate(&h),
        hydro_turbine_get_output(&h), hydro_turbine_get_energy(&h), hydro_turbine_get_energy_capacity(&h));

    cc_fission_reactor f;
    fission_reactor_find(&f);
    fission_reactor_set_control_rods(&f, 0.5);
    fission_reactor_scram(&f);
    printf("%.2f %.2f %.4f %.1f %.0f %d %.2f\n", fission_reactor_get_control_rods(&f), fission_reactor_get_power(&f),
        fission_reactor_get_reactivity(&f), fission_reactor_get_temperature(&f),
        fission_reactor_get_max_temperature(&f), fission_reactor_get_steam_rate(&f), fission_reactor_get_xenon(&f));
    cc_fuel_rod rods[9];
    int nrods = fission_reactor_get_fuel(&f, rods, 9);
    printf("%d %d %d %.2f %d %.2f %d %d %.2f %.2f\n", fission_reactor_get_fuel_rods(&f), nrods, rods[0].slot,
        rods[0].burnup, rods[1].slot, rods[1].burnup, fission_reactor_get_coolant(&f),
        fission_reactor_get_moderators(&f), fission_reactor_get_shielding(&f), fission_reactor_get_radiation(&f));

    cc_rtg r;
    rtg_find(&r);
    printf("%s %lld %d %.1f %lld %lld\n", rtg_name(&r), rtg_get_output(&r), rtg_get_fuel_rods(&r),
        rtg_get_fuel_left(&r), rtg_get_energy(&r), rtg_get_energy_capacity(&r));

    cc_battery_bank bb;
    battery_bank_find(&bb);
    battery_bank_set_mode(&bb, "charge");
    battery_bank_get_mode(&bb, buf, sizeof buf);
    printf("%lld %lld %.1f %lld %lld %s\n", battery_bank_get_energy(&bb), battery_bank_get_energy_capacity(&bb),
        battery_bank_get_fill(&bb), battery_bank_get_input_rate(&bb), battery_bank_get_output_rate(&bb), buf);

    cc_grid_interface g;
    grid_interface_find(&g);
    cc_grid_device devs[8];
    int ndevs = grid_interface_get_devices(&g, devs, 8);
    printf("%d %s %s %s %s %lld %lld %lld %lld %lld %lld %d %d\n", ndevs, devs[0].name, devs[0].type, devs[1].name,
        devs[1].type, grid_interface_get_supply(&g), grid_interface_get_demand(&g), grid_interface_get_transfer(&g),
        grid_interface_get_stored(&g), grid_interface_get_storage_capacity(&g), grid_interface_get_limit(&g),
        grid_interface_is_powered(&g), grid_interface_get_cable_count(&g));

    /* The lamps are on the grid: found through the grid interface by their names, lamp_0 and lamp_1. */
    int nlamps = lamp_find_all(NULL, 0);
    cc_lamp lamps[8];
    lamp_find_all(lamps, 8);
    for (int i = 0; i < nlamps && i < 8; i++) {
        lamp_set_brightness(&lamps[i], 12);
        lamp_set_on(&lamps[i], true);
    }
    cc_lamp l, other_lamp;
    lamp_find(&l);
    lamp_set_colour(&l, 0xFFAA00);
    lamp_set_color(&l, 0x00FFFF);
    lamp_get_kind(&l, buf, sizeof buf);
    bool wrapped = lamp_wrap(&other_lamp, "lamp_1");
    printf("%d %s %d %s %d %d %d %d %d %d %d %s %lld\n", nlamps, lamp_name(&l), wrapped, other_lamp.name,
        lamp_wrap(&other_lamp, "grid_0"), lamp_is_on(&l), lamp_get_brightness(&l), lamp_get_colour(&l),
        lamp_get_color(&l), lamp_is_powered(&l), lamp_is_lit(&l), buf, lamp_get_power_use(&l));

    cc_machine ms[8], m, crusher, none;
    int nm = machine_find_all(ms, 8);
    printf("%d %s %s %s %d %d\n", nm, ms[0].name, ms[1].name, ms[2].name, machine_wrap(&crusher, "crusher_0"),
        machine_wrap(&none, "lamp_0"));
    machine_find(&m);
    bool ok = machine_start(&m, 16, NULL, 0);
    printf("%d %d %d %.2f %d %lld %lld %lld\n", ok, machine_is_running(&m), machine_get_remaining(&m),
        machine_get_progress(&m), machine_get_made(&m), machine_get_energy_use(&m), machine_get_energy(&m),
        machine_get_energy_capacity(&m));
    cc_recipe rec;
    cc_item items[8];
    if (machine_get_recipe(&m, &rec)) {
        int ni = machine_get_items(&m, items, 8);
        printf("%d %s %d %s %d %lld %d %d %d %s %d\n", rec.input_count, rec.inputs[0].name, rec.inputs[0].count,
            rec.output.name, rec.output.count, rec.energy, rec.time, ni, items[0].slot, items[0].name, items[0].count);
    }
    machine_stop(&m);
    ok = machine_start(&crusher, 0, buf, sizeof buf);
    printf("%d %s %d %d %d %d\n", ok, buf, machine_is_running(&crusher), machine_get_remaining(&crusher),
        machine_get_recipe(&crusher, &rec), machine_get_items(&crusher, items, 8));

    cc_centrifuge cf;
    centrifuge_find(&cf);
    centrifuge_set_speed(&cf, 1500);
    bool started = centrifuge_start(&cf, 2, NULL, 0);
    printf("%d %.1f %.0f %.2f %d %d %d %.1f %d %lld\n", started, centrifuge_get_speed(&cf),
        centrifuge_get_target_speed(&cf), centrifuge_get_vibration(&cf), centrifuge_is_crashed(&cf),
        centrifuge_is_running(&cf), centrifuge_get_remaining(&cf), centrifuge_get_progress(&cf),
        centrifuge_get_made(&cf), centrifuge_get_energy_use(&cf));
    if (centrifuge_get_recipe(&cf, &rec)) {
        int ni = centrifuge_get_items(&cf, items, 8);
        printf("%s %d %s %lld %d %d %s %d %lld %lld\n", rec.inputs[0].name, rec.inputs[0].count, rec.output.name,
            rec.energy, rec.time, ni, items[0].name, items[0].count, centrifuge_get_energy(&cf),
            centrifuge_get_energy_capacity(&cf));
    }
    bool fixed = centrifuge_repair(&cf, buf, sizeof buf);
    centrifuge_stop(&cf);
    printf("%d %s\n", fixed, buf);

    cc_event ev;
    for (int i = 0; i < 5; i++) {
        os_pull_event_typed(&ev);
        if (strcmp(ev.name, "turbine_damaged") == 0) printf("damaged %s %.2f\n", ev.side, ev.damage);
        else if (strcmp(ev.name, "machine_done") == 0) printf("done %s %d %s\n", ev.side, ev.made, ev.reason);
        else printf("%s %s %s\n", ev.name, ev.side, ev.reason);
    }
    cc_event crash = os_wait_event(NULL);
    printf("%s %s %.2f %d\n", crash.name, crash.side, crash.damage, crash.made);
    return 0;
}
