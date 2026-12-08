#include <cstdio>
#include <cstddef>
using std::size_t;
template <size_t I, class... T> struct TI;
template <size_t I> struct TI<I> {
    static const int depth = 100;
};
template <size_t I, class H, class... T> struct TI<I, H, T...> {
    static const int depth = 1 + TI<I + 1, T...>::depth;
};
template <class... T> struct L {
    static const int n = sizeof...(T);
};
template <class H, class... T> struct M {
    typedef L<T...> rest;
};
int main() {
    int a = M<int, char, long>::rest::n;
    int b = TI<5>::depth;
    int c = TI<0, int>::depth;
    int d = TI<0, int, char>::depth;
    printf("%d\n", (int)(a * 1000000 + b * 10000 + c * 100 + d));
    return 0;
}
