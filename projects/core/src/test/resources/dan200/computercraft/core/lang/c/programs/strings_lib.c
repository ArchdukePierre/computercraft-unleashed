// clang-skip: long is 32 bits on Windows (strtoul overflows there).
#include <stdio.h>
#include <string.h>
#include <stdlib.h>
#include <ctype.h>
int main(void) {
    char buf[64] = "Hello";
    strcat(buf, ", World");
    printf("%s %zu\n", buf, strlen(buf));
    printf("%d %d %d\n", strcmp("abc", "abd") < 0, strcmp("b", "a") > 0, strcmp("same", "same"));
    printf("%d\n", strncmp("hello", "help", 3));
    char *p = strchr(buf, 'W');
    printf("%s\n", p);
    printf("%s\n", strrchr(buf, 'l'));
    printf("%s\n", strstr(buf, "lo, "));
    printf("%zu %zu\n", strspn("aaabbc", "ab"), strcspn("hello world", " "));
    char copy[64];
    strcpy(copy, buf);
    strncpy(copy, "XY", 2);
    printf("%s\n", copy);
    char *dup = strdup("duplicate");
    dup[0] = 'D';
    printf("%s\n", dup);
    free(dup);
    char text[] = "one,two,,three";
    for (char *t = strtok(text, ","); t; t = strtok(NULL, ",")) printf("[%s]", t);
    printf("\n");
    char up[] = "MiXeD 123";
    for (int i = 0; up[i]; i++) up[i] = toupper((unsigned char)up[i]);
    printf("%s\n", up);
    int digits = 0, alphas = 0, spaces = 0;
    for (const char *q = "a1 b2 c3!"; *q; q++) {
        if (isdigit(*q)) digits++;
        if (isalpha(*q)) alphas++;
        if (isspace(*q)) spaces++;
    }
    printf("%d %d %d\n", digits, alphas, spaces);
    printf("%d %ld %lld %.3f\n", atoi("  -42xyz"), atol("1234567"), atoll("-9000000000"), atof("3.25e2"));
    char *end;
    long v = strtol("0x1fZ", &end, 16);
    printf("%ld %s\n", v, end);
    v = strtol("0777", &end, 0);
    printf("%ld\n", v);
    double dv = strtod("  1.5e3 rest", &end);
    printf("%.1f [%s]\n", dv, end);
    unsigned long uv = strtoul("4294967296", NULL, 10);
    printf("%lu\n", uv);
    char mem[8];
    memset(mem, 'a', 7);
    mem[7] = 0;
    printf("%s\n", mem);
    memmove(mem + 1, mem, 5);
    mem[0] = 'b';
    printf("%s\n", mem);
    printf("%d\n", memcmp("abc", "abd", 3) < 0);
    char s1[20];
    sprintf(s1, "%d-%s-%c", 12, "ab", 'z');
    printf("%s\n", s1);
    char s2[8];
    int n = snprintf(s2, sizeof s2, "%s", "truncated text");
    printf("%s %d\n", s2, n);
    return 0;
}
