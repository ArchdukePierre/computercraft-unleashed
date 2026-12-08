#include <iostream>
#include <map>
#include <set>
#include <vector>
#include <algorithm>
#include <numeric>
#include <functional>
#include <string>
int main() {
    std::map<std::string, int> ages;
    ages["bob"] = 30;
    ages["alice"] = 25;
    ages.insert({"carol", 35});
    ages.emplace("dave", 40);
    ages["bob"] += 1;
    for (const auto& [name, age] : ages) std::cout << name << ":" << age << " ";
    std::cout << "\n" << ages.size() << " " << ages.count("alice") << " " << ages.count("zed") << "\n";
    ages.erase("carol");
    auto it = ages.find("dave");
    if (it != ages.end()) std::cout << it->first << "=" << it->second << "\n";
    std::set<int> s = {5, 1, 4, 1, 3};
    for (int x : s) std::cout << x << " ";
    std::cout << "| " << *s.begin() << " " << *s.rbegin() << "\n";
    std::vector<int> v = {9, 2, 7, 4, 5, 1, 8, 3, 6, 0, 15, 12, 11, 14, 13, 10, 19, 17, 16, 18};
    std::sort(v.begin(), v.end());
    for (int x : v) std::cout << x << " ";
    std::cout << "\n";
    std::sort(v.begin(), v.end(), std::greater<int>());
    std::cout << v.front() << " " << v.back() << "\n";
    std::sort(v.begin(), v.end(), [](int a, int b) { return a % 5 < b % 5 || (a % 5 == b % 5 && a < b); });
    for (int x : v) std::cout << x << " ";
    std::cout << "\nsum=" << std::accumulate(v.begin(), v.end(), 0) << " max=" << *std::max_element(v.begin(), v.end()) << "\n";
    std::vector<int> w(5);
    std::iota(w.begin(), w.end(), 1);
    std::reverse(w.begin(), w.end());
    std::cout << w[0] << w[1] << w[2] << w[3] << w[4] << " found=" << (std::find(w.begin(), w.end(), 3) - w.begin()) << "\n";
    std::function<int(int, int)> op = [](int a, int b) { return a * b; };
    std::cout << op(6, 7) << " " << std::count_if(v.begin(), v.end(), [](int x) { return x > 10; }) << "\n";
    std::multimap<int, std::string> mm;
    mm.insert({1, "a"}); mm.insert({1, "b"}); mm.insert({0, "z"});
    for (auto& p : mm) std::cout << p.first << p.second << " ";
    std::cout << "\n";
    std::vector<std::string> words = {"pear", "apple", "fig", "banana"};
    std::sort(words.begin(), words.end());
    for (auto& x : words) std::cout << x << " ";
    std::cout << std::binary_search(words.begin(), words.end(), "fig") << "\n";
    return 0;
}
