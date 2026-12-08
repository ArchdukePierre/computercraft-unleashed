// clang-skip: reading past the end is undefined; we give 0 inside the program's memory.
#include <stdio.h>
int main(void) {
    int a[4] = { 1, 2, 3, 4 };
    int sum = 0;
    for (int i = 0; i < 4; i++) sum += a[i];
    printf("%d\n", sum);
    return 0;
}
