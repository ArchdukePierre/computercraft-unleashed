fn main() {
    let a = 10;
    let mut b = 3;
    b += 4;
    let c = a * b - 5;
    println!("{} {} {}", a, b, c);
    let x = 7 / 2;
    let y = -7 / 2;
    let z = -7 % 3;
    println!("{} {} {}", x, y, z);
    let f = 7.0 / 2.0;
    println!("{}", f);
    let shadow = 5;
    let shadow = shadow * 2;
    {
        let shadow = shadow + 1;
        println!("inner {}", shadow);
    }
    println!("outer {}", shadow);
    let t = (1, "two", 3.5);
    println!("{} {} {}", t.0, t.1, t.2);
    let (p, q) = (8, 9);
    println!("{}", p + q);
    let big: i64 = 9_000_000_000;
    println!("{}", big * 2);
    let flag = a > 5 && b < 100 || false;
    println!("{}", flag);
    println!("{}", !flag);
}
