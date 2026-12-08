// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.cfamily;

import dan200.computercraft.core.lang.Languages;
import dan200.computercraft.core.lang.LuaHarness;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@ResourceLock(CFamilyTesting.LOCK)
public class CcDevicesTest {
    private static void check(String language, String file, String expected) throws IOException {
        check(language, file, expected, "devices_fakes.lua", "RECORD_CC_DEVICES");
    }

    private static void check(String language, String file, String expected, String fakes, String recordVar) throws IOException {
        var r = CFamilyTesting.runWithPrelude(language, file, CFamilyTesting.resource("ccapi/" + file),
            CFamilyTesting.resource("ccapi/" + fakes));
        var record = System.getenv(recordVar);
        if (record != null) Files.writeString(Path.of(record + "_" + language + ".out"), r.all(), StandardCharsets.UTF_8);
        assertNull(r.error(), r::all);
        assertEquals(CFamilyTesting.resource("ccapi/" + expected), r.output());
    }

    private static void compiles(String language, String name, String source) {
        var result = Languages.compile(Objects.requireNonNull(Languages.byId(language)), source, "@/" + name);
        assertNotNull(result.lua(), () -> LuaHarness.describe(result.diagnostics()));
    }

    @Test
    public void cDevices() throws IOException {
        check("c", "devices.c", "devices_c.out");
    }

    @Test
    public void cppDevices() throws IOException {
        check("cpp", "devices.cpp", "devices_cpp.out");
    }

    @Test
    public void cUnleashedMachines() throws IOException {
        check("c", "unleashed.c", "unleashed_c.out", "unleashed_fakes.lua", "RECORD_CC_UNLEASHED");
    }

    @Test
    public void cppUnleashedMachines() throws IOException {
        check("cpp", "unleashed.cpp", "unleashed_cpp.out", "unleashed_fakes.lua", "RECORD_CC_UNLEASHED");
    }

    @Test
    public void cUnleashedPower() throws IOException {
        check("c", "power.c", "power_c.out", "power_fakes.lua", "RECORD_CC_POWER");
    }

    @Test
    public void cppUnleashedPower() throws IOException {
        check("cpp", "power.cpp", "power_cpp.out", "power_fakes.lua", "RECORD_CC_POWER");
    }

    @Test
    public void powerHelpExamplesCompile() {
        compiles("c", "power.c", """
            #include <stdio.h>
            #include <stdlib.h>
            #include <cc.h>
            int main(void) {
                int count = lamp_find_all(NULL, 0);
                cc_lamp *lamps = malloc((count + 1) * sizeof(cc_lamp));
                lamp_find_all(lamps, count);
                for (int i = 0; i < count; i++) {
                    lamp_set_brightness(&lamps[i], 12);
                    lamp_set_on(&lamps[i], true);
                }
                printf("%d lamps on\\n", count);
                free(lamps);
                cc_steam_turbine turbine;
                if (!steam_turbine_find(&turbine)) {
                    printf("No steam turbine found\\n");
                    return 1;
                }
                steam_turbine_set_valve(&turbine, 1);
                for (;;) {
                    if (steam_turbine_is_tripped(&turbine)) steam_turbine_reset(&turbine);
                    double rpm = steam_turbine_get_rotor_speed(&turbine);
                    double load = steam_turbine_get_load(&turbine) + (rpm - 1800) / 4000;
                    if (load < 0) load = 0;
                    if (load > 1) load = 1;
                    steam_turbine_set_load(&turbine, load);
                    printf("%.0f RPM, load %.2f, %lld FE/t\\n", rpm, load, steam_turbine_get_output(&turbine));
                    os_sleep(1);
                }
            }
            """);
        compiles("cpp", "power.cpp", """
            #include <cc>
            #include <cstdio>
            #include <iostream>
            int main() {
                auto lamps = cc::lamp::find_all();
                for (auto& l : lamps) {
                    l.set_brightness(12);
                    l.set_on(true);
                }
                std::cout << lamps.size() << " lamps on\\n";
                auto turbine = cc::steam_turbine::find();
                if (!turbine) {
                    std::cout << "No steam turbine found\\n";
                    return 1;
                }
                turbine->set_valve(1);
                for (;;) {
                    if (turbine->is_tripped()) turbine->reset();
                    double rpm = turbine->get_rotor_speed();
                    double load = turbine->get_load() + (rpm - 1800) / 4000;
                    if (load < 0) load = 0;
                    if (load > 1) load = 1;
                    turbine->set_load(load);
                    std::printf("%.0f RPM, load %.2f, %lld FE/t\\n", rpm, load, turbine->get_output());
                    cc::os::sleep(1);
                }
            }
            """);
    }

    @Test
    public void unleashedHelpExamplesCompile() {
        compiles("c", "fusion.c", """
            #include <stdio.h>
            #include <cc.h>
            int main(void) {
                cc_fusion_reactor reactor;
                cc_ar_controller hud;
                char why[128];
                if (!fusion_reactor_find(&reactor) || !ar_controller_find(&hud)) {
                    printf("Needs a fusion reactor and an AR controller\\n");
                    return 1;
                }
                if (!fusion_reactor_ignite(&reactor, why, sizeof why)) {
                    printf("Cannot ignite: %s\\n", why);
                    return 1;
                }
                ar_controller_clear(&hud);
                int label = ar_controller_add_text(&hud, 10, 10, "Fusion", 0xFFFFFF, -1);
                int bar = ar_controller_add_bar(&hud, 10, 22, 120, 6, 0, -1, -1);
                char text[64];
                while (fusion_reactor_is_ignited(&reactor)) {
                    if (fusion_reactor_get_stability(&reactor) < 0.5)
                        fusion_reactor_set_field_strength(&reactor, fusion_reactor_get_field_strength(&reactor) + 0.05);
                    double t = fusion_reactor_get_temperature(&reactor);
                    snprintf(text, sizeof text, "Fusion %.0f MK, %.0f FE/t", t, fusion_reactor_get_net_output(&reactor));
                    ar_controller_set_text(&hud, label, text);
                    ar_controller_set_value(&hud, bar, t / 150);
                    os_sleep(1);
                }
                printf("The reactor went out\\n");
                return 0;
            }
            """);
        compiles("cpp", "fusion.cpp", """
            #include <cc>
            #include <cstdio>
            #include <iostream>
            int main() {
                auto reactor = cc::fusion_reactor::find();
                auto hud = cc::ar_controller::find();
                if (!reactor || !hud) {
                    std::cout << "Needs a fusion reactor and an AR controller\\n";
                    return 1;
                }
                if (auto [ok, why] = reactor->ignite(); !ok) {
                    std::cout << "Cannot ignite: " << why << "\\n";
                    return 1;
                }
                hud->clear();
                int label = hud->add_text(10, 10, "Fusion", 0xFFFFFF);
                int bar = hud->add_bar(10, 22, 120, 6, 0);
                while (reactor->is_ignited()) {
                    if (reactor->get_stability() < 0.5) reactor->set_field_strength(reactor->get_field_strength() + 0.05);
                    double t = reactor->get_temperature();
                    char text[64];
                    std::snprintf(text, sizeof text, "Fusion %.0f MK, %.0f FE/t", t, reactor->get_net_output());
                    hud->set_text(label, text);
                    hud->set_value(bar, t / 150);
                    cc::os::sleep(1);
                }
                std::cout << "The reactor went out\\n";
            }
            """);
    }

    @Test
    public void helpExamplesCompile() {
        compiles("c", "example.c", """
            #include <stdio.h>
            #include <string.h>
            #include <cc.h>
            int main(void) {
                cc_monitor mon;
                if (!monitor_find(&mon)) {
                    printf("No monitor attached\\n");
                    return 1;
                }
                monitor_set_text_scale(&mon, 0.5);
                monitor_clear(&mon);
                int w, h;
                monitor_get_size(&mon, &w, &h);
                char text[32];
                snprintf(text, sizeof text, "%dx%d, touch me", w, h);
                monitor_write_at(&mon, 1, 1, text, COLOR_YELLOW, COLOR_BLACK);
                cc_event ev;
                for (int n = 1;; n++) {
                    os_pull_event_typed_filter(&ev, "monitor_touch");
                    snprintf(text, sizeof text, "%d", n);
                    monitor_write_at(&mon, ev.x, ev.y, text, 0, 0);
                }
            }
            """);
        compiles("cpp", "example.cpp", """
            #include <cc>
            #include <iostream>
            #include <string>
            int main() {
                auto mon = cc::monitor::find();
                if (!mon) {
                    std::cout << "No monitor attached\\n";
                    return 1;
                }
                mon->set_text_scale(0.5);
                mon->clear();
                auto [w, h] = mon->get_size();
                mon->write_at(1, 1, std::to_string(w) + "x" + std::to_string(h) + ", touch me", cc::colors::yellow, cc::colors::black);
                for (int n = 1;; n++) {
                    cc::event ev = cc::pull_event("monitor_touch");
                    mon->write_at(ev.x, ev.y, std::to_string(n));
                }
            }
            """);
    }

    @Test
    public void everyFunctionCompiles() {
        var c = """
            #include <cc.h>
            int main(void) {
                cc_holoprojector h; cc_drive d; cc_modem m; cc_redstone_relay r; cc_computer k; cc_command_block b;
                cc_quantum_relay q; cc_workbench wb; cc_inventory i; cc_fluid_storage f; cc_energy_storage e;
                cc_speaker s; cc_printer p; cc_monitor mon;
                char buf[64]; char names[4][64]; int a, z; cc_value v[2]; cc_item it; cc_fluid fl[2];
                int samples[3] = { 0, 1, -1 };
                holoprojector_wrap(&h, "x"); holoprojector_set_size(&h, 1, 2); holoprojector_set_scale(&h, holoprojector_get_scale(&h));
                holoprojector_set_opacity(&h, holoprojector_get_opacity(&h)); holoprojector_write_at(&h, 1, 1, "x", 0, 0);
                holoprojector_set_cursor_blink(&h, !holoprojector_get_cursor_blink(&h)); holoprojector_scroll(&h, 1);
                holoprojector_clear_line(&h); holoprojector_get_size(&h, &a, &z); holoprojector_set_text_colour(&h, 1);
                holoprojector_set_background_colour(&h, holoprojector_get_background_colour(&h) + holoprojector_get_text_colour(&h));
                monitor_set_text_color(&mon, 1); monitor_set_background_color(&mon, monitor_get_background_color(&mon));
                printer_set_cursor_pos(&p, 1, 1); printer_get_cursor_pos(&p, &a, &z); printer_end_page(&p);
                printer_get_paper_level(&p); printer_write(&p, "x");
                speaker_play_sound(&s, "x", 1, 1); speaker_play_audio(&s, samples, 3, 1); speaker_stop(&s);
                drive_find(&d); drive_is_disk_present(&d); drive_get_disk_label(&d, buf, 64); drive_set_disk_label(&d, NULL);
                drive_has_data(&d); drive_get_mount_path(&d, buf, 64); drive_has_audio(&d); drive_get_audio_title(&d, buf, 64);
                drive_play_audio(&d); drive_stop_audio(&d); drive_eject_disk(&d); drive_get_disk_id(&d);
                modem_open(&m, 1); modem_is_open(&m, 1); modem_close(&m, 1); modem_close_all(&m);
                modem_transmit_value(&m, 1, 2, cc_number(3)); modem_is_wireless(&m); modem_is_present_remote(&m, "x");
                modem_get_type_remote(&m, "x", buf, 64); modem_has_type_remote(&m, "x", "y");
                modem_get_methods_remote(&m, "x", names, 4); modem_get_name_local(&m, buf, 64);
                redstone_relay_set_output(&r, "top", redstone_relay_get_output(&r, "top") || redstone_relay_get_input(&r, "top"));
                redstone_relay_set_analog_output(&r, "top", redstone_relay_get_analog_output(&r, "top") + redstone_relay_get_analog_input(&r, "top"));
                redstone_relay_set_bundled_output(&r, "top", redstone_relay_get_bundled_output(&r, "top") | redstone_relay_get_bundled_input(&r, "top"));
                redstone_relay_test_bundled_input(&r, "top", 1);
                computer_shutdown(&k); computer_reboot(&k); computer_is_on(&k);
                command_block_get_command(&b, buf, 64); command_block_set_command(&b, "x"); command_block_run_command(&b, NULL, 0);
                quantum_relay_set_enabled(&q, !quantum_relay_is_enabled(&q));
                workbench_craft(&wb, 0, buf, 64);
                inventory_get_item_limit(&i, 1); inventory_pull_items(&i, "x", 1, 0, 0); inventory_get_item_detail(&i, 1, &it);
                fluid_storage_tanks(&f, fl, 2); fluid_storage_push_fluid(&f, "x", 0, NULL); fluid_storage_pull_fluid(&f, "x", 10, "w");
                energy_storage_get_energy(&e); energy_storage_get_energy_capacity(&e);
                commands_exec("x", buf, 64); commands_exec_async("x"); commands_list(names, 4);
                commands_get_block_position(&a, &z, &a); commands_get_block_info(1, 2, 3); commands_get_block_infos(1, 2, 3, 4, 5, 6);
                pocket_equip_back(buf, 64); pocket_unequip_back(NULL, 0); clipboard_set("x");
                disk_is_present("x"); disk_get_label("x", buf, 64); disk_set_label("x", "y"); disk_has_data("x");
                disk_get_mount_path("x", buf, 64); disk_has_audio("x"); disk_get_audio_title("x", buf, 64);
                disk_play_audio("x"); disk_stop_audio("x"); disk_eject("x"); disk_get_id("x");
                cc_event ev; os_pull_event_typed_filter(&ev, "x"); cc_event raw = os_wait_event_raw(NULL);
                return v[0].type + raw.argc + monitor_call(&mon, "x", 0, NULL, v, 2);
            }
            """;
        compiles("c", "all.c", c);
        var cpp = """
            #include <cc>
            int main() {
                auto h = cc::holoprojector::wrap("x");
                h->set_size(1, 2); h->set_scale(h->get_scale()); h->set_opacity(h->get_opacity()); h->write_at(1, 1, "x");
                auto d = cc::drive::find();
                d->set_disk_label(); d->get_disk_label(); d->get_mount_path(); d->get_audio_title(); d->eject_disk();
                auto m = cc::modem::find();
                m->open(1); m->transmit(1, 2, cc::value::of(3.0)); m->get_methods_remote("x"); m->get_type_remote("x");
                m->get_name_local();
                auto r = cc::redstone_relay::find(); r->set_output("top", r->get_input("top"));
                auto k = cc::computer::find(); k->reboot();
                auto [ok, why] = cc::command_block::find()->run_command();
                cc::quantum_relay::find()->set_enabled(true);
                cc::workbench::find()->craft();
                cc::inventory::find()->pull_items("x", 1);
                cc::fluid_storage::find()->push_fluid("x", 100, "minecraft:water");
                long long e = cc::energy_storage::find()->get_energy() + cc::energy_storage::find()->get_energy_capacity();
                auto sp = cc::speaker::find(); sp->play_audio({1, 2, 3}); sp->play_sound("x"); sp->stop();
                auto [cok, lines] = cc::commands::exec("x");
                auto pos = cc::commands::get_block_position();
                cc::commands::list(); cc::commands::get_block_info(1, 2, 3); cc::commands::exec_async("x");
                cc::pocket::equip_back(); cc::pocket::unequip_back(); cc::clipboard::set("x");
                cc::disk::set_label("x"); cc::disk::get_label("x"); cc::disk::eject("x"); cc::disk::get_id("x");
                cc::event ev = cc::os::pull_event_raw();
                return (int)e + pos[0] + ok + cok + (int)lines.size() + (int)why.size() + ev.x;
            }
            """;
        compiles("cpp", "all.cpp", cpp);
    }
}
