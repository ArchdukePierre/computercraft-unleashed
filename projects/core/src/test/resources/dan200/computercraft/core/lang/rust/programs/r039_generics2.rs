use std::collections::HashMap;
use std::fmt::Debug;
use std::hash::Hash;

#[derive(Debug, Clone, PartialEq)]
enum Tree<T> {
    Leaf,
    Node(Box<Tree<T>>, T, Box<Tree<T>>),
}

impl<T: PartialOrd + Copy + Debug> Tree<T> {
    fn new() -> Self { Tree::Leaf }
    fn insert(self, v: T) -> Self {
        match self {
            Tree::Leaf => Tree::Node(Box::new(Tree::Leaf), v, Box::new(Tree::Leaf)),
            Tree::Node(l, x, r) => {
                if v < x {
                    Tree::Node(Box::new(l.insert(v)), x, r)
                } else {
                    Tree::Node(l, x, Box::new(r.insert(v)))
                }
            }
        }
    }
    fn in_order(&self, out: &mut Vec<T>) {
        if let Tree::Node(l, x, r) = self {
            l.in_order(out);
            out.push(*x);
            r.in_order(out);
        }
    }
    fn depth(&self) -> usize {
        match self {
            Tree::Leaf => 0,
            Tree::Node(l, _, r) => 1 + l.depth().max(r.depth()),
        }
    }
}

fn group_by<T: Clone, K: Hash + Eq + Ord + Clone>(items: &[T], key: impl Fn(&T) -> K) -> Vec<(K, Vec<T>)> {
    let mut m: HashMap<K, Vec<T>> = HashMap::new();
    for it in items {
        m.entry(key(it)).or_default().push(it.clone());
    }
    let mut v: Vec<(K, Vec<T>)> = m.into_iter().collect();
    v.sort_by(|a, b| a.0.cmp(&b.0));
    v
}

struct Wrapper<T>(Vec<T>);

impl<T: Debug> std::fmt::Display for Wrapper<T> {
    fn fmt(&self, f: &mut std::fmt::Formatter) -> std::fmt::Result {
        write!(f, "[{}]", self.0.iter().map(|x| format!("{:?}", x)).collect::<Vec<_>>().join("|"))
    }
}

fn sum_all<T>(items: &[T]) -> T where T: Copy + std::ops::Add<Output = T> + Default {
    items.iter().fold(T::default(), |a, &b| a + b)
}

fn main() {
    let mut t = Tree::new();
    for v in [5, 3, 8, 1, 4, 9, 7] {
        t = t.insert(v);
    }
    let mut out = Vec::new();
    t.in_order(&mut out);
    println!("{:?} depth {}", out, t.depth());
    let words = ["apple", "avocado", "banana", "blueberry", "cherry"];
    for (k, g) in group_by(&words, |w| w.chars().next().unwrap()) {
        println!("{} {:?}", k, g);
    }
    println!("{}", Wrapper(vec!["a", "b"]));
    println!("{}", Wrapper(vec![Some(1), None]));
    println!("{} {}", sum_all(&[1, 2, 3]), sum_all(&[0.5, 0.25]));
    let empty: Tree<i32> = Tree::Leaf;
    println!("{:?} {}", empty, empty == Tree::Leaf);
}
