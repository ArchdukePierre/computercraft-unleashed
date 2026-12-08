use cc::{ArController, FusionReactor};

fn main() {
    let reactor = FusionReactor::find().expect("no reactor");
    let ar = ArController::find().expect("no AR controller");
    let (ok, why) = reactor.ignite();
    if !ok {
        println!("{:?}", why);
        return;
    }
    let label = ar.add_text(10.0, 10.0, "Reactor", Some(0xFF8800), None);
    let bar = ar.add_bar(10.0, 22.0, 120.0, 6.0, 0.0, None, None);
    loop {
        let field = reactor.required_field() + 0.08;
        reactor.set_field_strength(if field > 1.0 { 1.0 } else { field });
        reactor.set_heating(if reactor.temperature() < 140.0 { 1.0 } else { 0.0 });
        reactor.set_injection_rate(if reactor.density() < 0.55 { 1.0 } else { 0.3 });
        ar.set_text(label, &format!("Reactor {:.0} FE/t", reactor.net_output()));
        ar.set_value(bar, reactor.stability());
        cc::os::sleep(0.5);
    }
}
