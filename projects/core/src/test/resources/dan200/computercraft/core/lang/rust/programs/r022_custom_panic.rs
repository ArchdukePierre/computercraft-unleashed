#[derive(Debug)]
struct Account { balance: i64 }

impl Account {
    fn withdraw(&mut self, amount: i64) {
        if amount > self.balance {
            panic!("insufficient funds: have {}, need {}", self.balance, amount);
        }
        self.balance -= amount;
    }
}

fn main() {
    let mut a = Account { balance: 100 };
    a.withdraw(30);
    println!("{:?}", a);
    assert_eq!(a.balance, 70);
    assert!(a.balance > 0, "balance must be positive");
    a.withdraw(500);
    println!("never");
}
