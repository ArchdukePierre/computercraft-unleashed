#[derive(Debug, Default, Clone, PartialEq)]
struct Config {
    name: String,
    level: u8,
    tags: Vec<String>,
    ratio: f64,
    nested: Option<Box<Config>>,
}

fn main() {
    let pi = 3.14159265;
    println!("{:.2} {:.0} {:8.3}|{:<8.1}|{:^9.2}|", pi, pi, pi, pi, pi);
    println!("{:5}|{:<5}|{:^5}|{:>5}|{:05}|{:+}", 42, 42, 42, 42, 42, 42);
    println!("{:x} {:X} {:o} {:b} {:#x} {:#b} {:08b}", 255, 255, 8, 5, 255, 5, 5);
    println!("{:*^11}|{:-<6}|{:>6}", "mid", "ab", "r");
    println!("{:?} {:?} {:?}", "quote\"d", 'c', '\n');
    println!("{} {} {}", 1.0, 1.5e10, 0.1 + 0.2);
    println!("{:?} {:?} {:?}", 1.0, 1e21, 1e-7);
    println!("{} {}", f64::MAX, f64::MIN_POSITIVE);
    println!("{} {} {}", f64::NAN, f64::INFINITY, -f64::INFINITY);
    println!("{} {}", 100000000.0f32, 0.1f32 + 0.2f32);
    println!("{:e} {:E}", 1234.5, 0.00012);
    let width = 7;
    let prec = 2;
    println!("[{:width$.prec$}] [{:>1$}] [{:.*}]", 2.71828, 5, 3, 1.23456);
    let name = "Ann";
    let age = 30;
    println!("{name} is {age} years old, {0} {0}", name);
    let c = Config { name: "main".into(), level: 3, tags: vec!["a".into(), "b".into()], ratio: 0.5, nested: Some(Box::new(Config::default())) };
    println!("{:?}", c);
    println!("{:#?}", c);
    let d = Config::default();
    println!("{:?} {}", d, d == Config::default());
    let t = (1, "two", [3, 4], Some(5u8), ());
    println!("{:?}", t);
    println!("{:#?}", (1, vec![(2, 'x')]));
    println!("{:>10?}|{:<12?}|", Some(1), vec![1, 2]);
    let s = format!("{:>4}{:>4}", 1, 22);
    println!("{}|{}", s, s.len());
    eprintln!("this goes to stderr");
    print!("no newline, ");
    println!("then newline");
    println!("{{literal braces}} {}", '{');
    println!("{:?}", "tab\there");
    println!("{:?}", "üñí");
    println!("{:5}|{:<3}|", 'x', true);
    println!("{:.3}", 1.0f64 / 3.0);
    println!("{}", 255u8 as i8);
    println!("{}", -1i32 as u32);
    println!("{}", 3.99f64 as i32);
    println!("{}", -3.99f64 as i32);
    println!("{}", 300i32 as u8);
    println!("{}", u64::MAX);
    println!("{} {}", i32::MIN, i64::MAX);
}
