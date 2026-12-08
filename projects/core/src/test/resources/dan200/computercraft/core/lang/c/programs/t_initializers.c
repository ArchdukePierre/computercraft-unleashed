#include <stdio.h>
struct point { int x, y; };
struct rect { struct point tl, br; const char *name; };
struct config { int width, height; double scale; int flags[4]; };
static int area(struct rect r) { return (r.br.x - r.tl.x) * (r.br.y - r.tl.y); }
int main(void) {
    struct rect r = { .tl = { 1, 2 }, .br = { .x = 11, .y = 7 }, .name = "box" };
    printf("%s %d\n", r.name, area(r));
    printf("%d\n", area((struct rect){ { 0, 0 }, { 3, 3 }, "tmp" }));
    struct config c = { .height = 600, .flags = { [2] = 5, [0] = 1 }, .width = 800 };
    printf("%d %d %.1f %d %d %d %d\n", c.width, c.height, c.scale, c.flags[0], c.flags[1], c.flags[2], c.flags[3]);
    int arr[10] = { [3] = 30, [7] = 70, 80, [1] = 10 };
    for (int i = 0; i < 10; i++) printf("%d ", arr[i]);
    printf("\n");
    struct point pts[] = { [2] = { 5, 5 }, { 6, 6 }, [0].y = 9 };
    printf("%zu: %d,%d %d,%d %d,%d %d,%d\n", sizeof pts / sizeof pts[0], pts[0].x, pts[0].y, pts[1].x, pts[1].y, pts[2].x, pts[2].y, pts[3].x, pts[3].y);
    int *p = (int[]){ 4, 5, 6 };
    p[1] *= 10;
    printf("%d %d %d\n", p[0], p[1], p[2]);
    char grid[2][4] = { "abc", { 'x', 'y' } };
    printf("%s %s %d\n", grid[0], grid[1], grid[1][3]);
    return 0;
}
