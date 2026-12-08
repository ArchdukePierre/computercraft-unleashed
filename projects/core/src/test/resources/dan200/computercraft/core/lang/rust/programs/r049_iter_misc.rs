struct Fib {
    a: u64,
    b: u64,
}

impl Iterator for Fib {
    type Item = u64;
    fn next(&mut self) -> Option<u64> {
        let r = self.a;
        self.a = self.b;
        self.b += r;
        Some(r)
    }
}

fn main() {
    let f: Vec<u64> = Fib { a: 0, b: 1 }.take(15).collect();
    println!("{:?}", f);
    let even_sum: u64 = Fib { a: 0, b: 1 }.take_while(|&x| x < 4_000_000).filter(|x| x % 2 == 0).sum();
    println!("{}", even_sum);
    let v = vec![5, 3, 8, 1, 9, 2];
    println!("{:?}", v.iter().enumerate().filter(|(i, _)| i % 2 == 0).map(|(_, x)| x * 10).collect::<Vec<_>>());
    println!("{:?}", v.iter().zip(v.iter().skip(1)).map(|(a, b)| b - a).collect::<Vec<i32>>());
    println!("{:?}", v.windows(2).map(|w| w[0] + w[1]).collect::<Vec<_>>());
    println!("{:?}", v.chunks(4).map(|c| c.to_vec()).collect::<Vec<_>>());
    println!("{:?}", (1..20).step_by(4).rev().collect::<Vec<_>>());
    println!("{:?}", v.iter().rev().skip_while(|&&x| x != 1).collect::<Vec<_>>());
    println!("{:?}", vec![vec![1, 2], vec![3], vec![]].into_iter().flatten().collect::<Vec<i32>>());
    println!("{:?}", (1..4).flat_map(|x| (0..x).map(move |y| x * 10 + y)).collect::<Vec<_>>());
    println!("{} {} {:?} {:?}", v.iter().any(|&x| x > 8), v.iter().all(|&x| x > 0), v.iter().position(|&x| x == 8), v.iter().find(|&&x| x > 100));
    println!("{:?} {:?}", v.iter().max(), v.iter().min_by_key(|&&x| (x as i32 - 4).abs()));
    println!("{}", v.iter().fold(String::new(), |acc, x| acc + &x.to_string()));
    let (small, big): (Vec<i32>, Vec<i32>) = v.iter().partition(|&&x| x < 5);
    println!("{:?} {:?}", small, big);
    let mut it = v.iter().peekable();
    while let Some(x) = it.next() {
        if let Some(&&nx) = it.peek() {
            print!("{}<{}>{} ", x, nx > *x, nx);
        }
    }
    println!();
    println!("{:?}", (1..=5).scan(0, |acc, x| { *acc += x; Some(*acc) }).collect::<Vec<_>>());
    println!("{:?}", "a-b-c".split('-').chain("d e".split(' ')).collect::<Vec<_>>());
    println!("{}", (1..=10).product::<u64>());
    println!("{:?}", v.iter().copied().reduce(|a, b| a.max(b)));
    let names = ["ann", "bob", "cy"];
    let ages = [31, 25, 47];
    let joined: Vec<String> = names.iter().zip(ages.iter()).map(|(n, a)| format!("{n}:{a}")).collect();
    println!("{}", joined.join(" "));
    println!("{}", v.iter().count());
    println!("{:?}", v.iter().last());
    println!("{:?}", v.iter().nth(2));
    let mut sorted = v.clone();
    sorted.sort_unstable_by(|a, b| b.cmp(a));
    println!("{:?}", sorted);
    println!("{:?}", (0..3).cycle().take(7).collect::<Vec<_>>());
    println!("{:?}", std::iter::repeat("ab").take(3).collect::<String>());
    println!("{:?}", std::iter::once(1).chain(2..4).collect::<Vec<_>>());
    let s: i32 = (1..=100).filter(|n| n % 3 == 0 || n % 5 == 0).sum();
    println!("{}", s);
}
