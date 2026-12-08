#include <iostream>
#include <numeric>
#include <vector>
#include <functional>
int main() {
    std::vector<int> v(6);
    std::iota(v.begin(), v.end(), 1);
    std::cout << std::accumulate(v.begin(), v.end(), 1, std::multiplies<int>()) << "\n";
    std::vector<int> ps(6);
    std::partial_sum(v.begin(), v.end(), ps.begin());
    for (int x : ps) std::cout << x << " ";
    std::cout << "\n";
    std::vector<int> d(6);
    std::adjacent_difference(ps.begin(), ps.end(), d.begin());
    for (int x : d) std::cout << x << " ";
    std::cout << "\n";
    std::cout << std::gcd(84, 36) << " " << std::lcm(4, 6) << " " << std::gcd(-12, 18) << "\n";
    std::cout << std::reduce(v.begin(), v.end()) << " " << std::transform_reduce(v.begin(), v.end(), 0, std::plus<>(), [](int x) { return x * x; }) << "\n";
    std::vector<int> ex(6);
    std::exclusive_scan(v.begin(), v.end(), ex.begin(), 0);
    for (int x : ex) std::cout << x << " ";
    std::cout << "\n" << std::midpoint(2, 9) << " " << std::midpoint(1.0, 2.0) << "\n";
    return 0;
}
