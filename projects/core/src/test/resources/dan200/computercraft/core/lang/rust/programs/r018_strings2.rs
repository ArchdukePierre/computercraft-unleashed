fn caesar(s: &str, k: u8) -> String {
    s.chars()
        .map(|c| {
            if c.is_ascii_lowercase() {
                (((c as u8 - b'a' + k) % 26) + b'a') as char
            } else if c.is_ascii_uppercase() {
                (((c as u8 - b'A' + k) % 26) + b'A') as char
            } else {
                c
            }
        })
        .collect()
}

fn is_palindrome(s: &str) -> bool {
    let clean: Vec<char> = s.chars().filter(|c| c.is_alphanumeric()).map(|c| c.to_ascii_lowercase()).collect();
    clean.iter().eq(clean.iter().rev())
}

fn word_freq(s: &str) -> Vec<(String, usize)> {
    let mut m = std::collections::BTreeMap::new();
    for w in s.split(|c: char| !c.is_alphabetic()).filter(|w| !w.is_empty()) {
        *m.entry(w.to_lowercase()).or_insert(0) += 1;
    }
    let mut v: Vec<(String, usize)> = m.into_iter().collect();
    v.sort_by(|a, b| b.1.cmp(&a.1).then(a.0.cmp(&b.0)));
    v
}

fn main() {
    println!("{}", caesar("Hello, World!", 3));
    println!("{}", caesar(&caesar("abcxyz", 13), 13));
    println!("{} {}", is_palindrome("A man, a plan, a canal: Panama"), is_palindrome("hello"));
    println!("{:?}", word_freq("The cat and the hat. THE end, and fin."));
    let s = "Hello World";
    let rev_words: Vec<&str> = s.split_whitespace().rev().collect();
    println!("{}", rev_words.join(" "));
    let acronym: String = "portable network graphics".split(' ').map(|w| w.chars().next().unwrap().to_ascii_uppercase()).collect();
    println!("{}", acronym);
    let mut chars: Vec<char> = "hello".chars().collect();
    chars.sort();
    chars.dedup();
    println!("{:?}", chars);
    let csv = "name,age\nann,30\nbob,25";
    for (i, line) in csv.lines().enumerate().skip(1) {
        let fields: Vec<&str> = line.split(',').collect();
        println!("{} {} {}", i, fields[0], fields[1].parse::<u32>().unwrap() + 1);
    }
    let padded = format!("{:0>5}", "42");
    println!("{}", padded);
    let title: String = "rust is fun".split(' ').map(|w| {
        let mut cs = w.chars();
        match cs.next() {
            Some(f) => f.to_uppercase().chain(cs).collect::<String>(),
            None => String::new(),
        }
    }).collect::<Vec<_>>().join(" ");
    println!("{}", title);
    let bytes = "AZ".as_bytes();
    println!("{:?} {}", bytes, bytes[1] - bytes[0]);
    let st = String::from_utf8(vec![82, 117, 115, 116]).unwrap();
    println!("{}", st);
    let num_str = "  -17  ";
    let n: i32 = num_str.trim().parse().expect("number");
    println!("{}", n * 2);
    let mut s2 = String::with_capacity(10);
    for i in 0..3 {
        s2.push_str(&i.to_string());
        s2 += "-";
    }
    s2.pop();
    println!("{} {}", s2, s2.len());
    s2.insert(0, '[');
    s2.insert_str(s2.len(), "]");
    println!("{}", s2);
    println!("{}", s2.replacen("-", "+", 1));
    println!("{:?}", "a1b22c333".split(char::is_numeric).filter(|s| !s.is_empty()).collect::<Vec<_>>());
    println!("{:?}", "one two  three".splitn(2, ' ').collect::<Vec<_>>());
    println!("{:?}", "x=1;y=2;".split_terminator(';').collect::<Vec<_>>());
    println!("{:?} {:?}", "hello".char_indices().nth(1), "hello".rfind('l'));
    println!("{}", "Grüße".to_uppercase());
    println!("{}", "ABC".to_lowercase() + &"def".to_uppercase());
    println!("{:?}", "  a b  ".trim_matches(' '));
    println!("{:?}", "xxabcxx".trim_start_matches('x'));
    println!("{:?}", "prefix-body".strip_prefix("prefix-"));
    println!("{}", "abc".chars().rev().collect::<String>());
    println!("{}", 'Z' as u8 as char);
    println!("{:?}", "Hello".chars().map(|c| c.is_uppercase()).collect::<Vec<_>>());
    println!("{:?}", char::from_digit(7, 10));
    println!("{:?}", '9'.to_digit(10));
    println!("{}", std::char::from_u32(0x41).unwrap());
    println!("{}", "repeat".len() * 2);
    let comparison = "apple" < "banana";
    println!("{}", comparison);
}
