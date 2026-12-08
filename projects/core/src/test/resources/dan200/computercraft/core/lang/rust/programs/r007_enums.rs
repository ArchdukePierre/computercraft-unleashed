#[derive(Debug)]
enum Shape {
    Circle(f64),
    Rect { w: f64, h: f64 },
    Triangle(f64, f64, f64),
    Empty,
}

impl Shape {
    fn area(&self) -> f64 {
        match self {
            Shape::Circle(r) => 3.14 * r * r,
            Shape::Rect { w, h } => w * h,
            Shape::Triangle(a, b, c) => {
                let s = (a + b + c) / 2.0;
                (s * (s - a) * (s - b) * (s - c)).sqrt()
            }
            Shape::Empty => 0.0,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
enum Dir {
    North,
    East,
    South,
    West,
}

impl Dir {
    fn turn(self) -> Dir {
        match self {
            Dir::North => Dir::East,
            Dir::East => Dir::South,
            Dir::South => Dir::West,
            Dir::West => Dir::North,
        }
    }
}

fn main() {
    let shapes = vec![
        Shape::Circle(1.0),
        Shape::Rect { w: 2.0, h: 3.5 },
        Shape::Triangle(3.0, 4.0, 5.0),
        Shape::Empty,
    ];
    for s in &shapes {
        println!("{:?} -> {:.2}", s, s.area());
    }
    let mut d = Dir::North;
    for _ in 0..5 {
        d = d.turn();
    }
    println!("{:?} {}", d, d == Dir::East);
    println!("{}", Dir::South as i32);
    let maybe: Option<i32> = Some(5);
    if let Some(v) = maybe {
        println!("got {}", v);
    }
    let none: Option<i32> = None;
    println!("{:?} {:?}", none, none.unwrap_or(-1));
    println!("{:?}", maybe.map(|x| x * 3));
    println!("{:?}", maybe.and_then(|x| if x > 10 { Some(x) } else { None }));
    let results: Vec<Result<i32, String>> = vec![Ok(1), Err("bad".to_string()), Ok(3)];
    for r in &results {
        match r {
            Ok(v) if *v > 2 => println!("big ok {}", v),
            Ok(v) => println!("ok {}", v),
            Err(e) => println!("err {}", e),
        }
    }
}
