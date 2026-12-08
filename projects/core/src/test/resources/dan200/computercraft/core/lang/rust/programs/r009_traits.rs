use std::fmt;

trait Animal {
    fn name(&self) -> String;
    fn sound(&self) -> String;
    fn speak(&self) -> String {
        format!("{} says {}", self.name(), self.sound())
    }
}

struct Dog;
struct Cat {
    lives: u8,
}

impl Animal for Dog {
    fn name(&self) -> String {
        "Dog".to_string()
    }
    fn sound(&self) -> String {
        "woof".to_string()
    }
}

impl Animal for Cat {
    fn name(&self) -> String {
        format!("Cat({})", self.lives)
    }
    fn sound(&self) -> String {
        "meow".to_string()
    }
    fn speak(&self) -> String {
        format!("{} purrs", self.name())
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
struct V2 {
    x: f64,
    y: f64,
}

impl std::ops::Add for V2 {
    type Output = V2;
    fn add(self, o: V2) -> V2 {
        V2 { x: self.x + o.x, y: self.y + o.y }
    }
}

impl std::ops::Mul<f64> for V2 {
    type Output = V2;
    fn mul(self, k: f64) -> V2 {
        V2 { x: self.x * k, y: self.y * k }
    }
}

impl fmt::Display for V2 {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(f, "({:.1}, {:.1})", self.x, self.y)
    }
}

fn describe<T: Animal>(a: &T) -> String {
    a.speak()
}

fn loudest(animals: &[Box<dyn Animal>]) -> String {
    animals.iter().map(|a| a.sound().to_uppercase()).collect::<Vec<_>>().join(" ")
}

fn main() {
    let d = Dog;
    let c = Cat { lives: 9 };
    println!("{}", describe(&d));
    println!("{}", describe(&c));
    let zoo: Vec<Box<dyn Animal>> = vec![Box::new(Dog), Box::new(Cat { lives: 3 })];
    for a in zoo.iter() {
        println!("{}", a.speak());
    }
    println!("{}", loudest(&zoo));
    let a = V2 { x: 1.0, y: 2.0 };
    let b = V2 { x: 0.5, y: -1.0 };
    println!("{}", a + b);
    println!("{}", (a + b) * 2.0);
    println!("{:?}", a);
    let s = a.to_string();
    println!("{} {}", s, s.len());
}
