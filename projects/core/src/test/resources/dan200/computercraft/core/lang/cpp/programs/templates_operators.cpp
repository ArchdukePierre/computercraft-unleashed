#include <cstdio>
namespace geo {
    struct Vec { double x, y; };
    Vec operator+(Vec a, Vec b) { return {a.x + b.x, a.y + b.y}; }
    double dot(const Vec& a, const Vec& b) { return a.x * b.x + a.y * b.y; }
}
template <typename T> T maxOf(T a, T b) { return a > b ? a : b; }
template <typename T, int N> struct Arr {
    T data[N];
    int size() const { return N; }
    T& operator[](int i) { return data[i]; }
    const T& operator[](int i) const { return data[i]; }
};
struct Counter {
    static int count;
    int v;
    Counter() : v(++count) {}
    Counter& operator++() { ++v; return *this; }
    Counter operator++(int) { Counter old = *this; ++v; return old; }
    bool operator==(const Counter& o) const { return v == o.v; }
    explicit operator bool() const { return v != 0; }
};
int Counter::count = 0;
template <class F> int apply(F f, int x) { return f(x); }
enum class Color { Red, Green = 5, Blue };
int main() {
    geo::Vec a{1, 2}, b{3, 4};
    auto c = a + b;
    printf("%.1f %.1f dot=%.1f\n", c.x, c.y, geo::dot(a, b));
    printf("%d %.2f %c\n", maxOf(3, 7), maxOf(2.5, 1.5), maxOf('a', 'z'));
    Arr<int, 4> arr{};
    for (int i = 0; i < arr.size(); i++) arr[i] = i * i;
    int sum = 0;
    for (int x : arr.data) sum += x;
    printf("sum=%d size=%d\n", sum, arr.size());
    Counter k1, k2;
    Counter k3 = k1++;
    ++k2;
    printf("count=%d k1=%d k2=%d k3=%d eq=%d\n", Counter::count, k1.v, k2.v, k3.v, k1 == k2);
    if (k1) printf("k1 true\n");
    int base = 10;
    auto add = [base](int x) { return x + base; };
    auto mul = [&base](int x) { base++; return x * base; };
    int r1 = add(5);
    int r2 = apply(add, 1);
    int r3 = mul(2);
    printf("%d %d %d base=%d\n", r1, r2, r3, base);
    auto gen = [](auto x, auto y) { return x + y; };
    printf("%d %.1f\n", gen(1, 2), gen(1.5, 2.0));
    Color col = Color::Green;
    printf("%d %d\n", (int)col, col == Color::Green);
    switch (col) { case Color::Red: printf("red\n"); break; case Color::Green: printf("green\n"); break; default: break; }
    return 0;
}
