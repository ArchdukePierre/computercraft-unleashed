#include <stdio.h>
#include <string.h>
void bubble(int *a, int n) {
    for (int i = 0; i < n; i++)
        for (int j = 0; j + 1 < n - i; j++)
            if (a[j] > a[j + 1]) { int t = a[j]; a[j] = a[j + 1]; a[j + 1] = t; }
}
void quick(int *a, int lo, int hi) {
    if (lo >= hi) return;
    int p = a[(lo + hi) / 2], i = lo, j = hi;
    while (i <= j) {
        while (a[i] < p) i++;
        while (a[j] > p) j--;
        if (i <= j) { int t = a[i]; a[i] = a[j]; a[j] = t; i++; j--; }
    }
    quick(a, lo, j);
    quick(a, i, hi);
}
void merge_sort(int *a, int *tmp, int n) {
    if (n < 2) return;
    int mid = n / 2;
    merge_sort(a, tmp, mid);
    merge_sort(a + mid, tmp, n - mid);
    int i = 0, j = mid, k = 0;
    while (i < mid && j < n) tmp[k++] = a[i] <= a[j] ? a[i++] : a[j++];
    while (i < mid) tmp[k++] = a[i++];
    while (j < n) tmp[k++] = a[j++];
    memcpy(a, tmp, n * sizeof(int));
}
void insertion(char **s, int n) {
    for (int i = 1; i < n; i++) {
        char *key = s[i];
        int j = i - 1;
        while (j >= 0 && strcmp(s[j], key) > 0) { s[j + 1] = s[j]; j--; }
        s[j + 1] = key;
    }
}
int main(void) {
    int a[] = { 9, 4, 7, 1, 8, 2, 6, 3, 5, 0 };
    int b[10], c[10], tmp[10];
    memcpy(b, a, sizeof a);
    memcpy(c, a, sizeof a);
    bubble(a, 10);
    quick(b, 0, 9);
    merge_sort(c, tmp, 10);
    for (int i = 0; i < 10; i++) printf("%d%d%d ", a[i], b[i], c[i]);
    printf("\n");
    char *words[] = { "pear", "apple", "fig", "banana", "cherry" };
    insertion(words, 5);
    for (int i = 0; i < 5; i++) printf("%s ", words[i]);
    printf("\n");
    static int big[2000];
    unsigned s = 1;
    for (int i = 0; i < 2000; i++) { s = s * 1664525u + 1013904223u; big[i] = (int)(s >> 8) % 10000; }
    quick(big, 0, 1999);
    int ok = 1;
    for (int i = 1; i < 2000; i++) if (big[i - 1] > big[i]) ok = 0;
    printf("sorted=%d first=%d last=%d\n", ok, big[0], big[1999]);
    return 0;
}
