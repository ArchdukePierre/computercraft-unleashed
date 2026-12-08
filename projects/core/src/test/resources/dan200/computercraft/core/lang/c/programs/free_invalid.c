// clang-skip: crashes are compared by hand.
#include <stdio.h>
#include <stdlib.h>
int main(void) {
    int x;
    printf("freeing a stack address\n");
    free(&x);
    return 0;
}
