fn main() {
    let mut v = vec![5, 3, 8, 1, 9, 2];
    v.push(7);
    println!("{:?} len {}", v, v.len());
    v.sort();
    println!("{:?}", v);
    v.reverse();
    println!("{:?}", v);
    println!("{:?}", v.pop());
    println!("first {:?} last {:?}", v.first(), v.last());
    println!("contains 8: {}", v.contains(&8));
    let doubled: Vec<i32> = v.iter().map(|x| x * 2).collect();
    println!("{:?}", doubled);
    let evens: Vec<&i32> = v.iter().filter(|x| **x % 2 == 0).collect();
    println!("{:?}", evens);
    let sum: i32 = v.iter().sum();
    println!("sum {}", sum);
    let mut w = vec![1, 1, 2, 3, 3, 3, 4];
    w.dedup();
    println!("{:?}", w);
    w.retain(|&x| x != 3);
    println!("{:?}", w);
    w.insert(1, 10);
    println!("{:?}", w);
    let removed = w.remove(0);
    println!("removed {} -> {:?}", removed, w);
    let zeros = vec![0; 5];
    println!("{:?}", zeros);
    let mut grid = vec![vec![0; 3]; 2];
    grid[1][2] = 5;
    println!("{:?}", grid);
    for (i, x) in v.iter().enumerate().take(3) {
        print!("{}:{} ", i, x);
    }
    println!();
    for x in v.iter_mut() {
        *x += 100;
    }
    println!("{:?}", v);
    let s = &v[1..3];
    println!("{:?} {}", s, s.len());
    let windows: Vec<i32> = [1, 2, 3, 4].windows(2).map(|w| w[0] + w[1]).collect();
    println!("{:?}", windows);
    let chunks: Vec<Vec<i32>> = [1, 2, 3, 4, 5].chunks(2).map(|c| c.to_vec()).collect();
    println!("{:?}", chunks);
    let max = v.iter().max().unwrap();
    let min = v.iter().min().unwrap();
    println!("{} {}", max, min);
    let pos = v.iter().position(|&x| x == 105);
    println!("{:?}", pos);
    let mut words = vec!["pear", "apple", "fig", "banana"];
    words.sort_by_key(|w| w.len());
    println!("{:?}", words);
    words.sort_by(|a, b| b.cmp(a));
    println!("{:?}", words);
    let joined = words.join("-");
    println!("{}", joined);
    let mut e: Vec<i32> = Vec::new();
    e.extend([3, 4].iter());
    e.extend(vec![5, 6]);
    println!("{:?} {}", e, e.is_empty());
}
