use cc::{Event, Inventory, Monitor};
use cc::monitor;
use cc::printer::Printer;

fn main() {
    let mon = Monitor::find().unwrap();
    println!("{} {:?}", mon.name(), mon.size());
    println!("{}", monitor::find_all().len());
    mon.set_text_scale(0.5);
    mon.write_at(2, 3, "hi", cc::colours::WHITE, cc::colours::BLACK);
    println!("{:06x}", mon.palette_colour(cc::colours::RED));
    println!("{}", mon.is_colour());

    println!("{}", Printer::wrap("right").is_none());
    let printer = Printer::wrap("left").unwrap();
    println!("{:?}", printer.page_size());
    printer.set_page_title(Some("Menu"));

    let chest = Inventory::find().unwrap();
    for s in chest.list() {
        println!("slot {} {} x{}", s.slot, s.name, s.count);
    }
    println!("{:?}", chest.item_detail(3));
    println!("{:?}", chest.item_detail(2));
    println!("{}", chest.push_items("left", 1, None, Some(2)));

    let tank = cc::FluidStorage::find().unwrap();
    println!("{:?}", tank.tanks());

    let relay = cc::QuantumRelay::find().unwrap();
    println!("{:?}", relay.stats());

    let modem = cc::Modem::find().unwrap();
    modem.transmit(5, 6, cc::Value::from("hello"));
    println!("{:?}", modem.call_remote("chest_0", "size", Vec::new()));

    let speaker = cc::Speaker::find().unwrap();
    println!("{}", speaker.play_note("harp", Some(1.0), None));
    println!("{}", cc::Holoprojector::find().is_none());

    for _ in 0..6 {
        let e = cc::pull_event();
        match &e {
            Event::MonitorTouch { side, x, y } => println!("touch {} {} {}", side, x, y),
            _ => println!("{} {:?}", e.name(), e),
        }
    }
    println!("{:?}", cc::pull_event_raw());
}
