// clang-skip: crashes are compared by hand.
#include <stdio.h>
#include <stdlib.h>
int main(void) {
    printf("about to abort");
    fflush(stdout);
    printf("\n");
    abort();
}
