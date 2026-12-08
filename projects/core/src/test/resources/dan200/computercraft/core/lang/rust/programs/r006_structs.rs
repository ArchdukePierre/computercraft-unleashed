#[derive(Debug, Clone, PartialEq)]
struct Point {
    x: i32,
    y: i32,
}

impl Point {
    fn new(x: i32, y: i32) -> Self {
        Point { x, y }
    }

    fn origin() -> Point {
        Point { x: 0, y: 0 }
    }

    fn manhattan(&self, other: &Point) -> i32 {
        (self.x - other.x).abs() + (self.y - other.y).abs()
    }

    fn translate(&mut self, dx: i32, dy: i32) {
        self.x += dx;
        self.y += dy;
    }
}

#[derive(Debug)]
struct Rect {
    top_left: Point,
    width: u32,
    height: u32,
}

impl Rect {
    fn area(&self) -> u32 {
        self.width * self.height
    }
}

struct Counter(u32);

fn main() {
    let mut p = Point::new(3, 4);
    let o = Point::origin();
    println!("{:?} {:?}", p, o);
    println!("distance {}", p.manhattan(&o));
    p.translate(1, -1);
    println!("{:?}", p);
    let q = p.clone();
    println!("equal {}", p == q);
    let r = Rect { top_left: Point { x: 1, ..o }, width: 10, height: 5 };
    println!("{:?} area {}", r, r.area());
    println!("{:#?}", r);
    let mut c = Counter(0);
    c.0 += 5;
    println!("{}", c.0);
    let Point { x, y } = p;
    println!("{} {}", x, y);
}
