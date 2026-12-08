use std::fmt;
use std::ops::{Add, Index, IndexMut, Mul, Neg, Sub, AddAssign};
use std::cmp::Ordering;

#[derive(Debug, Clone, Copy, PartialEq, Default)]
struct Vec3 {
    x: f64,
    y: f64,
    z: f64,
}

impl Vec3 {
    const ZERO: Vec3 = Vec3 { x: 0.0, y: 0.0, z: 0.0 };
    fn new(x: f64, y: f64, z: f64) -> Self { Vec3 { x, y, z } }
    fn dot(self, o: Vec3) -> f64 { self.x * o.x + self.y * o.y + self.z * o.z }
    fn len(self) -> f64 { self.dot(self).sqrt() }
}

impl Add for Vec3 { type Output = Vec3; fn add(self, o: Vec3) -> Vec3 { Vec3::new(self.x + o.x, self.y + o.y, self.z + o.z) } }
impl Sub for Vec3 { type Output = Vec3; fn sub(self, o: Vec3) -> Vec3 { Vec3::new(self.x - o.x, self.y - o.y, self.z - o.z) } }
impl Mul<f64> for Vec3 { type Output = Vec3; fn mul(self, k: f64) -> Vec3 { Vec3::new(self.x * k, self.y * k, self.z * k) } }
impl Neg for Vec3 { type Output = Vec3; fn neg(self) -> Vec3 { self * -1.0 } }
impl AddAssign for Vec3 { fn add_assign(&mut self, o: Vec3) { self.x += o.x; self.y += o.y; self.z += o.z; } }

impl fmt::Display for Vec3 {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        write!(f, "<{}, {}, {}>", self.x, self.y, self.z)
    }
}

struct Matrix {
    rows: usize,
    cols: usize,
    data: Vec<f64>,
}

impl Index<(usize, usize)> for Matrix {
    type Output = f64;
    fn index(&self, (r, c): (usize, usize)) -> &f64 { &self.data[r * self.cols + c] }
}

impl IndexMut<(usize, usize)> for Matrix {
    fn index_mut(&mut self, (r, c): (usize, usize)) -> &mut f64 { &mut self.data[r * self.cols + c] }
}

#[derive(Debug, Eq, PartialEq)]
struct Version {
    major: u32,
    minor: u32,
    patch: u32,
}

impl PartialOrd for Version {
    fn partial_cmp(&self, other: &Self) -> Option<Ordering> { Some(self.cmp(other)) }
}

impl Ord for Version {
    fn cmp(&self, other: &Self) -> Ordering {
        self.major.cmp(&other.major).then(self.minor.cmp(&other.minor)).then_with(|| self.patch.cmp(&other.patch))
    }
}

trait Shape {
    fn area(&self) -> f64;
    fn name(&self) -> &str { "shape" }
}

struct Sq(f64);
struct Circ(f64);
impl Shape for Sq { fn area(&self) -> f64 { self.0 * self.0 } fn name(&self) -> &str { "square" } }
impl Shape for Circ { fn area(&self) -> f64 { std::f64::consts::PI * self.0 * self.0 } }

fn total_area(shapes: &[&dyn Shape]) -> f64 { shapes.iter().map(|s| s.area()).sum() }

fn biggest<'a>(shapes: &'a [Box<dyn Shape>]) -> &'a dyn Shape {
    let mut best = &shapes[0];
    for s in shapes.iter() {
        if s.area() > best.area() { best = s; }
    }
    best.as_ref()
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, PartialOrd, Ord)]
enum Suit { Clubs, Diamonds, Hearts, Spades }

fn main() {
    let a = Vec3::new(1.0, 2.0, 2.0);
    let mut b = Vec3::ZERO;
    b += a;
    b += Vec3::new(0.5, 0.5, 0.5);
    println!("{} {} {}", a + b, a - b, -a);
    println!("{} {:.3}", a.dot(b), a.len());
    println!("{:?}", Vec3::default() == Vec3::ZERO);
    let mut m = Matrix { rows: 2, cols: 2, data: vec![0.0; 4] };
    m[(0, 1)] = 5.0;
    m[(1, 0)] += 2.5;
    println!("{} {} {} {}", m[(0, 0)], m[(0, 1)], m[(1, 0)], m.rows);
    let mut vs = vec![
        Version { major: 1, minor: 2, patch: 3 },
        Version { major: 1, minor: 0, patch: 9 },
        Version { major: 0, minor: 9, patch: 0 },
    ];
    vs.sort();
    println!("{:?}", vs.iter().map(|v| format!("{}.{}.{}", v.major, v.minor, v.patch)).collect::<Vec<_>>());
    println!("{}", vs[0] < vs[1]);
    println!("{:?}", vs.iter().max());
    let s1 = Sq(2.0);
    let c1 = Circ(1.0);
    println!("{:.3}", total_area(&[&s1, &c1]));
    let boxes: Vec<Box<dyn Shape>> = vec![Box::new(Sq(1.0)), Box::new(Circ(2.0)), Box::new(Sq(3.0))];
    let big = biggest(&boxes);
    println!("{} {:.2}", big.name(), big.area());
    for s in &boxes { print!("{} ", s.name()); }
    println!();
    let mut hand = vec![Suit::Spades, Suit::Clubs, Suit::Hearts, Suit::Diamonds];
    hand.sort();
    println!("{:?} {}", hand, Suit::Hearts > Suit::Diamonds);
    println!("{:?}", 3.cmp(&5));
    println!("{:?}", "b".cmp("a"));
    println!("{:?}", 2.0f64.partial_cmp(&f64::NAN));
    println!("{}", std::cmp::max(3, 9) + std::cmp::min(3, 9));
}
