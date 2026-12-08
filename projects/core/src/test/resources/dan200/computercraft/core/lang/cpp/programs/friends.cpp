#include <iostream>
class Account;
class Auditor {
public:
    static int peek(const Account& a);
};
class Account {
    int balance;
    friend class Bank;
    friend int Auditor::peek(const Account&);
    friend std::ostream& operator<<(std::ostream& os, const Account& a) { return os << "Account(" << a.balance << ")"; }
    friend bool operator<(const Account& a, const Account& b) { return a.balance < b.balance; }
public:
    explicit Account(int b) : balance(b) {}
};
class Bank {
public:
    static void transfer(Account& from, Account& to, int amount) {
        from.balance -= amount;
        to.balance += amount;
    }
};
int Auditor::peek(const Account& a) { return a.balance; }
int main() {
    Account x(100), y(50);
    Bank::transfer(x, y, 30);
    std::cout << x << " " << y << " " << Auditor::peek(x) << " " << (x < y) << " " << (y < x) << "\n";
    return 0;
}
