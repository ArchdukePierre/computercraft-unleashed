#include <iostream>
#include <unordered_map>
#include <unordered_set>
#include <vector>
#include <algorithm>
#include <string>
int main() {
    std::vector<int> nums = {2, 7, 11, 15, -3, 4, 9};
    int target = 13;
    std::unordered_map<int, int> seen;
    for (int i = 0; i < (int)nums.size(); i++) {
        auto it = seen.find(target - nums[i]);
        if (it != seen.end()) std::cout << "pair " << it->second << ',' << i << '\n';
        seen[nums[i]] = i;
    }
    std::unordered_map<std::string, int> counts;
    for (const char* w : {"a", "b", "a", "c", "b", "a"}) counts[w]++;
    std::vector<std::pair<std::string, int>> items(counts.begin(), counts.end());
    std::sort(items.begin(), items.end());
    for (const auto& [k, v] : items) std::cout << k << v << ' ';
    std::cout << counts.size() << ' ' << counts.count("z") << ' ' << counts.at("a") << '\n';
    std::unordered_set<int> s;
    for (int x : {5, 3, 5, 1, 3, 9}) s.insert(x);
    std::vector<int> sorted(s.begin(), s.end());
    std::sort(sorted.begin(), sorted.end());
    for (int x : sorted) std::cout << x << ' ';
    std::cout << s.size() << ' ' << s.contains(9) << s.contains(4) << '\n';
    s.erase(5);
    std::cout << s.count(5) << ' ' << s.size() << '\n';
    std::unordered_map<int, std::vector<std::string>> groups;
    for (std::string w : {"tea", "eat", "ate", "tan", "nat", "bat"}) {
        std::string key = w;
        std::sort(key.begin(), key.end());
        int h = 0;
        for (char c : key) h = h * 31 + c;
        groups[h].push_back(w);
    }
    std::vector<std::string> lines;
    for (auto& [h, ws] : groups) {
        std::string line;
        for (auto& w : ws) line += w + ' ';
        lines.push_back(line);
    }
    std::sort(lines.begin(), lines.end());
    for (auto& l : lines) std::cout << l << "| ";
    std::cout << '\n';
    try {
        counts.at("missing");
    } catch (const std::out_of_range&) {
        std::cout << "at() threw out_of_range\n";
    }
}
