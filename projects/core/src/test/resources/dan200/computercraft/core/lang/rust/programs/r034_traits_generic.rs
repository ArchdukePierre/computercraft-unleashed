use std::collections::HashMap;
use std::fmt::{self, Debug, Display};
use std::hash::Hash;
use std::ops::Add;

#[derive(Debug, Clone, Copy, PartialEq, Default)]
struct Money { cents: i64 }

impl Add for Money {
    type Output = Money;
    fn add(self, o: Money) -> Money { Money { cents: self.cents + o.cents } }
}

impl std::iter::Sum for Money {
    fn sum<I: Iterator<Item = Money>>(iter: I) -> Money { iter.fold(Money::default(), |a, b| a + b) }
}

impl Display for Money {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(f, "${}.{:02}", self.cents / 100, self.cents % 100)
    }
}

fn count_by<T, K, F>(items: &[T], key: F) -> Vec<(K, usize)>
where
    K: Hash + Eq + Ord + Clone,
    F: Fn(&T) -> K,
{
    let mut m: HashMap<K, usize> = HashMap::new();
    for it in items {
        *m.entry(key(it)).or_insert(0) += 1;
    }
    let mut v: Vec<(K, usize)> = m.into_iter().collect();
    v.sort();
    v
}

trait Describe {
    fn describe(&self) -> String;
}

impl<T: Debug> Describe for Vec<T> {
    fn describe(&self) -> String { format!("vec of {}: {:?}", self.len(), self) }
}

impl Describe for i32 {
    fn describe(&self) -> String { format!("int {}", self) }
}

fn show_all(items: &[&dyn Describe]) {
    for i in items { println!("{}", i.describe()); }
}

#[derive(Debug, PartialEq, Eq, Hash, Clone, Copy, PartialOrd, Ord)]
struct Pos { x: i32, y: i32 }

fn largest_pair<T: PartialOrd + Copy>(pairs: &[(T, T)]) -> Option<(T, T)> {
    pairs.iter().copied().fold(None, |best, p| match best {
        None => Some(p),
        Some(b) => if p.0 > b.0 || (p.0 == b.0 && p.1 > b.1) { Some(p) } else { Some(b) },
    })
}

fn main() {
    let wallet = vec![Money { cents: 150 }, Money { cents: 275 }, Money { cents: 5 }];
    let total: Money = wallet.iter().copied().sum();
    println!("{} {}", total, Money { cents: 7 });
    let words = ["apple", "bob", "cat", "anna", "cow"];
    println!("{:?}", count_by(&words, |w| w.chars().next().unwrap()));
    println!("{:?}", count_by(&words, |w| w.len()));
    show_all(&[&vec![1, 2], &7]);
    let mut visited: HashMap<Pos, u32> = HashMap::new();
    for (x, y) in [(0, 0), (1, 0), (0, 0), (2, 3), (1, 0), (0, 0)] {
        *visited.entry(Pos { x, y }).or_insert(0) += 1;
    }
    let mut v: Vec<_> = visited.into_iter().collect();
    v.sort_by(|a, b| b.1.cmp(&a.1).then(a.0.cmp(&b.0)));
    println!("{:?}", v);
    println!("{:?}", largest_pair(&[(1, 5), (3, 2), (3, 4)]));
    println!("{:?}", largest_pair::<f64>(&[]));
}
