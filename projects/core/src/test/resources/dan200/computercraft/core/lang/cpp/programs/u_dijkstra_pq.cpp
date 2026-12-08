#include <iostream>
#include <vector>
#include <queue>
#include <limits>
#include <functional>
int main() {
    int n = 6;
    std::vector<std::vector<std::pair<int, int>>> adj(n);
    auto edge = [&](int u, int v, int w) {
        adj[u].push_back({v, w});
        adj[v].push_back({u, w});
    };
    edge(0, 1, 7); edge(0, 2, 9); edge(0, 5, 14); edge(1, 2, 10); edge(1, 3, 15);
    edge(2, 3, 11); edge(2, 5, 2); edge(3, 4, 6); edge(4, 5, 9);
    const long long INF = std::numeric_limits<long long>::max();
    std::vector<long long> dist(n, INF);
    std::vector<int> parent(n, -1);
    std::priority_queue<std::pair<long long, int>, std::vector<std::pair<long long, int>>, std::greater<>> pq;
    dist[0] = 0;
    pq.push({0, 0});
    while (!pq.empty()) {
        auto [d, u] = pq.top();
        pq.pop();
        if (d != dist[u]) continue;
        for (auto [v, w] : adj[u]) {
            if (dist[u] + w < dist[v]) {
                dist[v] = dist[u] + w;
                parent[v] = u;
                pq.push({dist[v], v});
            }
        }
    }
    for (int v = 0; v < n; v++) {
        std::cout << v << ": " << dist[v] << " via";
        std::vector<int> path;
        for (int x = v; x != -1; x = parent[x]) path.push_back(x);
        for (auto it = path.rbegin(); it != path.rend(); ++it) std::cout << ' ' << *it;
        std::cout << '\n';
    }
    std::priority_queue<int> maxq;
    for (int x : {5, 1, 8, 3, 9, 2}) maxq.push(x);
    while (!maxq.empty()) { std::cout << maxq.top() << ' '; maxq.pop(); }
    std::cout << '\n';
}
