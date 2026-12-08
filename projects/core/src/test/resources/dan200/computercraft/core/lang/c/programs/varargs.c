#include <stdio.h>
#include <stdarg.h>
#include <string.h>
int sum(int count, ...) {
    va_list ap;
    va_start(ap, count);
    int total = 0;
    for (int i = 0; i < count; i++) total += va_arg(ap, int);
    va_end(ap);
    return total;
}
double avg(int count, ...) {
    va_list ap;
    va_start(ap, count);
    double total = 0;
    for (int i = 0; i < count; i++) total += va_arg(ap, double);
    va_end(ap);
    return total / count;
}
void my_printf(const char *fmt, ...) {
    va_list ap;
    va_start(ap, fmt);
    printf("[log] ");
    vprintf(fmt, ap);
    va_end(ap);
}
int concat(char *out, ...) {
    va_list ap;
    va_start(ap, out);
    out[0] = 0;
    const char *s;
    int n = 0;
    while ((s = va_arg(ap, const char *)) != NULL) {
        strcat(out, s);
        n++;
    }
    va_end(ap);
    return n;
}
long long mixed(int n, ...) {
    va_list ap, copy;
    va_start(ap, n);
    va_copy(copy, ap);
    long long a = va_arg(ap, long long);
    char c = (char)va_arg(ap, int);
    double d = va_arg(ap, double);
    long long again = va_arg(copy, long long);
    va_end(copy);
    va_end(ap);
    return a + c + (long long)d + again;
}
int main(void) {
    printf("%d\n", sum(5, 1, 2, 3, 4, 5));
    printf("%.2f\n", avg(3, 1.0, 2.5, 4.0));
    my_printf("%s=%d %c\n", "x", 42, '!');
    char buf[64];
    int n = concat(buf, "a", "bc", "def", NULL);
    printf("%s %d\n", buf, n);
    printf("%lld\n", mixed(3, 10000000000LL, 'A', 2.75));
    char out[32];
    snprintf(out, sizeof out, "%05.1f|%-4s|", 3.14159, "ab");
    printf("%s\n", out);
    return 0;
}
