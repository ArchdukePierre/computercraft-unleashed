#include <climits>
#include <cstdint>
#include <iostream>
#include <limits>
int main() {
    std::cout << std::numeric_limits<int>::max() << ' ' << std::numeric_limits<int>::min() << '\n';
    std::cout << std::numeric_limits<long long>::max() << ' ' << std::numeric_limits<unsigned long long>::max() << '\n';
    std::cout << +std::numeric_limits<signed char>::min() << ' ' << +std::numeric_limits<unsigned char>::max() << '\n';
    std::cout << std::numeric_limits<short>::max() << ' ' << std::numeric_limits<unsigned short>::max() << '\n';
    std::cout << std::numeric_limits<double>::digits << ' ' << std::numeric_limits<float>::digits << ' '
              << std::numeric_limits<double>::digits10 << ' ' << std::numeric_limits<float>::max_digits10 << '\n';
    std::cout << std::numeric_limits<double>::epsilon() << ' ' << std::numeric_limits<float>::epsilon() << '\n';
    std::cout << std::numeric_limits<double>::has_infinity << std::numeric_limits<int>::is_signed
              << std::numeric_limits<unsigned>::is_signed << std::numeric_limits<int>::is_integer << '\n';
    std::cout << std::numeric_limits<double>::infinity() << ' ' << -std::numeric_limits<double>::infinity() << '\n';
    std::cout << std::numeric_limits<double>::max() << ' ' << std::numeric_limits<double>::lowest() << '\n';
    std::cout << INT32_MAX << ' ' << INT64_MIN << ' ' << UINT8_MAX << ' ' << CHAR_BIT << '\n';
    int big = std::numeric_limits<int>::max();
    unsigned wrapped = static_cast<unsigned>(big) + 1u;
    std::cout << wrapped << ' ' << (std::numeric_limits<unsigned>::max() + 1u) << '\n';
}
