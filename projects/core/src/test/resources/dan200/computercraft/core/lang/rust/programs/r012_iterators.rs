fn main() {
    let v: Vec<i32> = (1..=10).collect();
    let evens: Vec<i32> = v.iter().filter(|&&x| x % 2 == 0).cloned().collect();
    println!("{:?}", evens);
    let squares: Vec<i32> = v.iter().map(|x| x * x).take(4).collect();
    println!("{:?}", squares);
    let total: i32 = v.iter().fold(0, |acc, x| acc + x);
    println!("{}", total);
    let prod: i64 = (1..=10).map(|x| x as i64).product();
    println!("{}", prod);
    println!("{}", v.iter().any(|&x| x > 9));
    println!("{}", v.iter().all(|&x| x > 0));
    println!("{:?}", v.iter().find(|&&x| x * x > 30));
    println!("{:?}", v.iter().rev().skip(2).step_by(3).collect::<Vec<_>>());
    let pairs: Vec<(i32, char)> = vec![1, 2, 3].into_iter().zip("abc".chars()).collect();
    println!("{:?}", pairs);
    let (small, big): (Vec<i32>, Vec<i32>) = v.iter().partition(|&&x| x < 5);
    println!("{:?} {:?}", small, big);
    let nested = vec![vec![1, 2], vec![3], vec![]];
    let flat: Vec<i32> = nested.into_iter().flatten().collect();
    println!("{:?}", flat);
    let fm: Vec<char> = vec!["hi", "yo"].iter().flat_map(|s| s.chars()).collect();
    println!("{:?}", fm);
    let chained: Vec<i32> = (1..3).chain(7..9).collect();
    println!("{:?}", chained);
    println!("{:?}", v.iter().max_by_key(|&&x| (x % 4, x)));
    println!("{:?}", v.iter().min_by(|a, b| (*a % 3).cmp(&(*b % 3)).then(b.cmp(a))));
    println!("{}", v.iter().count());
    println!("{:?}", v.iter().last());
    println!("{:?}", v.iter().nth(3));
    println!("{:?}", v.iter().skip_while(|&&x| x < 7).collect::<Vec<_>>());
    println!("{:?}", v.iter().take_while(|&&x| x < 4).collect::<Vec<_>>());
    let mut it = v.iter().peekable();
    while let Some(x) = it.next() {
        if let Some(&&next) = it.peek() {
            if next % 5 == 0 {
                print!("[{}]", x);
            }
        }
    }
    println!();
    let running: Vec<i32> = v.iter().scan(0, |s, &x| { *s += x; Some(*s) }).collect();
    println!("{:?}", running);
    let words = vec!["apple", "bob", "kayak", "level", "rust"];
    let palins: Vec<&&str> = words.iter().filter(|w| w.chars().eq(w.chars().rev())).collect();
    println!("{:?}", palins);
    let s: String = vec!['a', 'b', 'c'].iter().collect();
    println!("{}", s);
    let pos: Vec<usize> = "a-b-c".match_indices('-').map(|(i, _)| i).collect();
    println!("{:?}", pos);
    let sum_sq: u32 = (1..=5u32).map(|x| x.pow(2)).sum();
    println!("{}", sum_sq);
    let mut sorted = vec![3.2, 1.5, 2.7];
    sorted.sort_by(|a, b| a.partial_cmp(b).unwrap());
    println!("{:?}", sorted);
    let dedup: Vec<i32> = vec![1, 1, 2, 2, 2, 3].into_iter().fold(Vec::new(), |mut acc, x| {
        if acc.last() != Some(&x) {
            acc.push(x);
        }
        acc
    });
    println!("{:?}", dedup);
    let cycled: Vec<i32> = [1, 2].iter().cycle().take(5).cloned().collect();
    println!("{:?}", cycled);
    let enumerated: Vec<String> = ["x", "y"].iter().enumerate().map(|(i, s)| format!("{}{}", s, i)).collect();
    println!("{:?}", enumerated);
    let summed = std::iter::repeat(2).take(3).sum::<i32>();
    let succ: Vec<u32> = std::iter::successors(Some(1u32), |&x| if x < 100 { Some(x * 3) } else { None }).collect();
    println!("{} {:?}", summed, succ);
    let from_fn: Vec<i32> = {
        let mut c = 0;
        std::iter::from_fn(move || {
            c += 1;
            if c <= 3 { Some(c * 10) } else { None }
        })
        .collect()
    };
    println!("{:?}", from_fn);
}
