#include <iostream>
#include <stdexcept>
#include <string>
struct Guard {
    std::string name;
    explicit Guard(std::string n) : name(std::move(n)) { std::cout << "acquire " << name << '\n'; }
    ~Guard() { std::cout << "release " << name << '\n'; }
};
class AppError : public std::runtime_error {
public:
    AppError(const std::string& msg, int code) : std::runtime_error(msg), code_(code) {}
    int code() const { return code_; }
private:
    int code_;
};
class NetworkError : public AppError {
public:
    using AppError::AppError;
};
static void level3(int mode) {
    Guard g("level3");
    if (mode == 1) throw NetworkError("connection reset", 104);
    if (mode == 2) throw std::logic_error("bad state");
    if (mode == 3) throw 42;
    std::cout << "level3 ok\n";
}
static void level2(int mode) {
    Guard g("level2");
    try {
        level3(mode);
    } catch (const std::logic_error& e) {
        std::cout << "level2 caught logic_error: " << e.what() << ", rethrowing\n";
        throw;
    }
}
int main() {
    for (int mode = 0; mode <= 3; mode++) {
        std::cout << "-- mode " << mode << '\n';
        try {
            level2(mode);
        } catch (const AppError& e) {
            std::cout << "AppError " << e.what() << " code " << e.code() << '\n';
        } catch (const std::exception& e) {
            std::cout << "std::exception " << e.what() << '\n';
        } catch (int v) {
            std::cout << "int " << v << '\n';
        }
    }
    try {
        try {
            throw std::out_of_range("index 7");
        } catch (std::exception& e) {
            std::cout << "inner " << e.what() << '\n';
            throw std::runtime_error(std::string("wrapped: ") + e.what());
        }
    } catch (const std::runtime_error& e) {
        std::cout << "outer " << e.what() << '\n';
    }
}
