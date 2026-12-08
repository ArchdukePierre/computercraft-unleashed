#include <stdio.h>
int main(void) {
    int n;
    if (scanf("%d", &n) != 1) return 1;
    long long total = 0;
    for (int i = 0; i < n; i++) {
        int x;
        scanf("%d", &x);
        total += x;
    }
    char name[32];
    double weight;
    scanf("%31s %lf", name, &weight);
    char c;
    scanf(" %c", &c);
    printf("n=%d total=%lld name=%s weight=%.2f c=%c\n", n, total, name, weight, c);
    int a, b;
    int got = scanf("%d-%d", &a, &b);
    printf("got=%d a=%d b=%d\n", got, a, b);
    char word[16];
    scanf(" %[a-z]", word);
    printf("word=%s\n", word);
    unsigned hex;
    scanf("%x", &hex);
    printf("hex=%u\n", hex);
    int r = scanf("%d", &a);
    printf("eof=%d\n", r);
    return 0;
}
