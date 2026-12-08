use std::collections::HashMap;
use std::fmt::Display;

fn largest<T: PartialOrd + Copy>(list: &[T]) -> T {
    let mut largest = list[0];
    for &item in list {
        if item > largest {
            largest = item;
        }
    }
    largest
}

#[derive(Debug)]
struct Pair<T> {
    a: T,
    b: T,
}

impl<T: Display + PartialOrd> Pair<T> {
    fn cmp_display(&self) {
        if self.a >= self.b {
            println!("The largest member is a = {}", self.a);
        } else {
            println!("The largest member is b = {}", self.b);
        }
    }
}

struct Stack<T> {
    items: Vec<T>,
}

impl<T: std::fmt::Debug> Stack<T> {
    fn new() -> Self {
        Stack { items: Vec::new() }
    }
    fn push(&mut self, t: T) {
        self.items.push(t);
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
    fn is_empty(&self) -> bool {
        self.items.is_empty()
    }
}

fn describe<K: Display, V: Display>(m: &HashMap<K, V>, keys: &[K]) -> String
where
    K: std::hash::Hash + Eq,
{
    keys.iter().map(|k| format!("{}={}", k, m[k])).collect::<Vec<_>>().join(";")
}

fn apply<F>(f: F, n: i32) -> i32
where
    F: Fn(i32) -> i32,
{
    f(f(n))
}

fn make_adder(k: i32) -> impl Fn(i32) -> i32 {
    move |x| x + k
}

fn make_boxed(k: i32) -> Box<dyn Fn(i32) -> i32> {
    if k > 0 { Box::new(move |x| x * k) } else { Box::new(|x| -x) }
}

fn main() {
    println!("{}", largest(&[34, 50, 25, 100, 65]));
    println!("{}", largest(&['y', 'm', 'a', 'q']));
    println!("{}", largest(&[1.5, -2.0, 0.25]));
    let p = Pair { a: 3, b: 9 };
    p.cmp_display();
    Pair { a: "zeta", b: "alpha" }.cmp_display();
    println!("{:?}", Pair { a: 1.5, b: 2.5 });
    let mut s: Stack<String> = Stack::new();
    for w in "one two three".split(' ') {
        s.push(w.to_uppercase());
    }
    println!("{} {:?} {}", s.len(), s.peek(), s.is_empty());
    while let Some(top) = s.pop() {
        print!("{} ", top);
    }
    println!();
    let mut m = HashMap::new();
    m.insert("a", 1);
    m.insert("b", 22);
    println!("{}", describe(&m, &["b", "a"]));
    println!("{}", apply(|x| x * 3, 2));
    let add5 = make_adder(5);
    println!("{}", apply(&add5, 1));
    println!("{} {}", make_boxed(4)(5), make_boxed(0)(5));
    let fs: Vec<Box<dyn Fn(i32) -> i32>> = vec![Box::new(|x| x + 1), Box::new(|x| x * x), make_boxed(3)];
    println!("{:?}", fs.iter().map(|f| f(7)).collect::<Vec<_>>());
    let mut counter = 0;
    let mut inc = || {
        counter += 2;
        counter
    };
    inc();
    inc();
    println!("counter {}", counter);
}
