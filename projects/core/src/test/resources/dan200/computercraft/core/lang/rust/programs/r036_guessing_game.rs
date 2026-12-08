use std::cmp::Ordering;
use std::io;

fn main() {
    println!("Guess the number!");
    let secret_number = 42;
    loop {
        println!("Please input your guess.");
        let mut guess = String::new();
        let read = io::stdin().read_line(&mut guess).expect("Failed to read line");
        if read == 0 {
            println!("No more input");
            break;
        }
        let guess: u32 = match guess.trim().parse() {
            Ok(num) => num,
            Err(_) => {
                println!("That's not a number!");
                continue;
            }
        };
        println!("You guessed: {guess}");
        match guess.cmp(&secret_number) {
            Ordering::Less => println!("Too small!"),
            Ordering::Greater => println!("Too big!"),
            Ordering::Equal => {
                println!("You win!");
                break;
            }
        }
    }
}
