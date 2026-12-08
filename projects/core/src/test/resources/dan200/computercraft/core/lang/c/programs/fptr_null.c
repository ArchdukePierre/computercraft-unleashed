// clang-skip: crashes are compared by hand.
#include <stdio.h>
int main(void) {
    void (*f)(void) = 0;
    printf("calling null\n");
    f();
    return 0;
}
