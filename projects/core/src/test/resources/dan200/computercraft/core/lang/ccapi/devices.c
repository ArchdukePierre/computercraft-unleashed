#include <stdio.h>
#include <string.h>
#include <cc.h>

int main(void) {
    cc_monitor mon;
    if (!monitor_find(&mon)) return 1;
    int w, h;
    monitor_get_size(&mon, &w, &h);
    printf("%s %d %d\n", monitor_name(&mon), w, h);
    cc_monitor all[4];
    cc_monitor other;
    printf("%d %d %d\n", monitor_find_all(all, 4), monitor_wrap(&other, "left"), monitor_wrap(&other, "right"));
    monitor_set_text_scale(&mon, 0.5);
    printf("%.1f\n", monitor_get_text_scale(&mon));
    monitor_clear(&mon);
    monitor_write(&mon, "hi");
    monitor_write_at(&mon, 2, 3, "there", COLOR_WHITE, COLOR_BLACK);
    monitor_write_at(&mon, 1, 1, "keep", 0, 0);
    monitor_blit(&mon, "ab", "01", "ff");
    int x, y;
    monitor_get_cursor_pos(&mon, &x, &y);
    printf("%d %d %d %d\n", x, y, monitor_is_colour(&mon), monitor_is_color(&mon));
    printf("%06x\n", monitor_get_palette_colour(&mon, COLOR_RED));
    monitor_set_palette_color(&mon, COLOR_RED, 0xFF0000);
    cc_value r[4];
    int n = monitor_call(&mon, "getSize", 0, NULL, r, 4);
    printf("%d %.0f %.0f\n", n, r[0].n, r[1].n);

    cc_printer p;
    printf("%d\n", printer_wrap(&p, "right"));
    printer_wrap(&p, "left");
    int pw, ph;
    printer_get_page_size(&p, &pw, &ph);
    printf("%d %d %d %d\n", pw, ph, printer_new_page(&p), printer_get_ink_level(&p));
    printer_set_page_title(&p, "Menu");
    printer_set_page_title(&p, NULL);

    cc_inventory chest;
    inventory_find(&chest);
    cc_inventory invs[4];
    printf("%s %d %d\n", inventory_name(&chest), inventory_size(&chest), inventory_find_all(invs, 4));
    cc_item items[8];
    int count = inventory_list(&chest, items, 8);
    for (int i = 0; i < count; i++) printf("slot %d %s %d\n", items[i].slot, items[i].name, items[i].count);
    cc_item item;
    if (inventory_get_item_detail(&chest, 3, &item)) {
        cc_value display = cc_get_field(item.detail, "displayName");
        printf("%s %d %s\n", item.name, item.count, display.s);
    }
    printf("%d\n", inventory_get_item_detail(&chest, 2, &item));
    printf("%d\n", inventory_push_items(&chest, "left", 1, 8, 2));
    printf("%d\n", inventory_push_items(&chest, "left", 1, 0, 0));

    cc_fluid_storage tank;
    fluid_storage_find(&tank);
    cc_fluid fluids[4];
    int tanks = fluid_storage_tanks(&tank, fluids, 4);
    printf("%d %s %d\n", tanks, fluids[0].name, fluids[0].amount);

    cc_quantum_relay relay;
    quantum_relay_find(&relay);
    cc_value stats = quantum_relay_get_stats(&relay);
    printf("%.0f %d\n", cc_get_field(stats, "toWireless").n, cc_get_field(stats, "enabled").b);

    cc_modem modem;
    modem_find(&modem);
    modem_transmit(&modem, 5, 6, "hello");
    cc_value arg = cc_string("chest_0");
    n = modem_call_remote(&modem, "chest_0", "size", 1, &arg, r, 4);
    printf("%d %s %.0f\n", n, r[0].s, r[1].n);
    char names[4][64];
    n = modem_get_names_remote(&modem, names, 4);
    printf("%d %s %s\n", n, names[0], names[1]);

    cc_speaker speaker;
    printf("%d\n", speaker_find(&speaker) && speaker_play_note(&speaker, "harp", 1, 1));
    cc_holoprojector holo;
    printf("%d\n", holoprojector_find(&holo));

    cc_computer computer;
    computer_find(&computer);
    char label[32];
    printf("%s %d %d %s\n", computer_name(&computer), computer_get_id(&computer),
        computer_get_label(&computer, label, sizeof label), label);
    computer_turn_on(&computer);

    cc_event ev;
    for (int i = 0; i < 6; i++) {
        os_pull_event_typed(&ev);
        if (strcmp(ev.name, "monitor_touch") == 0) printf("touch %s %d %d\n", ev.side, ev.x, ev.y);
        else if (strcmp(ev.name, "key") == 0) printf("key %d %d\n", ev.key, ev.held);
        else if (strcmp(ev.name, "char") == 0) printf("char %c\n", ev.ch);
        else if (strcmp(ev.name, "modem_message") == 0)
            printf("modem %s %d %d %s %.1f %d\n", ev.side, ev.channel, ev.reply_channel, ev.message.s, ev.distance,
                ev.has_distance);
        else if (strcmp(ev.name, "peripheral_detach") == 0) printf("detach %s\n", ev.side);
        else printf("%s %d %.0f %s\n", ev.name, ev.argc, ev.argv[0].n, ev.argv[1].s);
    }
    cc_event click = os_wait_event(NULL);
    printf("click %d %d %d %d\n", click.button, click.x, click.y, click.argc);
    char name[32];
    n = os_pull_event(name, sizeof name);
    printf("%s %d %d %d %s\n", name, n, cc_event_int(1), cc_event_bool(2), cc_event_string(3));
    os_pull_event_typed_raw(&ev);
    printf("%s\n", ev.name);
    return 0;
}
