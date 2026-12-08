#include <iostream>
#include <iomanip>
#include <string>
int main() {
    std::cout << std::setw(8) << 42 << '|' << std::left << std::setw(8) << 42 << '|' << std::right << '\n';
    std::cout << std::setfill('0') << std::setw(6) << 123 << std::setfill(' ') << '\n';
    std::cout << std::fixed << std::setprecision(3) << 3.14159 << ' ' << 2.0 << ' ' << 1e-5 << '\n';
    std::cout << std::scientific << std::setprecision(2) << 12345.678 << ' ' << 0.00042 << '\n';
    std::cout << std::defaultfloat << std::setprecision(6) << 12345.678 << ' ' << 0.1 + 0.2 << ' ' << 1e20 << ' ' << 100.0 << '\n';
    std::cout << std::hex << 255 << ' ' << std::uppercase << 255 << ' ' << std::showbase << 255 << std::nouppercase << ' ' << 255 << '\n';
    std::cout << std::dec << std::noshowbase << std::oct << 8 << ' ' << std::showbase << 8 << std::noshowbase << std::dec << '\n';
    std::cout << std::boolalpha << true << ' ' << false << std::noboolalpha << ' ' << true << '\n';
    std::cout << std::showpos << 5 << ' ' << -5 << ' ' << 0 << std::noshowpos << '\n';
    std::cout << std::setw(10) << std::internal << -42 << '|' << std::setw(10) << std::left << "left" << '|' << std::right << '\n';
    std::cout << std::setprecision(4) << 3.14159265 << ' ' << std::showpoint << 2.0 << std::noshowpoint << ' ' << 2.0 << '\n';
    std::cout << std::setw(5) << 'x' << std::setw(5) << "ab" << std::setw(2) << "long" << '\n';
    std::cout << 1.0 / 3 << ' ' << 2.0 / 3 << ' ' << 1e-7 << ' ' << 123456789.0 << '\n';
    std::cout << std::fixed << std::setprecision(0) << 2.5 << ' ' << 3.5 << ' ' << -0.4 << std::defaultfloat << '\n';
    char c = 'A';
    unsigned char uc = 200;
    signed char sc = -5;
    std::cout << c << ' ' << +c << ' ' << uc << ' ' << +uc << ' ' << +sc << ' ' << static_cast<int>(sc) << '\n';
    std::cout << std::string(3, '=') << std::setw(6) << std::setfill('*') << "mid" << std::setfill(' ') << "\n";
}
