#include <stdio.h>
#include <stdint.h>
#include <inttypes.h>
int main(void) {
    long long a = 9223372036854775807LL;
    printf("%lld\n", a);
    a = a + 1;
    printf("%lld\n", a);
    unsigned long long u = 18446744073709551615ULL;
    printf("%llu\n", u);
    u = u + 2;
    printf("%llu\n", u);
    long long b = 1000000007LL;
    long long c = 999999999LL * 999999999LL;
    printf("%lld\n", c);
    printf("%lld\n", c % b);
    long long x = 1;
    for (int i = 0; i < 62; i++) x *= 2;
    printf("%lld\n", x);
    printf("%lld\n", x * 2);
    printf("%lld\n", -x * 2);
    long long y = 123456789012345LL;
    printf("%lld %lld\n", y / 1000, y % 1000);
    printf("%lld %lld\n", -y / 1000, -y % 1000);
    unsigned long long z = 0xDEADBEEFCAFEBABEULL;
    printf("%llx %llX %llu\n", z, z, z);
    printf("%llx\n", z >> 4);
    printf("%llx\n", z << 4);
    printf("%llx\n", z & 0xFFFF0000FFFF0000ULL);
    printf("%llx\n", z | 1);
    printf("%llx\n", z ^ 0xFFFFFFFFFFFFFFFFULL);
    long long neg = -1;
    printf("%llx\n", (unsigned long long)neg);
    printf("%lld\n", neg >> 10);
    int64_t i64 = INT64_MIN;
    printf("%" PRId64 "\n", i64);
    uint64_t u64 = UINT64_MAX;
    printf("%" PRIu64 " %" PRIx64 "\n", u64, u64);
    long long p = 1;
    long long mod = 998244353;
    long long base = 3;
    long long e = 1000000;
    while (e > 0) {
        if (e & 1) p = p * base % mod;
        base = base * base % mod;
        e >>= 1;
    }
    printf("%lld\n", p);
    long long fact = 1;
    for (int i = 1; i <= 20; i++) fact *= i;
    printf("%lld\n", fact);
    fact *= 21;
    printf("%lld\n", fact);
    printf("%lld\n", (long long)(1e18));
    printf("%llu\n", (unsigned long long)1e19);
    double d = (double)9007199254740993LL;
    printf("%.1f\n", d);
    printf("%lld\n", 9007199254740993LL);
    printf("%lld\n", 9007199254740993LL + 2);
    return 0;
}
