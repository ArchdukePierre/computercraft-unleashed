#include <stdio.h>
void inc_all(int *p, int n) {
    for (int *q = p; q < p + n; q++) (*q)++;
}
int main(void) {
    int a[5] = { 1, 2, 3, 4, 5 };
    int *p = a;
    printf("%d %d %d\n", *p, *(p + 2), p[4]);
    p++;
    printf("%d\n", *p);
    printf("%d\n", (int)(&a[4] - p));
    inc_all(a, 5);
    for (int i = 0; i < 5; i++) printf("%d ", a[i]);
    printf("\n");
    int **pp = &p;
    **pp = 100;
    printf("%d\n", a[1]);
    int *end = a + 5;
    int count = 0;
    for (int *q = a; q != end; ++q) count += *q;
    printf("%d\n", count);
    char s[] = "pointer";
    char *c = s;
    while (*c) {
        *c = *c - 32;
        c++;
    }
    printf("%s\n", s);
    int m[3][4];
    for (int i = 0; i < 3; i++)
        for (int j = 0; j < 4; j++) m[i][j] = i * 10 + j;
    int *flat = &m[0][0];
    printf("%d %d\n", flat[5], m[2][3]);
    int (*row)[4] = m;
    row++;
    printf("%d\n", (*row)[2]);
    printf("%d\n", 3[a]);
    void *v = a;
    int *back = v;
    printf("%d\n", back[2]);
    printf("%d\n", p == &a[1]);
    printf("%d %d\n", p > a, p < a);
    return 0;
}
