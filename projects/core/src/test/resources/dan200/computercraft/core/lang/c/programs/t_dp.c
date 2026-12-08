#include <stdio.h>
#include <string.h>
static int max(int a, int b) { return a > b ? a : b; }
static int min3(int a, int b, int c) { int m = a < b ? a : b; return m < c ? m : c; }
static int lcs(const char *a, const char *b, char *out) {
    int n = (int)strlen(a), m = (int)strlen(b);
    int dp[32][32] = { { 0 } };
    for (int i = 1; i <= n; i++)
        for (int j = 1; j <= m; j++)
            dp[i][j] = a[i - 1] == b[j - 1] ? dp[i - 1][j - 1] + 1 : max(dp[i - 1][j], dp[i][j - 1]);
    int len = dp[n][m], i = n, j = m;
    out[len] = '\0';
    while (i > 0 && j > 0) {
        if (a[i - 1] == b[j - 1]) { out[--len] = a[i - 1]; i--; j--; }
        else if (dp[i - 1][j] >= dp[i][j - 1]) i--;
        else j--;
    }
    return dp[n][m];
}
static int edit_distance(const char *a, const char *b) {
    int n = (int)strlen(a), m = (int)strlen(b), dp[32][32];
    for (int i = 0; i <= n; i++) dp[i][0] = i;
    for (int j = 0; j <= m; j++) dp[0][j] = j;
    for (int i = 1; i <= n; i++)
        for (int j = 1; j <= m; j++)
            dp[i][j] = min3(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + (a[i - 1] != b[j - 1]));
    return dp[n][m];
}
static int knapsack(const int *w, const int *v, int n, int cap) {
    int best[101] = { 0 };
    for (int i = 0; i < n; i++)
        for (int c = cap; c >= w[i]; c--) best[c] = max(best[c], best[c - w[i]] + v[i]);
    return best[cap];
}
int main(void) {
    char out[32];
    int n = lcs("AGGTAB", "GXTXAYB", out);
    printf("lcs %d %s\n", n, out);
    printf("edit %d %d %d\n", edit_distance("kitten", "sitting"), edit_distance("", "abc"), edit_distance("flaw", "lawn"));
    int w[] = { 10, 20, 30 }, v[] = { 60, 100, 120 };
    printf("knapsack %d %d\n", knapsack(w, v, 3, 50), knapsack(w, v, 3, 25));
    long long ways[51] = { 1 };
    int coins[] = { 1, 5, 10, 25 };
    for (int c = 0; c < 4; c++) for (int a = coins[c]; a <= 50; a++) ways[a] += ways[a - coins[c]];
    printf("change for 50: %lld\n", ways[50]);
    return 0;
}
