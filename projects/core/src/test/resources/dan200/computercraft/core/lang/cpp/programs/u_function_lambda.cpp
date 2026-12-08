#include <iostream>
#include <functional>
#include <vector>
#include <map>
#include <string>
#include <algorithm>
static int apply_fn(const std::function<int(int)>& f, int x) { return f ? f(x) : -1; }
static std::function<int()> make_counter(int start) {
    return [n = start]() mutable { return n++; };
}
static std::function<int(int)> compose(std::function<int(int)> f, std::function<int(int)> g) {
    return [f, g](int x) { return f(g(x)); };
}
struct Multiplier {
    int k;
    int operator()(int x) const { return x * k; }
};
static int triple(int x) { return 3 * x; }
int main() {
    int base = 10;
    auto add_base = [base](int x) { return x + base; };
    auto add_ref = [&base](int x) { return x + base; };
    base = 100;
    std::cout << add_base(1) << ' ' << add_ref(1) << '\n';
    std::function<int(int)> f = triple;
    std::cout << apply_fn(f, 5) << ' ' << apply_fn(Multiplier{7}, 6) << ' ' << apply_fn(nullptr, 1) << '\n';
    auto c1 = make_counter(5), c2 = make_counter(100);
    std::cout << c1() << c1() << c1() << ' ' << c2() << '\n';
    auto inc_then_double = compose([](int x) { return x * 2; }, [](int x) { return x + 1; });
    std::cout << inc_then_double(4) << '\n';
    std::map<std::string, std::function<double(double, double)>> ops = {
        {"add", std::plus<double>()}, {"sub", std::minus<double>()}, {"max", [](double a, double b) { return a > b ? a : b; }},
    };
    for (const auto& [name, op] : ops) std::cout << name << '=' << op(7, 3) << ' ';
    std::cout << '\n';
    std::vector<int> v = {5, 3, 8, 1};
    int calls = 0;
    std::sort(v.begin(), v.end(), [&calls](int a, int b) { ++calls; return a < b; });
    std::cout << v[0] << v[3] << ' ' << (calls > 0) << '\n';
    std::function<long long(int)> fact = [&fact](int n) -> long long { return n <= 1 ? 1 : n * fact(n - 1); };
    std::cout << fact(15) << '\n';
    auto generic = [](auto a, auto b) { return a + b; };
    std::cout << generic(1, 2) << ' ' << generic(std::string("a"), "b") << ' ' << generic(0.5, 1) << '\n';
    int total = 0;
    std::for_each(v.begin(), v.end(), [&](int x) { total += x; });
    std::cout << total << '\n';
}
