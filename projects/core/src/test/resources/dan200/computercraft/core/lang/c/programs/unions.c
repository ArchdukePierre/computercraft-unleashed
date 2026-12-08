#include <stdio.h>
#include <string.h>
#include <stdint.h>
union u32f { float f; uint32_t u; unsigned char b[4]; };
union u64d { double d; uint64_t u; int32_t half[2]; };
union mixed { int i; char c; short s; };
int main(void) {
    union u32f a;
    a.f = 1.0f;
    printf("%08x\n", (unsigned)a.u);
    printf("%02x %02x %02x %02x\n", a.b[0], a.b[1], a.b[2], a.b[3]);
    a.u = 0x40490fdb;
    printf("%.6f\n", a.f);
    union u64d b;
    b.d = -2.5;
    printf("%016llx\n", (unsigned long long)b.u);
    printf("%d %d\n", b.half[0], b.half[1]);
    b.u = 0x3FF8000000000000ULL;
    printf("%g\n", b.d);
    union mixed m;
    m.i = 0x11223344;
    printf("%x %x\n", m.c, m.s);
    m.c = 0x7f;
    printf("%x\n", m.i);
    printf("%zu %zu %zu\n", sizeof(union u32f), sizeof(union u64d), sizeof(union mixed));
    int x = 0x01020304;
    unsigned char *p = (unsigned char *)&x;
    printf("%d %d %d %d\n", p[0], p[1], p[2], p[3]);
    p[1] = 0xFF;
    printf("%08x\n", x);
    double d = 3.0;
    uint64_t bits;
    memcpy(&bits, &d, sizeof d);
    printf("%llx\n", (unsigned long long)bits);
    float f;
    uint32_t fb = 0x3f800000;
    memcpy(&f, &fb, 4);
    printf("%f\n", f);
    char buf[8];
    int32_t v = -2;
    memcpy(buf, &v, 4);
    printf("%d %d %d %d\n", buf[0], buf[1], buf[2], buf[3]);
    int32_t w;
    memcpy(&w, buf, 4);
    printf("%d\n", w);
    return 0;
}
