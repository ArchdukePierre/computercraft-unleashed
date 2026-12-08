#include <stdio.h>
#include <string.h>
/* Factorials with decimal digits stored least significant first. */
static int multiply(int *digits, int len, int k) {
    int carry = 0;
    for (int i = 0; i < len; i++) {
        int x = digits[i] * k + carry;
        digits[i] = x % 10;
        carry = x / 10;
    }
    while (carry) {
        digits[len++] = carry % 10;
        carry /= 10;
    }
    return len;
}
static void add_strings(const char *a, const char *b, char *out) {
    int i = (int)strlen(a) - 1, j = (int)strlen(b) - 1, k = 0, carry = 0;
    char tmp[128];
    while (i >= 0 || j >= 0 || carry) {
        int s = carry + (i >= 0 ? a[i--] - '0' : 0) + (j >= 0 ? b[j--] - '0' : 0);
        tmp[k++] = (char)('0' + s % 10);
        carry = s / 10;
    }
    for (int x = 0; x < k; x++) out[x] = tmp[k - 1 - x];
    out[k] = '\0';
}
int main(void) {
    int digits[200] = { 1 }, len = 1;
    for (int k = 2; k <= 50; k++) len = multiply(digits, len, k);
    printf("50! = ");
    for (int i = len - 1; i >= 0; i--) putchar('0' + digits[i]);
    printf(" (%d digits)\n", len);
    char a[128] = "1", b[128] = "1", c[128];
    for (int i = 3; i <= 100; i++) {
        add_strings(a, b, c);
        strcpy(a, b);
        strcpy(b, c);
    }
    printf("fib(100) = %s\n", b);
    return 0;
}
