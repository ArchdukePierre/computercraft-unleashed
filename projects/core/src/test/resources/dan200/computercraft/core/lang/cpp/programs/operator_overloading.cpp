#include <iostream>
struct Vec2 {
    double x, y;
    Vec2(double x = 0, double y = 0) : x(x), y(y) {}
    Vec2 operator+(const Vec2& o) const { return {x + o.x, y + o.y}; }
    Vec2 operator-(const Vec2& o) const { return {x - o.x, y - o.y}; }
    Vec2 operator-() const { return {-x, -y}; }
    Vec2 operator*(double k) const { return {x * k, y * k}; }
    Vec2& operator+=(const Vec2& o) {
        x += o.x;
        y += o.y;
        return *this;
    }
    bool operator==(const Vec2& o) const { return x == o.x && y == o.y; }
    double operator[](int i) const { return i == 0 ? x : y; }
    double operator()(const Vec2& o) const { return x * o.x + y * o.y; }
};
Vec2 operator*(double k, const Vec2& v) { return v * k; }
std::ostream& operator<<(std::ostream& os, const Vec2& v) { return os << "(" << v.x << ", " << v.y << ")"; }
struct Counter {
    int n = 0;
    Counter& operator++() {
        ++n;
        return *this;
    }
    Counter operator++(int) {
        Counter old = *this;
        ++n;
        return old;
    }
    explicit operator bool() const { return n != 0; }
    operator int() const { return n; }
};
int main() {
    Vec2 a(1, 2), b(3, 4);
    std::cout << a + b << " " << a - b << " " << -a << " " << a * 3 << " " << 2 * b << "\n";
    a += b;
    std::cout << a << " " << (a == Vec2(4, 6)) << " " << (a == b) << " " << a[0] << " " << a[1] << " " << a(b) << "\n";
    Counter c;
    Counter old = c++;
    ++c;
    std::cout << old.n << " " << c.n << " " << (c ? "yes" : "no") << " " << c + 10 << "\n";
    return 0;
}
