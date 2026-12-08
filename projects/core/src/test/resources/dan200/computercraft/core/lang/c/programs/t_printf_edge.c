#include <stdio.h>
#include <limits.h>
#include <stdint.h>
int main(void) {
    printf("[%5d] [%-5d] [%05d] [%+d] [% d] [%+05d]\n", 42, 42, 42, 42, 42, -42);
    printf("[%x] [%X] [%#x] [%#o] [%o] [%#X]\n", 255, 255, 255, 8, 8, 0);
    printf("[%10.3f] [%-10.2f] [%+.1f] [%010.4f] [%.0f] [%.0f]\n", 3.14159, 2.5, 7.25, -1.5, 2.5, 3.5);
    printf("[%e] [%.2E] [%g] [%g] [%g] [%G]\n", 12345.678, 0.000123, 100000.0, 1000000.0, 0.0001, 1e-5);
    printf("[%g] [%.3g] [%#g] [%g] [%.10g]\n", 1.5, 1234567.0, 1.0, 0.1 + 0.2, 0.1 + 0.2);
    printf("[%s] [%10s] [%-10s] [%.3s] [%*s] [%-*.*s]\n", "hi", "hi", "hi", "truncate", 6, "x", 6, 2, "abcdef");
    printf("[%c] [%3c] [%-3c] [%%]\n", 'A', 'B', 'C');
    printf("%d %d %u\n", INT_MAX, INT_MIN, UINT_MAX);
    printf("%lld %lld %llu\n", LLONG_MAX, LLONG_MIN, ULLONG_MAX);
    printf("%hhd %hhu %hd %hu\n", (signed char)200, (unsigned char)300, (short)70000, (unsigned short)-1);
    printf("%zu %td %jd\n", sizeof(int64_t), (ptrdiff_t)-5, (intmax_t)1 << 40);
    printf("[%*d] [%-*d] [%.*f]\n", 6, 7, 4, 8, 3, 1.0 / 3);
    printf("[%.0e] [%#.0e] [%#.0f] [%.3d] [%.0d]\n", 15000.0, 2.0, 3.0, 7, 0);
    printf("[%5.1s] [%c%c%c]\n", "xyz", 'a', 98, 'c' + 1);
    char buf[16];
    int w = snprintf(buf, sizeof buf, "%s-%d-%s", "overflowing", 12345, "text");
    printf("%d [%s]\n", w, buf);
    printf("%5.2f%%\n", 99.555);
    return 0;
}
