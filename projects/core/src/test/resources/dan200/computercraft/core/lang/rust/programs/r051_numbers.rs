fn gcd(a: u64, b: u64) -> u64 {
    if b == 0 { a } else { gcd(b, a % b) }
}

fn is_prime(n: u32) -> bool {
    if n < 2 {
        return false;
    }
    let mut i = 2;
    while i * i <= n {
        if n % i == 0 {
            return false;
        }
        i += 1;
    }
    true
}

fn main() {
    println!("{} {}", gcd(48, 18), gcd(1071, 462));
    let primes: Vec<u32> = (1..60).filter(|&n| is_prime(n)).collect();
    println!("{:?}", primes);
    println!("{} {} {}", i32::MAX, i32::MIN, u8::MAX);
    println!("{} {}", i64::MAX, i64::MIN);
    println!("{} {}", u64::MAX, u32::MAX);
    println!("{:?} {:?}", 200u8.checked_add(100), 200u8.checked_add(50));
    println!("{} {}", 200u8.wrapping_add(100), 250u8.saturating_add(10));
    println!("{} {}", 5u32.saturating_sub(10), (-128i8).wrapping_neg());
    println!("{} {}", i32::MAX.wrapping_add(1), (-7i32).rem_euclid(3));
    println!("{} {} {}", -7 / 2, -7 % 2, (-7i32).div_euclid(2));
    println!("{} {}", 2i64.pow(40), 3u64.pow(20));
    println!("{} {}", (-5i32).abs(), (-5i32).signum());
    println!("{} {}", 17 / 5, 17 % 5);
    println!("{}", 255 as u8 as i8);
    println!("{} {}", -1i32 as u32, 300i32 as u8);
    println!("{} {}", 3.99f64 as i32, -3.99f64 as i32);
    println!("{} {}", 1e20 as i32, f64::NAN as i32);
    println!("{}", 'A' as u8 + 2);
    println!("{}", (b'a' + 3) as char);
    println!("{:b} {:o} {:x} {:X} {:#x} {:#b}", 42, 42, 255, 255, 255, 5);
    println!("{:08b} {:#010x}", 5u8, 255);
    println!("{} {}", 0b1010 & 0b0110, 0b1010 | 0b0110);
    println!("{} {} {}", 0b1010 ^ 0b0110, 1u32 << 10, 1024 >> 3);
    println!("{} {}", !0u8, !5i32);
    println!("{} {}", u32::MAX.count_ones(), 40u32.trailing_zeros());
    println!("{} {}", 1u64 << 40, (1u64 << 63) >> 60);
    println!("{}", i64::MAX / 3);
    println!("{}", 12345678901234567i64 * 3);
    println!("{}", 9007199254740993i64);
    println!("{}", 9007199254740993i64 + 2);
    println!("{}", u64::MAX - 1);
    println!("{}", (u64::MAX / 7) * 3);
    println!("{}", i64::MIN + 1);
    println!("{:?}", i64::MAX.checked_mul(2));
    println!("{:?}", 10i64.checked_div(0));
    println!("{}", 1_000_000i64 * 1_000_000);
    println!("{}", 0xFFi32 + 0o17 + 0b11);
    println!("{}", usize::MAX);
    println!("{}", (12345u32).to_string().len());
    println!("{:5}|{:<5}|{:^5}|{:>5}|{:05}|{:+}", 42, 42, 42, 42, 42, 42);
    println!("{:5}|{:<5}|{:^5}|{:>5}|{:05}", -42, -42, -42, -42, -42);
    println!("{}", u128::MAX);
    println!("{}", i128::MIN);
    println!("{}", 2u128.pow(100));
    let big: u64 = 18_000_000_000_000_000_000;
    println!("{}", big);
    println!("{}", big % 1000);
    println!("{}", i64::MAX.to_string().len());
    println!("{}", (-17i64).abs() as u64);
    println!("{} {}", 7u32.leading_zeros(), 255u8.reverse_bits());
    println!("{}", 10i32.pow(9));
    println!("{}", 1u64.rotate_left(65));
    println!("{}", i16::MAX as i32 + 1);
    println!("{} {}", 100i32.min(5), 3.max(9));
    println!("{}", 15.clamp(0, 10));
    println!("{}", (2.0f64).powf(0.5));
    println!("{} {} {}", 7.0f64.sqrt(), (1.0f64).exp(), std::f64::consts::E.ln());
    println!("{} {} {} {}", 2.5f64.round(), -2.5f64.round(), 2.4f64.ceil(), -2.4f64.floor());
    println!("{} {}", 3.7f64.trunc(), 3.7f64.fract());
    println!("{} {}", (0.5f64).sin(), (1.0f64).atan2(1.0));
    println!("{} {}", 10f64.log10(), 8f64.log2());
    println!("{}", f64::EPSILON);
    println!("{} {}", 1.0f64.max(f64::NAN), f64::NAN.min(2.0));
    println!("{} {}", (0.1f64 + 0.2 == 0.3), ((0.1f64 + 0.2) - 0.3).abs() < f64::EPSILON);
    println!("{}", 5 as f64 / 2 as f64);
    println!("{}", (7.0f64 / 0.0).is_infinite());
    println!("{}", (0.0f64 / 0.0).is_nan());
    println!("{}", 1e300 * 1e10);
    println!("{} {}", -0.0f64 == 0.0, 100.0f64.to_string());
    println!("{} {} {}", 1.5e-7, 2.0e-5, 123e30);
}
