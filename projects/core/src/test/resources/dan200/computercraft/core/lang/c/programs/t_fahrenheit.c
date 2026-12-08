#include <stdio.h>
/* K&R 1.2: print a Fahrenheit-Celsius table */
int main(void) {
    float fahr, celsius;
    int lower = 0, upper = 300, step = 20;
    fahr = lower;
    while (fahr <= upper) {
        celsius = (5.0f / 9.0f) * (fahr - 32.0f);
        printf("%3.0f %6.1f\n", fahr, celsius);
        fahr = fahr + step;
    }
    for (int f = 300; f >= 0; f -= 100) printf("%3d %6.1f\n", f, (5.0 / 9.0) * (f - 32));
    return 0;
}
