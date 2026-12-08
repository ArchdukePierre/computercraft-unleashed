#include <stdio.h>
#include <stdarg.h>
#include <string.h>
static int sum(int count, ...) {
    va_list ap;
    va_start(ap, count);
    int total = 0;
    for (int i = 0; i < count; i++) total += va_arg(ap, int);
    va_end(ap);
    return total;
}
static double average(int count, ...) {
    va_list ap;
    va_start(ap, count);
    double s = 0;
    for (int i = 0; i < count; i++) s += va_arg(ap, double);
    va_end(ap);
    return count ? s / count : 0;
}
static void logf_(const char *level, const char *fmt, ...) {
    char buf[128];
    va_list ap;
    va_start(ap, fmt);
    int n = vsnprintf(buf, sizeof buf, fmt, ap);
    va_end(ap);
    printf("[%s] %s (%d chars)\n", level, buf, n);
}
static const char *join(char *out, size_t size, const char *sep, ...) {
    va_list ap;
    va_start(ap, sep);
    out[0] = '\0';
    const char *s;
    int first = 1;
    while ((s = va_arg(ap, const char *)) != NULL) {
        if (!first) strncat(out, sep, size - strlen(out) - 1);
        strncat(out, s, size - strlen(out) - 1);
        first = 0;
    }
    va_end(ap);
    return out;
}
int main(void) {
    printf("%d %d %d\n", sum(0), sum(3, 1, 2, 3), sum(5, 10, -20, 30, -40, 50));
    printf("%.3f\n", average(4, 1.5, 2.5, 3.0, 4.0));
    logf_("info", "%s has %d items costing %.2f", "cart", 3, 19.989);
    logf_("warn", "%5s|%-5s|%05d", "ab", "cd", 42);
    char out[64];
    printf("%s\n", join(out, sizeof out, ", ", "red", "green", "blue", (char *)NULL));
    return 0;
}
