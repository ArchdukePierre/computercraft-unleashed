use std::cmp::Reverse;
use std::collections::{BTreeMap, BTreeSet, BinaryHeap};

fn dijkstra(adj: &Vec<Vec<(usize, u32)>>, src: usize) -> Vec<Option<u32>> {
    let mut dist: Vec<Option<u32>> = vec![None; adj.len()];
    let mut heap = BinaryHeap::new();
    dist[src] = Some(0);
    heap.push(Reverse((0u32, src)));
    while let Some(Reverse((d, u))) = heap.pop() {
        if let Some(best) = dist[u] {
            if d > best {
                continue;
            }
        }
        for &(v, w) in &adj[u] {
            let nd = d + w;
            if dist[v].map_or(true, |cur| nd < cur) {
                dist[v] = Some(nd);
                heap.push(Reverse((nd, v)));
            }
        }
    }
    dist
}

fn main() {
    let mut scores: BTreeMap<String, Vec<u32>> = BTreeMap::new();
    for (name, s) in [("zed", 70), ("amy", 95), ("bob", 82), ("amy", 88), ("zed", 91), ("cat", 60)] {
        scores.entry(name.to_string()).or_insert_with(Vec::new).push(s);
    }
    for (name, list) in &scores {
        let avg = list.iter().sum::<u32>() as f64 / list.len() as f64;
        println!("{:<4} {:?} avg {:.1}", name, list, avg);
    }
    println!("{:?}", scores.keys().collect::<Vec<_>>());
    println!("{:?}", scores.first_key_value());
    println!("{:?}", scores.range("b".to_string().."d".to_string()).map(|(k, _)| k.as_str()).collect::<Vec<_>>());
    let mut heap = BinaryHeap::new();
    for x in [5, 1, 8, 3, 9, 2] {
        heap.push(x);
    }
    println!("{:?} {}", heap.peek(), heap.len());
    let mut out = vec![];
    while let Some(x) = heap.pop() {
        out.push(x);
    }
    println!("{:?}", out);
    let mut minheap = BinaryHeap::new();
    for x in [5, 1, 8, 3] {
        minheap.push(Reverse(x));
    }
    println!("{:?}", minheap.pop().map(|Reverse(x)| x));
    let sorted = BinaryHeap::from(vec![4, 7, 1]).into_sorted_vec();
    println!("{:?}", sorted);
    let set: BTreeSet<char> = "mississippi".chars().collect();
    println!("{:?}", set);
    println!("{:?} {:?}", set.iter().next(), set.iter().next_back());
    let adj = vec![vec![(1, 4), (2, 1)], vec![(3, 1)], vec![(1, 2), (3, 5)], vec![], vec![]];
    let d = dijkstra(&adj, 0);
    println!("{:?}", d);
    let mut bt = BTreeMap::new();
    bt.insert(3, "c");
    bt.insert(1, "a");
    bt.insert(2, "b");
    println!("{:?}", bt);
    println!("{:?}", bt.remove(&2));
    println!("{:?} {:?}", bt.get(&1), bt.get(&2));
    println!("{:?}", bt.last_key_value());
    println!("{}", bt.contains_key(&3));
}
