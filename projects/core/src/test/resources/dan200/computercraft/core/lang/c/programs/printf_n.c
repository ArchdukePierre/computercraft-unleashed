// clang-skip: the Microsoft C library rejects %n and prints %a differently.
#include <stdio.h>
int main(void) {
    int n1, n2;
    printf("abc%n def%n\n", &n1, &n2);
    printf("%d %d\n", n1, n2);
    printf("[%a] [%A] [%a] [%a] [%.2a]\n", 1.0, 0.5, 255.5, -0.1, 3.14159);
    long l = 1L << 40;
    printf("%ld %zu %zu\n", l, sizeof(long), sizeof(long double));
    return 0;
}
