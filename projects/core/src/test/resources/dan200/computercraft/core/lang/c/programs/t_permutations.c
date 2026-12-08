#include <stdio.h>
#include <string.h>
static void swap(char *a, char *b) { char t = *a; *a = *b; *b = t; }
static int count;
static void permute(char *s, int k, int n) {
    if (k == n) {
        if (count < 8) printf("%s\n", s);
        count++;
        return;
    }
    for (int i = k; i < n; i++) {
        swap(&s[k], &s[i]);
        permute(s, k + 1, n);
        swap(&s[k], &s[i]);
    }
}
static void subsets(const int *a, int n) {
    for (int mask = 0; mask < (1 << n); mask++) {
        int s = 0;
        printf("{");
        for (int i = 0, first = 1; i < n; i++) {
            if (mask & (1 << i)) {
                printf(first ? "%d" : ",%d", a[i]);
                first = 0;
                s += a[i];
            }
        }
        printf("}=%d ", s);
    }
    printf("\n");
}
int main(void) {
    char s[] = "abcd";
    permute(s, 0, (int)strlen(s));
    printf("%d permutations\n", count);
    int a[] = { 1, 2, 4 };
    subsets(a, 3);
    return 0;
}
