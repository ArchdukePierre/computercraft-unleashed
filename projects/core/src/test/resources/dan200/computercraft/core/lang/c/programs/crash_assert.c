// clang-skip: crashes are compared by hand.
#include <stdio.h>
#include <assert.h>
int checked(int x) {
    assert(x > 0 && "x must be positive");
    return x * 2;
}
int main(void) {
    printf("%d\n", checked(4));
    printf("%d\n", checked(-1));
    return 0;
}
