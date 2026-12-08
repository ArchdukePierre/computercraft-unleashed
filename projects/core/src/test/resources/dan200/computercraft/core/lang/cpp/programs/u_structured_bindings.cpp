#include <iostream>
#include <map>
#include <tuple>
#include <string>
#include <array>
struct Point { int x, y; };
static std::tuple<int, int, int> divmod3(int a, int b) { return {a / b, a % b, b}; }
static std::pair<std::string, bool> lookup(const std::map<std::string, int>& m, const std::string& k) {
    auto it = m.find(k);
    if (it == m.end()) return {"missing", false};
    return {std::to_string(it->second), true};
}
int main() {
    auto [q, r, d] = divmod3(17, 5);
    std::cout << q << ' ' << r << ' ' << d << '\n';
    Point p{3, 4};
    auto& [px, py] = p;
    px = 30;
    std::cout << p.x << ' ' << py << '\n';
    std::map<std::string, int> ages = {{"ann", 31}, {"bob", 25}};
    for (auto& [name, age] : ages) age += 1;
    for (const auto& [name, age] : ages) std::cout << name << '=' << age << ' ';
    std::cout << '\n';
    auto [text, found] = lookup(ages, "bob");
    std::cout << text << ' ' << found << ' ' << lookup(ages, "cy").first << '\n';
    std::array<int, 3> arr{7, 8, 9};
    auto [a0, a1, a2] = arr;
    std::cout << a0 + a1 + a2 << '\n';
    int raw[2] = {5, 6};
    auto [r0, r1] = raw;
    std::cout << r0 * r1 << '\n';
    if (auto [it, ok] = ages.insert({"cy", 40}); ok) std::cout << "inserted " << it->first << '\n';
    if (auto [it, ok] = ages.insert({"cy", 50}); !ok) std::cout << "kept " << it->second << '\n';
    int x = 1, y = 2;
    std::tie(x, y) = std::make_pair(y, x);
    std::cout << x << y << '\n';
    std::string first;
    std::tie(first, std::ignore) = std::make_tuple("only first", 99);
    std::cout << first << '\n';
}
