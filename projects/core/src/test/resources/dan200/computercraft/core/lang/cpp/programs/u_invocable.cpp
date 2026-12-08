#include <type_traits>
#include <cstdio>
int f(int) { return 1; }
struct S { void operator()(double) {} };
int main() {
    std::printf("%d %d %d %d\n", std::is_invocable_v<decltype(f), int>, std::is_invocable_v<decltype(f), const char*>,
                std::is_invocable_v<S, double>, std::is_invocable_v<S>);
}
