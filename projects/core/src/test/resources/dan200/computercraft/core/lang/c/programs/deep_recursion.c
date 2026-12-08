#include <stdio.h>
#include <stdlib.h>
static int *next_node;
static int visited_count;
static void dfs(int u, int n) {
    visited_count++;
    if (u + 1 < n) dfs(next_node[u], n);
}
int main(void) {
    int n = 150000;
    next_node = malloc(n * sizeof(int));
    for (int i = 0; i < n; i++) next_node[i] = i + 1;
    dfs(0, n);
    printf("%d\n", visited_count);
    free(next_node);
    return 0;
}
