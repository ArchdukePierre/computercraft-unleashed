fn c_to_f(c: f64) -> f64 {
    c * 9.0 / 5.0 + 32.0
}

fn main() {
    println!("{:>8} {:>8}", "Celsius", "Fahr");
    println!("{}", "-".repeat(17));
    let mut c = -40.0;
    while c <= 100.0 {
        println!("{:>8.1} {:>8.1}", c, c_to_f(c));
        c += 12.5;
    }
    for f in [0.0f64, 32.0, 98.6, 212.0] {
        let c = (f - 32.0) * 5.0 / 9.0;
        println!("{f}F = {c:.3}C = {:e}", c);
    }
    println!("{:?} {:?} {:?}", 1.0f64, 0.1 + 0.2, 1e21);
    println!("{} {} {}", 1.0f64, 0.1 + 0.2, 1e21);
    println!("{} {} {}", f64::NAN, f64::INFINITY, -f64::INFINITY);
    println!("{:.2} {:.2} {:.0} {:.0} {:.0}", 2.675, 1.005, 0.5, 1.5, 2.5);
    println!("{} {}", 1e15, 1e16);
    println!("{:?} {:?}", 1e15, 1e16);
    println!("{} {:?} {}", 0.000001, 0.0000001, 123456789.123456789);
    println!("{} {}", f64::MAX, f64::MIN_POSITIVE);
    println!("{} {}", 1.0f32 / 3.0, 0.1f32 + 0.2f32);
    println!("{:?} {}", 16777217.0f32, 3.14159f32);
}
