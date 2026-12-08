#include <iostream>
#include <numeric>
#include <sstream>
#include <stdexcept>
class Fraction {
public:
    Fraction(long long n = 0, long long d = 1) : n_(n), d_(d) {
        if (d_ == 0) throw std::invalid_argument("zero denominator");
        normalize();
    }
    friend Fraction operator+(const Fraction& a, const Fraction& b) { return {a.n_ * b.d_ + b.n_ * a.d_, a.d_ * b.d_}; }
    friend Fraction operator-(const Fraction& a, const Fraction& b) { return {a.n_ * b.d_ - b.n_ * a.d_, a.d_ * b.d_}; }
    friend Fraction operator*(const Fraction& a, const Fraction& b) { return {a.n_ * b.n_, a.d_ * b.d_}; }
    friend Fraction operator/(const Fraction& a, const Fraction& b) { return {a.n_ * b.d_, a.d_ * b.n_}; }
    Fraction operator-() const { return {-n_, d_}; }
    Fraction& operator+=(const Fraction& o) { return *this = *this + o; }
    friend bool operator==(const Fraction& a, const Fraction& b) { return a.n_ == b.n_ && a.d_ == b.d_; }
    friend bool operator<(const Fraction& a, const Fraction& b) { return a.n_ * b.d_ < b.n_ * a.d_; }
    explicit operator double() const { return static_cast<double>(n_) / d_; }
    friend std::ostream& operator<<(std::ostream& os, const Fraction& f) {
        if (f.d_ == 1) return os << f.n_;
        return os << f.n_ << '/' << f.d_;
    }
    friend std::istream& operator>>(std::istream& is, Fraction& f) {
        long long n, d;
        char slash;
        if (is >> n >> slash >> d && slash == '/') f = Fraction(n, d);
        return is;
    }
private:
    void normalize() {
        if (d_ < 0) { n_ = -n_; d_ = -d_; }
        long long g = std::gcd(n_ < 0 ? -n_ : n_, d_);
        if (g > 1) { n_ /= g; d_ /= g; }
    }
    long long n_, d_;
};
int main() {
    Fraction a(1, 2), b(3, 4), c(-6, 8);
    std::cout << a + b << ' ' << a - b << ' ' << a * b << ' ' << a / b << ' ' << c << ' ' << -c << '\n';
    std::cout << (a < b) << (b < a) << (Fraction(2, 4) == a) << ' ' << static_cast<double>(b) << '\n';
    Fraction sum;
    for (int i = 1; i <= 10; i++) sum += Fraction(1, i * (i + 1));
    std::cout << "telescoping sum " << sum << '\n';
    std::istringstream in("5/10 7/3 x");
    Fraction f;
    while (in >> f) std::cout << "read " << f << '\n';
    try {
        Fraction bad(1, 0);
    } catch (const std::invalid_argument& e) {
        std::cout << "error: " << e.what() << '\n';
    }
    std::cout << Fraction(10) << ' ' << Fraction(0, 5) << ' ' << a + 1 << '\n';
}
