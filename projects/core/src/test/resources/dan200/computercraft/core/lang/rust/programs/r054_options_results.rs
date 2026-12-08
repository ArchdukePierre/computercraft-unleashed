#[derive(Debug, PartialEq)]
enum ParseError {
    Empty,
    BadNumber(String),
}

fn parse_list(s: &str) -> Result<Vec<i32>, ParseError> {
    if s.trim().is_empty() {
        return Err(ParseError::Empty);
    }
    s.split(',')
        .map(|p| p.trim().parse::<i32>().map_err(|_| ParseError::BadNumber(p.trim().to_string())))
        .collect()
}

fn first_even(v: &[i32]) -> Option<&i32> {
    v.iter().find(|x| *x % 2 == 0)
}

fn div(a: f64, b: f64) -> Result<f64, String> {
    if b == 0.0 {
        Err(String::from("division by zero"))
    } else {
        Ok(a / b)
    }
}

fn chain(a: f64, b: f64, c: f64) -> Result<f64, String> {
    let x = div(a, b)?;
    let y = div(x, c)?;
    Ok(x + y)
}

fn get_name(id: u32) -> Option<&'static str> {
    match id {
        1 => Some("ann"),
        2 => Some("bob"),
        _ => None,
    }
}

fn initials(id: u32) -> Option<char> {
    let name = get_name(id)?;
    name.chars().next().map(|c| c.to_ascii_uppercase())
}

fn main() {
    println!("{:?}", parse_list("1, 2, 3"));
    println!("{:?}", parse_list("1, x, 3"));
    println!("{:?}", parse_list("  "));
    println!("{:?} {:?}", first_even(&[1, 3, 4, 6]), first_even(&[1]));
    println!("{:?} {:?}", chain(10.0, 2.0, 5.0), chain(1.0, 0.0, 1.0));
    println!("{:?} {:?}", initials(2), initials(9));
    let mut o = Some(3);
    println!("{:?} {:?}", o.take(), o);
    println!("{:?}", o.get_or_insert_with(|| 10));
    println!("{:?} {:?}", o.replace(20), o);
    if let Some(x) = o.as_mut() {
        *x += 1;
    }
    println!("{:?}", o);
    println!("{:?} {:?}", Some(4).filter(|x| x % 2 == 1), Some(1).xor(None::<i32>));
    println!("{:?} {:?}", Some(1).zip(Some("a")), Some(2).or(Some(3)));
    println!("{:?} {:?}", None.or(Some(3)), Some(5).and(Some("x")));
    println!("{} {}", Some(2).map_or_else(|| -1, |v| v * 3), None::<i32>.unwrap_or_else(|| 7));
    println!("{:?} {:?}", Some(5).ok_or("none"), None::<i32>.ok_or_else(|| format!("missing {}", 1)));
    println!("{} {}", Some(3).is_some_and(|x| x > 2), None::<i32>.is_none());
    let r: Result<i32, String> = Ok(3);
    println!("{:?} {:?} {:?}", r.as_ref().ok(), r.as_ref().err(), r.as_ref().map(|x| x * 2));
    let e: Result<i32, String> = Err("bad".into());
    println!("{:?} {} {}", e.as_ref().map_err(|s| s.len()), e.clone().unwrap_or(0), e.clone().unwrap_or_default());
    println!("{} {}", e.is_err(), r.is_ok());
    println!("{:?}", r.and_then(|x| if x > 2 { Ok(x * 100) } else { Err("small".to_string()) }));
    let results = vec![Ok(1), Err("x"), Ok(3)];
    let oks: Vec<i32> = results.iter().filter_map(|r| r.ok()).collect();
    println!("{:?}", oks);
    let all: Result<Vec<i32>, &str> = results.into_iter().collect();
    println!("{:?}", all);
    let opts = vec![Some(1), Some(2), None];
    let summed: Option<i32> = opts.iter().copied().sum();
    println!("{:?}", summed);
    let flat: Vec<i32> = opts.into_iter().flatten().collect();
    println!("{:?}", flat);
    println!("{:?}", "42".parse::<i32>().ok().and_then(|n| n.checked_mul(1000000000)));
    println!("{:?} {:?} {:?}", "+5".parse::<i32>(), " 5".parse::<i32>().is_err(), "".parse::<i32>().map_err(|e| e.to_string()));
    println!("{:?}", "-0".parse::<i32>());
    println!("{:?}", "3.14".parse::<f32>());
    println!("{:?}", "1e3".parse::<f64>());
    println!("{:?}", "inf".parse::<f64>());
    println!("{:?}", "true".parse::<bool>());
    println!("{:?}", "x".parse::<char>());
    println!("{}", "256".parse::<u8>().unwrap_err());
    println!("{}", "-1".parse::<u32>().unwrap_err());
    println!("{}", "abc".parse::<i64>().unwrap_err());
    println!("{}", "1.5.2".parse::<f64>().unwrap_err());
}
