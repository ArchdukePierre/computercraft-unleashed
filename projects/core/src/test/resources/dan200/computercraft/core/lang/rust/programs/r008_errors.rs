use std::fmt;
use std::num::ParseIntError;

#[derive(Debug)]
enum AppError {
    Parse(ParseIntError),
    Negative(i64),
}

impl fmt::Display for AppError {
    fn fmt(&self, f: &mut fmt::Formatter) -> fmt::Result {
        match self {
            AppError::Parse(e) => write!(f, "parse error: {}", e),
            AppError::Negative(n) => write!(f, "{} is negative", n),
        }
    }
}

impl From<ParseIntError> for AppError {
    fn from(e: ParseIntError) -> Self {
        AppError::Parse(e)
    }
}

fn parse_positive(s: &str) -> Result<i64, AppError> {
    let n: i64 = s.trim().parse()?;
    if n < 0 {
        return Err(AppError::Negative(n));
    }
    Ok(n)
}

fn sum_all(items: &[&str]) -> Result<i64, AppError> {
    let mut total = 0;
    for item in items {
        total += parse_positive(item)?;
    }
    Ok(total)
}

fn first_char_upper(s: &str) -> Option<char> {
    let c = s.chars().next()?;
    Some(c.to_ascii_uppercase())
}

fn main() {
    println!("{:?}", parse_positive("42"));
    match parse_positive("-7") {
        Ok(n) => println!("ok {}", n),
        Err(e) => println!("error: {}", e),
    }
    match parse_positive("abc") {
        Ok(n) => println!("ok {}", n),
        Err(e) => println!("error: {}", e),
    }
    println!("{:?}", sum_all(&["1", "2", " 3 "]).unwrap());
    if let Err(e) = sum_all(&["1", "x"]) {
        println!("sum failed: {}", e);
    }
    println!("{:?} {:?}", first_char_upper("rust"), first_char_upper(""));
    let r: Result<u8, _> = "300".parse::<u8>();
    println!("{:?}", r);
    let e = "".parse::<i32>().unwrap_err();
    println!("{}", e);
    let v: Result<Vec<i32>, _> = "1 2 3".split(' ').map(|s| s.parse::<i32>()).collect();
    println!("{:?}", v);
    let w: Option<Vec<i32>> = vec![Some(1), None].into_iter().collect();
    println!("{:?}", w);
}
