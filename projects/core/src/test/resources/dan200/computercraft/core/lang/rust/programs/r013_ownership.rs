#[derive(Debug, Clone)]
struct Item {
    name: String,
    qty: u32,
}

fn total(items: &[Item]) -> u32 {
    items.iter().map(|i| i.qty).sum()
}

fn bump(items: &mut Vec<Item>) {
    for it in items.iter_mut() {
        it.qty += 1;
    }
    items.push(Item { name: "new".into(), qty: 1 });
}

fn take(item: Item) -> String {
    format!("took {}", item.name)
}

fn longest<'a>(a: &'a str, b: &'a str) -> &'a str {
    if a.len() >= b.len() { a } else { b }
}

fn first_word(s: &str) -> &str {
    s.split(' ').next().unwrap_or("")
}

fn main() {
    let mut items = vec![
        Item { name: "apple".to_string(), qty: 3 },
        Item { name: "pear".to_string(), qty: 2 },
    ];
    println!("{}", total(&items));
    bump(&mut items);
    println!("{} {:?}", total(&items), items.last().unwrap());
    let copy = items[0].clone();
    items[0].qty = 100;
    println!("{} {}", copy.qty, items[0].qty);
    println!("{}", take(copy));
    let a = String::from("hello there");
    let b = "hi";
    println!("{}", longest(&a, b));
    println!("{}", first_word(&a));
    let mut x = 5;
    let r = &mut x;
    *r += 1;
    println!("{}", x);
    let mut v = vec![1, 2, 3];
    {
        let first = &mut v[0];
        *first = 10;
    }
    let last = v.last_mut().unwrap();
    *last *= 2;
    println!("{:?}", v);
    let mut s = String::from("ab");
    let t = &mut s;
    t.push('c');
    println!("{}", s);
    let boxed: Box<i32> = Box::new(41);
    let unboxed = *boxed + 1;
    println!("{}", unboxed);
    let mut arr = [1, 2, 3];
    for x in arr.iter_mut() {
        *x *= 3;
    }
    println!("{:?}", arr);
    let mut a2 = [[0u8; 3]; 2];
    a2[1][1] = 7;
    let b2 = a2;
    a2[0][0] = 9;
    println!("{:?} {:?}", a2, b2);
    let mut p = (1, 2);
    let q = p;
    p.0 = 50;
    println!("{:?} {:?}", p, q);
    std::mem::swap(&mut p.0, &mut p.1);
    println!("{:?}", p);
    let mut names = vec!["x".to_string(), "y".to_string()];
    let taken = std::mem::take(&mut names[0]);
    println!("{:?} {:?}", taken, names);
    let old = std::mem::replace(&mut names, vec!["z".to_string()]);
    println!("{:?} {:?}", old, names);
}
