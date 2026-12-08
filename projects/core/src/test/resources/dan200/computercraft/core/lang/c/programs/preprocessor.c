#include <stdio.h>
#define SQUARE(x) ((x) * (x))
#define MAX(a, b) ((a) > (b) ? (a) : (b))
#define STR(x) #x
#define XSTR(x) STR(x)
#define CAT(a, b) a##b
#define VERSION 3
#define DEBUG_PRINT(fmt, ...) printf("debug: " fmt "\n", __VA_ARGS__)
#define LOG(...) printf(__VA_ARGS__)
#define EMPTY
#define COUNT_ARGS(...) COUNT_IMPL(__VA_ARGS__, 5, 4, 3, 2, 1)
#define COUNT_IMPL(a, b, c, d, e, n, ...) n
#define ELOG(fmt, ...) printf(fmt, ##__VA_ARGS__)
#if VERSION >= 3 && defined(SQUARE)
#define FEATURE "on"
#elif VERSION == 2
#define FEATURE "maybe"
#else
#define FEATURE "off"
#endif
#ifndef NOT_DEFINED
#define NOT_DEFINED 1
#endif
#ifdef NOT_DEFINED
int nd = NOT_DEFINED;
#endif
#undef VERSION
#ifdef VERSION
#error "VERSION should be undefined"
#endif
int CAT(my, var) = 17;
int main(void) {
    printf("%d %d\n", SQUARE(4 + 1), MAX(3, 8));
    printf("%s %s\n", STR(hello world), XSTR(__LINE__));
    printf("%d\n", myvar);
    printf("%s %d\n", FEATURE, nd);
    DEBUG_PRINT("%d+%d", 1, 2);
    LOG("plain\n");
    printf("%d %d %d\n", COUNT_ARGS(a), COUNT_ARGS(a, b, c), COUNT_ARGS(1, 2, 3, 4, 5));
    ELOG("no args\n");
    ELOG("one arg %d\n", 1);
    printf("%s:%d\n", __FILE__, __LINE__);
    printf("%s\n", __func__);
    int x = 2 EMPTY + 3;
    printf("%d\n", x);
#if 1 + 2 * 3 == 7 && !(0)
    printf("arith ok\n");
#endif
#if (-1 > 0u)
    printf("unsigned compare in #if\n");
#endif
#if defined __STDC_VERSION__ && __STDC_VERSION__ >= 201112L
    printf("C11 or later\n");
#endif
    return 0;
}
