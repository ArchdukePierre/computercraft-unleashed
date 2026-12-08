fn divide(a: i32, b: i32) -> i32 { a / b }
fn main() {
    println!("{}", divide(7, 2));
    let zero = "0".parse::<i32>().unwrap();
    println!("{}", divide(1, zero));
}
