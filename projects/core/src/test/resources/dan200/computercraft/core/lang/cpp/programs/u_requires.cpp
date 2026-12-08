#include <cstdio>
#include <type_traits>
template <typename T> requires (sizeof(T) > 1) T twice(T x) { return x * 2; }
template <typename T> concept Small = sizeof(T) <= 4;
template <Small T> T thrice(T x) { return x * 3; }
template <typename T> concept Integral = std::is_integral_v<T>;
auto add(Integral auto a, Integral auto b) { return a + b; }
template <typename T> T pick(T a) requires std::is_integral_v<T> { return a; }
double pick(double d) { return -d; }
int main() { std::printf("%d %d %d %d %g\n", twice(4), thrice(5), add(2, 3), pick(7), pick(2.5)); }
