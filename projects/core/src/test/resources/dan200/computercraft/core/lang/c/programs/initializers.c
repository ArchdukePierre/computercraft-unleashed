#include <stdio.h>
struct point { int x, y, z; };
struct line { struct point a, b; const char *label; };
int main(void) {
    int a[10] = { [2] = 5, [7] = 9, 10 };
    for (int i = 0; i < 10; i++) printf("%d ", a[i]);
    printf("\n");
    struct point p = { .z = 3, .x = 1 };
    printf("%d %d %d\n", p.x, p.y, p.z);
    struct line l = { .b = { .y = 7 }, .label = "diag", .a.x = 2 };
    printf("%d %d %d %s\n", l.a.x, l.b.y, l.b.x, l.label);
    int b[] = { 1, 2, 3, [9] = 4 };
    printf("%zu\n", sizeof b / sizeof b[0]);
    char s[10] = "hi";
    printf("%d %d %d\n", s[0], s[2], s[9]);
    char t[] = { 'a', 'b', 'c' };
    printf("%zu\n", sizeof t);
    struct point pts[] = { { 1, 2, 3 }, [2] = { .y = 8 } };
    printf("%zu %d %d\n", sizeof pts / sizeof pts[0], pts[2].y, pts[1].x);
    int m[2][3] = { 1, 2, 3, 4, 5 };
    printf("%d %d %d\n", m[1][0], m[1][1], m[1][2]);
    int *cp = (int[]){ 10, 20, 30 };
    printf("%d\n", cp[1]);
    struct point q = (struct point){ .y = 4 };
    printf("%d %d\n", q.y, q.x);
    q = (struct point){ 9, 8, 7 };
    printf("%d %d %d\n", q.x, q.y, q.z);
    int zero[5] = { 0 };
    printf("%d\n", zero[4]);
    struct { int n; char name[8]; } recs[2] = { { 1, "one" }, { 2, "two" } };
    printf("%d %s %s\n", recs[1].n, recs[0].name, recs[1].name);
    double dd[3] = { 1.5, [2] = 2.5 };
    printf("%.1f %.1f %.1f\n", dd[0], dd[1], dd[2]);
    return 0;
}
