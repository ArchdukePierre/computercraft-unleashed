use std::cell::{Cell, RefCell};
use std::collections::HashMap;
use std::rc::{Rc, Weak};

#[derive(Debug)]
struct Node {
    val: i32,
    children: RefCell<Vec<Rc<Node>>>,
    parent: RefCell<Weak<Node>>,
}

struct Counter {
    hits: Cell<u32>,
}

impl Counter {
    fn hit(&self) { self.hits.set(self.hits.get() + 1); }
}

fn main() {
    let shared = Rc::new(RefCell::new(vec![1, 2]));
    let a = Rc::clone(&shared);
    let b = shared.clone();
    a.borrow_mut().push(3);
    b.borrow_mut().push(4);
    println!("{:?} count={}", shared.borrow(), Rc::strong_count(&shared));
    {
        let v = shared.borrow();
        println!("len {}", v.len());
    }
    let leaf = Rc::new(Node { val: 3, children: RefCell::new(vec![]), parent: RefCell::new(Weak::new()) });
    println!("leaf parent = {:?}", leaf.parent.borrow().upgrade().map(|p| p.val));
    let branch = Rc::new(Node { val: 5, children: RefCell::new(vec![Rc::clone(&leaf)]), parent: RefCell::new(Weak::new()) });
    *leaf.parent.borrow_mut() = Rc::downgrade(&branch);
    println!("leaf parent = {:?}", leaf.parent.borrow().upgrade().map(|p| p.val));
    println!("branch children = {:?}", branch.children.borrow().iter().map(|c| c.val).collect::<Vec<_>>());
    let c = Counter { hits: Cell::new(0) };
    c.hit();
    c.hit();
    println!("hits {}", c.hits.get());
    let cache: RefCell<HashMap<u64, u64>> = RefCell::new(HashMap::new());
    fn fib(n: u64, cache: &RefCell<HashMap<u64, u64>>) -> u64 {
        if n < 2 { return n; }
        if let Some(&v) = cache.borrow().get(&n) { return v; }
        let r = fib(n - 1, cache) + fib(n - 2, cache);
        cache.borrow_mut().insert(n, r);
        r
    }
    println!("fib 80 = {}", fib(80, &cache));
    let value = Rc::new(5);
    let v2 = value.clone();
    println!("{} {}", *value + *v2, Rc::ptr_eq(&value, &v2));
    let x = RefCell::new(String::from("hi"));
    x.borrow_mut().push_str(" there");
    let len = x.borrow().len();
    println!("{} {}", x.borrow(), len);
    let swapped = x.replace(String::from("new"));
    println!("{} {}", swapped, x.into_inner());
}
