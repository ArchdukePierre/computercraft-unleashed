#include <functional>
#include <iostream>
#include <map>
#include <unordered_map>
#include <vector>
int main() {
    std::unordered_map<long long, long long> memo;
    std::function<long long(long long)> ways = [&](long long n) -> long long {
        if (n < 0) return 0;
        if (n == 0) return 1;
        if (auto it = memo.find(n); it != memo.end()) return it->second;
        long long r = ways(n - 1) + ways(n - 2) + ways(n - 3);
        memo[n] = r;
        return r;
    };
    std::cout << ways(10) << ' ' << ways(40) << '\n';
    std::map<std::pair<int, int>, long long> grid;
    std::function<long long(int, int)> paths = [&](int r, int c) -> long long {
        if (r == 0 || c == 0) return 1;
        auto key = std::make_pair(r, c);
        auto it = grid.find(key);
        if (it != grid.end()) return it->second;
        return grid[key] = paths(r - 1, c) + paths(r, c - 1);
    };
    std::cout << paths(16, 16) << ' ' << grid.size() << '\n';
    std::vector<std::vector<int>> tri = {{3}, {7, 4}, {2, 4, 6}, {8, 5, 9, 3}};
    for (int row = (int)tri.size() - 2; row >= 0; row--)
        for (int i = 0; i <= row; i++) tri[row][i] += std::max(tri[row + 1][i], tri[row + 1][i + 1]);
    std::cout << tri[0][0] << '\n';
}
