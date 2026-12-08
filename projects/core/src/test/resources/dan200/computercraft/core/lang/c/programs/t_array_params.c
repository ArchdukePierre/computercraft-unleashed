#include <stdio.h>
static int sum(int a[], int n) { int s = 0; for (int i = 0; i < n; i++) s += a[i]; return s; }
static size_t param_size(int a[10]) { return sizeof a; }
static void fill(int rows, int cols, int m[rows][cols]) {
    for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) m[r][c] = r * 10 + c;
}
static int trace(int n, int m[][4]) { int t = 0; for (int i = 0; i < n; i++) t += m[i][i]; return t; }
int main(void) {
    int a[] = { 5, 10, 15, 20 };
    int *p = a;
    printf("%d %zu %zu %d\n", sum(a, 4), sizeof a, sizeof p == sizeof(int *), param_size(a) == sizeof(int *));
    printf("%d %d %d\n", *(p + 2), p[3], 2[a]);
    int (*pa)[4] = &a;
    printf("%d %d\n", (*pa)[1], (int)(sizeof *pa / sizeof **pa));
    int m[3][4];
    fill(3, 4, m);
    printf("%d %d\n", m[2][3], trace(3, m));
    int n = 5;
    int vla[n];
    for (int i = 0; i < n; i++) vla[i] = i * i;
    printf("%zu %d\n", sizeof vla / sizeof vla[0], vla[4]);
    char *names[] = { "ann", "bob", "cy" };
    char **pp = names;
    printf("%s %c %s\n", pp[1], *pp[2], *(pp + 0));
    int *end = a + 4;
    int count = 0;
    for (int *q = a; q != end; ++q) count += *q > 7;
    printf("%d %td\n", count, end - a);
    return 0;
}
