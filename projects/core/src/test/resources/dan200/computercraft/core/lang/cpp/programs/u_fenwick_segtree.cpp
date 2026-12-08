#include <iostream>
#include <vector>
#include <algorithm>
#include <climits>
struct Fenwick {
    std::vector<long long> t;
    explicit Fenwick(int n) : t(n + 1) {}
    void add(int i, long long v) { for (i++; i < (int)t.size(); i += i & -i) t[i] += v; }
    long long prefix(int i) const { long long s = 0; for (i++; i > 0; i -= i & -i) s += t[i]; return s; }
    long long range(int l, int r) const { return prefix(r) - (l ? prefix(l - 1) : 0); }
};
struct MinTree {
    int n;
    std::vector<int> t;
    explicit MinTree(const std::vector<int>& a) : n((int)a.size()), t(2 * a.size()) {
        for (int i = 0; i < n; i++) t[n + i] = a[i];
        for (int i = n - 1; i > 0; i--) t[i] = std::min(t[2 * i], t[2 * i + 1]);
    }
    void set(int i, int v) { for (t[i += n] = v; i > 1; i >>= 1) t[i >> 1] = std::min(t[i], t[i ^ 1]); }
    int query(int l, int r) const {
        int res = INT_MAX;
        for (l += n, r += n + 1; l < r; l >>= 1, r >>= 1) {
            if (l & 1) res = std::min(res, t[l++]);
            if (r & 1) res = std::min(res, t[--r]);
        }
        return res;
    }
};
int main() {
    std::vector<int> a = {5, 2, 8, 6, 1, 9, 4, 7, 3, 0};
    Fenwick fw((int)a.size());
    for (int i = 0; i < (int)a.size(); i++) fw.add(i, a[i]);
    std::cout << fw.range(0, 9) << ' ' << fw.range(2, 5) << ' ' << fw.range(7, 7) << '\n';
    fw.add(3, 10);
    std::cout << fw.range(2, 5) << '\n';
    MinTree mt(a);
    std::cout << mt.query(0, 3) << ' ' << mt.query(5, 8) << ' ' << mt.query(0, 9) << '\n';
    mt.set(4, 50);
    mt.set(9, 60);
    std::cout << mt.query(0, 9) << ' ' << mt.query(3, 6) << '\n';
}
