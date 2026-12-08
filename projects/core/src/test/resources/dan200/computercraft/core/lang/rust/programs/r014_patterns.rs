#[derive(Debug)]
enum Expr {
    Num(i64),
    Add(Box<Expr>, Box<Expr>),
    Mul(Box<Expr>, Box<Expr>),
    Neg(Box<Expr>),
}

fn eval(e: &Expr) -> i64 {
    match e {
        Expr::Num(n) => *n,
        Expr::Add(a, b) => eval(a) + eval(b),
        Expr::Mul(a, b) => eval(a) * eval(b),
        Expr::Neg(inner) => -eval(inner),
    }
}

fn show(e: &Expr) -> String {
    match e {
        Expr::Num(n) if *n < 0 => format!("({})", n),
        Expr::Num(n) => n.to_string(),
        Expr::Add(a, b) => format!("({} + {})", show(a), show(b)),
        Expr::Mul(a, b) => format!("{} * {}", show(a), show(b)),
        Expr::Neg(x) => format!("-{}", show(x)),
    }
}

fn classify(v: &[i32]) -> &'static str {
    match v {
        [] => "empty",
        [x] if *x == 0 => "single zero",
        [_] => "single",
        [first, .., last] if first == last => "bookends",
        [_, rest @ ..] if rest.len() > 2 => "long",
        _ => "other",
    }
}

fn main() {
    let e = Expr::Add(
        Box::new(Expr::Num(2)),
        Box::new(Expr::Mul(Box::new(Expr::Num(3)), Box::new(Expr::Neg(Box::new(Expr::Num(-4)))))),
    );
    println!("{} = {}", show(&e), eval(&e));
    for v in [vec![], vec![0], vec![5], vec![1, 2, 1], vec![1, 2, 3, 4], vec![1, 2]] {
        println!("{:?} -> {}", v, classify(&v));
    }
    let point = (3, -2);
    match point {
        (0, 0) => println!("origin"),
        (x, 0) | (0, x) => println!("axis {}", x),
        (x, y) if x > 0 && y < 0 => println!("quadrant 4: {} {}", x, y),
        _ => println!("elsewhere"),
    }
    let n = 42;
    let desc = match n {
        1 | 2 | 3 => "small",
        4..=9 => "medium",
        x @ 10..=99 if x % 2 == 0 => "even two-digit",
        _ => "big",
    };
    println!("{}", desc);
    let opt = Some((1, "x"));
    if let Some((num, s)) = opt {
        println!("{} {}", num, s);
    }
    let mut stack = vec![1, 2, 3];
    while let Some(top) = stack.pop() {
        print!("{} ", top);
    }
    println!();
    let v = vec![(1, 'a'), (2, 'b')];
    for &(n, c) in &v {
        print!("{}{} ", c, n);
    }
    println!();
    let msg = Some("hello");
    let Some(m) = msg else { panic!("none") };
    println!("{}", m);
    let ch = 'k';
    println!("{}", matches!(ch, 'a'..='m'));
    struct P { x: i32, y: i32, z: i32 }
    let p = P { x: 1, y: 2, z: 3 };
    let P { x, .. } = p;
    println!("{} {}", x, p.y + p.z);
    let r = &Some(5);
    if let Some(v) = r {
        println!("ref {}", v + 1);
    }
    let nested = Some(Some(3));
    match nested {
        Some(Some(x)) => println!("inner {}", x),
        Some(None) => println!("some none"),
        None => println!("none"),
    }
}
