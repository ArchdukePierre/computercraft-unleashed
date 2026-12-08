#include <stdio.h>
#include <stdlib.h>
#include <ctype.h>
#include <errno.h>
int main(void) {
    const char *s = "Hello World 123 _x!";
    int alpha = 0, digit = 0, space = 0, upper = 0, punct = 0;
    for (const char *p = s; *p; p++) {
        alpha += isalpha((unsigned char)*p) != 0;
        digit += isdigit((unsigned char)*p) != 0;
        space += isspace((unsigned char)*p) != 0;
        upper += isupper((unsigned char)*p) != 0;
        punct += ispunct((unsigned char)*p) != 0;
    }
    printf("%d %d %d %d %d\n", alpha, digit, space, upper, punct);
    for (const char *p = s; *p; p++) putchar(islower((unsigned char)*p) ? toupper((unsigned char)*p) : tolower((unsigned char)*p));
    putchar('\n');
    char *end;
    long v = strtol("  -0x1fZ", &end, 16);
    printf("%ld [%s]\n", v, end);
    printf("%ld %ld %ld\n", strtol("0755", NULL, 0), strtol("0x10", NULL, 0), strtol("1010", NULL, 2));
    printf("%ld\n", strtol("zz", NULL, 36));
    unsigned long ul = strtoul("4294967295", &end, 10);
    printf("%lu [%s]\n", ul, end);
    double dv = strtod("3.5e2xyz", &end);
    printf("%g [%s]\n", dv, end);
    printf("%g %g\n", strtod("-.25", NULL), strtod("1e-3", NULL));
    printf("%d %d %d\n", atoi("42abc"), atoi("  -7"), atoi("abc"));
    printf("%g %lld\n", atof("2.75"), atoll("9000000000"));
    errno = 0;
    strtol("99999999999999999999", &end, 10);
    printf("%d\n", errno == ERANGE);
    v = strtol("abc", &end, 10);
    printf("%ld %d\n", v, *end == 'a');
    return 0;
}
