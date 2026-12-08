#include <deque>
#include <iostream>
#include <vector>
#include <map>
static std::vector<int> window_max(const std::vector<int>& a, int k) {
    std::deque<int> dq;
    std::vector<int> out;
    for (int i = 0; i < (int)a.size(); i++) {
        while (!dq.empty() && dq.front() <= i - k) dq.pop_front();
        while (!dq.empty() && a[dq.back()] <= a[i]) dq.pop_back();
        dq.push_back(i);
        if (i >= k - 1) out.push_back(a[dq.front()]);
    }
    return out;
}
int main() {
    std::vector<int> a = {1, 3, -1, -3, 5, 3, 6, 7, 2, 2, 9};
    for (int x : window_max(a, 3)) std::cout << x << ' ';
    std::cout << '\n';
    std::multimap<std::string, int> scores = {{"amy", 7}, {"bob", 3}, {"amy", 9}, {"cal", 4}, {"amy", 2}};
    auto [lo, hi] = scores.equal_range("amy");
    for (auto it = lo; it != hi; ++it) std::cout << it->second << ' ';
    std::cout << scores.count("amy") << ' ' << scores.count("zed") << '\n';
    scores.erase("amy");
    for (const auto& [k, v] : scores) std::cout << k << v << ' ';
    std::cout << '\n';
    std::map<int, std::string> m = {{5, "five"}, {1, "one"}, {9, "nine"}};
    auto it = m.upper_bound(4);
    std::cout << it->first << ' ' << std::prev(it)->second << ' ' << m.rbegin()->second << '\n';
    m.emplace_hint(m.end(), 12, "twelve");
    std::cout << m.size() << ' ' << (--m.end())->second << '\n';
}
