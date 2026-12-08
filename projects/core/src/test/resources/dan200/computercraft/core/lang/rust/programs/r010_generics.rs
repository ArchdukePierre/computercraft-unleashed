use std::fmt::Display;

#[derive(Debug)]
struct Stack<T> {
    items: Vec<T>,
}

impl<T: Clone + Display> Stack<T> {
    fn new() -> Self {
        Stack { items: Vec::new() }
    }
    fn push(&mut self, v: T) {
        self.items.push(v);
    }
    fn pop(&mut self) -> Option<T> {
        self.items.pop()
    }
    fn peek(&self) -> Option<&T> {
        self.items.last()
    }
    fn len(&self) -> usize {
        self.items.len()
    }
    fn show(&self) -> String {
        self.items.iter().map(|x| x.to_string()).collect::<Vec<_>>().join(",")
    }
}

fn largest<T: PartialOrd + Copy>(list: &[T]) -> T {
    let mut m = list[0];
    for &x in list {
        if x > m {
            m = x;
        }
    }
    m
}

fn pair_up<A, B>(a: A, b: B) -> (A, B) {
    (a, b)
}

fn print_all<T>(items: &[T])
where
    T: Display,
{
    for i in items {
        print!("<{}>", i);
    }
    println!();
}

fn main() {
    let mut s: Stack<i32> = Stack::new();
    for i in 1..=4 {
        s.push(i * i);
    }
    println!("{} len {}", s.show(), s.len());
    println!("{:?} {:?}", s.pop(), s.peek());
    let mut names = Stack::new();
    names.push(String::from("a"));
    names.push(String::from("b"));
    println!("{}", names.show());
    println!("{}", largest(&[3, 9, 2]));
    println!("{}", largest(&[1.5, 0.2]));
    println!("{}", largest(&['x', 'b', 'z']));
    println!("{:?}", pair_up(1, "one"));
    print_all(&["p", "q"]);
    print_all(&[1.5, 2.25]);
    println!("{:?}", s);
}
