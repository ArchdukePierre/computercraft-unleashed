#[derive(Debug, Clone, Copy, PartialEq, Default, PartialOrd, Eq, Hash, Ord)]
struct Span { start: usize, end: usize }
#[derive(Debug, Clone, Default)]
struct Kw { and: i32, or: i32, not: bool, then: String, elseif: u8, function: f64, local: i64, nil: Option<i32>, repeat: u32, until: u32, goto: char, r#in: i32, r#do: i32, r#while: i32, r#for: i32, r#if: i32, r#else: i32, r#return: i32, r#break: i32, r#true: i32, r#false: i32 }
enum Tok { Range { start: i32, end: i32 }, Other }
fn main() {
    let s = Span { start: 1, end: 5 };
    let mut t = s;
    t.end += 10;
    println!("{:?} {:?} {}", s, t, s == t);
    let Span { start, end } = t;
    println!("{} {}", start, end);
    let u = Span { end: 99, ..s };
    println!("{:?} {:?}", u, Span::default());
    println!("{}", u.end - u.start);
    let k = Kw { and: 1, or: 2, not: true, then: "x".into(), elseif: 3, function: 1.5, local: 7, nil: None, repeat: 4, until: 5, goto: 'g', r#in: 6, r#do: 7, r#while: 8, r#for: 9, r#if: 10, r#else: 11, r#return: 12, r#break: 13, r#true: 14, r#false: 15 };
    let k2 = k.clone();
    println!("{:?}", k2);
    println!("{}", k.and + k.or + k.local as i32 + k.r#in);
    let tok = Tok::Range { start: 2, end: 8 };
    if let Tok::Range { start, end } = tok { println!("{}..{}", start, end); }
    let mut spans = vec![Span { start: 3, end: 4 }, Span { start: 1, end: 2 }];
    spans.sort();
    println!("{:?}", spans);
    let mut set = std::collections::HashSet::new();
    set.insert(s);
    println!("{}", set.contains(&Span { start: 1, end: 5 }));
    let end = 5;
    let local = end * 2;
    let function = |nil: i32| nil + local;
    println!("{}", function(end));
}
