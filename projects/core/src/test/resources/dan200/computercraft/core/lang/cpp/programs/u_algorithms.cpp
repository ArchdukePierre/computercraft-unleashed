#include <iostream>
#include <vector>
#include <algorithm>
#include <numeric>
#include <string>
#include <iterator>
template <typename C>
void show(const C& c) {
    for (const auto& x : c) std::cout << x << ' ';
    std::cout << '\n';
}
int main() {
    std::vector<int> v(10);
    std::iota(v.begin(), v.end(), 1);
    std::cout << std::accumulate(v.begin(), v.end(), 0) << ' ' << std::accumulate(v.begin(), v.begin() + 5, 1, std::multiplies<int>()) << '\n';
    std::vector<int> ps(v.size());
    std::partial_sum(v.begin(), v.end(), ps.begin());
    show(ps);
    std::vector<int> diffs(v.size());
    std::adjacent_difference(ps.begin(), ps.end(), diffs.begin());
    show(diffs);
    std::cout << std::inner_product(v.begin(), v.begin() + 3, v.begin() + 3, 0) << '\n';
    std::rotate(v.begin(), v.begin() + 3, v.end());
    show(v);
    std::reverse(v.begin(), v.end());
    show(v);
    std::cout << std::count_if(v.begin(), v.end(), [](int x) { return x % 3 == 0; }) << ' '
              << *std::find_if(v.begin(), v.end(), [](int x) { return x < 5; }) << ' '
              << std::all_of(v.begin(), v.end(), [](int x) { return x > 0; })
              << std::any_of(v.begin(), v.end(), [](int x) { return x > 9; })
              << std::none_of(v.begin(), v.end(), [](int x) { return x > 10; }) << '\n';
    std::vector<int> dup = {1, 1, 2, 2, 2, 3, 1, 1};
    dup.erase(std::unique(dup.begin(), dup.end()), dup.end());
    show(dup);
    std::vector<int> squares;
    std::transform(v.begin(), v.end(), std::back_inserter(squares), [](int x) { return x * x; });
    show(squares);
    std::vector<int> evens;
    std::copy_if(squares.begin(), squares.end(), std::back_inserter(evens), [](int x) { return x % 2 == 0; });
    show(evens);
    std::string s = "abc";
    do std::cout << s << ' ';
    while (std::next_permutation(s.begin(), s.end()));
    std::cout << '\n';
    std::vector<int> f(5);
    std::fill(f.begin(), f.end(), 3);
    std::fill_n(f.begin(), 2, 9);
    show(f);
    auto [mn, mx] = std::minmax_element(squares.begin(), squares.end());
    std::cout << *mn << ' ' << *mx << ' ' << std::min({4, 2, 8}) << ' ' << std::max(3, 7) << ' ' << std::clamp(15, 0, 10) << '\n';
    std::cout << std::gcd(84, 36) << ' ' << std::lcm(4, 6) << '\n';
    std::vector<int> sorted = {1, 3, 3, 3, 5, 8, 13};
    auto lo = std::lower_bound(sorted.begin(), sorted.end(), 3);
    auto hi = std::upper_bound(sorted.begin(), sorted.end(), 3);
    std::cout << (lo - sorted.begin()) << ' ' << (hi - sorted.begin()) << ' ' << std::binary_search(sorted.begin(), sorted.end(), 8)
              << std::binary_search(sorted.begin(), sorted.end(), 4) << '\n';
    auto range = std::equal_range(sorted.begin(), sorted.end(), 3);
    std::cout << std::distance(range.first, range.second) << '\n';
    std::vector<int> a = {1, 2, 3}, b = {1, 2, 4};
    std::cout << std::equal(a.begin(), a.end(), b.begin()) << std::lexicographical_compare(a.begin(), a.end(), b.begin(), b.end()) << '\n';
    std::swap(a, b);
    show(a);
    std::replace(a.begin(), a.end(), 4, 40);
    show(a);
}
