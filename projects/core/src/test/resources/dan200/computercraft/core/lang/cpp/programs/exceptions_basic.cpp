#include <iostream>
#include <stdexcept>
#include <string>
class ParseError : public std::runtime_error {
public:
    int line;
    ParseError(const std::string& m, int l) : std::runtime_error(m), line(l) {}
};
int parse(const std::string& s) {
    if (s.empty()) throw std::invalid_argument("empty");
    if (s[0] == '-') throw ParseError("negative: " + s, 7);
    if (s == "x") throw 42;
    return std::stoi(s);
}
int main() {
    for (std::string s : {"12", "", "-3", "x", "99"}) {
        try {
            std::cout << "ok " << parse(s) << "\n";
        } catch (const ParseError& e) {
            std::cout << "parse error at " << e.line << ": " << e.what() << "\n";
        } catch (const std::logic_error& e) {
            std::cout << "logic error: " << e.what() << "\n";
        } catch (int code) {
            std::cout << "code " << code << "\n";
        }
    }
    try {
        try {
            throw std::runtime_error("inner");
        } catch (const std::exception& e) {
            std::cout << "caught " << e.what() << ", rethrowing\n";
            throw;
        }
    } catch (const std::runtime_error& e) {
        std::cout << "outer caught " << e.what() << "\n";
    }
    try {
        throw std::out_of_range("range");
    } catch (...) {
        std::cout << "catch-all\n";
    }
    return 0;
}
