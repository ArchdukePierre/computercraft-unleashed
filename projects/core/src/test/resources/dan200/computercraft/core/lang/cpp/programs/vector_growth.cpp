#include <iostream>
#include <vector>
#include <string>
#include <memory>
struct T { int id; T(int i) : id(i) { std::cout << "ctor " << id << "\n"; } T(const T& o) : id(o.id) { std::cout << "copy " << id << "\n"; } T(T&& o) noexcept : id(o.id) { std::cout << "move " << id << "\n"; o.id = -1; } ~T() { std::cout << "dtor " << id << "\n"; } };
struct Shape { virtual ~Shape() = default; virtual double area() const = 0; };
struct Sq : Shape { double s; Sq(double s) : s(s) {} double area() const override { return s * s; } };
int main() {
    std::vector<int> v = {5, 3, 8};
    v.push_back(1);
    for (int x : v) std::cout << x << " ";
    std::cout << "size=" << v.size() << " cap=" << v.capacity() << "\n";
    std::vector<int> w;
    for (int i = 0; i < 9; i++) { w.push_back(i * i); std::cout << w.capacity() << " "; }
    std::cout << "\n";
    std::vector<std::string> names{"ann", "bob"};
    names.emplace_back("cy");
    names.insert(names.begin(), "zed");
    for (const auto& n : names) std::cout << n << ",";
    std::cout << names.back() << " " << names.front() << "\n";
    {
        std::vector<T> ts;
        ts.reserve(2);
        ts.emplace_back(1);
        ts.push_back(T(2));
        ts.emplace_back(3);
        std::cout << "--\n";
    }
    std::vector<std::unique_ptr<Shape>> shapes;
    shapes.push_back(std::make_unique<Sq>(2.0));
    shapes.emplace_back(new Sq(3.0));
    double total = 0;
    for (auto& s : shapes) total += s->area();
    std::cout << "total " << total << "\n";
    auto sp = std::make_shared<std::string>("shared");
    auto sp2 = sp;
    std::cout << *sp2 << " " << sp.use_count() << "\n";
    std::vector<std::vector<int>> grid(3, std::vector<int>(4, 7));
    grid[1][2] = 9;
    int sum = 0;
    for (auto& row : grid) for (int x : row) sum += x;
    std::cout << sum << "\n";
    try { v.at(10) = 1; } catch (const std::exception& e) { std::cout << e.what() << "\n"; }
    return 0;
}
