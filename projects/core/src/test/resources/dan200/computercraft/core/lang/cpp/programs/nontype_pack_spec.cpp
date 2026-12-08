#include <cstdio>
#include <cstddef>
using std::size_t;
template <class T, size_t N> struct A { static const int v = 1; };
template <class T> struct A<T, 0> { static const int v = 2; };
template <size_t N, int... I> struct B { static const int v = 1; };
template <int... I> struct B<0, I...> { static const int v = 2; };
template <class T, size_t N, T... I> struct C { static const int v = 1; };
template <class T, T... I> struct C<T, 0, I...> { static const int v = 2; };
int main() {
    printf("%d\n", (int)(A<int, 0>::v * 100 + B<0, 1, 2>::v * 10 + C<long, 0, 1, 2>::v));
    return 0;
}
