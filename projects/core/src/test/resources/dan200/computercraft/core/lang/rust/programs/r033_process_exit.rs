use std::process;

fn check(n: i32) -> Result<i32, String> {
    if n > 10 { Err(format!("{} is too big", n)) } else { Ok(n * 2) }
}

fn main() {
    println!("{:?}", check(3));
    match check(42) {
        Ok(v) => println!("{}", v),
        Err(e) => {
            println!("error: {}", e);
            process::exit(0);
        }
    }
    println!("not reached");
}
