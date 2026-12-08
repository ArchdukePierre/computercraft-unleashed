fn main() {
    let mut total = 0;
    for i in 0..10 {
        if i % 2 == 0 {
            continue;
        }
        total += i;
    }
    println!("odd sum {}", total);
    let mut n = 27u64;
    let mut steps = 0;
    while n != 1 {
        n = if n % 2 == 0 { n / 2 } else { 3 * n + 1 };
        steps += 1;
    }
    println!("collatz steps {}", steps);
    let mut count = 0;
    let found = loop {
        count += 1;
        if count * count > 50 {
            break count;
        }
    };
    println!("found {}", found);
    'outer: for i in 1..5 {
        for j in 1..5 {
            if i * j == 6 {
                println!("pair {} {}", i, j);
                break 'outer;
            }
            if j > i {
                continue 'outer;
            }
        }
    }
    for i in (1..=3).rev() {
        print!("{} ", i);
    }
    println!();
    let grade = |score: u32| match score {
        90..=100 => 'A',
        80..=89 => 'B',
        70..=79 => 'C',
        _ => 'F',
    };
    println!("{} {} {}", grade(95), grade(81), grade(12));
}
