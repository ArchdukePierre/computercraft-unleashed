#include <iostream>
#include <string>
#include <sstream>
#include <tuple>
template <typename... Args>
void print_all(const Args&... args) {
    bool first = true;
    ((std::cout << (first ? "" : ", ") << args, first = false), ...);
    std::cout << '\n';
}
template <typename... Ts>
auto sum(Ts... xs) { return (xs + ... + 0); }
template <typename... Ts>
bool all_positive(Ts... xs) { return ((xs > 0) && ...); }
template <typename T>
std::string to_str(const T& v) {
    std::ostringstream os;
    os << v;
    return os.str();
}
template <typename... Ts>
std::string concat(const Ts&... xs) { return (std::string() + ... + to_str(xs)); }
template <typename F, typename... Args>
auto call_twice(F f, Args... args) { return f(args...) + f(args...); }
template <std::size_t... I, typename Tuple>
void print_tuple(const Tuple& t, std::index_sequence<I...>) {
    ((std::cout << (I == 0 ? "(" : ", ") << std::get<I>(t)), ...);
    std::cout << ")\n";
}
template <typename... Ts>
constexpr std::size_t count_args(Ts...) { return sizeof...(Ts); }
int main() {
    print_all(1, 2.5, "three", 'c', std::string("five"));
    std::cout << sum(1, 2, 3, 4) << ' ' << sum(1.5, 2.5) << ' ' << sum() << '\n';
    std::cout << all_positive(1, 2, 3) << all_positive(1, -2, 3) << all_positive() << '\n';
    std::cout << concat("x=", 3, ", y=", 4.5, ", ok=", true) << '\n';
    std::cout << call_twice([](int a, int b) { return a * b; }, 3, 4) << '\n';
    auto t = std::make_tuple(1, "two", 3.0);
    print_tuple(t, std::make_index_sequence<3>{});
    std::cout << count_args() << count_args(1, 'a', "s") << '\n';
}
