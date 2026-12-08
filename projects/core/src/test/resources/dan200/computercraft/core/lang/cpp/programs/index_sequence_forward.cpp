#include <cstdio>
#include <utility>
#include <type_traits>
template <class F, class... A> decltype(auto) inv(F&& f, A&&... a) { return std::forward<F>(f)(std::forward<A>(a)...); }
template <class T> struct Sz;
template <class... T> struct Pk {};
template <class... T> struct Sz<Pk<T...>> : std::integral_constant<unsigned long, sizeof...(T)> {};
template <class T> inline constexpr unsigned long sz_v = Sz<T>::value;
template <unsigned long... I> int sum(std::index_sequence<I...>) { return (0 + ... + (int)I); }
template <class P> int f(P&&) { return sum(std::make_index_sequence<sz_v<std::remove_reference_t<P>>>{}); }
struct Q {
    int n = 0;
    Q& operator=(int v) { n = v; return *this; }
};
Q mk() { return Q(); }
int g = 0;
void side() { g = 7; }
int main() {
    std::index_sequence<0, 1, 2> s;
    auto t = std::make_index_sequence<4>{};
    inv(side);
    int a = inv([](int x) { return x * 3; }, 5);
    mk() = 4;
    printf("%d\n", (int)(sum(t) + a * 10 + g * 100 + f(Pk<int, int, int>{}) * 1000));
    return 0;
}
