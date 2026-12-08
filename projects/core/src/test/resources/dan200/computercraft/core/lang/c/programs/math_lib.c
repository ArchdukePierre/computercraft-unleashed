#define _USE_MATH_DEFINES
#include <stdio.h>
#include <math.h>
int main(void) {
    printf("%.6f %.6f %.6f\n", sqrt(2.0), pow(2.0, 10.0), pow(2.0, 0.5));
    printf("%.6f %.6f %.6f\n", exp(1.0), log(10.0), log10(1000.0));
    printf("%.6f %.6f %.6f\n", sin(M_PI / 6), cos(M_PI / 3), tan(M_PI / 4));
    printf("%.6f %.6f %.6f\n", asin(1.0), acos(0.0), atan(1.0));
    printf("%.6f %.6f\n", atan2(1.0, -1.0), atan2(-1.0, -1.0));
    printf("%.1f %.1f %.1f %.1f\n", floor(2.7), ceil(2.2), floor(-2.7), ceil(-2.2));
    printf("%.1f %.1f %.1f %.1f\n", round(2.5), round(-2.5), round(0.49999999999999994), trunc(-3.9));
    printf("%.3f %.3f\n", fmod(10.5, 3.0), fmod(-10.5, 3.0));
    printf("%.4f %.4f\n", fabs(-3.25), hypot(3.0, 4.0));
    printf("%d %d %d\n", isnan(NAN) != 0, isinf(INFINITY) != 0, isinf(-INFINITY) != 0);
    printf("%d %d\n", isnan(1.0), isfinite(1.0 / 3));
    printf("%.6f %.6f\n", cbrt(27.0), log2(1024.0));
    printf("%f %f\n", sqrt(-1.0) != sqrt(-1.0) ? 1.0 : 0.0, HUGE_VAL);
    printf("%.4f %.4f %.4f\n", sinh(1.0), cosh(1.0), tanh(1.0));
    double ip;
    double frac = modf(3.75, &ip);
    printf("%.2f %.2f\n", ip, frac);
    int e;
    double m = frexp(48.0, &e);
    printf("%.4f %d %.1f\n", m, e, ldexp(0.75, 6));
    printf("%.1f %.1f\n", fmax(1.0, 2.0), fmin(1.0, 2.0));
    printf("%ld %lld\n", lround(2.5), llround(-2.5));
    float f = 0.1f;
    printf("%.10f\n", f);
    printf("%.10f\n", f * 3);
    float g = 16777216.0f;
    g += 1.0f;
    printf("%.1f\n", g);
    printf("%.9g\n", (float)1.0 / 3.0f);
    double big = 1e308;
    printf("%g %g\n", big * 10, -big * 10);
    printf("%.3e\n", 6.02214076e23);
    return 0;
}
