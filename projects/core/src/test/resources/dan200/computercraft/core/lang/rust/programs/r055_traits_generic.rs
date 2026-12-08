use std::collections::HashMap;
use std::fmt::Debug;

trait Animal {
    fn name(&self) -> String;
    fn sound(&self) -> String;
    fn speak(&self) -> String {
        format!("{} says {}", self.name(), self.sound())
    }
    fn kind() -> &'static str where Self: Sized {
        "animal"
    }
}

#[derive(Debug, Clone)]
struct Dog {
    name: String,
}

#[derive(Debug, Clone)]
struct Cat;

impl Animal for Dog {
    fn name(&self) -> String {
        self.name.clone()
    }
    fn sound(&self) -> String {
        "woof".into()
    }
    fn kind() -> &'static str {
        "dog"
    }
}

impl Animal for Cat {
    fn name(&self) -> String {
        "cat".into()
    }
    fn sound(&self) -> String {
        "meow".into()
    }
    fn speak(&self) -> String {
        "the cat ignores you".to_string()
    }
}

trait Describe {
    const PREFIX: &'static str;
    fn describe(&self) -> String;
}

impl<T: Debug> Describe for Vec<T> {
    const PREFIX: &'static str = "vec";
    fn describe(&self) -> String {
        format!("{} of {}: {:?}", Self::PREFIX, self.len(), self)
    }
}

fn loudest<A: Animal>(animals: &[A]) -> Option<String> {
    animals.iter().map(|a| a.speak()).max_by_key(|s| s.len())
}

fn chorus(animals: &[&dyn Animal]) -> String {
    animals.iter().map(|a| a.sound()).collect::<Vec<_>>().join("-")
}

trait Summary {
    fn summarize_author(&self) -> String;
    fn summarize(&self) -> String {
        format!("(Read more from {}...)", self.summarize_author())
    }
}

struct Tweet {
    username: String,
    content: String,
}

impl Summary for Tweet {
    fn summarize_author(&self) -> String {
        format!("@{}", self.username)
    }
}

fn notify(item: &impl Summary) -> String {
    format!("Breaking news! {}", item.summarize())
}

fn counts<T: std::hash::Hash + Eq + Clone, I: IntoIterator<Item = T>>(items: I) -> HashMap<T, usize> {
    let mut m = HashMap::new();
    for i in items {
        *m.entry(i).or_default() += 1;
    }
    m
}

trait Shape {
    fn area(&self) -> f64;
}

impl Shape for f64 {
    fn area(&self) -> f64 {
        self * self
    }
}

fn main() {
    let dogs = vec![Dog { name: "rex".into() }, Dog { name: "fido the great".into() }];
    for d in &dogs {
        println!("{}", d.speak());
    }
    println!("{:?}", loudest(&dogs));
    println!("{} {}", Dog::kind(), Cat::kind());
    let c = Cat;
    println!("{}", chorus(&[&dogs[0], &c, &dogs[1]]));
    println!("{}", c.speak());
    println!("{}", vec![1, 2, 3].describe());
    println!("{}", <Vec<i32> as Describe>::PREFIX);
    let t = Tweet { username: "rustlang".into(), content: "2024 edition".into() };
    println!("{} [{}]", notify(&t), t.content);
    let cs = counts("hello world".chars());
    let mut v: Vec<_> = cs.into_iter().filter(|(_, n)| *n > 1).collect();
    v.sort();
    println!("{:?}", v);
    println!("{}", 3.0f64.area());
}
