#include <stdio.h>
static unsigned long long fib_memo[91];
static unsigned long long fib(int n) {
    if (n < 2) return (unsigned long long)n;
    if (fib_memo[n]) return fib_memo[n];
    return fib_memo[n] = fib(n - 1) + fib(n - 2);
}
static int ackermann(int m, int n) {
    if (m == 0) return n + 1;
    if (n == 0) return ackermann(m - 1, 1);
    return ackermann(m - 1, ackermann(m, n - 1));
}
static int collatz(long long n) { int steps = 0; while (n != 1) { n = n % 2 ? 3 * n + 1 : n / 2; steps++; } return steps; }
static int is_even(int n);
static int is_odd(int n) { return n == 0 ? 0 : is_even(n - 1); }
static int is_even(int n) { return n == 0 ? 1 : is_odd(n - 1); }
static void to_binary(unsigned n) { if (n > 1) to_binary(n / 2); putchar('0' + n % 2); }
int main(void) {
    printf("%llu %llu\n", fib(50), fib(90));
    printf("%d %d\n", ackermann(2, 3), ackermann(3, 3));
    int best = 0, arg = 0;
    for (int i = 1; i < 10000; i++) { int s = collatz(i); if (s > best) { best = s; arg = i; } }
    printf("collatz %d takes %d steps\n", arg, best);
    printf("%d %d\n", is_even(1000), is_odd(777));
    to_binary(2026);
    putchar('\n');
    return 0;
}
