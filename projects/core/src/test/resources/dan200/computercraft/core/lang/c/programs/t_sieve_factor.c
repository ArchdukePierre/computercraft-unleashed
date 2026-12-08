#include <stdio.h>
#include <string.h>
#include <stdbool.h>
int main(void) {
    enum { LIMIT = 200 };
    bool composite[LIMIT + 1];
    memset(composite, 0, sizeof composite);
    int count = 0;
    for (int i = 2; i <= LIMIT; i++) {
        if (composite[i]) continue;
        count++;
        for (int j = i * i; j <= LIMIT; j += i) composite[j] = true;
    }
    printf("%d primes up to %d\n", count, LIMIT);
    for (int i = 180; i <= LIMIT; i++) if (!composite[i]) printf("%d ", i);
    printf("\n");
    long long numbers[] = { 360, 97, 1001, 600851475143LL, 1LL << 40 };
    for (int k = 0; k < 5; k++) {
        long long n = numbers[k];
        printf("%lld =", n);
        for (long long p = 2; p * p <= n; p++) {
            while (n % p == 0) {
                printf(" %lld", p);
                n /= p;
            }
        }
        if (n > 1) printf(" %lld", n);
        printf("\n");
    }
    return 0;
}
