struct XorShift { s: u64 }
impl XorShift {
    fn next(&mut self) -> u64 {
        let mut x = self.s;
        x ^= x << 13;
        x ^= x >> 7;
        x ^= x << 17;
        self.s = x;
        x
    }
}

struct Lcg(u64);
impl Lcg {
    fn next(&mut self) -> u32 {
        self.0 = self.0.wrapping_mul(6364136223846793005).wrapping_add(1442695040888963407);
        (self.0 >> 33) as u32
    }
}

fn fnv1a(s: &str) -> u64 {
    let mut h: u64 = 0xcbf29ce484222325;
    for b in s.bytes() {
        h ^= b as u64;
        h = h.wrapping_mul(0x100000001b3);
    }
    h
}

fn splitmix(state: &mut u64) -> u64 {
    *state = state.wrapping_add(0x9E3779B97F4A7C15);
    let mut z = *state;
    z = (z ^ (z >> 30)).wrapping_mul(0xBF58476D1CE4E5B9);
    z = (z ^ (z >> 27)).wrapping_mul(0x94D049BB133111EB);
    z ^ (z >> 31)
}

fn main() {
    let mut r = XorShift { s: 88172645463325252 };
    let v: Vec<u64> = (0..5).map(|_| r.next()).collect();
    println!("{:?}", v);
    let mut l = Lcg(42);
    println!("{:?}", (0..5).map(|_| l.next()).collect::<Vec<_>>());
    println!("{} {} {}", fnv1a(""), fnv1a("a"), fnv1a("hello world"));
    let mut st = 1234567u64;
    println!("{} {}", splitmix(&mut st), splitmix(&mut st));
    let a: i64 = -1234567890123;
    let b: i64 = 987654321987;
    println!("{} {} {}", a.wrapping_mul(b), a.wrapping_add(i64::MAX), a.wrapping_sub(i64::MIN));
    println!("{} {} {}", a & b, a | b, a ^ b);
    println!("{} {} {}", !a, a >> 3, a << 20);
    println!("{} {}", i64::MIN >> 63, (i64::MIN as u64) >> 63);
    println!("{} {}", (-1i64) as u64, u64::MAX as i64);
    println!("{} {}", 0xDEADBEEFCAFEBABEu64.rotate_left(13), 0xDEADBEEFCAFEBABEu64.rotate_right(7));
    println!("{} {}", 0xDEADBEEFCAFEBABEu64.count_ones(), 0xDEADBEEFCAFEBABEu64.leading_zeros());
    println!("{} {}", 0xDEADBEEFCAFEBABEu64.trailing_zeros(), (1u64 << 63).trailing_zeros());
    println!("{} {}", u64::MAX.wrapping_add(2), 0u64.wrapping_sub(1));
    println!("{} {}", i64::MAX.wrapping_add(1), i64::MIN.wrapping_neg());
    println!("{:x} {:X} {:b}", 0xDEADBEEFCAFEBABEu64, u64::MAX, 1u64 << 60);
    println!("{:?} {:?}", u64::MAX.checked_add(1), 5u64.checked_sub(6));
    println!("{} {}", u64::MAX / 3, u64::MAX % 1000);
    println!("{} {}", (u64::MAX >> 1) as i64, ((1u64 << 53) + 1) as f64);
    let mut h: u64 = 0;
    for i in 0..1000u64 {
        h = h.rotate_left(5) ^ i.wrapping_mul(0x9E3779B97F4A7C15);
    }
    println!("{}", h);
    let x: usize = 1 << 40;
    println!("{} {}", x.wrapping_mul(x), x.wrapping_mul(3) >> 2);
    let s: i64 = -5;
    println!("{} {} {}", s >> 1, s << 62, (s as u64) >> 60);
    println!("{}", 12345678901234567890u64 ^ 9876543210987654321u64);
    println!("{}", (12345678901234567890u64 & 0xFFFF_FFFF) | (1 << 40));
    println!("{}", 0x8000_0000_0000_0000u64 | 1);
    let mut acc = 0u64;
    for i in 1..=50u64 { acc = acc.wrapping_mul(31).wrapping_add(i * i); }
    println!("{}", acc);
    println!("{}", i64::MIN.wrapping_mul(-1));
    println!("{}", (-7i64).wrapping_mul(3_000_000_000_000_000_000i64 / 1000));
}
