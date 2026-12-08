#include <iostream>
#include <string>
#include <iterator>
#include <algorithm>
template <typename Derived>
struct Comparable {
    friend bool operator!=(const Derived& a, const Derived& b) { return !(a == b); }
    friend bool operator>(const Derived& a, const Derived& b) { return b < a; }
    friend bool operator<=(const Derived& a, const Derived& b) { return !(b < a); }
};
struct Version : Comparable<Version> {
    int major, minor;
    Version(int a, int b) : major(a), minor(b) {}
    friend bool operator==(const Version& a, const Version& b) { return a.major == b.major && a.minor == b.minor; }
    friend bool operator<(const Version& a, const Version& b) { return a.major != b.major ? a.major < b.major : a.minor < b.minor; }
};
template <typename Derived>
struct Shape {
    double area() const { return static_cast<const Derived*>(this)->area_impl(); }
};
struct Sq : Shape<Sq> { double s; explicit Sq(double x) : s(x) {} double area_impl() const { return s * s; } };
class Range {
public:
    class iterator {
    public:
        using iterator_category = std::forward_iterator_tag;
        using value_type = int;
        using difference_type = std::ptrdiff_t;
        using pointer = const int*;
        using reference = int;
        iterator(int v, int step) : v_(v), step_(step) {}
        int operator*() const { return v_; }
        iterator& operator++() { v_ += step_; return *this; }
        iterator operator++(int) { iterator t = *this; v_ += step_; return t; }
        bool operator==(const iterator& o) const { return v_ >= o.v_; }
        bool operator!=(const iterator& o) const { return v_ < o.v_; }
    private:
        int v_, step_;
    };
    Range(int lo, int hi, int step = 1) : lo_(lo), hi_(hi), step_(step) {}
    iterator begin() const { return {lo_, step_}; }
    iterator end() const { return {hi_, step_}; }
private:
    int lo_, hi_, step_;
};
int main() {
    Version a(1, 4), b(1, 10), c(1, 4);
    std::cout << (a < b) << (a > b) << (a != c) << (a <= c) << (b == c) << '\n';
    Sq sq(3);
    std::cout << sq.area() << '\n';
    for (int x : Range(0, 20, 4)) std::cout << x << ' ';
    std::cout << '\n';
    Range r(1, 6);
    int total = 0;
    for (auto it = r.begin(); it != r.end(); it++) total += *it;
    std::cout << total << ' ' << std::count_if(r.begin(), r.end(), [](int x) { return x % 2; }) << '\n';
}
