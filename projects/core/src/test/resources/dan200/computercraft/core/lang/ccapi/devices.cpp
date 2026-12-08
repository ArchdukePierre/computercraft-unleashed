#include <cc>
#include <cstdio>
#include <iostream>

int main() {
    auto mon = cc::monitor::find();
    if (!mon) return 1;
    auto [w, h] = mon->get_size();
    std::cout << mon->name() << " " << w << " " << h << "\n";
    std::cout << cc::monitor::find_all().size() << " " << cc::monitor::wrap("left").has_value() << " "
              << cc::monitor::wrap("right")->name() << "\n";
    mon->set_text_scale(0.5);
    std::cout << mon->get_text_scale() << "\n";
    mon->clear();
    mon->write("hi");
    mon->write_at(2, 3, "there", cc::colors::white, cc::colors::black);
    mon->write_at(1, 1, "keep");
    mon->blit("ab", "01", "ff");
    auto pos = mon->get_cursor_pos();
    std::cout << pos.first << " " << pos.second << " " << mon->is_colour() << " " << mon->is_color() << "\n";
    std::printf("%06x\n", mon->get_palette_colour(cc::colors::red));
    mon->set_palette_color(cc::colors::red, 0xFF0000);
    auto size = mon->call("getSize");
    std::cout << size.size() << " " << size[1].integer() << "\n";

    std::cout << cc::printer::wrap("right").has_value() << "\n";
    auto p = cc::printer::wrap("left");
    auto page = p->get_page_size();
    std::cout << page.first << " " << page.second << " " << p->new_page() << " " << p->get_ink_level() << "\n";
    p->set_page_title("Menu");
    p->set_page_title();

    auto chest = cc::inventory::find();
    std::cout << chest->name() << " " << chest->size() << " " << cc::inventory::find_all().size() << "\n";
    for (auto& it : chest->list()) std::cout << "slot " << it.slot << " " << it.name << " " << it.count << "\n";
    if (auto d = chest->get_item_detail(3)) std::cout << d->name << " " << d->count << " " << d->detail["displayName"].string() << "\n";
    std::cout << chest->get_item_detail(2).has_value() << "\n";
    std::cout << chest->push_items("left", 1, 8, 2) << "\n";

    for (auto& f : cc::fluid_storage::find()->tanks()) std::cout << f.name << " " << f.amount << "\n";
    auto stats = cc::quantum_relay::find()->get_stats();
    std::cout << stats["toWireless"].integer() << " " << stats["enabled"].boolean() << "\n";

    auto modem = cc::modem::find();
    modem->transmit(5, 6, "hello");
    auto remote = modem->call_remote("chest_0", "size");
    std::cout << remote.size() << " " << remote[0].string() << " " << remote[1].integer() << "\n";
    for (auto& n : modem->get_names_remote()) std::cout << n << " ";
    std::cout << "\n";

    std::cout << cc::speaker::find()->play_note("harp", 1) << "\n";
    std::cout << cc::holoprojector::find().has_value() << "\n";

    auto computer = cc::computer::find();
    std::cout << computer->name() << " " << computer->get_id() << " " << computer->get_label().value_or("?") << "\n";
    computer->turn_on();

    for (int i = 0; i < 6; i++) {
        cc::event ev = cc::pull_event();
        if (ev.name == "monitor_touch") std::cout << "touch " << ev.side << " " << ev.x << " " << ev.y << "\n";
        else if (ev.name == "key") std::cout << "key " << ev.key << " " << ev.held << "\n";
        else if (ev.name == "char") std::cout << "char " << ev.ch << "\n";
        else if (ev.name == "modem_message")
            std::cout << "modem " << ev.side << " " << ev.channel << " " << ev.reply_channel << " " << ev.message.string()
                      << " " << ev.distance.value_or(-1) << "\n";
        else if (ev.name == "peripheral_detach") std::cout << "detach " << ev.side << "\n";
        else std::cout << ev.name << " " << ev.values.size() << " " << ev.integer(0) << " " << ev.string(1) << "\n";
    }
    cc::event click = cc::os::pull_event();
    std::cout << "click " << click.button << " " << click.x << " " << click.y << " " << click.number(1) << "\n";
    cc::event task = cc::pull_event();
    std::cout << "task " << task.id << " " << task.success << " " << task.values.size() << " " << task.values[0].string() << "\n";
    std::cout << cc::pull_event_raw().name << "\n";
    return 0;
}
