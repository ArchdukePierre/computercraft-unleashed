#include <iostream>
#include <stdexcept>
#include <string>
#include <memory>
struct Part {
    std::string name;
    explicit Part(std::string n, bool fail = false) : name(std::move(n)) {
        if (fail) throw std::runtime_error("cannot build " + name);
        std::cout << "built " << name << '\n';
    }
    ~Part() { std::cout << "removed " << name << '\n'; }
};
struct Machine {
    Part engine;
    Part wheels;
    Part radio;
    explicit Machine(bool bad_radio) : engine("engine"), wheels("wheels"), radio("radio", bad_radio) {
        std::cout << "machine ready\n";
    }
    ~Machine() { std::cout << "machine scrapped\n"; }
};
int main() {
    try {
        Machine ok(false);
    } catch (const std::exception& e) {
        std::cout << "unexpected " << e.what() << '\n';
    }
    std::cout << "--\n";
    try {
        Machine bad(true);
        std::cout << "not reached\n";
    } catch (const std::exception& e) {
        std::cout << "caught: " << e.what() << '\n';
    }
    std::cout << "--\n";
    try {
        auto p = std::make_unique<Machine>(true);
    } catch (const std::runtime_error& e) {
        std::cout << "caught again: " << e.what() << '\n';
    }
}
