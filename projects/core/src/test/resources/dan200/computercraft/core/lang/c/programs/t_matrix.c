#include <stdio.h>
#define N 3
static void multiply(double a[N][N], double b[N][N], double out[N][N]) {
    for (int i = 0; i < N; i++)
        for (int j = 0; j < N; j++) {
            double s = 0;
            for (int k = 0; k < N; k++) s += a[i][k] * b[k][j];
            out[i][j] = s;
        }
}
static double det3(double m[N][N]) {
    return m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1])
         - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0])
         + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0]);
}
static void print(const char *name, double m[N][N]) {
    printf("%s:\n", name);
    for (int i = 0; i < N; i++) {
        for (int j = 0; j < N; j++) printf("%8.2f", m[i][j]);
        printf("\n");
    }
}
int main(void) {
    double a[N][N] = { { 1, 2, 3 }, { 0, 1, 4 }, { 5, 6, 0 } };
    double b[N][N] = { { -24, 18, 5 }, { 20, -15, -4 }, { -5, 4, 1 } };
    double c[N][N], t[N][N];
    multiply(a, b, c);
    print("a*b", c);
    for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) t[j][i] = a[i][j];
    print("transpose", t);
    printf("det a = %g, det b = %g\n", det3(a), det3(b));
    int grid[2][3] = { { 1, 2, 3 }, { 4, 5, 6 } };
    int (*row)[3] = grid;
    printf("%d %d %zu %zu\n", row[1][2], *(*(row + 1) + 1), sizeof grid, sizeof grid[0]);
    return 0;
}
