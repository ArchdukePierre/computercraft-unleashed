fn info(v: &[i32]) -> String {
    match v {
        [] => "empty".to_string(),
        [x] => format!("one {}", x),
        [first, .., last] if first == last => format!("same {}", first),
        [first, rest @ ..] => format!("first {} more {}", first, rest.len()),
    }
}

fn sum(v: &[i32]) -> i32 {
    match v {
        [] => 0,
        [head, tail @ ..] => head + sum(tail),
    }
}

fn pairs(v: &[(i32, i32)]) -> i32 {
    match v {
        [(a, b), rest @ ..] => a * b + pairs(rest),
        [] => 0,
    }
}

fn arr(a: [i32; 3]) -> &'static str {
    match a {
        [0, _, _] => "starts with zero",
        [_, 0, _] => "zero in the middle",
        [.., 0] => "ends with zero",
        [_, _, _] => "no zero",
    }
}

fn last_two(v: &[char]) -> String {
    match v {
        [.., a, b] => format!("{}{}", a, b),
        [a] => a.to_string(),
        [] => String::new(),
    }
}

fn words(v: Vec<&str>) -> String {
    match v.as_slice() {
        ["hello", name] => format!("greeting {}", name),
        [cmd, args @ ..] => format!("{} with {} args", cmd, args.len()),
        [] => "nothing".to_string(),
    }
}

fn main() {
    for v in [vec![], vec![7], vec![1, 2, 1], vec![1, 2, 3]] {
        println!("{} {}", info(&v), sum(&v));
    }
    println!("{}", pairs(&[(1, 2), (3, 4)]));
    for a in [[0, 1, 2], [1, 0, 2], [1, 2, 0], [1, 2, 3]] {
        println!("{}", arr(a));
    }
    println!("{} {} {:?}", last_two(&['a', 'b', 'c']), last_two(&['z']), last_two(&[]));
    println!("{}", words(vec!["hello", "bob"]));
    println!("{}", words(vec!["ls", "-l", "x"]));
    println!("{}", words(vec![]));
    let v = [1, 2, 3, 4, 5];
    if let [a, b, ..] = v {
        println!("{} {}", a, b);
    }
    if let [.., y, z] = &v[..] {
        println!("{} {}", y, z);
    }
    match &v[1..3] {
        [x, y] => println!("two {} {}", x, y),
        _ => println!("other"),
    }
}
