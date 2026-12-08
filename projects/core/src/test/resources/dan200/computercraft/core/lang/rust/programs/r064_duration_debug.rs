use std::time::Duration;
fn main() {
    let ds = [Duration::from_millis(1500), Duration::from_millis(250), Duration::from_micros(1500), Duration::from_nanos(7),
              Duration::new(2, 0), Duration::new(1, 5), Duration::from_secs(0), Duration::from_millis(1999), Duration::from_micros(999_999)];
    for d in ds.iter() {
        println!("{:?} {:.2?} {:.0?} {:>10?}|", d, d, d, d);
        println!("{:.3?} {:.1?}", d, d);
    }
    println!("{:?}", Duration::from_millis(100) * 3);
}
