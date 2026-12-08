#include <stdio.h>
#include <stdlib.h>
static int moves;
static void hanoi(int n, char from, char to, char via) {
    if (n == 0) return;
    hanoi(n - 1, from, via, to);
    if (n >= 3) printf("move disk %d %c -> %c\n", n, from, to);
    moves++;
    hanoi(n - 1, via, to, from);
}
static int solutions, first[8];
static int cols[8];
static int safe(int row, int col) {
    for (int r = 0; r < row; r++) {
        if (cols[r] == col || abs(cols[r] - col) == row - r) return 0;
    }
    return 1;
}
static void queens(int row) {
    if (row == 8) {
        if (solutions++ == 0) for (int i = 0; i < 8; i++) first[i] = cols[i];
        return;
    }
    for (int c = 0; c < 8; c++) {
        if (safe(row, c)) { cols[row] = c; queens(row + 1); }
    }
}
int main(void) {
    hanoi(4, 'A', 'C', 'B');
    printf("%d moves\n", moves);
    queens(0);
    printf("%d solutions, first:", solutions);
    for (int i = 0; i < 8; i++) printf(" %d", first[i]);
    printf("\n");
    return 0;
}
