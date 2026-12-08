use std::collections::HashMap;
fn counts<T: std::hash::Hash + Eq + Clone, I: IntoIterator<Item = T>>(items: I) -> HashMap<T, usize> {
    let mut m = HashMap::new();
    for i in items {
        *m.entry(i).or_default() += 1;
    }
    m
}
fn firsts<I: IntoIterator>(items: I) -> Vec<I::Item> {
    items.into_iter().take(2).collect()
}
fn main() {
    let cs = counts("hello world".chars());
    let v: Vec<_> = cs.into_iter().filter(|(_, n)| *n > 1).collect();
    println!("{}", v.len());
    let f = firsts(vec![1, 2, 3]);
    let g: Vec<i32> = f.iter().map(|x| x * 2).collect();
    println!("{:?}", g);
    let c2 = counts(vec!["a", "b", "a"]);
    let mut w: Vec<(&&str, &usize)> = c2.iter().filter(|(k, _)| k.len() == 1).collect();
    w.sort();
    println!("{:?}", w);
}
