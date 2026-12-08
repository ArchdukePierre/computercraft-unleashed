#include <iomanip>
#include <iostream>
int main() {
    std::cout << std::setw(6) << 42 << "|" << std::left << std::setw(6) << 42 << "|" << std::right << "\n";
    std::cout << std::setfill('0') << std::setw(5) << 7 << std::setfill(' ') << "\n";
    std::cout << std::hex << 255 << " " << std::uppercase << 255 << std::nouppercase << " " << std::showbase << 255 << std::noshowbase << std::dec << "\n";
    std::cout << std::oct << 8 << std::dec << " " << 8 << "\n";
    std::cout << std::fixed << std::setprecision(2) << 3.14159 << " " << 2.0 << "\n";
    std::cout << std::scientific << 12345.678 << "\n";
    std::cout.unsetf(std::ios::floatfield);
    std::cout << std::setprecision(6) << 1.0 / 3 << " " << 100.0 << " " << 1e-7 << "\n";
    std::cout << std::boolalpha << true << " " << false << std::noboolalpha << " " << true << "\n";
    std::cout << std::showpos << 5 << " " << -5 << std::noshowpos << "\n";
    std::cout << std::setw(8) << std::internal << -42 << "\n";
    double vals[] = {0.1, 2.5, 1234.5678};
    for (double d : vals) std::cout << std::setw(10) << std::fixed << std::setprecision(1) << d << "\n";
    return 0;
}
