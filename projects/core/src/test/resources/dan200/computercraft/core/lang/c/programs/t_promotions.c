#include <stdio.h>
int main(void) {
    char c = 'A';
    unsigned char uc = 250;
    signed char sc = -100;
    printf("%d %d %d\n", c + 1, uc + 10, sc - 100);
    uc += 10;
    sc -= 100;
    printf("%d %d\n", uc, sc);
    unsigned u = 1;
    int i = -1;
    printf("%d %d %d\n", i < (int)u, (unsigned)i > u, i < 0);
    printf("%u %d\n", u - 2, (int)(u - 2));
    short s1 = 30000, s2 = 30000;
    int sum = s1 + s2;
    short wrapped = (short)(s1 + s2);
    printf("%d %d\n", sum, wrapped);
    printf("%d %d %d %d\n", 7 / 2, -7 / 2, 7 % -2, -7 % 2);
    printf("%d %d\n", 1 << 4, -16 >> 2);
    long long big = 2147483647;
    big += 1;
    int truncated = (int)(big * 3);
    printf("%lld %d\n", big, truncated);
    unsigned long long ull = 0;
    ull -= 1;
    printf("%llu %llx\n", ull, ull >> 4);
    double d = 7 / 2;
    double e = 7 / 2.0;
    printf("%.1f %.1f %d\n", d, e, (int)-3.99);
    printf("%d %d\n", (char)300, (unsigned char)-1);
    printf("%zu %zu %zu\n", sizeof(char), sizeof(c + c), sizeof(1.0f + 1));
    return 0;
}
