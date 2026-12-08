#include <iostream>
#include <initializer_list>
#include <vector>
#include <string>
#include <map>
class Bag {
public:
    Bag(std::initializer_list<int> items) : items_(items) { std::cout << "list ctor with " << items.size() << '\n'; }
    Bag(int count, int value) : items_(static_cast<std::size_t>(count), value) { std::cout << "count ctor\n"; }
    int sum() const { int s = 0; for (int x : items_) s += x; return s; }
    std::size_t size() const { return items_.size(); }
private:
    std::vector<int> items_;
};
struct Config {
    std::string name;
    int retries = 3;
    double timeout = 1.5;
};
static int total(std::initializer_list<int> xs) {
    int t = 0;
    for (int x : xs) t += x;
    return t;
}
int main() {
    Bag a{1, 2, 3, 4};
    Bag b(3, 7);
    Bag c{3, 7};
    std::cout << a.sum() << ' ' << b.sum() << ' ' << b.size() << ' ' << c.sum() << ' ' << c.size() << '\n';
    std::vector<int> v1(3, 5), v2{3, 5};
    std::cout << v1.size() << ' ' << v2.size() << '\n';
    Config cfg{"server"};
    Config cfg2{"client", 5, 0.25};
    std::cout << cfg.name << ' ' << cfg.retries << ' ' << cfg.timeout << " | " << cfg2.name << ' ' << cfg2.retries << ' ' << cfg2.timeout << '\n';
    std::cout << total({}) << ' ' << total({1, 2, 3}) << '\n';
    std::map<std::string, std::vector<int>> m{{"a", {1, 2}}, {"b", {}}};
    std::cout << m["a"].size() << m["b"].size() << '\n';
    int arr[]{4, 5, 6};
    std::cout << arr[2] << '\n';
}
