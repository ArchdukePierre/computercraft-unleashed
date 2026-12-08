use std::collections::HashMap;
use std::rc::Rc;
trait Shape { fn area(&self) -> f64; fn name(&self) -> String { "shape".to_string() } }
struct Circle { r: f64 }
struct Sq { s: f64 }
impl Shape for Circle { fn area(&self) -> f64 { 3.0 * self.r * self.r } fn name(&self) -> String { "circle".into() } }
impl Shape for Sq { fn area(&self) -> f64 { self.s * self.s } }
struct Holder { shape: Box<dyn Shape>, label: &'static str }
fn pick(n: i32) -> Box<dyn Shape> {
    match n { 0 => Box::new(Circle { r: 1.0 }), _ => Box::new(Sq { s: n as f64 }) }
}
fn pick2(n: i32) -> Box<dyn Shape> {
    if n == 0 { return Box::new(Circle { r: 2.0 }); }
    Box::new(Sq { s: 1.5 })
}
fn show(s: &dyn Shape) -> String { format!("{} {:.1}", s.name(), s.area()) }
fn show_mut(s: &mut dyn Shape) -> f64 { s.area() }
fn main() {
    let a: Box<dyn Shape> = Box::new(Circle { r: 1.0 });
    println!("{}", a.area());
    let c = Circle { r: 2.0 };
    let r: &dyn Shape = &c;
    println!("{}", r.area());
    println!("{}", show(&c));
    println!("{}", show(&Sq { s: 3.0 }));
    let mut sq = Sq { s: 4.0 };
    println!("{}", show_mut(&mut sq));
    println!("{} {}", pick(0).name(), pick(2).area());
    println!("{} {}", pick2(0).area(), pick2(1).area());
    let h = Holder { shape: Box::new(Sq { s: 2.0 }), label: "h" };
    println!("{} {}", h.label, h.shape.area());
    let mut cur: Box<dyn Shape> = Box::new(Circle { r: 1.0 });
    println!("{}", cur.area());
    cur = Box::new(Sq { s: 5.0 });
    println!("{}", cur.area());
    let mut v: Vec<Box<dyn Shape>> = Vec::new();
    v.push(Box::new(Circle { r: 1.0 }));
    v.push(pick(3));
    println!("{:?}", v.iter().map(|s| s.area()).collect::<Vec<_>>());
    let o: Option<Box<dyn Shape>> = Some(Box::new(Sq { s: 1.0 }));
    println!("{}", o.map(|s| s.area()).unwrap_or(0.0));
    let mut ops: HashMap<&str, Box<dyn Fn(f64, f64) -> f64>> = HashMap::new();
    ops.insert("add", Box::new(|a, b| a + b));
    ops.insert("mul", Box::new(|a, b| a * b));
    println!("{} {}", ops["add"](2.0, 3.0), (ops.get("mul").unwrap())(2.0, 3.0));
    let rc: Rc<dyn Shape> = Rc::new(Circle { r: 1.0 });
    let rc2 = Rc::clone(&rc);
    println!("{} {}", rc.area(), rc2.name());
    let make = |k: f64| -> Box<dyn Fn(f64) -> f64> { Box::new(move |x| x * k) };
    println!("{}", make(3.0)(2.0));
    let shapes: Vec<&dyn Shape> = vec![&c, &sq];
    let total: f64 = shapes.iter().map(|s| s.area()).sum();
    println!("{}", total);
    let t: (Box<dyn Shape>, i32) = (Box::new(Sq { s: 2.0 }), 1);
    println!("{} {}", t.0.area(), t.1);
    let arr: [Box<dyn Shape>; 2] = [Box::new(Sq { s: 1.0 }), Box::new(Circle { r: 1.0 })];
    println!("{}", arr[1].area());
    let callbacks: Vec<Box<dyn Fn() -> String>> = (0..3).map(|i| Box::new(move || format!("cb{}", i)) as Box<dyn Fn() -> String>).collect();
    for cb in &callbacks { print!("{} ", cb()); }
    println!();
    let mut counter = 0;
    let mut incs: Vec<Box<dyn FnMut() -> i32>> = Vec::new();
    incs.push(Box::new(move || { counter += 1; counter }));
    println!("{} {}", incs[0](), incs[0]());
}
