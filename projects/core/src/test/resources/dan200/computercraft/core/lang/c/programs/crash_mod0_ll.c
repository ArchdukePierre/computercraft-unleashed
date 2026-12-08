// clang-skip: crashes are compared by hand.
#include <stdio.h>
int main(void) {
    long long a = 7, b = 0;
    double d = 1.0 / 0.0;
    printf("%f\n", d);
    printf("%lld\n", a % b);
    return 0;
}
