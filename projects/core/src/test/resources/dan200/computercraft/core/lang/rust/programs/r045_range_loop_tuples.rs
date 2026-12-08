fn main() {
    let mut n = 0;
    for dr in -1..=1 {
        for dc in -1..=1 {
            if (dr, dc) != (0, 0) { n += 1; }
            let t = (dr, dc);
            if t == (1, 1) { n += 10; }
        }
    }
    for (i, x) in (0..3).enumerate() { if (i, x) == (2, 2) { n += 100; } }
    let pairs: Vec<(i32, i32)> = (0..3).flat_map(|a| (0..2).map(move |b| (a, b))).collect();
    for p in &pairs { if *p == (1, 1) { n += 1000; } }
    for x in [1, 2, 3] { if Some(x) == Some(2) { n += 10000; } }
    println!("{} {:?}", n, pairs);
}
