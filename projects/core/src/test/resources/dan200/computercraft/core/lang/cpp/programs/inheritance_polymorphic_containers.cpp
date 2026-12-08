#include <iostream>
#include <memory>
#include <string>
#include <vector>
class Employee {
protected:
    std::string name;
    double salary;
public:
    Employee(std::string n, double s) : name(std::move(n)), salary(s) {}
    virtual ~Employee() = default;
    virtual double pay() const { return salary; }
    virtual std::string title() const { return "Employee"; }
    std::string describe() const { return title() + " " + name + ": " + std::to_string((int)pay()); }
};
class Manager : public Employee {
    double bonus;
public:
    Manager(std::string n, double s, double b) : Employee(std::move(n), s), bonus(b) {}
    double pay() const override { return Employee::pay() + bonus; }
    std::string title() const override { return "Manager"; }
};
class Intern final : public Employee {
public:
    using Employee::Employee;
    double pay() const override { return salary / 2; }
    std::string title() const override { return "Intern"; }
};
int main() {
    std::vector<std::shared_ptr<Employee>> staff;
    staff.push_back(std::make_shared<Employee>("ann", 1000));
    staff.push_back(std::make_shared<Manager>("bob", 2000, 500));
    staff.push_back(std::make_shared<Intern>("cy", 800));
    double total = 0;
    for (const auto& e : staff) {
        std::cout << e->describe() << "\n";
        total += e->pay();
    }
    std::cout << "total " << total << "\n";
    auto m = std::dynamic_pointer_cast<Manager>(staff[1]);
    auto i = std::dynamic_pointer_cast<Manager>(staff[2]);
    std::cout << (m != nullptr) << (i == nullptr) << " " << staff[1].use_count() << "\n";
    return 0;
}
