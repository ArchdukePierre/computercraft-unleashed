#include <iostream>
#include <map>
#include <string>
int main() {
    std::map<std::string, int> m;
    m["one"] = 1;
    m["two"] = 2;
    m.insert({"three", 3});
    m.emplace("four", 4);
    m.insert_or_assign("one", 11);
    auto [it, inserted] = m.try_emplace("two", 22);
    std::cout << inserted << it->second << "\n";
    for (const auto& [k, v] : m) std::cout << k << ":" << v << " ";
    std::cout << "\n";
    std::cout << m.size() << m.count("two") << m.contains("five") << "\n";
    auto lb = m.lower_bound("p");
    std::cout << lb->first << " " << m.upper_bound("three")->first << "\n";
    m.erase("two");
    m.erase(m.begin());
    for (auto it2 = m.rbegin(); it2 != m.rend(); ++it2) std::cout << it2->first << " ";
    std::cout << "\n";
    std::map<int, std::string, std::greater<int>> desc = {{1, "a"}, {3, "c"}, {2, "b"}};
    for (auto& [k, v] : desc) std::cout << k << v;
    std::cout << "\n";
    std::multimap<int, std::string> mm;
    mm.insert({2, "x"});
    mm.insert({1, "y"});
    mm.insert({2, "z"});
    std::cout << mm.count(2) << " ";
    auto range = mm.equal_range(2);
    for (auto i = range.first; i != range.second; ++i) std::cout << i->second;
    std::cout << "\n";
    try {
        m.at("missing");
    } catch (const std::out_of_range& e) {
        std::cout << "missing key\n";
    }
    return 0;
}
