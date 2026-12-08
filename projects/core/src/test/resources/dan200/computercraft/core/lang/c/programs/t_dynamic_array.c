#include <stdio.h>
#include <stdlib.h>
#include <string.h>
typedef struct { int *data; size_t size, cap; } Vec;
static void vec_push(Vec *v, int x) {
    if (v->size == v->cap) {
        size_t cap = v->cap ? v->cap * 2 : 4;
        int *p = realloc(v->data, cap * sizeof *p);
        if (!p) exit(1);
        v->data = p;
        v->cap = cap;
        printf("grow to %zu\n", cap);
    }
    v->data[v->size++] = x;
}
int main(void) {
    Vec v = { 0 };
    for (int i = 0; i < 20; i++) vec_push(&v, i * i);
    long sum = 0;
    for (size_t i = 0; i < v.size; i++) sum += v.data[i];
    printf("size %zu cap %zu sum %ld\n", v.size, v.cap, sum);
    int rows = 4, cols = 5;
    int **grid = malloc(rows * sizeof *grid);
    for (int r = 0; r < rows; r++) {
        grid[r] = calloc(cols, sizeof **grid);
        for (int c = 0; c < cols; c++) grid[r][c] = r * c;
    }
    for (int r = 0; r < rows; r++) {
        for (int c = 0; c < cols; c++) printf("%3d", grid[r][c]);
        printf("\n");
        free(grid[r]);
    }
    free(grid);
    int *flat = malloc(sizeof(int[3][4]));
    int (*m)[4] = (int (*)[4])flat;
    for (int i = 0; i < 12; i++) flat[i] = i;
    printf("%d %d\n", m[2][1], m[1][3]);
    free(flat);
    char *s = malloc(4);
    strcpy(s, "abc");
    s = realloc(s, 32);
    strcat(s, "defghijklmnop");
    printf("%s %zu\n", s, strlen(s));
    free(s);
    free(v.data);
    return 0;
}
