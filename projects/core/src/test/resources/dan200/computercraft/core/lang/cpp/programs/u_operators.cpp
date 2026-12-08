#include <iostream>
#include <string>
#include <vector>
class Vec2 {
public:
    double x = 0, y = 0;
    Vec2() = default;
    Vec2(double a, double b) : x(a), y(b) {}
    Vec2 operator+(const Vec2& o) const { return {x + o.x, y + o.y}; }
    Vec2 operator-(const Vec2& o) const { return {x - o.x, y - o.y}; }
    Vec2 operator*(double k) const { return {x * k, y * k}; }
    friend Vec2 operator*(double k, const Vec2& v) { return v * k; }
    double operator*(const Vec2& o) const { return x * o.x + y * o.y; }
    Vec2& operator+=(const Vec2& o) { x += o.x; y += o.y; return *this; }
    bool operator==(const Vec2& o) const { return x == o.x && y == o.y; }
    double& operator[](int i) { return i == 0 ? x : y; }
    friend std::ostream& operator<<(std::ostream& os, const Vec2& v) { return os << '(' << v.x << ", " << v.y << ')'; }
};
class Counter {
public:
    int value = 0;
    Counter& operator++() { ++value; return *this; }
    Counter operator++(int) { Counter old = *this; ++value; return old; }
    Counter& operator--() { --value; return *this; }
    explicit operator bool() const { return value != 0; }
    operator int() const { return value; }
};
class Poly {
public:
    explicit Poly(std::vector<int> c) : coef_(std::move(c)) {}
    long long operator()(long long x) const {
        long long r = 0;
        for (auto it = coef_.rbegin(); it != coef_.rend(); ++it) r = r * x + *it;
        return r;
    }
private:
    std::vector<int> coef_;
};
int main() {
    Vec2 a(1, 2), b(3, -1);
    std::cout << a + b << ' ' << a - b << ' ' << a * 2 << ' ' << 0.5 * b << ' ' << a * b << '\n';
    a += b;
    a[1] = 10;
    std::cout << a << ' ' << (a == Vec2(4, 10)) << '\n';
    Counter c;
    Counter old = c++;
    ++c;
    ++++c;
    --c;
    std::cout << old.value << ' ' << c.value << ' ' << static_cast<bool>(c) << ' ' << c + 5 << '\n';
    if (c) std::cout << "counter is truthy\n";
    Poly p({1, 0, 2});
    std::cout << p(3) << ' ' << p(-2) << ' ' << Poly({5})(100) << '\n';
}
