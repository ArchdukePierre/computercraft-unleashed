#include <iostream>
#include <unordered_map>
#include <unordered_set>
#include <string>
int main() {
    std::unordered_set<int> s;
    for (int i = 1; i <= 20; i++) s.insert(i);
    for (int x : s) std::cout << x << " ";
    std::cout << "\nbuckets " << s.bucket_count() << " size " << s.size() << "\n";
    std::unordered_map<std::string, int> m;
    m["apple"] = 1;
    m["banana"] = 2;
    m["cherry"] = 3;
    m["date"] = 4;
    for (auto& [k, v] : m) std::cout << k << "=" << v << " ";
    std::cout << "\n" << m.count("apple") << m.count("zzz") << " " << m.bucket_count() << "\n";
    m.erase("banana");
    for (auto& p : m) std::cout << p.first << " ";
    std::cout << "\n";
    std::unordered_map<int, int> sq;
    for (int i = 0; i < 100; i++) sq[i * 7 % 101] = i;
    long sum = 0;
    for (auto& p : sq) sum += p.first * p.second;
    std::cout << sq.size() << " " << sum << " " << sq.bucket_count() << " " << sq.load_factor() << "\n";
    std::unordered_multiset<int> ms = {3, 1, 3, 2, 1, 3};
    for (int x : ms) std::cout << x << " ";
    std::cout << "| " << ms.count(3) << "\n";
    std::unordered_set<std::string> words = {"one", "two", "three", "four", "five"};
    for (auto& w : words) std::cout << w << " ";
    std::cout << "\n" << std::hash<std::string>()("hello") << "\n";
    std::cout << std::hash<int>()(42) << " " << std::hash<double>()(1.5) << "\n";
    try {
        m.at("nope");
    } catch (const std::out_of_range& e) {
        std::cout << "caught " << e.what() << "\n";
    }
    return 0;
}
