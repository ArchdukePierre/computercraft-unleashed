#include <concepts>
#include <iostream>
#include <string>
#include <vector>
template <typename T>
concept Numeric = std::integral<T> || std::floating_point<T>;
template <Numeric T>
T square(T x) { return x * x; }
template <typename T>
concept HasSize = requires(const T& c) {
    c.size();
};
template <HasSize C>
std::size_t count(const C& c) { return c.size(); }
auto add(std::integral auto a, std::integral auto b) { return a + b; }
template <typename T>
    requires std::totally_ordered<T>
const T& largest(const T& a, const T& b) { return a < b ? b : a; }
template <typename T>
std::string kind(T) requires std::signed_integral<T> { return "signed"; }
std::string kind(double) { return "double"; }
int main() {
    std::cout << square(7) << ' ' << square(1.5) << '\n';
    std::cout << count(std::string("hello")) << ' ' << count(std::vector<int>{1, 2, 3}) << '\n';
    std::cout << add(2, 40) << ' ' << largest(3, 9) << ' ' << largest(std::string("b"), std::string("a")) << '\n';
    std::cout << kind(5) << ' ' << kind(2.5) << '\n';
    static_assert(std::same_as<int, int>);
}
