#include <iostream>
#include <vector>
#include <string>
int main() {
    std::vector<int> v;
    std::cout << v.empty() << v.size() << "\n";
    v.assign(5, 7);
    v.insert(v.begin() + 2, 99);
    v.insert(v.end(), {1, 2, 3});
    v.erase(v.begin());
    v.erase(v.begin() + 3, v.begin() + 5);
    for (int x : v) std::cout << x << " ";
    std::cout << "| " << v.size() << " " << v.front() << " " << v.back() << " " << v.at(1) << "\n";
    v.resize(3);
    v.resize(5, -1);
    for (size_t i = 0; i < v.size(); i++) std::cout << v[i] << " ";
    std::cout << "\n";
    std::vector<std::vector<int>> grid(3, std::vector<int>(4, 0));
    for (int r = 0; r < 3; r++)
        for (int c = 0; c < 4; c++) grid[r][c] = r * 4 + c;
    std::cout << grid[2][3] << " " << grid[1].size() << "\n";
    std::vector<std::string> s = {"a", "b"};
    std::vector<std::string> t = s;
    t.push_back("c");
    s.swap(t);
    std::cout << s.size() << t.size() << (s == t) << (s != t) << (t < s) << "\n";
    v.clear();
    std::cout << v.size() << v.empty() << "\n";
    std::vector<bool> flags(5, false);
    flags[2] = true;
    int on = 0;
    for (bool f : flags) on += f;
    std::cout << on << flags.size() << "\n";
    for (auto it = s.rbegin(); it != s.rend(); ++it) std::cout << *it;
    std::cout << "\n";
    try {
        v.at(3);
    } catch (const std::out_of_range&) {
        std::cout << "out of range\n";
    }
    return 0;
}
