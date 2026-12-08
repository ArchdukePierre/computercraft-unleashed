#include <algorithm>
#include <iostream>
#include <vector>
int main() {
    std::vector<int> v = {3, 1, 4, 1, 5, 9, 2, 6};
    std::make_heap(v.begin(), v.end());
    std::cout << v.front() << " " << std::is_heap(v.begin(), v.end()) << "\n";
    v.push_back(7);
    std::push_heap(v.begin(), v.end());
    std::pop_heap(v.begin(), v.end());
    std::cout << v.back() << "\n";
    v.pop_back();
    std::sort_heap(v.begin(), v.end());
    for (int x : v) std::cout << x;
    std::cout << "\n";
    std::cout << std::min(3, 7) << std::max(3, 7) << std::min({4, 2, 8}) << std::max({4, 2, 8}) << std::clamp(15, 0, 10) << std::clamp(-5, 0, 10) << "\n";
    auto [lo, hi] = std::minmax_element(v.begin(), v.end());
    std::cout << *lo << *hi << "\n";
    auto mm = std::minmax(9, 2);
    std::cout << mm.first << mm.second << "\n";
    std::vector<int> a = {1, 2, 3}, b = {1, 2, 4};
    std::cout << std::lexicographical_compare(a.begin(), a.end(), b.begin(), b.end()) << std::equal(a.begin(), a.end(), b.begin()) << "\n";
    auto mis = std::mismatch(a.begin(), a.end(), b.begin());
    std::cout << *mis.first << *mis.second << "\n";
    return 0;
}
