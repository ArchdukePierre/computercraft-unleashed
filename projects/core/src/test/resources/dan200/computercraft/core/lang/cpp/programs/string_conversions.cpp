#include <iostream>
#include <string>
int main() {
    std::cout << std::stoi("  42abc") << " " << std::stol("-123456789012") << " " << std::stoul("ff", nullptr, 16) << " " << std::stoi("0x1A", nullptr, 0) << "\n";
    std::size_t pos;
    int n = std::stoi("123xyz", &pos);
    std::cout << n << " " << pos << "\n";
    std::cout << std::stod("3.25e2") << " " << std::stof("1.5") << "\n";
    try {
        std::stoi("abc");
    } catch (const std::invalid_argument& e) {
        std::cout << "invalid " << e.what() << "\n";
    }
    try {
        std::stoi("99999999999");
    } catch (const std::out_of_range& e) {
        std::cout << "range " << e.what() << "\n";
    }
    std::cout << std::to_string(3.5) << " " << std::to_string(-0.25f) << " " << std::to_string(1234567890123LL) << "\n";
    return 0;
}
