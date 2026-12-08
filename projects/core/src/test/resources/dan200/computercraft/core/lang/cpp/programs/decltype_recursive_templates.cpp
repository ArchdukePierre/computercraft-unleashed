#include <cstdio>
#include <utility>
#include <type_traits>
template <class T> struct Box {
    T v;
    T* ptr() { return &v; }
    template <class F> auto map1(F&& f) {
        typedef std::remove_cv_t<decltype(f(v))> U;
        return Box<U>{f(v)};
    }
    template <class F> auto map2(F&& f) {
        typedef std::remove_cv_t<decltype(std::forward<F>(f)(*ptr()))> U;
        return Box<U>{f(v)};
    }
    template <int I = 0> int count() {
        if constexpr (I < 3) return 1 + count<I + 1>();
        else return 0;
    }
};
template <int N> int fact() {
    if constexpr (N <= 1) return 1;
    else return N * fact<N - 1>();
}
int main() {
    Box<int> b{20};
    auto c = b.map1([](int x) { return x * 2.5; });
    auto d = b.map2([](int x) { return x + 1; });
    printf("%d\n", (int)((int)c.v + d.v + b.count() + fact<5>()));
    return 0;
}
