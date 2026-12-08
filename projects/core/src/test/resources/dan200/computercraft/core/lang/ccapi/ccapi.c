#include <stdio.h>
#include <string.h>
#include <cc.h>

static void terminal(void) {
    int w, h, x, y;
    term_get_size(&w, &h);
    printf("size %d %d\n", w, h);
    term_set_cursor_pos(3, 4);
    term_get_cursor_pos(&x, &y);
    printf("cursor %d %d\n", x, y);
    printf("before ");
    term_write("direct");
    printf("\n");
    term_set_text_color(COLOR_RED);
    term_set_background_colour(COLOUR_BLACK);
    printf("colors %d %d %d\n", term_get_text_color(), term_get_background_color(), term_is_color());
    term_blit("ab", "01", "ff");
    term_clear();
    term_clear_line();
    term_scroll(2);
    term_set_cursor_blink(true);
    printf("blink %d\n", term_get_cursor_blink());
    term_set_palette_color(COLOR_RED, 1, 0.5, 0.25);
}

static void system_info(void) {
    char label[16];
    printf("id %d\n", os_get_computer_id());
    printf("label %d\n", os_get_computer_label(label, sizeof label));
    os_set_computer_label("a very long label");
    if (os_get_computer_label(label, sizeof label)) printf("label '%s'\n", label);
    printf("clock %.1f time %.2f day %d epoch %lld\n", os_clock(), os_time(), os_day(), os_epoch());
    int t = os_start_timer(1.5);
    printf("timer %d\n", t);
    os_cancel_timer(t);
    printf("alarm %d\n", os_set_alarm(6.5));
    os_cancel_alarm(12);
    printf("version %s\n", os_version());
    os_sleep(0.5);
}

static void events(void) {
    char name[32];
    os_queue_event("custom");
    int n = os_pull_event(name, sizeof name);
    printf("event %s %d\n", name, n);
    cc_value args[3] = { cc_string("key"), cc_number(28), cc_bool(false) };
    cc_lua_call("os.queueEvent", 3, args, NULL, 0);
    n = os_pull_event_filter("key", name, sizeof name);
    printf("%s %d count %d code %d held %d types %d %d\n", name, n, cc_event_count(), cc_event_int(1), cc_event_bool(2),
           cc_event_type(1), cc_event_type(2));
    printf("key %s %s\n", keys_get_name(cc_event_int(1)), keys_get_name(1) ? "?" : "(null)");
    cc_lua_call("os.queueEvent", 2, (cc_value[]){ cc_string("char"), cc_string("q") }, NULL, 0);
    cc_event e = os_wait_event("char");
    printf("%s %d %s %s\n", e.name, e.argc, e.argv[0].s, cc_event_string(1));
    os_queue_event("terminate");
    n = os_pull_event_raw(name, sizeof name);
    printf("raw %s %d\n", name, n);
}

static void redstone(void) {
    redstone_set_output("top", true);
    printf("out %d %d in %d %d\n", redstone_get_output("top"), redstone_get_output("left"), redstone_get_input("back"),
           redstone_get_input("top"));
    redstone_set_analog_output("top", 7);
    printf("analog %d %d\n", redstone_get_analog_output("top"), redstone_get_analog_input("back"));
    redstone_set_bundled_output("back", COLOR_WHITE | COLOR_MAGENTA);
    printf("bundled %d %d %d %d\n", redstone_get_bundled_output("back"), redstone_get_bundled_input("back"),
           redstone_test_bundled_input("back", COLOR_ORANGE), redstone_test_bundled_input("back", COLOR_RED));
}

static void peripherals(void) {
    char type[16];
    char names[8][32];
    printf("present %d %d\n", peripheral_is_present("left"), peripheral_is_present("right"));
    if (peripheral_get_type("left", type, sizeof type)) printf("type %s\n", type);
    printf("type of right %d\n", peripheral_get_type("right", type, sizeof type));
    int n = peripheral_get_names(names, 8);
    for (int i = 0; i < n; i++) printf("name %s\n", names[i]);
    cc_value modem = peripheral_wrap("left");
    cc_value out[2];
    n = cc_method_call(modem, "isWireless", 0, NULL, out, 2);
    printf("wireless %d %d %d\n", n, out[0].type == CC_BOOL, out[0].b);
    cc_value msg[3] = { cc_number(1), cc_number(2), cc_string("hi") };
    cc_method_call(modem, "transmit", 3, msg, NULL, 0);
    printf("find %d %d\n", peripheral_find("modem").type, peripheral_find("printer").type);
}

static void network(void) {
    char buf[64];
    rednet_open("left");
    printf("open %d %d\n", rednet_is_open("left"), rednet_is_open("right"));
    printf("sent %d\n", rednet_send(5, "ping", "chat"));
    rednet_broadcast("hello", NULL);
    int from = rednet_receive("chat", 0, buf, sizeof buf);
    printf("from %d %s\n", from, buf);
    printf("timeout %d\n", rednet_receive(NULL, 1.0, buf, sizeof buf));
    rednet_host("chat", "server");
    printf("lookup %d %d\n", rednet_lookup("chat", "server"), rednet_lookup("chat", "nobody"));
    rednet_close("left");
}

static void turtles(void) {
    char name[40];
    printf("forward %d back %d\n", turtle_forward(), turtle_back());
    turtle_turn_left();
    turtle_dig_down();
    turtle_select(3);
    printf("slot %d count %d space %d\n", turtle_get_selected_slot(), turtle_get_item_count(2), turtle_get_item_space(2));
    if (turtle_get_item_name(1, name, sizeof name)) printf("item %s\n", name);
    printf("item 2 %d\n", turtle_get_item_name(2, name, sizeof name));
    printf("fuel %d limit %d\n", turtle_get_fuel_level(), turtle_get_fuel_limit());
    turtle_refuel(1);
    turtle_drop(5);
    turtle_suck_up(64);
    turtle_transfer_to(4, 10);
    printf("craft %d\n", turtle_craft(1));
    if (turtle_inspect(name, sizeof name)) printf("front %s\n", name);
    printf("up %d\n", turtle_inspect_up(name, sizeof name));
    if (turtle_inspect_down(name, sizeof name)) printf("down %s\n", name);
}

static void files(void) {
    char names[8][64];
    printf("exists %d %d dir %d ro %d\n", fs_exists("data.txt"), fs_exists("nope"), fs_is_dir("rom"), fs_is_read_only("rom"));
    printf("mkdir %d %d\n", fs_make_dir("logs"), fs_is_dir("logs"));
    printf("delete %d %d\n", fs_delete("rom"), fs_delete("old.txt"));
    printf("copy %d move %d\n", fs_copy("a", "b"), fs_move("b", "c"));
    printf("size %lld %lld free %lld\n", fs_get_size("data.txt"), fs_get_size("nope"), fs_get_free_space(""));
    int n = fs_list("", names, 8);
    printf("list %d:", n);
    for (int i = 0; i < n; i++) printf(" %s", names[i]);
    printf("\nlist missing %d\n", fs_list("data.txt", names, 8));
}

static void others(void) {
    double x, y, z;
    if (gps_locate(2, &x, &y, &z)) printf("gps %g %g %g\n", x, y, z);
    printf("run %d %d dir %s\n", shell_run("ls"), shell_run("fail"), shell_dir());
}

static void lua(void) {
    cc_value out[4];
    cc_value args[2] = { cc_string("ab"), cc_number(3) };
    int n = cc_lua_call("string.rep", 2, args, out, 4);
    printf("rep %d %s\n", n, out[0].s);
    n = cc_lua_call("pair", 2, (cc_value[]){ cc_number(6), cc_number(7) }, out, 4);
    printf("pair %d %g %g\n", n, out[0].n, out[1].n);
    n = cc_lua_eval("return 1 + 2, 'x', nil, true", out, 4);
    printf("eval %d %g %s %d %d\n", n, out[0].n, out[1].s, out[2].type, out[3].b);
    cc_value t = cc_new_table();
    cc_set_field(t, "name", cc_string("box"));
    cc_set_index(t, 1, cc_number(10));
    cc_set_index(t, 2, cc_number(20));
    printf("len %d name %s first %g missing %d\n", cc_len(t), cc_get_field(t, "name").s, cc_get_index(t, 1).n,
           cc_get_field(t, "nope").type);
    cc_value k = cc_nil(), v;
    int count = 0;
    double sum = 0;
    while (cc_next(t, &k, &v)) {
        count++;
        if (v.type == CC_NUMBER) sum += v.n;
    }
    printf("pairs %d sum %g\n", count, sum);
    cc_value math = cc_get_global("math");
    printf("pi %.5f\n", cc_get_field(math, "pi").n);
    cc_value max = cc_get_field(math, "max");
    n = cc_call_value(max, 3, (cc_value[]){ cc_number(3), cc_number(9), cc_number(4) }, out, 4);
    printf("max %d %g type %d\n", n, out[0].n, max.type);
    printf("global %g\n", cc_get_global("math.huge").n > 1e300 ? 1.0 : 0.0);
    cc_release(t);
    cc_release(out[0]);
}

int main(void) {
    terminal();
    system_info();
    events();
    redstone();
    peripherals();
    network();
    turtles();
    files();
    others();
    lua();
    return 0;
}
