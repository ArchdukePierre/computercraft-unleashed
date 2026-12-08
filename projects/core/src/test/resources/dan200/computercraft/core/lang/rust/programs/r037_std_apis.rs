use std::collections::HashMap;

fn main() {
    let mut stock: HashMap<String, i32> = HashMap::new();
    for item in ["apple", "pear", "apple", "fig", "apple"] {
        stock.entry(item.to_string()).and_modify(|n| *n += 1).or_insert(1);
    }
    let mut items: Vec<(&String, &i32)> = stock.iter().collect();
    items.sort_by(|a, b| b.1.cmp(a.1).then_with(|| a.0.cmp(b.0)));
    println!("{:?}", items);
    let total: i32 = stock.values().sum();
    println!("{} {}", total, stock.values().copied().max().unwrap());
    let mut v = vec![3, 1, 4, 1, 5, 9, 2, 6];
    v.sort_unstable();
    println!("{:?}", v);
    v.extend_from_slice(&[7, 7]);
    v.dedup();
    println!("{:?} {}", v, v.len());
    let (left, right) = v.split_at(3);
    println!("{:?} {:?}", left, right);
    println!("{:?}", v.iter().rev().enumerate().take(2).collect::<Vec<_>>());
    println!("{:?}", v.iter().map(|&x| x as f64 / 2.0).fold(f64::MIN, f64::max));
    println!("{}", v.iter().any(|&x| x > 8));
    println!("{:?}", v.chunks(3).map(|c| c.iter().sum::<i32>()).collect::<Vec<_>>());
    println!("{:?}", v.first().zip(v.last()));
    let words = vec!["hello".to_string(), "world".to_string()];
    println!("{}", words.concat());
    println!("{}", words.join(", "));
    let upper: Vec<String> = words.iter().map(|w| w.to_uppercase()).collect();
    println!("{:?}", upper);
    let lens: HashMap<&str, usize> = words.iter().map(|w| (w.as_str(), w.len())).collect();
    let mut lv: Vec<_> = lens.into_iter().collect();
    lv.sort();
    println!("{:?}", lv);
    let s = "  Mixed Case Text  ";
    println!("[{}] [{}]", s.trim().to_lowercase(), s.trim().replace(' ', "_"));
    println!("{:?}", s.trim().split(' ').map(|w| w.len()).collect::<Vec<_>>());
    let mut chars: Vec<char> = "hello".chars().collect();
    chars.reverse();
    println!("{}", chars.iter().collect::<String>());
    println!("{}", "abc".chars().map(|c| ((c as u8) + 1) as char).collect::<String>());
    let nums = "1,2,,3";
    let parsed: Vec<i32> = nums.split(',').filter_map(|s| s.parse().ok()).collect();
    println!("{:?}", parsed);
    println!("{:.3} {:.3} {}", 2f64.sqrt(), (1.0f64).exp(), 10f64.powi(3));
    println!("{} {} {}", (-7i32).abs(), 7i32.pow(2), (17 as f64 / 4.0).floor());
    println!("{} {}", i32::MAX.checked_add(1).is_none(), 5u32.saturating_sub(9));
    let opt: Option<&str> = None;
    println!("{}", opt.unwrap_or_default().is_empty());
    println!("{}", opt.map_or("none".to_string(), |s| s.to_uppercase()));
    let res: Result<i32, String> = Err("bad".into());
    println!("{}", res.clone().unwrap_or_else(|e| e.len() as i32));
    println!("{:?}", res.ok());
    let mut counter = [0usize; 26];
    for c in "banana".chars() {
        counter[(c as u8 - b'a') as usize] += 1;
    }
    println!("{:?}", &counter[..3]);
    let pairs = vec![("a", 1), ("b", 2)];
    let (names, values): (Vec<&str>, Vec<i32>) = pairs.into_iter().unzip();
    println!("{:?} {:?}", names, values);
    let mut grid = vec![vec![0; 3]; 3];
    for (i, row) in grid.iter_mut().enumerate() {
        for (j, cell) in row.iter_mut().enumerate() {
            *cell = i * 3 + j;
        }
    }
    println!("{:?}", grid);
    let flat: Vec<usize> = grid.into_iter().flatten().filter(|x| x % 2 == 0).collect();
    println!("{:?}", flat);
    let sentence = "the quick brown fox";
    let longest = sentence.split_whitespace().max_by_key(|w| w.len()).unwrap();
    println!("{}", longest);
    let caps = sentence.split(' ').map(|w| w[..1].to_uppercase() + &w[1..]).collect::<Vec<_>>().join(" ");
    println!("{}", caps);
}
