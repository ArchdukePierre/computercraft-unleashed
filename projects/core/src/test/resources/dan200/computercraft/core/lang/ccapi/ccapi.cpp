#include <cc>
#include <iostream>
#include <string>
#include <vector>

int main() {
    auto [w, h] = cc::term::get_size();
    std::cout << "size " << w << ' ' << h << '\n';
    cc::term::set_cursor_pos(2, 5);
    auto pos = cc::term::get_cursor_pos();
    std::cout << "cursor " << pos.first << ' ' << pos.second << '\n';
    std::cout << "before ";
    cc::term::write("direct");
    std::cout << std::endl;
    cc::term::set_text_color(cc::colors::red);
    cc::term::set_background_color(cc::colors::black);
    std::cout << "colors " << cc::term::get_text_color() << ' ' << cc::term::get_background_color() << ' '
              << cc::term::is_color() << '\n';
    cc::term::blit("hi", "e0", "ff");
    cc::term::clear();
    cc::term::clear_line();
    cc::term::scroll(1);
    cc::term::set_cursor_blink(false);
    std::cout << "blink " << std::boolalpha << cc::term::get_cursor_blink() << std::noboolalpha << '\n';
    cc::term::set_palette_color(cc::colors::blue, 0, 0, 1);

    std::cout << "id " << cc::os::get_computer_id() << '\n';
    std::cout << "label " << cc::os::get_computer_label().has_value() << '\n';
    cc::os::set_computer_label("miner");
    std::cout << "label " << cc::os::get_computer_label().value_or("none") << '\n';
    std::cout << "clock " << cc::os::clock() << " time " << cc::os::time() << " day " << cc::os::day() << " epoch "
              << cc::os::epoch() << '\n';
    int t = cc::os::start_timer(2);
    cc::os::cancel_timer(t);
    cc::os::cancel_alarm(cc::os::set_alarm(7));
    std::cout << "version " << cc::os::version() << '\n';
    cc::os::sleep(0.25);

    cc::os::queue_event("custom");
    auto e = cc::os::pull_event();
    std::cout << "event " << e.name << ' ' << e.args.size() << '\n';
    cc::lua_call("os.queueEvent", {cc::value::of("key"), cc::value::of(28.0), cc::value::of(true)});
    cc::lua_call("os.queueEvent", {cc::value::of("char"), cc::value::of("z")});
    e = cc::os::pull_event("char");
    std::cout << e.name << ' ' << e.string(0) << '\n';
    e = cc::os::pull_event("key");
    std::cout << e.name << ' ' << e.integer(0) << ' ' << e.boolean(1) << ' ' << cc::keys::get_name(e.integer(0))
              << " [" << cc::keys::get_name(2) << "] " << e.number(5) << '\n';

    cc::redstone::set_output("front", true);
    std::cout << "redstone " << cc::redstone::get_output("front") << cc::redstone::get_input("back")
              << cc::redstone::get_analog_input("back") << ' ' << cc::redstone::get_analog_output("x") << ' '
              << cc::redstone::test_bundled_input("back", cc::colors::orange) << '\n';
    cc::redstone::set_analog_output("front", 3);
    cc::redstone::set_bundled_output("front", cc::colors::lime);
    std::cout << cc::redstone::get_bundled_output("front") << ' ' << cc::redstone::get_bundled_input("front") << '\n';

    std::cout << "present " << cc::peripheral::is_present("left") << ' ' << cc::peripheral::get_type("left").value_or("?")
              << ' ' << cc::peripheral::get_type("top").has_value() << '\n';
    for (const auto& n : cc::peripheral::get_names()) std::cout << "name " << n << '\n';
    cc::value modem = cc::peripheral::wrap("left");
    auto r = modem.call("isWireless");
    std::cout << "wireless " << r.size() << ' ' << r[0].boolean() << '\n';
    modem.call("transmit", {cc::value::of(1.0), cc::value::of(2.0), cc::value::of(std::string("msg"))});
    std::cout << "find " << cc::peripheral::find("modem").is_nil() << cc::peripheral::find("printer").is_nil() << '\n';

    cc::rednet::open("left");
    std::cout << "open " << cc::rednet::is_open("left") << '\n';
    cc::rednet::send(5, "ping");
    cc::rednet::broadcast("all", "news");
    if (auto m = cc::rednet::receive("chat")) std::cout << "from " << m->first << ' ' << m->second << '\n';
    std::cout << "timeout " << cc::rednet::receive("", 1.0).has_value() << '\n';
    cc::rednet::host("chat", "server");
    std::cout << "lookup " << cc::rednet::lookup("chat", "server") << ' ' << cc::rednet::lookup("chat") << '\n';
    cc::rednet::close("left");

    bool moved = cc::turtle::forward();
    bool back = cc::turtle::back();
    std::cout << "turtle " << moved << back << '\n';
    cc::turtle::up();
    cc::turtle::turn_right();
    cc::turtle::dig();
    cc::turtle::place();
    cc::turtle::select(2);
    std::cout << "slot " << cc::turtle::get_selected_slot() << ' ' << cc::turtle::get_item_count(3) << ' '
              << cc::turtle::get_item_space(3) << ' ' << cc::turtle::get_item_name(1).value_or("") << ' '
              << cc::turtle::get_item_name(2).has_value() << '\n';
    std::cout << "fuel " << cc::turtle::get_fuel_level() << ' ' << cc::turtle::get_fuel_limit() << '\n';
    cc::turtle::refuel();
    cc::turtle::drop(3);
    cc::turtle::suck();
    cc::turtle::transfer_to(5);
    cc::turtle::compare_up();
    cc::turtle::compare_down();
    cc::turtle::attack_up();
    cc::turtle::attack_down();
    cc::turtle::drop_up(2);
    cc::turtle::drop_down(1);
    cc::turtle::suck_up(3);
    cc::turtle::suck_down();
    cc::turtle::equip_left();
    cc::turtle::equip_right();
    std::cout << "craft " << cc::turtle::craft() << " inspect " << cc::turtle::inspect().value_or("air") << ' '
              << cc::turtle::inspect_up().value_or("air") << ' ' << cc::turtle::inspect_down().value_or("air") << '\n';

    std::cout << "fs " << cc::fs::exists("data.txt") << cc::fs::is_dir("rom") << cc::fs::is_read_only("rom")
              << cc::fs::make_dir("logs") << cc::fs::remove("rom") << cc::fs::copy("a", "b") << cc::fs::move("b", "c")
              << ' ' << cc::fs::get_size("data.txt") << ' ' << cc::fs::get_free_space("") << '\n';
    for (const auto& n : cc::fs::list("")) std::cout << "file " << n << '\n';
    std::cout << "missing " << cc::fs::list("data.txt").size() << '\n';

    if (auto p = cc::gps::locate()) std::cout << "gps " << (*p)[0] << ' ' << (*p)[1] << ' ' << (*p)[2] << '\n';
    std::cout << "shell " << cc::shell::run("ls") << cc::shell::run("fail") << ' ' << cc::shell::dir() << '\n';

    auto rep = cc::lua_call("string.rep", {cc::value::of("xy"), cc::value::of(2.0)});
    std::cout << "rep " << rep.size() << ' ' << rep[0].string() << '\n';
    auto pr = cc::lua_call("pair", {cc::value::of(4.0), cc::value::of(5.0)});
    std::cout << "pair " << pr[0].integer() << ' ' << pr[1].number() << '\n';
    auto ev = cc::lua_eval("return { 10, 20, 30, name = 'list' }, 'two'");
    std::cout << "eval " << ev.size() << ' ' << ev[0].length() << ' ' << ev[0][2].integer() << ' '
              << ev[0]["name"].string() << ' ' << ev[1].string() << ' ' << (ev[0].type() == CC_TABLE) << '\n';
    return 0;
}
