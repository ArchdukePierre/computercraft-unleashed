#include <stdio.h>
int sum2d(int rows, int cols, int m[rows][cols]) {
    int s = 0;
    for (int i = 0; i < rows; i++)
        for (int j = 0; j < cols; j++) s += m[i][j];
    return s;
}
int main(void) {
    int n = 5;
    int a[n];
    for (int i = 0; i < n; i++) a[i] = i * 3;
    printf("%d %zu\n", a[4], sizeof a);
    int rows = 3, cols = 4;
    int m[rows][cols];
    for (int i = 0; i < rows; i++)
        for (int j = 0; j < cols; j++) m[i][j] = i + j;
    printf("%d\n", sum2d(rows, cols, m));
    for (int k = 1; k <= 3; k++) {
        double v[k];
        for (int i = 0; i < k; i++) v[i] = k / 2.0;
        printf("%.1f ", v[k - 1]);
    }
    printf("\n");
    return 0;
}
