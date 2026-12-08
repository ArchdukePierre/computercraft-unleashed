#include <compare>
#include <iostream>
#include <set>
#include <string>
struct Version {
    int major, minor, patch;
    auto operator<=>(const Version&) const = default;
    bool operator==(const Version&) const = default;
};
struct Name {
    std::string last, first;
    std::strong_ordering operator<=>(const Name& o) const {
        if (auto c = last <=> o.last; c != 0) return c;
        return first <=> o.first;
    }
    bool operator==(const Name& o) const = default;
};
int main() {
    Version a{1, 2, 3}, b{1, 10, 0}, c{1, 2, 3};
    std::cout << (a < b) << (a == c) << (a != b) << (b > a) << (a <= c) << '\n';
    auto r = a <=> b;
    std::cout << (r < 0) << (r == 0) << (r > 0) << '\n';
    std::set<Version> vs = {{2, 0, 0}, {1, 9, 9}, {1, 10, 0}, {1, 2, 3}};
    for (const auto& v : vs) std::cout << v.major << '.' << v.minor << '.' << v.patch << ' ';
    std::cout << '\n';
    Name x{"Smith", "Ann"}, y{"Smith", "Bob"}, z{"Adams", "Zed"};
    std::cout << (x < y) << (z < x) << (x == Name{"Smith", "Ann"}) << '\n';
    std::cout << ((1 <=> 2) < 0) << ((2.5 <=> 2.5) == 0) << '\n';
}
