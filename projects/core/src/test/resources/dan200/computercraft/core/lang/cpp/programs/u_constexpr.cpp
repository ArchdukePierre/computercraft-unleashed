#include <iostream>
#include <array>
constexpr long long fib(int n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); }
constexpr int square(int x) { return x * x; }
constexpr std::array<int, 6> make_squares() {
    std::array<int, 6> a{};
    for (int i = 0; i < 6; i++) a[i] = square(i);
    return a;
}
struct Point {
    int x, y;
    constexpr Point(int a, int b) : x(a), y(b) {}
    constexpr int manhattan() const { return (x < 0 ? -x : x) + (y < 0 ? -y : y); }
};
template <int N>
struct Buffer {
    char data[N];
    static constexpr int size = N;
};
int main() {
    constexpr long long f20 = fib(20);
    static_assert(f20 == 6765, "fib");
    constexpr auto sq = make_squares();
    for (int x : sq) std::cout << x << ' ';
    std::cout << f20 << '\n';
    constexpr Point p(-3, 4);
    static_assert(p.manhattan() == 7);
    Buffer<square(4)> buf;
    std::cout << sizeof(buf.data) << ' ' << Buffer<8>::size << ' ' << p.manhattan() << '\n';
    int arr[square(3)] = {};
    std::cout << sizeof arr / sizeof arr[0] << '\n';
    if constexpr (sizeof(int) == 4) std::cout << "int is 32 bits\n";
}
