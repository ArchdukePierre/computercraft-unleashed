// clang-skip: Microsoft lays out bit-fields of mixed types differently.
#include <stdio.h>
struct flags {
    unsigned a : 1;
    unsigned b : 3;
    unsigned c : 4;
    int s : 5;
    unsigned long long big : 40;
};
struct packed_rgb { unsigned r : 5, g : 6, b : 5; };
int main(void) {
    struct flags f = { 1, 5, 9, -3, 0x123456789ULL };
    printf("%u %u %u %d %llx\n", f.a, f.b, f.c, f.s, (unsigned long long)f.big);
    f.b = 9;
    f.s = 15;
    f.s++;
    printf("%u %d\n", f.b, f.s);
    f.c += 10;
    printf("%u\n", f.c);
    struct packed_rgb px = { 31, 63, 0 };
    px.b = px.r / 2;
    printf("%u %u %u %zu\n", px.r, px.g, px.b, sizeof px);
    unsigned short raw;
    __builtin_memcpy(&raw, &px, 2);
    printf("%04x\n", raw);
    printf("%zu\n", sizeof(struct flags));
    return 0;
}
