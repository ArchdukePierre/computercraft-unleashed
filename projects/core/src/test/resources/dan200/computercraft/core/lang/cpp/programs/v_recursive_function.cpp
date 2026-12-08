#include <functional>
#include <cstdio>
#include <unordered_map>
int main() {
    std::unordered_map<long long, long long> memo;
    std::function<long long(long long)> w1 = [&](long long n) -> long long {
        if (n < 0) return 0;
        if (n == 0) return 1;
        long long r = w1(n - 1) + w1(n - 2) + w1(n - 3);
        return r;
    };
    std::printf("w1 %lld\n", w1(4));
    std::function<long long(long long)> w2 = [&](long long n) -> long long {
        if (n <= 0) return n == 0 ? 1 : 0;
        if (auto it = memo.find(n); it != memo.end()) return it->second;
        long long r = w2(n - 1) + w2(n - 2) + w2(n - 3);
        memo[n] = r;
        return r;
    };
    std::printf("w2 %lld\n", w2(4));
    auto it = memo.find(3);
    std::printf("%d %lld\n", it != memo.end(), it != memo.end() ? it->second : -1LL);
}
