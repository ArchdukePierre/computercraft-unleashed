use std::rc::Rc;

#[derive(Debug)]
enum List {
    Cons(i32, Rc<List>),
    Nil,
}

use List::{Cons, Nil};

fn count_in(r: Rc<List>) -> usize {
    Rc::strong_count(&r)
}

fn main() {
    let a = Rc::new(Cons(5, Rc::new(Cons(10, Rc::new(Nil)))));
    println!("count after creating a = {}", Rc::strong_count(&a));
    let b = Cons(3, Rc::clone(&a));
    println!("count after creating b = {}", Rc::strong_count(&a));
    {
        let c = Cons(4, Rc::clone(&a));
        println!("count after creating c = {}", Rc::strong_count(&a));
        if let Cons(v, _) = &c {
            println!("c starts with {}", v);
        }
    }
    println!("count after c goes out of scope = {}", Rc::strong_count(&a));
    println!("inside a call {}", count_in(Rc::clone(&a)));
    println!("after the call {}", Rc::strong_count(&a));
    let shared = Rc::new(String::from("shared"));
    let list: Vec<Rc<String>> = (0..4).map(|_| Rc::clone(&shared)).collect();
    println!("{} {}", Rc::strong_count(&shared), list.len());
    drop(list);
    println!("{}", Rc::strong_count(&shared));
    let x = Rc::new(5);
    let y = Rc::clone(&x);
    let r = Rc::try_unwrap(x);
    println!("{:?}", r.is_err());
    drop(r);
    println!("{}", Rc::strong_count(&y));
    let z = Rc::new(vec![1, 2]);
    let z2 = Rc::clone(&z);
    drop(z2);
    match Rc::try_unwrap(z) {
        Ok(v) => println!("unwrapped {:?}", v),
        Err(_) => println!("still shared"),
    }
    if let Cons(n, _) = &b {
        println!("b {}", n);
    }
}
