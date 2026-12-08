// clang-skip: crashes are compared by hand.
#include <stdio.h>
int divide(int a, int b) { return a / b; }
int main(void) {
    printf("%d\n", divide(10, 3));
    printf("%d\n", divide(1, 0));
    return 0;
}
