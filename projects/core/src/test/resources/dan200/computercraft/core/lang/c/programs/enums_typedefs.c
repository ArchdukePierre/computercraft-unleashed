#include <stdio.h>
enum color { RED, GREEN = 5, BLUE, LAST = BLUE + 10 };
typedef enum { NORTH, EAST, SOUTH, WEST } dir;
typedef unsigned char byte;
typedef int (*cmp_fn)(int, int);
typedef struct { int w, h; } size_t2;
typedef int matrix3[3][3];
static const char *dir_name(dir d) {
    switch (d) {
        case NORTH: return "north";
        case EAST: return "east";
        case SOUTH: return "south";
        case WEST: return "west";
    }
    return "?";
}
static int bigger(int a, int b) { return a > b ? a : b; }
int main(void) {
    enum color c = BLUE;
    printf("%d %d %d %d\n", RED, GREEN, c, LAST);
    for (dir d = NORTH; d <= WEST; d++) printf("%s ", dir_name(d));
    printf("\n");
    byte b = 250;
    b += 10;
    printf("%d\n", b);
    cmp_fn f = bigger;
    printf("%d\n", f(3, 9));
    size_t2 s = { 4, 5 };
    printf("%d\n", s.w * s.h);
    matrix3 m = { { 1 }, { 0, 1 }, { 0, 0, 1 } };
    int trace = 0;
    for (int i = 0; i < 3; i++) trace += m[i][i];
    printf("%d %zu\n", trace, sizeof(matrix3));
    printf("%zu\n", sizeof(enum color));
    return 0;
}
