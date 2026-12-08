#define _USE_MATH_DEFINES
#include <stdio.h>
#include <math.h>
#include <float.h>
int main(void) {
    float f = 0.1f;
    double d = 0.1;
    printf("%.10f %.17g %.9g\n", f, d, (double)f);
    printf("%d %d\n", f == 0.1, (double)f == (double)0.1f);
    float acc = 0;
    for (int i = 0; i < 10; i++) acc += 0.1f;
    printf("%.8f %d\n", acc, acc == 1.0f);
    printf("%g %g\n", FLT_EPSILON, DBL_EPSILON);
    printf("%.4f %.4f %.4f %.4f\n", floor(-2.5), ceil(-2.5), round(-2.5), trunc(-2.5));
    printf("%.4f %.4f %.4f\n", round(2.5), round(0.49999999999999994), rint(2.5));
    printf("%.4f %.4f %.4f\n", fmod(7.5, 2), fmod(-7.5, 2), remainder(7.5, 2));
    printf("%.6f %.6f %.6f\n", sqrt(2), cbrt(27), pow(2, 0.5));
    printf("%.6f %.6f %.6f\n", exp(1), log(10), log10(1000));
    printf("%.6f %.6f %.6f\n", sin(M_PI / 6), cos(M_PI / 3), atan2(1, 1) * 4);
    printf("%.6f %.6f\n", hypot(3, 4), fabs(-0.5));
    double inf = INFINITY, nan = NAN;
    printf("%f %f %d %d %d\n", inf, -inf, isinf(inf), isnan(nan), nan != nan);
    printf("%e %g\n", DBL_MAX, DBL_MIN);
    printf("%.3f %.3f\n", (float)1 / 3, 1.0 / 3);
    double x = 1e16;
    printf("%.1f %.1f\n", x + 1, x + 2);
    printf("%d %d %d\n", (int)2.9999999, (int)-0.5, (int)1e9);
    return 0;
}
