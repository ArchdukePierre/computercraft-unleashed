#include <iostream>
#include <map>
#include <string>
#include <tuple>
#include <utility>
struct Point {
    int x;
    double y;
};
std::pair<int, std::string> lookup() { return {7, "seven"}; }
std::tuple<int, int, int> triple() { return {1, 2, 3}; }
int main() {
    Point p{3, 4.5};
    auto [x, y] = p;
    auto& [rx, ry] = p;
    rx = 10;
    std::cout << x << " " << y << " " << p.x << "\n";
    int arr[3] = {4, 5, 6};
    auto [a, b, c] = arr;
    std::cout << a + b + c << "\n";
    auto [num, word] = lookup();
    std::cout << num << " " << word << "\n";
    auto [t1, t2, t3] = triple();
    std::cout << t1 * 100 + t2 * 10 + t3 << "\n";
    std::map<std::string, int> m = {{"b", 2}, {"a", 1}, {"c", 3}};
    for (const auto& [k, v] : m) std::cout << k << "=" << v << " ";
    std::cout << "\n";
    for (auto& [k, v] : m) v *= 10;
    std::cout << m["c"] << "\n";
    return 0;
}
