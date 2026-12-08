use std::collections::{BTreeMap, BTreeSet, HashMap, HashSet, VecDeque, BinaryHeap};
use std::cmp::Reverse;

fn main() {
    let text = "the cat sat on the mat the end";
    let mut counts: BTreeMap<&str, usize> = BTreeMap::new();
    for w in text.split(' ') {
        *counts.entry(w).or_insert(0) += 1;
    }
    for (w, c) in &counts {
        println!("{}: {}", w, c);
    }
    let mut hm: HashMap<String, i32> = HashMap::new();
    hm.insert("a".to_string(), 1);
    hm.insert("b".to_string(), 2);
    if let Some(v) = hm.get_mut("a") {
        *v += 10;
    }
    let mut keys: Vec<_> = hm.keys().cloned().collect();
    keys.sort();
    println!("{:?} {:?} {}", keys, hm.get("a"), hm.contains_key("z"));
    println!("{:?}", hm.remove("b"));
    println!("{}", hm.len());
    let set: HashSet<i32> = [1, 2, 3, 2, 1].iter().cloned().collect();
    let mut sv: Vec<_> = set.into_iter().collect();
    sv.sort();
    println!("{:?}", sv);
    let a: BTreeSet<i32> = [1, 2, 3, 4].iter().cloned().collect();
    let b: BTreeSet<i32> = [3, 4, 5].iter().cloned().collect();
    println!("{:?}", a.intersection(&b).collect::<Vec<_>>());
    println!("{:?}", a.union(&b).cloned().collect::<Vec<i32>>());
    println!("{:?}", a.difference(&b).collect::<Vec<_>>());
    let mut dq = VecDeque::new();
    dq.push_back(1);
    dq.push_back(2);
    dq.push_front(0);
    println!("{:?} {:?} {:?}", dq, dq.front(), dq.back());
    dq.pop_front();
    println!("{:?} {}", dq, dq.len());
    let mut heap = BinaryHeap::new();
    for x in [5, 1, 8, 3, 9, 2] {
        heap.push(x);
    }
    let mut out = Vec::new();
    while let Some(x) = heap.pop() {
        out.push(x);
    }
    println!("{:?}", out);
    let mut minheap = BinaryHeap::new();
    for x in [5, 1, 8] {
        minheap.push(Reverse(x));
    }
    println!("{:?}", minheap.pop().map(|Reverse(x)| x));
    let mut scores: HashMap<&str, Vec<u32>> = HashMap::new();
    scores.entry("ann").or_default().push(90);
    scores.entry("ann").or_default().push(80);
    scores.entry("bob").or_insert_with(Vec::new).push(70);
    let mut names: Vec<_> = scores.iter().map(|(k, v)| (k.to_string(), v.iter().sum::<u32>())).collect();
    names.sort();
    println!("{:?}", names);
    let bt: BTreeMap<i32, char> = vec![(3, 'c'), (1, 'a'), (2, 'b')].into_iter().collect();
    println!("{:?}", bt);
    println!("{:?} {:?}", bt.keys().next(), bt.values().last());
}
