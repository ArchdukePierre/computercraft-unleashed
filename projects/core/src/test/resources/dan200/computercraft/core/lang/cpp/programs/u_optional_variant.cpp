#include <iostream>
#include <optional>
#include <variant>
#include <string>
#include <vector>
static std::optional<int> parse_int(const std::string& s) {
    if (s.empty()) return std::nullopt;
    int v = 0;
    for (char c : s) {
        if (c < '0' || c > '9') return std::nullopt;
        v = v * 10 + (c - '0');
    }
    return v;
}
using Value = std::variant<int, double, std::string>;
struct Printer {
    void operator()(int i) const { std::cout << "int " << i; }
    void operator()(double d) const { std::cout << "double " << d; }
    void operator()(const std::string& s) const { std::cout << "string \"" << s << '"'; }
};
int main() {
    for (const char* s : {"123", "", "12a", "007"}) {
        auto r = parse_int(s);
        std::cout << '"' << s << "\" -> " << (r ? std::to_string(*r) : "none") << ' ' << r.value_or(-1) << '\n';
    }
    std::optional<std::string> name;
    std::cout << name.has_value() << ' ';
    name = "Ada";
    std::cout << name.has_value() << ' ' << *name << ' ' << name->size() << '\n';
    name.reset();
    std::cout << bool(name) << '\n';
    std::vector<Value> values = {42, 3.5, std::string("hello"), 7};
    for (const auto& v : values) {
        std::visit(Printer{}, v);
        std::cout << " (index " << v.index() << ")\n";
    }
    Value v = 10;
    std::cout << std::holds_alternative<int>(v) << ' ' << std::get<int>(v) << '\n';
    v = std::string("now a string");
    std::cout << std::holds_alternative<int>(v) << ' ' << std::get<std::string>(v) << '\n';
    if (auto p = std::get_if<double>(&v)) std::cout << *p << '\n';
    else std::cout << "not a double\n";
    double sum = 0;
    for (const auto& x : values) {
        std::visit([&sum](const auto& a) {
            using T = std::decay_t<decltype(a)>;
            if constexpr (std::is_same_v<T, std::string>) sum += a.size();
            else sum += a;
        }, x);
    }
    std::cout << sum << '\n';
}
