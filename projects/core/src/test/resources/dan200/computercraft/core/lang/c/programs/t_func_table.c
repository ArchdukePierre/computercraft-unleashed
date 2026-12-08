#include <stdio.h>
typedef double (*binop)(double, double);
static double add(double a, double b) { return a + b; }
static double sub(double a, double b) { return a - b; }
static double mul(double a, double b) { return a * b; }
static double divide(double a, double b) { return b == 0 ? 0 : a / b; }
struct op { char symbol; binop fn; };
static const struct op ops[] = { { '+', add }, { '-', sub }, { '*', mul }, { '/', divide } };
static binop lookup(char c) {
    for (size_t i = 0; i < sizeof ops / sizeof ops[0]; i++) if (ops[i].symbol == c) return ops[i].fn;
    return NULL;
}
static double apply_all(double x, double (*const fs[])(double, double), int n) {
    for (int i = 0; i < n; i++) x = fs[i](x, 2);
    return x;
}
int main(void) {
    const char *exprs[] = { "3+4", "10-7.5", "6*7", "1/8", "5%2" };
    for (int i = 0; i < 5; i++) {
        double a, b;
        char c;
        if (sscanf(exprs[i], "%lf%c%lf", &a, &c, &b) != 3) continue;
        binop f = lookup(c);
        if (f) printf("%s = %g\n", exprs[i], f(a, b));
        else printf("%s: unknown operator '%c'\n", exprs[i], c);
    }
    double (*chain[])(double, double) = { add, mul, sub, divide };
    printf("%g\n", apply_all(5, chain, 4));
    binop g = &mul;
    printf("%g %g\n", (*g)(3, 3), g(2, 0.5));
    return 0;
}
