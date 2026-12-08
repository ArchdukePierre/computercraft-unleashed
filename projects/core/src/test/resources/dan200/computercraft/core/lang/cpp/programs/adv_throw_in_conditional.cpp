#include <stdexcept>
#include <cstdio>
int pick(bool fail) {
    int v = fail ? throw std::runtime_error("x") : 5;
    return v;
}
int main() {
    printf("%d\n", pick(false));
    try { pick(true); } catch (const std::exception &e) { printf("caught %s\n", e.what()); }
    int w = 3 > 2 ? 7 : throw 1;
    printf("%d\n", w);
}
