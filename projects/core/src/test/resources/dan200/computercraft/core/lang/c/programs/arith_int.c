#include <stdio.h>
#include <limits.h>
int main(void) {
    int a = INT_MAX;
    a = a + 1;
    printf("%d\n", a);
    unsigned u = 0;
    u = u - 1;
    printf("%u\n", u);
    int b = INT_MIN;
    printf("%d %d\n", b, -b);
    int c = 123456789;
    printf("%d\n", c * 1000);
    unsigned d = 123456789u;
    printf("%u\n", d * 1000u);
    short s = 32767;
    s++;
    printf("%d\n", s);
    unsigned short us = 0;
    us--;
    printf("%u\n", us);
    signed char sc = 127;
    sc++;
    printf("%d\n", sc);
    unsigned char uc = 255;
    uc++;
    printf("%d\n", uc);
    printf("%d %d %d %d\n", 17 / 5, 17 % 5, -17 / 5, -17 % 5);
    printf("%d %d\n", 17 / -5, 17 % -5);
    printf("%u %u\n", 4000000000u / 3u, 4000000000u % 7u);
    int x = 1 << 31;
    printf("%d\n", x);
    printf("%d %d\n", -1 >> 1, -16 >> 2);
    printf("%u\n", 0xFFFFFFFFu >> 4);
    printf("%d\n", 5 & 3);
    printf("%d %d %d\n", 5 | 3, 5 ^ 3, ~5);
    printf("%u\n", ~0u);
    int e = 7;
    e <<= 3;
    e |= 1;
    e ^= 0xF0;
    e &= 0x7F;
    e >>= 1;
    printf("%d\n", e);
    int m = 1103515245;
    printf("%d\n", m * 12345 + 12345);
    unsigned h = 2166136261u;
    for (int i = 0; i < 10; i++) {
        h ^= (unsigned)i;
        h *= 16777619u;
    }
    printf("%u\n", h);
    printf("%d\n", (int)(char)300);
    printf("%d\n", (int)(unsigned char)-1);
    printf("%d\n", (int)(short)70000);
    printf("%u\n", (unsigned)-5);
    printf("%d\n", 'a' + 1);
    printf("%d\n", -7 / 2 * 2 + -7 % 2);
    return 0;
}
