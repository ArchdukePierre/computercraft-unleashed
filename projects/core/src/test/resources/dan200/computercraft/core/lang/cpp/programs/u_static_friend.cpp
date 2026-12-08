#include <iostream>
#include <string>
class Account {
public:
    explicit Account(std::string owner, double balance = 0) : owner_(std::move(owner)), balance_(balance), id_(++next_id_) { ++open_; }
    Account(const Account& o) : owner_(o.owner_ + " (copy)"), balance_(o.balance_), id_(++next_id_) { ++open_; }
    ~Account() { --open_; }
    static int open() { return open_; }
    friend void transfer(Account& from, Account& to, double amount);
    friend class Auditor;
    int id() const { return id_; }
private:
    std::string owner_;
    double balance_;
    int id_;
    static int next_id_;
    static inline int open_ = 0;
};
int Account::next_id_ = 1000;
void transfer(Account& from, Account& to, double amount) {
    if (from.balance_ < amount) {
        std::cout << "insufficient funds in " << from.owner_ << '\n';
        return;
    }
    from.balance_ -= amount;
    to.balance_ += amount;
}
class Auditor {
public:
    static void report(const Account& a) { std::cout << a.id_ << ' ' << a.owner_ << ' ' << a.balance_ << '\n'; }
};
int main() {
    Account alice("alice", 100), bob("bob");
    transfer(alice, bob, 30);
    transfer(bob, alice, 50);
    Auditor::report(alice);
    Auditor::report(bob);
    {
        Account copy = alice;
        Auditor::report(copy);
        std::cout << "open " << Account::open() << '\n';
    }
    std::cout << "open " << Account::open() << ' ' << alice.id() << '\n';
}
