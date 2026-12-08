#include <iostream>
#include <vector>
#include <numeric>
#include <algorithm>
#include <tuple>
struct DSU {
    std::vector<int> parent, size;
    explicit DSU(int n) : parent(n), size(n, 1) { std::iota(parent.begin(), parent.end(), 0); }
    int find(int x) { return parent[x] == x ? x : parent[x] = find(parent[x]); }
    bool unite(int a, int b) {
        a = find(a);
        b = find(b);
        if (a == b) return false;
        if (size[a] < size[b]) std::swap(a, b);
        parent[b] = a;
        size[a] += size[b];
        return true;
    }
};
int main() {
    std::vector<std::tuple<int, int, int>> edges = {
        {4, 0, 1}, {8, 0, 7}, {11, 1, 7}, {8, 1, 2}, {7, 7, 8}, {1, 7, 6}, {2, 2, 8},
        {6, 8, 6}, {4, 2, 5}, {7, 2, 3}, {2, 6, 5}, {14, 3, 5}, {9, 3, 4}, {10, 5, 4},
    };
    std::sort(edges.begin(), edges.end());
    DSU dsu(9);
    int total = 0;
    for (const auto& [w, u, v] : edges) {
        if (dsu.unite(u, v)) {
            total += w;
            std::cout << u << '-' << v << ' ' << w << '\n';
        }
    }
    std::cout << "MST weight " << total << '\n';
    DSU groups(10);
    for (auto [a, b] : std::vector<std::pair<int, int>>{{1, 2}, {3, 4}, {2, 3}, {7, 8}}) groups.unite(a, b);
    int components = 0;
    for (int i = 0; i < 10; i++) components += groups.find(i) == i;
    std::cout << components << " components, size of 1's: " << groups.size[groups.find(1)] << '\n';
}
