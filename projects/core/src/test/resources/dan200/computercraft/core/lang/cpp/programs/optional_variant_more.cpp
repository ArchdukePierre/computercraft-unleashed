#include <iostream>
#include <optional>
#include <string>
#include <variant>
#include <vector>
std::optional<int> find_index(const std::vector<std::string>& v, const std::string& s) {
    for (size_t i = 0; i < v.size(); i++)
        if (v[i] == s) return (int)i;
    return {};
}
using Value = std::variant<int, double, std::string>;
std::string show(const Value& v) {
    if (auto p = std::get_if<int>(&v)) return "int:" + std::to_string(*p);
    if (auto p = std::get_if<double>(&v)) return "double:" + std::to_string(*p);
    return "string:" + std::get<std::string>(v);
}
int main() {
    std::vector<std::string> names = {"a", "b", "c"};
    auto i = find_index(names, "c");
    auto j = find_index(names, "z");
    std::cout << i.has_value() << *i << " " << j.has_value() << j.value_or(-1) << "\n";
    std::optional<std::string> o;
    o = "hi";
    o->append("!");
    std::cout << *o << " " << o->size() << "\n";
    o.emplace(3, 'z');
    std::cout << *o << "\n";
    std::vector<Value> vals = {1, 2.5, std::string("x")};
    for (auto& v : vals) std::cout << show(v) << " ";
    std::cout << "\n";
    Value v = 10;
    v = std::string("now a string");
    std::cout << v.index() << " " << std::holds_alternative<std::string>(v) << "\n";
    int total = 0;
    for (auto& x : vals) std::visit([&](auto&& a) { total += sizeof(a) > 4 ? 1 : 10; }, x);
    std::cout << total << "\n";
    return 0;
}
