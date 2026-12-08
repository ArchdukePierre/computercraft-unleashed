#include <iostream>
#include <array>
#include <tuple>
#include <optional>
#include <variant>
#include <string>
#include <vector>
#include <cmath>
#include <limits>

template <class... Ts> struct overloaded : Ts... { using Ts::operator()...; };
template <class... Ts> overloaded(Ts...) -> overloaded<Ts...>;

std::tuple<int, std::string, double> make() { return {7, "seven", 7.5}; }

std::optional<int> parse(const std::string& s) {
    if (s.empty() || s[0] < '0' || s[0] > '9') return std::nullopt;
    return std::stoi(s);
}

int main() {
    std::array<int, 5> a = {5, 3, 1, 4, 2};
    int sum = 0;
    for (int x : a) sum += x;
    std::cout << a.size() << " " << a[2] << " " << a.front() << " " << a.back() << " " << sum << "\n";
    auto [x, y, z] = make();
    std::cout << x << " " << y << " " << z << "\n";
    auto t = std::make_tuple(1, 'c', std::string("str"));
    std::cout << std::get<0>(t) << std::get<1>(t) << std::get<2>(t) << " " << std::tuple_size_v<decltype(t)> << "\n";
    std::get<0>(t) = 42;
    std::cout << std::get<int>(t) << "\n";
    int p, q;
    std::tie(p, std::ignore, q) = std::make_tuple(1, 2, 3);
    std::cout << p << q << "\n";
    std::cout << (std::make_tuple(1, 2) < std::make_tuple(1, 3)) << (std::make_tuple(1, 2) == std::make_tuple(1, 2)) << "\n";
    auto r = std::apply([](int a, int b) { return a * b; }, std::make_tuple(6, 7));
    std::cout << r << "\n";
    auto o1 = parse("123"), o2 = parse("abc");
    std::cout << o1.has_value() << " " << *o1 << " " << o2.has_value() << " " << o2.value_or(-1) << "\n";
    try {
        o2.value();
    } catch (const std::bad_optional_access& e) {
        std::cout << "caught " << e.what() << "\n";
    }
    std::optional<std::string> os = "hello";
    std::cout << os->size() << " " << (os == std::nullopt) << "\n";
    os.reset();
    std::cout << (os == std::nullopt) << "\n";
    std::variant<int, std::string, double> v = 10;
    std::cout << v.index() << " " << std::get<int>(v) << "\n";
    v = "text";
    std::cout << v.index() << " " << std::get<std::string>(v) << " " << std::holds_alternative<std::string>(v) << "\n";
    v = 2.5;
    std::visit(overloaded{
        [](int i) { std::cout << "int " << i << "\n"; },
        [](const std::string& s) { std::cout << "string " << s << "\n"; },
        [](double d) { std::cout << "double " << d << "\n"; }}, v);
    try {
        std::get<int>(v);
    } catch (const std::bad_variant_access& e) {
        std::cout << "caught " << e.what() << "\n";
    }
    std::vector<std::variant<int, std::string>> items = {1, "two", 3};
    for (auto& it : items) std::visit([](auto&& val) { std::cout << val << ";"; }, it);
    std::cout << "\n";
    std::cout << std::sqrt(16) << " " << std::abs(-3.5) << " " << std::pow(2, 10) << " " << std::floor(2.7f) << "\n";
    std::cout << std::numeric_limits<int>::max() << " " << std::numeric_limits<int>::min() << " " << std::numeric_limits<unsigned char>::max() + 0 << "\n";
    std::cout << std::numeric_limits<double>::epsilon() << " " << std::numeric_limits<long long>::max() << "\n";
    std::cout << std::isnan(std::nan("")) << std::isinf(std::numeric_limits<double>::infinity()) << "\n";
    std::array arr2{1, 2, 3};
    std::tuple tt{1, 2.5, std::string("x")};
    std::cout << arr2.size() << " " << std::get<1>(tt) << "\n";
    return 0;
}
