#include <any>
#include <iostream>
#include <span>
#include <string>
#include <string_view>
#include <vector>
static int sum(std::span<const int> s) {
    int t = 0;
    for (int x : s) t += x;
    return t;
}
static std::string_view first_word(std::string_view s) {
    auto pos = s.find(' ');
    return pos == std::string_view::npos ? s : s.substr(0, pos);
}
int main() {
    std::any a = 42;
    std::cout << a.has_value() << ' ' << std::any_cast<int>(a) << '\n';
    a = std::string("text");
    std::cout << std::any_cast<std::string>(a) << ' ' << (a.type() == typeid(std::string)) << '\n';
    try {
        std::any_cast<double>(a);
    } catch (const std::bad_any_cast&) {
        std::cout << "bad_any_cast\n";
    }
    a.reset();
    std::cout << a.has_value() << '\n';
    int arr[] = {1, 2, 3, 4, 5};
    std::vector<int> v = {10, 20, 30};
    std::cout << sum(arr) << ' ' << sum(v) << ' ' << sum(std::span(arr).subspan(1, 3)) << '\n';
    std::span<int> sp(arr);
    sp[0] = 100;
    std::cout << arr[0] << ' ' << sp.size() << ' ' << sp.front() << ' ' << sp.back() << '\n';
    std::string_view sv = "hello world from c++";
    std::cout << first_word(sv) << '|' << sv.substr(6, 5) << '|' << sv.size() << '\n';
    sv.remove_prefix(6);
    sv.remove_suffix(4);
    std::cout << sv << ' ' << sv.starts_with("wor") << sv.ends_with("from") << ' ' << sv.find("ld") << '\n';
    std::string owned(sv);
    std::cout << owned.size() << '\n';
}
