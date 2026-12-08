#include <stdio.h>
#include <stdlib.h>
static int add(int a, int b) { return a + b; }
static int sub(int a, int b) { return a - b; }
static int mul(int a, int b) { return a * b; }
typedef int (*binop)(int, int);
int apply(binop f, int a, int b) { return f(a, b); }
int cmp_int(const void *a, const void *b) {
    int x = *(const int *)a, y = *(const int *)b;
    return (x > y) - (x < y);
}
int cmp_desc(const void *a, const void *b) {
    return *(const int *)b - *(const int *)a;
}
struct op { const char *name; binop fn; };
int main(void) {
    binop ops[3] = { add, sub, mul };
    for (int i = 0; i < 3; i++) printf("%d ", ops[i](7, 3));
    printf("\n");
    printf("%d\n", apply(mul, 6, 7));
    int (*fp)(int, int) = &add;
    printf("%d %d\n", fp(1, 2), (*fp)(3, 4));
    struct op table[] = { { "add", add }, { "sub", sub } };
    for (int i = 0; i < 2; i++) printf("%s=%d ", table[i].name, table[i].fn(10, 4));
    printf("\n");
    int a[] = { 5, 3, 9, 1, 7, 2, 8 };
    int n = sizeof a / sizeof a[0];
    qsort(a, n, sizeof(int), cmp_int);
    for (int i = 0; i < n; i++) printf("%d ", a[i]);
    printf("\n");
    qsort(a, n, sizeof a[0], cmp_desc);
    for (int i = 0; i < n; i++) printf("%d ", a[i]);
    printf("\n");
    int key = 7;
    qsort(a, n, sizeof(int), cmp_int);
    int *found = bsearch(&key, a, n, sizeof(int), cmp_int);
    printf("%d\n", found ? (int)(found - a) : -1);
    key = 4;
    found = bsearch(&key, a, n, sizeof(int), cmp_int);
    printf("%s\n", found ? "found" : "missing");
    printf("%d\n", fp == add);
    return 0;
}
