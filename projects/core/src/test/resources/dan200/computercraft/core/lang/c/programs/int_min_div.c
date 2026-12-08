// clang-skip: crashes are compared by hand.
#include <stdio.h>
#include <limits.h>
int main(int argc, char **argv) {
    int a = INT_MIN;
    int b = -argc;
    printf("%d\n", b);
    printf("%d\n", a / b);
    return 0;
}
