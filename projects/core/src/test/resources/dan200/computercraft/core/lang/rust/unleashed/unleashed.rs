use cc::{ArController, Capacitor, Event, FieldGenerator, FusionReactor, ParticleCollider, QuantumLink, QuantumProcessor, SolarPanel};

fn main() {
    let sun = SolarPanel::find().unwrap();
    println!("{} {} {} {} {}", sun.name(), sun.output(), sun.light(), sun.can_see_sky(), sun.energy());

    let cap = Capacitor::find().unwrap();
    println!("{} {:?}", cap.fill(), cap.outputs());
    cap.set_output("front", true);

    let reactor = FusionReactor::find().unwrap();
    println!("{:?}", reactor.ignite());
    reactor.set_heating(0.75);
    println!("{} {}", reactor.temperature(), reactor.energy_capacity());

    let qpu = QuantumProcessor::find().unwrap();
    qpu.h(0);
    qpu.cnot(0, 1);
    println!("{:?}", qpu.probabilities());
    println!("{:?}", qpu.amplitudes());
    println!("{:?}", qpu.run("h 0; cnot 0 1; measure; measure 0"));
    println!("{} {}", qpu.measure_all(), qpu.random(8));

    let link = QuantumLink::find().unwrap();
    println!("{:?}", link.partner());
    println!("{:?}", link.items());
    println!("{:?} {}", link.transfer_items(None), link.send(cc::Value::from("ping")));

    let collider = ParticleCollider::find().unwrap();
    println!("{:?}", collider.is_ring_complete());
    println!("{:?}", collider.last_collision());

    let field = FieldGenerator::find().unwrap();
    field.set_mode("repel");
    println!("{:?}", field.targets());
    println!("{:?}", field.entities());

    let ar = ArController::find().unwrap();
    let id = ar.add_text(10.0, 20.0, "Reactor", Some(0xFF5555), None);
    ar.set_value(id, 0.5);
    ar.move_to(id, 1.0, 2.0);
    println!("{} {:?}", id, ar.size());

    for _ in 0..5 {
        let e = cc::pull_event();
        match &e {
            Event::FusionQuench { side, reason } => println!("quench {} {}", side, reason),
            _ => println!("{} {:?}", e.name(), e),
        }
    }
}
