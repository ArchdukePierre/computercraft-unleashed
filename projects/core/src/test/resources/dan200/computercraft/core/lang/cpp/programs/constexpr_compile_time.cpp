#include <cstdio>
#include <type_traits>
constexpr int factorial(int n) { return n <= 1 ? 1 : n * factorial(n - 1); }
constexpr int fib(int n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); }
static_assert(factorial(5) == 120, "factorial");
static_assert(fib(10) == 55);
template <int N> struct Pow2 {
    static constexpr long value = 2 * Pow2<N - 1>::value;
};
template <> struct Pow2<0> {
    static constexpr long value = 1;
};
template <class T> const char* kind(T) {
    if constexpr (std::is_integral_v<T>) return "integral";
    else if constexpr (std::is_floating_point_v<T>) return "floating";
    else return "other";
}
constexpr int table[] = {factorial(3), factorial(4), fib(7)};
int main() {
    int arr[factorial(4)];
    printf("%zu %d %ld %d %d %d\n", sizeof(arr) / sizeof(arr[0]), fib(12), Pow2<20>::value, table[0], table[1], table[2]);
    printf("%s %s %s\n", kind(1), kind(2.0), kind("s"));
    constexpr int x = factorial(6);
    switch (720) {
        case x: printf("720 matched\n"); break;
        default: printf("no\n");
    }
    return 0;
}
