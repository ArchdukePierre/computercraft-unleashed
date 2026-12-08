use std::cell::RefCell;
use std::rc::Rc;

type Link = Option<Rc<RefCell<Node>>>;

struct Node {
    val: i32,
    next: Link,
}

struct Queue {
    head: Link,
    tail: Link,
    len: usize,
}

impl Queue {
    fn new() -> Self {
        Queue { head: None, tail: None, len: 0 }
    }

    fn push(&mut self, val: i32) {
        let node = Rc::new(RefCell::new(Node { val, next: None }));
        match self.tail.take() {
            Some(old) => old.borrow_mut().next = Some(Rc::clone(&node)),
            None => self.head = Some(Rc::clone(&node)),
        }
        self.tail = Some(node);
        self.len += 1;
    }

    fn pop(&mut self) -> Option<i32> {
        self.head.take().map(|old| {
            match old.borrow_mut().next.take() {
                Some(next) => self.head = Some(next),
                None => {
                    self.tail.take();
                }
            }
            self.len -= 1;
            let v = old.borrow().val;
            v
        })
    }
}

fn main() {
    let mut q = Queue::new();
    for i in 1..=5 {
        q.push(i * 10);
    }
    println!("len {}", q.len);
    while let Some(v) = q.pop() {
        print!("{} ", v);
    }
    println!();
    println!("len {} {}", q.len, q.head.is_none());
    q.push(7);
    if let Some(h) = &q.head {
        println!("head {} count {}", h.borrow().val, Rc::strong_count(h));
    }
}
