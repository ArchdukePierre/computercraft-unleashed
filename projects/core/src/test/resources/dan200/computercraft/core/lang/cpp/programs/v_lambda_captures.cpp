#include <algorithm>
#include <functional>
#include <iostream>
#include <memory>
#include <vector>
class Widget {
public:
    explicit Widget(int id) : id_(id) {}
    std::function<int()> getter() const { return [this] { return id_ * 10; }; }
    std::function<int()> snapshot() const { return [*this] { return id_; }; }
    void set(int id) { id_ = id; }
private:
    int id_;
};
int main() {
    Widget w(1);
    auto g = w.getter();
    auto s = w.snapshot();
    w.set(7);
    std::cout << g() << ' ' << s() << '\n';
    auto ptr = std::make_unique<int>(5);
    auto owner = [p = std::move(ptr)] { return *p * 2; };
    std::cout << owner() << ' ' << (ptr == nullptr) << '\n';
    int count = 0;
    auto counter = [&count, step = 2]() mutable { count += step; step++; return count; };
    counter();
    counter();
    std::cout << counter() << ' ' << count << '\n';
    std::vector<int> v = {5, 1, 4, 2, 3};
    int threshold = 3;
    v.erase(std::remove_if(v.begin(), v.end(), [=](int x) { return x < threshold; }), v.end());
    for (int x : v) std::cout << x;
    std::cout << '\n';
    auto add = [](auto... xs) { return (xs + ...); };
    std::cout << add(1, 2, 3) << ' ' << add(0.5, 0.25) << '\n';
    auto make_adder = [](int n) { return [n](int x) { return x + n; }; };
    auto add5 = make_adder(5);
    std::cout << add5(10) << '\n';
    std::vector<std::function<int(int)>> pipeline = {[](int x) { return x + 1; }, [](int x) { return x * 3; }, make_adder(-2)};
    int value = 4;
    for (auto& f : pipeline) value = f(value);
    std::cout << value << '\n';
}
