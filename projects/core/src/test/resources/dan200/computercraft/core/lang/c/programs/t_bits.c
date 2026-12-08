#include <stdio.h>
#include <stdint.h>
static int popcount(uint32_t x) { int c = 0; while (x) { x &= x - 1; c++; } return c; }
static uint32_t reverse_bits(uint32_t x) {
    uint32_t r = 0;
    for (int i = 0; i < 32; i++) { r = (r << 1) | (x & 1); x >>= 1; }
    return r;
}
static void binary(uint8_t v) { for (int i = 7; i >= 0; i--) putchar(v >> i & 1 ? '1' : '0'); }
int main(void) {
    uint32_t vals[] = { 0, 1, 0xF0F0, 0xFFFFFFFFu, 0x80000000u, 12345678 };
    for (int i = 0; i < 6; i++) printf("%08X pop %2d rev %08X pow2 %d\n", vals[i], popcount(vals[i]), reverse_bits(vals[i]),
                                       vals[i] && !(vals[i] & (vals[i] - 1)));
    int neg = -40;
    printf("%d %d %u %d\n", neg >> 2, neg / 4, (unsigned)neg >> 28, -7 % 3);
    uint8_t b = 0xA5;
    binary(b); putchar(' '); binary((uint8_t)~b); putchar(' '); binary((uint8_t)(b << 3)); putchar(' '); binary(b >> 3);
    putchar('\n');
    uint16_t h = 0xFFFF;
    h++;
    int16_t s16 = (int16_t)0x8000;
    printf("%u %d %d\n", h, s16, (int8_t)200);
    uint64_t big = 0x0123456789ABCDEFULL;
    printf("%016llX %016llX %llu\n", (unsigned long long)(big << 4), (unsigned long long)(big >> 12),
           (unsigned long long)(big ^ (big >> 32)) % 1000);
    printf("%d %d %d\n", 5 & 3, 5 | 3, 5 ^ 3);
    return 0;
}
