#include <functional>
#include <iostream>
#include <map>
#include <string>
#include <vector>
int apply(const std::function<int(int)>& f, int x) { return f(x); }
std::function<int(int)> compose(std::function<int(int)> f, std::function<int(int)> g) {
    return [f, g](int x) { return f(g(x)); };
}
int square(int x) { return x * x; }
int main() {
    std::map<std::string, std::function<int(int, int)>> ops = {
        {"add", [](int a, int b) { return a + b; }},
        {"mul", [](int a, int b) { return a * b; }},
        {"sub", std::minus<int>()},
    };
    for (auto& [name, op] : ops) std::cout << name << "=" << op(6, 3) << " ";
    std::cout << "\n";
    std::cout << apply(square, 5) << " " << apply([](int x) { return x + 1; }, 5) << "\n";
    auto inc_then_square = compose(square, [](int x) { return x + 1; });
    std::cout << inc_then_square(3) << "\n";
    std::function<int(int)> empty;
    std::cout << (bool)empty << (empty == nullptr) << "\n";
    try {
        empty(1);
    } catch (const std::bad_function_call&) {
        std::cout << "bad call\n";
    }
    std::vector<std::function<void()>> tasks;
    for (int i = 0; i < 3; i++) tasks.push_back([i] { std::cout << "task " << i << "\n"; });
    for (auto& t : tasks) t();
    std::function<int(int)> fib = [&](int n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); };
    std::cout << fib(15) << "\n";
    auto bound = std::bind(std::plus<int>(), std::placeholders::_1, 100);
    std::cout << bound(5) << "\n";
    return 0;
}
