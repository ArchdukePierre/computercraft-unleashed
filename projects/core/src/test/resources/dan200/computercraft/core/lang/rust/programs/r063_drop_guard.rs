struct Indent<'a> {
    depth: &'a std::cell::Cell<usize>,
}

impl<'a> Indent<'a> {
    fn new(depth: &'a std::cell::Cell<usize>) -> Self {
        depth.set(depth.get() + 1);
        Indent { depth }
    }
}

impl<'a> Drop for Indent<'a> {
    fn drop(&mut self) {
        self.depth.set(self.depth.get() - 1);
    }
}

fn log(depth: &std::cell::Cell<usize>, msg: &str) {
    println!("{}{}", "  ".repeat(depth.get()), msg);
}

fn walk(depth: &std::cell::Cell<usize>, n: u32) {
    let _g = Indent::new(depth);
    log(depth, &format!("enter {}", n));
    if n > 0 {
        walk(depth, n - 1);
    }
    log(depth, &format!("leave {}", n));
}

fn main() {
    let depth = std::cell::Cell::new(0);
    walk(&depth, 2);
    log(&depth, "done");
    {
        let _a = Indent::new(&depth);
        let _b = Indent::new(&depth);
        log(&depth, "two guards");
    }
    log(&depth, "after guards");
}
