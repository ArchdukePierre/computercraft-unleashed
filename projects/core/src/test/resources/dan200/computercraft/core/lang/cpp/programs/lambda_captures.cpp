#include <cstdio>
#include <functional>
#include <vector>
#include <algorithm>
struct Account {
    int balance = 10;
    auto depositor() {
        return [this](int x) { balance += x; };
    }
};
std::function<int()> make_counter() {
    int n = 0;
    return [n]() mutable { return ++n; };
}
int main() {
    int k = 3;
    auto by_value = [k](int x) { return x * k; };
    auto by_ref = [&k](int x) { k += x; };
    k = 4;
    by_ref(1);
    printf("%d %d\n", by_value(10), k);
    auto counter = make_counter();
    int c1 = counter();
    int c2 = counter();
    printf("%d %d\n", c1, c2);
    auto init = [v = k * 2, w = std::vector<int>{1, 2, 3}]() { return v + (int)w.size(); };
    printf("%d\n", init());
    Account acc;
    auto dep = acc.depositor();
    dep(5);
    dep(7);
    printf("%d\n", acc.balance);
    auto generic = [](auto a, auto b) { return a < b ? b : a; };
    printf("%d %.1f\n", generic(3, 9), generic(2.5, 1.0));
    std::vector<int> v = {5, 2, 8, 1};
    int threshold = 3;
    int above = (int)std::count_if(v.begin(), v.end(), [=](int x) { return x > threshold; });
    std::sort(v.begin(), v.end(), [](int a, int b) { return a > b; });
    printf("%d %d %d %d %d\n", above, v[0], v[1], v[2], v[3]);
    auto fact = [](auto self, int n) -> int { return n <= 1 ? 1 : n * self(self, n - 1); };
    printf("%d\n", fact(fact, 6));
    int total = 0;
    std::for_each(v.begin(), v.end(), [&](int x) { total += x; });
    printf("%d\n", total);
    return 0;
}
