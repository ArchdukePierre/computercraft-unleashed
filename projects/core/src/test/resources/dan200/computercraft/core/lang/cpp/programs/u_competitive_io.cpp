#include <iostream>
#include <vector>
#include <algorithm>
#include <numeric>
int main() {
    std::ios::sync_with_stdio(false);
    std::cin.tie(nullptr);
    int t;
    std::cin >> t;
    while (t--) {
        int n;
        long long k;
        std::cin >> n >> k;
        std::vector<long long> a(n);
        for (auto& x : a) std::cin >> x;
        std::vector<long long> prefix(n + 1, 0);
        std::partial_sum(a.begin(), a.end(), prefix.begin() + 1);
        int best = 0;
        for (int i = 0, j = 0; i < n; i++) {
            while (prefix[i + 1] - prefix[j] > k) j++;
            best = std::max(best, i - j + 1);
        }
        std::sort(a.begin(), a.end());
        std::cout << best << ' ' << a.front() << ' ' << a.back() << ' ' << prefix[n] << '\n';
    }
}
