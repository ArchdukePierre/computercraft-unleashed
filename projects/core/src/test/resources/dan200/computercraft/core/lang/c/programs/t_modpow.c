#include <stdio.h>
#include <stdint.h>
#include <inttypes.h>
static uint64_t mulmod(uint64_t a, uint64_t b, uint64_t m) {
    uint64_t r = 0;
    a %= m;
    while (b) {
        if (b & 1) r = (r + a) % m;
        a = (a * 2) % m;
        b >>= 1;
    }
    return r;
}
static uint64_t powmod(uint64_t b, uint64_t e, uint64_t m) {
    uint64_t r = 1 % m;
    b %= m;
    while (e) {
        if (e & 1) r = mulmod(r, b, m);
        b = mulmod(b, b, m);
        e >>= 1;
    }
    return r;
}
static int64_t gcd_ext(int64_t a, int64_t b, int64_t *x, int64_t *y) {
    if (b == 0) { *x = 1; *y = 0; return a; }
    int64_t x1, y1;
    int64_t g = gcd_ext(b, a % b, &x1, &y1);
    *x = y1;
    *y = x1 - (a / b) * y1;
    return g;
}
int main(void) {
    const uint64_t MOD = 1000000007ULL;
    printf("%" PRIu64 "\n", powmod(2, 1000000, MOD));
    printf("%" PRIu64 "\n", powmod(3, 200, 1000000000000000003ULL));
    printf("%" PRIu64 "\n", powmod(123456789, MOD - 2, MOD));
    int64_t x, y;
    int64_t g = gcd_ext(240, 46, &x, &y);
    printf("gcd %" PRId64 " x %" PRId64 " y %" PRId64 " check %" PRId64 "\n", g, x, y, 240 * x + 46 * y);
    uint64_t inv = (uint64_t)((gcd_ext(17, 3120, &x, &y), (x % 3120 + 3120) % 3120));
    printf("inverse of 17 mod 3120 = %" PRIu64 "\n", inv);
    uint64_t f = 1;
    for (int i = 1; i <= 25; i++) f *= (uint64_t)i;
    printf("25! mod 2^64 = %" PRIu64 "\n", f);
    return 0;
}
