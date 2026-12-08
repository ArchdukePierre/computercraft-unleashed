// clang-skip: crashes are compared by hand.
#include <stdio.h>
int forever(int n) {
    int pad[4];
    pad[n % 4] = n;
    return forever(n + 1) + pad[0];
}
int main(void) {
    printf("recursing\n");
    return forever(0);
}
