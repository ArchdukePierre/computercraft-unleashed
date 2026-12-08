use std::fmt;

#[derive(Debug, Clone, PartialEq)]
enum Token {
    Num(f64),
    Op(char),
    LParen,
    RParen,
}

fn tokenize(s: &str) -> Vec<Token> {
    let mut out = Vec::new();
    let chars: Vec<char> = s.chars().collect();
    let mut i = 0;
    while i < chars.len() {
        let c = chars[i];
        if c.is_ascii_digit() || c == '.' {
            let start = i;
            while i < chars.len() && (chars[i].is_ascii_digit() || chars[i] == '.') { i += 1; }
            let text: String = chars[start..i].iter().collect();
            out.push(Token::Num(text.parse().unwrap()));
            continue;
        }
        match c {
            '+' | '-' | '*' | '/' => out.push(Token::Op(c)),
            '(' => out.push(Token::LParen),
            ')' => out.push(Token::RParen),
            _ => {}
        }
        i += 1;
    }
    out
}

struct Parser { tokens: Vec<Token>, pos: usize }

impl Parser {
    fn peek(&self) -> Option<&Token> { self.tokens.get(self.pos) }
    fn next(&mut self) -> Option<Token> { let t = self.tokens.get(self.pos).cloned(); self.pos += 1; t }
    fn expr(&mut self) -> f64 {
        let mut v = self.term();
        while let Some(Token::Op(op)) = self.peek().cloned() {
            if op == '+' || op == '-' {
                self.next();
                let r = self.term();
                v = if op == '+' { v + r } else { v - r };
            } else {
                break;
            }
        }
        v
    }
    fn term(&mut self) -> f64 {
        let mut v = self.factor();
        loop {
            match self.peek() {
                Some(Token::Op('*')) => { self.next(); v *= self.factor(); }
                Some(Token::Op('/')) => { self.next(); v /= self.factor(); }
                _ => break,
            }
        }
        v
    }
    fn factor(&mut self) -> f64 {
        match self.next() {
            Some(Token::Num(n)) => n,
            Some(Token::Op('-')) => -self.factor(),
            Some(Token::LParen) => { let v = self.expr(); self.next(); v }
            t => panic!("unexpected {:?}", t),
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, PartialOrd, Ord)]
enum Level { Low = 1, Mid = 5, High = 10 }

impl fmt::Display for Level {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        let s = match self { Level::Low => "low", Level::Mid => "mid", Level::High => "high" };
        write!(f, "{:>6}", s)
    }
}

enum Shape { Circle { r: f64 }, Rect { w: f64, h: f64 } }

impl Shape {
    fn describe(&self) -> String {
        match *self {
            Shape::Circle { r } if r > 10.0 => "big circle".to_string(),
            Shape::Circle { r } => format!("circle r={}", r),
            Shape::Rect { w, h } if w == h => format!("square {}", w),
            Shape::Rect { w, .. } => format!("rect w={}", w),
        }
    }
}

fn main() {
    let toks = tokenize("3 + 4 * (2 - 1.5) / 2");
    println!("{:?}", toks);
    let mut p = Parser { tokens: toks, pos: 0 };
    println!("{}", p.expr());
    let mut p2 = Parser { tokens: tokenize("-(2+3)*4"), pos: 0 };
    println!("{}", p2.expr());
    let levels = [Level::High, Level::Low, Level::Mid];
    let mut sorted = levels.to_vec();
    sorted.sort();
    println!("{:?} {}", sorted, Level::Mid as i32);
    for l in &levels { println!("[{}]", l); }
    println!("{:?}", levels.iter().map(|&l| l as u8).sum::<u8>());
    for s in [Shape::Circle { r: 11.0 }, Shape::Circle { r: 2.5 }, Shape::Rect { w: 2.0, h: 2.0 }, Shape::Rect { w: 3.0, h: 1.0 }] {
        println!("{}", s.describe());
    }
    let opt: Option<Option<i32>> = Some(None);
    println!("{:?} {:?}", opt, opt.flatten());
    let r: Result<u8, String> = "7".parse::<u8>().map_err(|e| e.to_string());
    println!("{:?} {:?} {}", r, r.as_ref().ok(), r.clone().unwrap_or_default());
    let words = vec!["3", "x", "5"];
    let nums: Vec<i32> = words.iter().filter_map(|w| w.parse().ok()).collect();
    println!("{:?}", nums);
    println!("{:?}", Some(3).zip(Some('c')));
    println!("{:?}", Some(4).filter(|x| x % 2 == 1).or(Some(0)).xor(None::<i32>));
    println!("{:?}", None::<i32>.map_or(-1, |v| v * 2));
    println!("{:?}", Some(2).ok_or("none"));
    let mut maybe = Some(5);
    if let Some(x) = maybe.as_mut() { *x += 1; }
    println!("{:?}", maybe);
    let taken = maybe.take();
    println!("{:?} {:?}", taken, maybe);
    println!("{:?}", maybe.get_or_insert(9));
}
