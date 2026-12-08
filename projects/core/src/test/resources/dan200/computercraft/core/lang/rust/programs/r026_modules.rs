mod geometry {
    pub mod shapes {
        #[derive(Debug)]
        pub struct Square(pub f64);
        impl Square {
            pub fn area(&self) -> f64 { self.0 * self.0 }
        }
        pub fn unit() -> Square { Square(1.0) }
    }
    pub fn double(x: f64) -> f64 { x * 2.0 }
    pub const SCALE: f64 = 1.5;
}

mod counter {
    pub struct Counter { count: u32 }
    impl Counter {
        pub fn new() -> Self { Counter { count: 0 } }
        pub fn tick(&mut self) -> u32 { self.count += 1; self.count }
    }
    impl Default for Counter {
        fn default() -> Self { Self::new() }
    }
}

use geometry::shapes::{self, Square};
use counter::Counter;

static GREETING: &str = "hi";
const LIMIT: usize = 3;

fn main() {
    let s = Square(3.0);
    println!("{:?} {}", s, s.area());
    println!("{}", shapes::unit().area());
    println!("{}", geometry::double(geometry::SCALE));
    let mut c = Counter::default();
    for _ in 0..LIMIT { c.tick(); }
    println!("{} {}", c.tick(), GREETING);
    println!("{}", crate::geometry::double(1.0));
}
