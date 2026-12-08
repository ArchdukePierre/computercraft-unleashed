#[derive(Debug)]
enum Msg {
    Quit,
    Move { x: i32, y: i32 },
    Write(String),
    Color(u8, u8, u8),
}

fn classify(n: i32) -> &'static str {
    match n {
        i32::MIN..=-1 => "negative",
        0 => "zero",
        1 | 2 | 3 => "small",
        x if x % 2 == 0 => "even",
        _ => "odd",
    }
}

fn slice_info(v: &[i32]) -> String {
    match v {
        [] => "empty".to_string(),
        [x] => format!("one: {}", x),
        [first, .., last] if first == last => format!("same ends {}", first),
        [first, rest @ ..] => format!("first {} then {} more", first, rest.len()),
    }
}

fn main() {
    let msgs = vec![
        Msg::Move { x: 3, y: -1 },
        Msg::Write("hello".to_string()),
        Msg::Color(255, 128, 0),
        Msg::Quit,
    ];
    for m in &msgs {
        match m {
            Msg::Quit => println!("quit"),
            Msg::Move { x, y: 0 } => println!("horizontal {}", x),
            Msg::Move { x, y } => println!("move {} {}", x, y),
            Msg::Write(s) if s.len() > 3 => println!("long text {}", s),
            Msg::Write(s) => println!("text {}", s),
            Msg::Color(r, g, b) => println!("#{:02x}{:02X}{:02x}", r, g, b),
        }
    }
    for n in [-5, 0, 2, 10, 11] {
        println!("{} is {}", n, classify(n));
    }
    for v in [vec![], vec![7], vec![1, 2, 1], vec![1, 2, 3]] {
        println!("{}", slice_info(&v));
    }
    let point = (3, -3);
    match point {
        (0, 0) => println!("origin"),
        (x, y) if x == -y => println!("anti-diagonal {}", x),
        _ => println!("other"),
    }
    let n = 42;
    let msg = match n {
        e @ 1..=9 => format!("digit {}", e),
        e @ (10 | 20 | 30) => format!("round {}", e),
        e => format!("big {}", e),
    };
    println!("{}", msg);
    let opt: Option<Option<i32>> = Some(None);
    if let Some(None) = opt {
        println!("some none");
    }
    let pair = Some((1, "x"));
    if let Some((1, s)) = pair {
        println!("got {}", s);
    }
    let v = vec![(1, 'a'), (2, 'b')];
    for &(n, c) in &v {
        print!("{}{} ", c, n);
    }
    println!();
    let Some(val) = "17".parse::<i32>().ok() else {
        panic!("no");
    };
    println!("val {}", val);
    let c = 'k';
    let kind = match c {
        'a' | 'e' | 'i' | 'o' | 'u' => "vowel",
        'a'..='z' => "consonant",
        _ => "other",
    };
    println!("{}", kind);
    let arr = [1, 2, 3, 4, 5];
    let [a, b, rest @ ..] = arr;
    println!("{} {} {:?}", a, b, rest);
    let s = String::from("text");
    match s.as_str() {
        "text" => println!("matched str"),
        _ => println!("no"),
    }
    let r: Result<i32, String> = Err("boom".into());
    match &r {
        Ok(v) if *v > 0 => println!("pos"),
        Ok(_) => println!("nonpos"),
        Err(e) => println!("err {}", e),
    }
    println!("{}", matches!(msgs[0], Msg::Move { .. }));
    let x = 5u8;
    println!("{}", match x { 0..=4 => "low", 5..=u8::MAX => "high" });
}
