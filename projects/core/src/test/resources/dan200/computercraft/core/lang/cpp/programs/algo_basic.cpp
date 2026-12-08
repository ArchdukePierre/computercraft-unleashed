#include <algorithm>
#include <iostream>
#include <numeric>
#include <vector>
int main() {
    std::vector<int> v = {7, 2, 9, 4, 4, 1, 8, 3};
    std::cout << *std::min_element(v.begin(), v.end()) << " " << *std::max_element(v.begin(), v.end()) << "\n";
    std::cout << std::count(v.begin(), v.end(), 4) << " " << std::accumulate(v.begin(), v.end(), 0) << "\n";
    auto it = std::find(v.begin(), v.end(), 9);
    std::cout << (it - v.begin()) << " " << (std::find(v.begin(), v.end(), 42) == v.end()) << "\n";
    std::cout << std::all_of(v.begin(), v.end(), [](int x) { return x > 0; }) << std::any_of(v.begin(), v.end(), [](int x) { return x > 8; })
              << std::none_of(v.begin(), v.end(), [](int x) { return x > 100; }) << "\n";
    std::sort(v.begin(), v.end());
    for (int x : v) std::cout << x << " ";
    std::cout << "\n";
    auto last = std::unique(v.begin(), v.end());
    v.erase(last, v.end());
    for (int x : v) std::cout << x << " ";
    std::cout << "\n";
    std::cout << std::binary_search(v.begin(), v.end(), 8) << " " << (std::lower_bound(v.begin(), v.end(), 5) - v.begin()) << " "
              << (std::upper_bound(v.begin(), v.end(), 4) - v.begin()) << "\n";
    std::reverse(v.begin(), v.end());
    std::rotate(v.begin(), v.begin() + 2, v.end());
    for (int x : v) std::cout << x << " ";
    std::cout << "\n";
    std::vector<int> sq(v.size());
    std::transform(v.begin(), v.end(), sq.begin(), [](int x) { return x * x; });
    for (int x : sq) std::cout << x << " ";
    std::cout << "\n";
    std::vector<int> evens;
    std::copy_if(sq.begin(), sq.end(), std::back_inserter(evens), [](int x) { return x % 2 == 0; });
    std::cout << evens.size() << " " << std::inner_product(v.begin(), v.end(), v.begin(), 0) << "\n";
    std::fill(v.begin(), v.begin() + 2, 0);
    std::replace(v.begin(), v.end(), 0, -1);
    std::cout << v[0] << v[1] << " " << std::count_if(v.begin(), v.end(), [](int x) { return x < 0; }) << "\n";
    return 0;
}
