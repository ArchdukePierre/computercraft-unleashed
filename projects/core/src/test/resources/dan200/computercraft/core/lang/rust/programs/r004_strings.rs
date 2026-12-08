fn main() {
    let mut s = String::from("Hello");
    s.push_str(", world");
    s.push('!');
    println!("{} ({} bytes)", s, s.len());
    let upper = s.to_uppercase();
    println!("{}", upper);
    println!("{}", s.to_lowercase());
    println!("{}", s.replace("world", "Rust"));
    println!("{}", s.contains("world"));
    println!("{:?}", s.find(','));
    println!("{}", &s[0..5]);
    let words: Vec<&str> = "the quick  brown fox".split_whitespace().collect();
    println!("{:?}", words);
    let parts: Vec<&str> = "a,b,,c".split(',').collect();
    println!("{:?}", parts);
    let trimmed = "   padded   ".trim();
    println!("[{}]", trimmed);
    let n: i32 = "42".parse().unwrap();
    let bad: Result<i32, _> = "4x2".parse::<i32>();
    println!("{} {:?}", n + 1, bad.is_err());
    let reversed: String = "stressed".chars().rev().collect();
    println!("{}", reversed);
    let count = "mississippi".matches("ss").count();
    println!("{}", count);
    let caps: String = "hello world"
        .split(' ')
        .map(|w| {
            let mut c = w.chars();
            match c.next() {
                Some(first) => first.to_uppercase().collect::<String>() + c.as_str(),
                None => String::new(),
            }
        })
        .collect::<Vec<String>>()
        .join(" ");
    println!("{}", caps);
    let mut owned = String::new();
    for (i, ch) in "abc".chars().enumerate() {
        owned += &format!("{}{}", ch, i);
    }
    println!("{}", owned);
    println!("{}", "ab".repeat(3));
    println!("{:?}", "key=value".split_once('='));
    println!("{}", "Hello".starts_with("He") && "Hello".ends_with("lo"));
    let line = "  x  ";
    println!("[{}] [{}]", line.trim_start(), line.trim_end());
    println!("{}", 'a' as u32 + 1);
    println!("{}", (b'a' + 2) as char);
    println!("{}", "héllo".chars().count());
}
