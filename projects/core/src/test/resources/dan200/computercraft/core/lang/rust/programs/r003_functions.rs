fn fib(n: u32) -> u64 {
    if n < 2 { n as u64 } else { fib(n - 1) + fib(n - 2) }
}

fn gcd(a: u64, b: u64) -> u64 {
    if b == 0 { a } else { gcd(b, a % b) }
}

fn factorial(n: u64) -> u64 {
    (1..=n).product()
}

fn swap_pair(p: (i32, i32)) -> (i32, i32) {
    (p.1, p.0)
}

fn apply<F: Fn(i32) -> i32>(f: F, v: i32) -> i32 {
    f(v)
}

fn make_adder(n: i32) -> impl Fn(i32) -> i32 {
    move |x| x + n
}

fn main() {
    for i in 0..15 {
        print!("{} ", fib(i));
    }
    println!();
    println!("gcd {}", gcd(1071, 462));
    println!("20! = {}", factorial(20));
    println!("{:?}", swap_pair((1, 2)));
    println!("{}", apply(|x| x * x, 9));
    let add5 = make_adder(5);
    println!("{}", add5(10));
    let mut counter = 0;
    let mut inc = || {
        counter += 1;
        counter
    };
    inc();
    inc();
    println!("counter {}", inc());
}
