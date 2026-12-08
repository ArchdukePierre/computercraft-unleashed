fn main() {
    let x = 5;
    let x = x + 1;
    {
        let x = x * 2;
        println!("inner {}", x);
    }
    println!("outer {}", x);
    let s = "42";
    let s: i32 = s.parse().unwrap();
    let s = s * 2;
    println!("{}", s);
    let v = vec![1, 2, 3];
    let total = {
        let mut t = 0;
        for i in &v { t += i; }
        t
    };
    println!("{}", total);
    let label = if total > 5 { "big" } else { "small" };
    println!("{}", label);
    let result = 'search: {
        for (i, &x) in v.iter().enumerate() {
            if x == 2 { break 'search Some(i); }
        }
        None
    };
    println!("{:?}", result);
    let mut count = 0;
    let value = loop {
        count += 3;
        if count > 10 { break count * 2; }
    };
    println!("{}", value);
    let (a, mut b) = (1, 2);
    b += a;
    println!("{} {}", a, b);
    let [first, second, ..] = [10, 20, 30, 40];
    println!("{} {}", first, second);
    let t = (1, (2.5, 'z'), "s");
    let (_, (f, c), _) = t;
    println!("{} {}", f, c);
    let n = 7;
    let parity = match n % 2 { 0 => "even", _ => "odd" };
    println!("{}", parity);
    let mut i = 10;
    while i > 0 {
        i -= 3;
        if i == 4 { continue; }
        print!("{} ", i);
    }
    println!();
    let nested: Vec<Vec<i32>> = (1..4).map(|i| (0..i).collect()).collect();
    println!("{:?}", nested);
    let x = 5u8;
    let y = x as char;
    let z = 'A' as u8 + 2;
    println!("{:?} {}", y, z as char);
}
