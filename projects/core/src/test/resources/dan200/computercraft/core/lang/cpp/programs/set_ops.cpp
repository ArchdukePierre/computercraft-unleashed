#include <iostream>
#include <set>
#include <string>
int main() {
    std::set<int> s = {5, 3, 8, 1, 3, 9};
    s.insert(4);
    auto r = s.insert(5);
    std::cout << r.second << " " << s.size() << "\n";
    for (int x : s) std::cout << x << " ";
    std::cout << "\n" << *s.lower_bound(6) << " " << s.count(8) << " " << s.contains(2) << "\n";
    s.erase(3);
    s.erase(s.find(9));
    for (auto it = s.rbegin(); it != s.rend(); ++it) std::cout << *it;
    std::cout << "\n";
    std::multiset<std::string> words = {"b", "a", "b", "c", "a", "b"};
    std::cout << words.count("b") << " " << words.size() << " " << *words.begin() << "\n";
    words.erase("b");
    std::cout << words.size() << "\n";
    std::set<std::string, std::greater<std::string>> rev = {"x", "y", "z"};
    for (auto& w : rev) std::cout << w;
    std::cout << "\n";
    return 0;
}
