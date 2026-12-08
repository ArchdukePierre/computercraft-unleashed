fn main() {
    let a = vec![1, 2];
    let b = vec![1, 3];
    println!("checking");
    assert_eq!(a, b, "vectors differ at {}", 1);
}
