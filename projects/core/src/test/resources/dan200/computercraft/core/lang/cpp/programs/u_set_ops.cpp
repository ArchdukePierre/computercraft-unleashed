#include <iostream>
#include <set>
#include <vector>
#include <algorithm>
#include <iterator>
template <typename C>
void show(const char* name, const C& c) {
    std::cout << name << ":";
    for (const auto& x : c) std::cout << ' ' << x;
    std::cout << '\n';
}
int main() {
    std::set<int> a = {1, 3, 5, 7, 9, 11}, b = {3, 6, 9, 12};
    std::vector<int> out;
    std::set_union(a.begin(), a.end(), b.begin(), b.end(), std::back_inserter(out));
    show("union", out);
    out.clear();
    std::set_intersection(a.begin(), a.end(), b.begin(), b.end(), std::back_inserter(out));
    show("intersection", out);
    out.clear();
    std::set_difference(a.begin(), a.end(), b.begin(), b.end(), std::back_inserter(out));
    show("difference", out);
    out.clear();
    std::set_symmetric_difference(a.begin(), a.end(), b.begin(), b.end(), std::back_inserter(out));
    show("symmetric", out);
    std::cout << std::includes(a.begin(), a.end(), out.begin(), out.begin() + 2) << '\n';
    std::set<int, std::greater<int>> desc(a.begin(), a.end());
    show("desc", desc);
    auto it = a.lower_bound(6);
    std::cout << *it << ' ' << *a.upper_bound(7) << ' ' << (a.find(4) == a.end()) << ' ' << a.count(5) << '\n';
    a.erase(a.begin(), a.find(7));
    show("erased", a);
    auto [pos, inserted] = a.insert(9);
    std::cout << *pos << ' ' << inserted << ' ' << a.insert(10).second << '\n';
    std::multiset<int> ms = {5, 1, 5, 3, 5};
    std::cout << ms.count(5) << ' ' << std::distance(ms.lower_bound(5), ms.upper_bound(5)) << '\n';
}
