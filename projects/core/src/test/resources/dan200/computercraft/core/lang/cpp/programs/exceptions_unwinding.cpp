#include <cstdio>
#include <stdexcept>
struct Guard {
    const char* n;
    explicit Guard(const char* s) : n(s) { printf("enter %s\n", n); }
    ~Guard() { printf("leave %s\n", n); }
};
void level3(int x) {
    Guard g("level3");
    if (x > 2) throw std::runtime_error("too deep");
    printf("level3 done\n");
}
void level2(int x) {
    Guard g("level2");
    level3(x);
    printf("level2 done\n");
}
int run(int x) {
    Guard g("run");
    try {
        Guard inner("try-block");
        level2(x);
        return 1;
    } catch (const std::exception& e) {
        printf("caught: %s\n", e.what());
        return 0;
    }
}
int main() {
    printf("result %d\n", run(1));
    printf("result %d\n", run(5));
    return 0;
}
