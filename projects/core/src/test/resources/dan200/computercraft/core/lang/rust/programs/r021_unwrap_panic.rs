fn main() {
    let m: Option<i32> = None;
    println!("start");
    let r: Result<i32, String> = Err("boom".to_string());
    match r {
        Ok(v) => println!("{}", v),
        Err(ref e) => println!("err {}", e),
    }
    println!("{}", m.unwrap());
}
