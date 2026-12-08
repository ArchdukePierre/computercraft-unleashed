#include <stdio.h>
#include <string.h>
static void print(const char *name, const int *a, int n) {
    printf("%-9s", name);
    for (int i = 0; i < n; i++) printf(" %d", a[i]);
    printf("\n");
}
static void bubble(int *a, int n) {
    for (int i = 0; i < n - 1; i++)
        for (int j = 0; j < n - 1 - i; j++)
            if (a[j] > a[j + 1]) { int t = a[j]; a[j] = a[j + 1]; a[j + 1] = t; }
}
static void insertion(int *a, int n) {
    for (int i = 1; i < n; i++) {
        int key = a[i], j = i - 1;
        while (j >= 0 && a[j] > key) { a[j + 1] = a[j]; j--; }
        a[j + 1] = key;
    }
}
static void merge_sort(int *a, int *tmp, int lo, int hi) {
    if (hi - lo < 2) return;
    int mid = (lo + hi) / 2;
    merge_sort(a, tmp, lo, mid);
    merge_sort(a, tmp, mid, hi);
    int i = lo, j = mid, k = lo;
    while (i < mid && j < hi) tmp[k++] = a[i] <= a[j] ? a[i++] : a[j++];
    while (i < mid) tmp[k++] = a[i++];
    while (j < hi) tmp[k++] = a[j++];
    memcpy(a + lo, tmp + lo, (size_t)(hi - lo) * sizeof *a);
}
static void quick(int *a, int lo, int hi) {
    if (lo >= hi) return;
    int pivot = a[(lo + hi) / 2], i = lo, j = hi;
    while (i <= j) {
        while (a[i] < pivot) i++;
        while (a[j] > pivot) j--;
        if (i <= j) { int t = a[i]; a[i] = a[j]; a[j] = t; i++; j--; }
    }
    quick(a, lo, j);
    quick(a, i, hi);
}
int main(void) {
    const int src[] = { 38, 27, 43, 3, 9, 82, 10, -5, 27, 0 };
    enum { N = sizeof src / sizeof src[0] };
    int a[N], tmp[N];
    memcpy(a, src, sizeof a); bubble(a, N); print("bubble", a, N);
    memcpy(a, src, sizeof a); insertion(a, N); print("insertion", a, N);
    memcpy(a, src, sizeof a); merge_sort(a, tmp, 0, N); print("merge", a, N);
    memcpy(a, src, sizeof a); quick(a, 0, N - 1); print("quick", a, N);
    print("original", src, N);
    return 0;
}
