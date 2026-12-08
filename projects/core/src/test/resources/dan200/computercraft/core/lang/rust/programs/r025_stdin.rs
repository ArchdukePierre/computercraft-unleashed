use std::io::{self, BufRead, Read, Write};

fn main() {
    let stdin = io::stdin();
    let mut first = String::new();
    stdin.lock().read_line(&mut first).unwrap();
    let n: usize = first.trim().parse().unwrap();
    let mut nums = Vec::new();
    for _ in 0..n {
        let mut line = String::new();
        io::stdin().read_line(&mut line).expect("read");
        nums.push(line.trim().parse::<i64>().unwrap());
    }
    println!("sum={} max={:?}", nums.iter().sum::<i64>(), nums.iter().max());
    let rest: Vec<String> = stdin.lock().lines().map(|l| l.unwrap()).collect();
    println!("{} more lines: {:?}", rest.len(), rest);
    let mut out = io::stdout();
    writeln!(out, "done {}", n).unwrap();
    out.flush().unwrap();
}
