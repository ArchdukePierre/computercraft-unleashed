#include <stdio.h>
int main(void) {
    int y, m, d, n;
    if (sscanf("2026-11-25", "%d-%d-%d", &y, &m, &d) == 3) printf("%04d/%02d/%02d\n", y, m, d);
    char key[16], value[32];
    int count = sscanf("color = deep blue", "%15s = %31[^\n]", key, value);
    printf("%d [%s] [%s]\n", count, key, value);
    char a[8], b[8];
    count = sscanf("abc,defgh,ij", "%7[^,],%7[^,]%n", a, b, &n);
    printf("%d [%s] [%s] consumed %d\n", count, a, b, n);
    int hex, oct;
    double f;
    count = sscanf("ff 017 2.5e1", "%x %o %lf", &hex, &oct, &f);
    printf("%d %d %d %g\n", count, hex, oct, f);
    int i1, i2;
    count = sscanf("12 abc", "%d %d", &i1, &i2);
    printf("%d %d\n", count, i1);
    count = sscanf("", "%d", &i1);
    printf("%d\n", count);
    char c1, c2;
    count = sscanf("x y", "%c %c", &c1, &c2);
    printf("%d %c%c\n", count, c1, c2);
    int w;
    count = sscanf("123456", "%3d%d", &w, &i2);
    printf("%d %d %d\n", count, w, i2);
    unsigned u;
    count = sscanf("-1", "%u", &u);
    printf("%d %u\n", count, u);
    char word[10];
    count = sscanf("   spaced", "%s", word);
    printf("%d [%s]\n", count, word);
    return 0;
}
