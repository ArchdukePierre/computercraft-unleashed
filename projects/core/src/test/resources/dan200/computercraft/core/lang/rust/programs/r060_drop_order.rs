struct Noisy(&'static str);

impl Drop for Noisy {
    fn drop(&mut self) {
        println!("drop {}", self.0);
    }
}

struct Pair {
    first: Noisy,
    second: Noisy,
}

impl Drop for Pair {
    fn drop(&mut self) {
        println!("drop pair");
    }
}

fn make(name: &'static str) -> Noisy {
    let temp = Noisy("temp in make");
    println!("making {}", name);
    let _ = temp.0;
    Noisy(name)
}

fn takes(n: Noisy) {
    println!("took {}", n.0);
}

fn early(flag: bool) -> i32 {
    let _a = Noisy("early a");
    if flag {
        let _b = Noisy("early b");
        return 1;
    }
    let _c = Noisy("early c");
    2
}

fn main() {
    let _x = Noisy("x");
    let p = Pair { first: Noisy("first"), second: Noisy("second") };
    let m = make("made");
    takes(Noisy("arg"));
    println!("early {}", early(true));
    println!("early {}", early(false));
    for i in 0..3 {
        let _l = Noisy("loop");
        if i == 1 {
            println!("continue");
            continue;
        }
        if i == 2 {
            println!("break");
            break;
        }
        println!("iteration {}", i);
    }
    let v = vec![Noisy("v1"), Noisy("v2")];
    println!("vec of {}", v.len());
    let mut r = Noisy("r1");
    println!("{}", r.0);
    r = Noisy("r2");
    println!("{}", r.0);
    let boxed: Box<Noisy> = Box::new(Noisy("boxed"));
    println!("{}", boxed.0);
    let opt = Some(Noisy("some"));
    let none: Option<Noisy> = None;
    println!("{} {}", opt.is_some(), none.is_none());
    let moved = Noisy("moved");
    let kept = vec![moved];
    println!("kept {}", kept.len());
    let _ = p.first.0;
    println!("{}", m.0);
    println!("end of main");
}
