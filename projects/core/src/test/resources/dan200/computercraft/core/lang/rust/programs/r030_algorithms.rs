fn bubble_sort<T: PartialOrd>(v: &mut [T]) {
    let n = v.len();
    for i in 0..n {
        for j in 0..n - 1 - i {
            if v[j] > v[j + 1] {
                v.swap(j, j + 1);
            }
        }
    }
}

fn quicksort(v: Vec<i32>) -> Vec<i32> {
    if v.len() <= 1 { return v; }
    let pivot = v[0];
    let less: Vec<i32> = v[1..].iter().filter(|&&x| x < pivot).cloned().collect();
    let more: Vec<i32> = v[1..].iter().filter(|&&x| x >= pivot).cloned().collect();
    let mut out = quicksort(less);
    out.push(pivot);
    out.extend(quicksort(more));
    out
}

fn binary_search(v: &[i32], target: i32) -> Option<usize> {
    let (mut lo, mut hi) = (0usize, v.len());
    while lo < hi {
        let mid = lo + (hi - lo) / 2;
        if v[mid] == target { return Some(mid); }
        if v[mid] < target { lo = mid + 1; } else { hi = mid; }
    }
    None
}

fn primes(n: usize) -> Vec<usize> {
    let mut sieve = vec![true; n + 1];
    sieve[0] = false;
    if n >= 1 { sieve[1] = false; }
    let mut i = 2;
    while i * i <= n {
        if sieve[i] {
            let mut j = i * i;
            while j <= n { sieve[j] = false; j += i; }
        }
        i += 1;
    }
    sieve.iter().enumerate().filter(|(_, &p)| p).map(|(i, _)| i).collect()
}

fn gcd(a: u64, b: u64) -> u64 { if b == 0 { a } else { gcd(b, a % b) } }

fn hanoi(n: u32, from: char, to: char, via: char, moves: &mut Vec<(char, char)>) {
    if n == 0 { return; }
    hanoi(n - 1, from, via, to, moves);
    moves.push((from, to));
    hanoi(n - 1, via, to, from, moves);
}

fn permutations(items: &[i32]) -> Vec<Vec<i32>> {
    if items.len() <= 1 { return vec![items.to_vec()]; }
    let mut out = Vec::new();
    for i in 0..items.len() {
        let mut rest = items.to_vec();
        let x = rest.remove(i);
        for mut p in permutations(&rest) {
            p.insert(0, x);
            out.push(p);
        }
    }
    out
}

fn main() {
    let mut v = vec![5, 2, 9, 1, 5, 6];
    bubble_sort(&mut v);
    println!("{:?}", v);
    let mut words = vec!["pear", "apple", "fig"];
    bubble_sort(&mut words);
    println!("{:?}", words);
    println!("{:?}", quicksort(vec![3, 6, 1, 8, 2, 9, 2]));
    println!("{:?} {:?}", binary_search(&v, 6), binary_search(&v, 7));
    println!("{:?}", v.binary_search(&5).is_ok());
    println!("{:?}", primes(50));
    println!("{}", gcd(48, 180));
    let mut moves = Vec::new();
    hanoi(4, 'A', 'C', 'B', &mut moves);
    println!("{} moves, first {:?}, last {:?}", moves.len(), moves[0], moves[moves.len() - 1]);
    println!("{:?}", permutations(&[1, 2, 3]));
    let fibs: Vec<u128> = (0..100).scan((0u128, 1u128), |s, _| { let r = s.0; *s = (s.1, s.0 + s.1); Some(r) }).collect();
    println!("{}", fibs[99]);
    let fact: u128 = (1..=30u128).product();
    println!("{}", fact);
    let collatz_max = (1..30u64).max_by_key(|&n| {
        let mut x = n;
        let mut steps = 0;
        while x != 1 { x = if x % 2 == 0 { x / 2 } else { 3 * x + 1 }; steps += 1; }
        steps
    });
    println!("{:?}", collatz_max);
}
