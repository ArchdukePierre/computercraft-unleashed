use std::cell::RefCell;
use std::rc::Rc;

#[derive(Debug)]
struct Node {
    value: i32,
    next: Option<Rc<RefCell<Node>>>,
}

struct List {
    head: Option<Rc<RefCell<Node>>>,
    len: usize,
}

impl List {
    fn new() -> Self { List { head: None, len: 0 } }
    fn push_front(&mut self, v: i32) {
        let node = Rc::new(RefCell::new(Node { value: v, next: self.head.take() }));
        self.head = Some(node);
        self.len += 1;
    }
    fn to_vec(&self) -> Vec<i32> {
        let mut out = Vec::new();
        let mut cur = self.head.clone();
        while let Some(node) = cur {
            out.push(node.borrow().value);
            cur = node.borrow().next.clone();
        }
        out
    }
    fn double_all(&self) {
        let mut cur = self.head.clone();
        while let Some(node) = cur {
            node.borrow_mut().value *= 2;
            cur = node.borrow().next.clone();
        }
    }
}

struct Stack<T> {
    items: Option<Box<Item<T>>>,
}

struct Item<T> {
    value: T,
    below: Option<Box<Item<T>>>,
}

impl<T: std::fmt::Display> Stack<T> {
    fn push(&mut self, value: T) {
        let below = self.items.take();
        self.items = Some(Box::new(Item { value, below }));
    }
    fn pop(&mut self) -> Option<T> {
        self.items.take().map(|item| {
            self.items = item.below;
            item.value
        })
    }
    fn peek(&self) -> Option<&T> {
        self.items.as_ref().map(|item| &item.value)
    }
}

fn main() {
    let mut list = List::new();
    for v in 1..=4 {
        list.push_front(v);
    }
    println!("{:?} len {}", list.to_vec(), list.len);
    list.double_all();
    println!("{:?}", list.to_vec());
    let mut s = Stack { items: None };
    s.push("a");
    s.push("b");
    s.push("c");
    println!("{:?}", s.peek());
    println!("{:?} {:?}", s.pop(), s.pop());
    println!("{:?} {:?}", s.pop(), s.pop());
    let shared = Rc::new(RefCell::new(vec![1]));
    let others: Vec<Rc<RefCell<Vec<i32>>>> = (0..3).map(|_| Rc::clone(&shared)).collect();
    for (i, o) in others.iter().enumerate() {
        o.borrow_mut().push(i as i32 + 10);
    }
    println!("{:?} {}", shared.borrow(), Rc::strong_count(&shared));
}
