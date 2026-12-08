#include <stdio.h>
int ack(int m, int n) {
    if (m == 0) return n + 1;
    if (n == 0) return ack(m - 1, 1);
    return ack(m - 1, ack(m, n - 1));
}
long long fact(int n) { return n <= 1 ? 1 : n * fact(n - 1); }
int gcd(int a, int b) { return b == 0 ? a : gcd(b, a % b); }
void hanoi(int n, char from, char to, char via, int *moves) {
    if (n == 0) return;
    hanoi(n - 1, from, via, to, moves);
    (*moves)++;
    hanoi(n - 1, via, to, from, moves);
}
int is_even(int n);
int is_odd(int n) { return n == 0 ? 0 : is_even(n - 1); }
int is_even(int n) { return n == 0 ? 1 : is_odd(n - 1); }
int depth(int n) { return n == 0 ? 0 : 1 + depth(n - 1); }
void perm(char *s, int k, int n, int *count) {
    if (k == n) {
        if (*count < 3) printf("%s\n", s);
        (*count)++;
        return;
    }
    for (int i = k; i < n; i++) {
        char t = s[k]; s[k] = s[i]; s[i] = t;
        perm(s, k + 1, n, count);
        t = s[k]; s[k] = s[i]; s[i] = t;
    }
}
int main(void) {
    printf("%d\n", ack(2, 3));
    printf("%lld\n", fact(20));
    printf("%d\n", gcd(1071, 462));
    int moves = 0;
    hanoi(10, 'A', 'C', 'B', &moves);
    printf("%d\n", moves);
    printf("%d %d\n", is_even(10), is_odd(7));
    printf("%d\n", depth(100000));
    char s[] = "abcd";
    int count = 0;
    perm(s, 0, 4, &count);
    printf("%d\n", count);
    return 0;
}
