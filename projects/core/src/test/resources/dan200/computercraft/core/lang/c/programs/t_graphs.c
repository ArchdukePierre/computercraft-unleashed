#include <stdio.h>
#include <limits.h>
#include <stdbool.h>
#define V 6
static void dijkstra(int g[V][V], int src, int dist[V]) {
    bool done[V] = { false };
    for (int i = 0; i < V; i++) dist[i] = INT_MAX;
    dist[src] = 0;
    for (int k = 0; k < V; k++) {
        int u = -1;
        for (int i = 0; i < V; i++) if (!done[i] && (u < 0 || dist[i] < dist[u])) u = i;
        if (dist[u] == INT_MAX) break;
        done[u] = true;
        for (int v = 0; v < V; v++)
            if (g[u][v] && dist[u] + g[u][v] < dist[v]) dist[v] = dist[u] + g[u][v];
    }
}
static int bfs_grid(const char *grid[], int rows, int cols) {
    int dist[8][8], qr[64], qc[64], head = 0, tail = 0;
    for (int r = 0; r < rows; r++) for (int c = 0; c < cols; c++) dist[r][c] = -1;
    dist[0][0] = 0;
    qr[tail] = 0; qc[tail++] = 0;
    const int dr[] = { 1, -1, 0, 0 }, dc[] = { 0, 0, 1, -1 };
    while (head < tail) {
        int r = qr[head], c = qc[head++];
        for (int d = 0; d < 4; d++) {
            int nr = r + dr[d], nc = c + dc[d];
            if (nr < 0 || nc < 0 || nr >= rows || nc >= cols || grid[nr][nc] == '#' || dist[nr][nc] >= 0) continue;
            dist[nr][nc] = dist[r][c] + 1;
            qr[tail] = nr; qc[tail++] = nc;
        }
    }
    return dist[rows - 1][cols - 1];
}
int main(void) {
    int g[V][V] = {
        { 0, 7, 9, 0, 0, 14 }, { 7, 0, 10, 15, 0, 0 }, { 9, 10, 0, 11, 0, 2 },
        { 0, 15, 11, 0, 6, 0 }, { 0, 0, 0, 6, 0, 9 }, { 14, 0, 2, 0, 9, 0 },
    };
    int dist[V];
    dijkstra(g, 0, dist);
    for (int i = 0; i < V; i++) printf("%d:%d ", i, dist[i]);
    printf("\n");
    const char *maze[] = { "..#....", ".##.##.", "....#..", "#.#...#", "..#.#.." };
    printf("shortest path %d\n", bfs_grid(maze, 5, 7));
    return 0;
}
