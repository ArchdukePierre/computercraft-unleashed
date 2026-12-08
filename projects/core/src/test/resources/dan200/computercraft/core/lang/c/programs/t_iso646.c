#include <stdio.h>
#include <stdlib.h>
#include <iso646.h>
#include <stdalign.h>
#include <stdnoreturn.h>
static noreturn void die(int code) { printf("dying %d\n", code); exit(code); }
int main(void) {
    alignas(16) int x = 5;
    int y = 3;
    if (x > 1 and not (y == 0) or 0) printf("%d %d %d %zu\n", x bitand y, x bitor y, x xor y, alignof(double));
    y and_eq 1;
    printf("%d %d\n", y, compl 0);
    die(3);
}
