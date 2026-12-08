fn main() {
    let v: Vec<i32> = vec![1, 2, 3];
    let total: i32 = v.iter().sum();
    println!("total {}", total);
    let mut x: u8 = 250;
    for _ in 0..3 {
        x = x.wrapping_add(3);
    }
    println!("wrapped {}", x);
    println!("{:?} {:?}", 200u8.checked_add(100), 200u8.checked_add(50));
    println!("{}", 200u8.saturating_add(100));
    println!("{:?}", 5i32.overflowing_sub(10));
    let big: i32 = 2147483600;
    let mut acc = big;
    for i in 0..100 {
        acc += i;
    }
    println!("unreachable {}", acc);
}
