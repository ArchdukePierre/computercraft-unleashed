// clang-skip: crashes are compared by hand.
#include <stdio.h>
int main(void) {
    int *p = (int *)12345678;
    printf("writing\n");
    *p = 5;
    return 0;
}
