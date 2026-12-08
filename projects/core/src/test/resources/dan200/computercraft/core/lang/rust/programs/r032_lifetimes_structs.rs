#[derive(Debug)]
struct Highlight<'a> {
    text: &'a str,
    start: usize,
}

impl<'a> Highlight<'a> {
    fn word(&self) -> &'a str {
        self.text[self.start..].split(' ').next().unwrap_or("")
    }
}

struct Stack<'a, T> {
    items: Vec<&'a T>,
}

impl<'a, T: std::fmt::Display> Stack<'a, T> {
    fn push(&mut self, t: &'a T) { self.items.push(t); }
    fn render(&self) -> String { self.items.iter().map(|t| t.to_string()).collect::<Vec<_>>().join(" > ") }
}

fn longest_line(text: &str) -> &str {
    text.lines().max_by_key(|l| l.len()).unwrap_or("")
}

fn split_pair<'a>(s: &'a str, sep: char) -> (&'a str, &'a str) {
    match s.find(sep) {
        Some(i) => (&s[..i], &s[i + 1..]),
        None => (s, ""),
    }
}

fn main() {
    let novel = String::from("Call me Ishmael. Some years ago...");
    let h = Highlight { text: &novel, start: 8 };
    println!("{:?} -> {}", h, h.word());
    let (a, b, c) = (1, 2, 3);
    let mut st = Stack { items: Vec::new() };
    st.push(&a);
    st.push(&b);
    st.push(&c);
    println!("{}", st.render());
    let text = "short\na much longer line\nmid line";
    println!("{}", longest_line(text));
    println!("{:?}", split_pair("key:value:more", ':'));
    println!("{:?}", split_pair("novalue", ':'));
    let words: Vec<&str> = novel.split(' ').collect();
    let firsts: String = words.iter().filter_map(|w| w.chars().next()).collect();
    println!("{}", firsts);
}
