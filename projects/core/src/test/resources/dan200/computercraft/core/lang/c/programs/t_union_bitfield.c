#include <stdio.h>
#include <string.h>
#include <stdint.h>
struct flags { unsigned ready : 1; unsigned mode : 3; unsigned count : 4; signed delta : 4; };
union pun { float f; uint32_t u; unsigned char bytes[4]; };
int main(void) {
    struct flags fl = { 1, 5, 9, -3 };
    printf("%u %u %u %d\n", fl.ready, fl.mode, fl.count, fl.delta);
    fl.count += 10;
    fl.mode = 9;
    fl.delta = 7;
    fl.delta++;
    printf("%u %u %d\n", fl.count, fl.mode, fl.delta);
    union pun p;
    p.f = 1.0f;
    printf("%08X\n", p.u);
    p.f = -2.5f;
    printf("%08X %u %u\n", p.u, p.bytes[3], p.bytes[0]);
    p.u = 0x40490FDB;
    printf("%.6f\n", p.f);
    double d = 0.1;
    uint64_t bits;
    memcpy(&bits, &d, sizeof bits);
    printf("%016llX\n", (unsigned long long)bits);
    union { int i; char c[4]; } endian = { 0x01020304 };
    printf("%d %d\n", endian.c[0], endian.c[3]);
    return 0;
}
