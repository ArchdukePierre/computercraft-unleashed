use std::collections::HashMap;
use std::fmt::Debug;

trait Container {
    type Item;
    fn get(&self, i: usize) -> Option<&Self::Item>;
    fn first(&self) -> Option<&Self::Item> { self.get(0) }
    fn size(&self) -> usize;
}

struct Bag { items: Vec<String> }

impl Container for Bag {
    type Item = String;
    fn get(&self, i: usize) -> Option<&String> { self.items.get(i) }
    fn size(&self) -> usize { self.items.len() }
}

fn describe<C: Container>(c: &C) -> String where C::Item: Debug {
    format!("{} items, first {:?}", c.size(), c.first())
}

struct Fib { a: u64, b: u64 }

impl Iterator for Fib {
    type Item = u64;
    fn next(&mut self) -> Option<u64> {
        let r = self.a;
        self.a = self.b;
        self.b += r;
        Some(r)
    }
}

struct Countdown(u32);

impl Iterator for Countdown {
    type Item = u32;
    fn next(&mut self) -> Option<Self::Item> {
        if self.0 == 0 { None } else { self.0 -= 1; Some(self.0 + 1) }
    }
}

trait Animal {
    fn name(&self) -> String;
}

#[derive(Clone)]
struct Dog;
impl Animal for Dog { fn name(&self) -> String { "dog".into() } }

fn make_animals() -> Vec<Box<dyn Animal>> {
    vec![Box::new(Dog), Box::new(Dog)]
}

fn evens() -> impl Iterator<Item = u32> {
    (0..).step_by(2)
}

fn main() {
    let b = Bag { items: vec!["x".to_string(), "y".to_string()] };
    println!("{}", describe(&b));
    let f: Vec<u64> = Fib { a: 0, b: 1 }.take(12).collect();
    println!("{:?}", f);
    let big = Fib { a: 0, b: 1 }.skip_while(|&x| x < 1000).next();
    println!("{:?}", big);
    println!("{:?}", Countdown(4).collect::<Vec<_>>());
    let total: u32 = Countdown(10).filter(|n| n % 3 == 0).sum();
    println!("{}", total);
    println!("{}", make_animals().iter().map(|a| a.name()).collect::<Vec<_>>().join("+"));
    println!("{:?}", evens().skip(3).take(4).collect::<Vec<_>>());
    let mut index: HashMap<char, Vec<&str>> = HashMap::new();
    for w in ["apple", "avocado", "banana", "blueberry", "cherry"] {
        index.entry(w.chars().next().unwrap()).or_default().push(w);
    }
    let mut keys: Vec<&char> = index.keys().collect();
    keys.sort();
    for k in keys {
        println!("{} => {:?}", k, index[k]);
    }
}
