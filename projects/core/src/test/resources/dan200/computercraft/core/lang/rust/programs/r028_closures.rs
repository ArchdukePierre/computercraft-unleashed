fn compose<A, B, C>(f: impl Fn(A) -> B, g: impl Fn(B) -> C) -> impl Fn(A) -> C {
    move |x| g(f(x))
}

fn apply_n(f: &dyn Fn(i32) -> i32, n: usize, x: i32) -> i32 {
    let mut v = x;
    for _ in 0..n { v = f(v); }
    v
}

fn make_counter() -> impl FnMut() -> u32 {
    let mut count = 0;
    move || { count += 1; count }
}

struct Button {
    label: String,
    on_click: Box<dyn Fn(&str) -> String>,
}

fn sort_desc(v: &mut Vec<i32>) {
    v.sort_by(|a, b| b.cmp(a));
}

fn main() {
    let add1 = |x: i32| x + 1;
    let times2 = |x: i32| x * 2;
    let both = compose(add1, times2);
    println!("{}", both(5));
    println!("{}", apply_n(&|x| x * 3, 4, 1));
    let mut c = make_counter();
    c();
    c();
    println!("{}", c());
    let mut c2 = make_counter();
    println!("{}", c2());
    let b = Button { label: "ok".to_string(), on_click: Box::new(|who| format!("clicked by {}", who)) };
    println!("{}: {}", b.label, (b.on_click)("ann"));
    let mut v = vec![3, 1, 2];
    sort_desc(&mut v);
    println!("{:?}", v);
    let factor = 10;
    let scaled: Vec<i32> = v.iter().map(|x| x * factor).collect();
    println!("{:?}", scaled);
    let mut log = Vec::new();
    let mut record = |s: &str| log.push(s.to_uppercase());
    record("a");
    record("b");
    println!("{:?}", log);
    let fns: Vec<Box<dyn Fn(i32) -> i32>> = vec![Box::new(|x| x + 1), Box::new(|x| x * x), Box::new(move |x| x - factor)];
    println!("{:?}", fns.iter().map(|f| f(7)).collect::<Vec<_>>());
    let name = String::from("closure");
    let greet = move || format!("hello {}", name);
    println!("{}", greet());
    let maybe: Option<&dyn Fn() -> String> = Some(&greet);
    if let Some(f) = maybe { println!("{}", f()); }
    let adders: Vec<_> = (1..=3).map(|n| move |x: i32| x + n).collect();
    println!("{:?}", adders.iter().map(|f| f(10)).collect::<Vec<_>>());
}
