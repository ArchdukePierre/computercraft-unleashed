#include <iostream>
#include <vector>
#include <string>
#include <utility>
struct Item {
    std::string name;
    static int copies, moves;
    explicit Item(std::string n) : name(std::move(n)) {}
    Item(const Item& o) : name(o.name) { ++copies; }
    Item(Item&& o) noexcept : name(std::move(o.name)) { ++moves; }
    Item& operator=(const Item& o) { name = o.name; ++copies; return *this; }
    Item& operator=(Item&& o) noexcept { name = std::move(o.name); ++moves; return *this; }
};
int Item::copies = 0;
int Item::moves = 0;
int main() {
    std::vector<Item> v;
    v.reserve(2);
    v.emplace_back("a");
    v.emplace_back("b");
    v.emplace_back("c");
    std::cout << "copies " << Item::copies << " moves " << Item::moves << '\n';
    Item x("x");
    v.push_back(x);
    v.push_back(std::move(x));
    std::cout << "copies " << Item::copies << " moves " << Item::moves << " x='" << x.name << "'\n";
    std::vector<Item> w = std::move(v);
    std::cout << v.size() << ' ' << w.size() << " copies " << Item::copies << '\n';
    std::vector<Item> copy = w;
    std::cout << "copies " << Item::copies << '\n';
    std::swap(w[0], w[4]);
    for (const auto& i : w) std::cout << i.name;
    std::cout << '\n';
}
