#include <cstdio>
#include <iostream>

// Deeply nested parentheses must compile quickly: each "(" used to try a fold expression first, which doubled the
// work at every level.
template <typename... Ts>
int sum(Ts... xs) { return (xs + ... + 0); }

template <typename... Ts>
void show(const Ts &...xs) { ((std::cout << xs << ' '), ...); std::cout << '\n'; }

int main() {
    int x = 1;
    int y = ((((((((((((((((((((((((((((x + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1) + 1);
    std::printf("%d\n", y);
    double h = ((((((((((((((((((((2.0 * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1) * x + 1);
    std::printf("%g\n", h);
    std::printf("%d %d\n", sum(1, 2, 3, 4), sum());
    show(1, "two", 3.5);
    return 0;
}
