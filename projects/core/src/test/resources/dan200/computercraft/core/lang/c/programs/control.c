#include <stdio.h>
int main(void) {
    int total = 0;
    for (int i = 0; i < 10; i++) {
        if (i == 2) continue;
        if (i == 8) break;
        total += i;
    }
    printf("%d\n", total);
    int i = 0, j;
    while (1) {
        if (++i > 5) break;
        j = 0;
        do {
            if (j == i) break;
            j++;
            if (j % 2) continue;
            total++;
        } while (j < 10);
    }
    printf("%d %d %d\n", total, i, j);
    for (int a = 0, b = 10; a < b; a++, b--) total += a * b;
    printf("%d\n", total);
    int k = 0;
outer:
    for (int x = 0; x < 3; x++) {
        for (int y = 0; y < 3; y++) {
            if (x * y == 2) goto done;
            k++;
        }
    }
    if (k < 0) goto outer;
done:
    printf("k=%d\n", k);
    int n = 0;
loop:
    n++;
    if (n < 5) goto loop;
    printf("n=%d\n", n);
    for (int c = 0; c < 7; c++) {
        switch (c % 4) {
            case 0:
                printf("zero ");
                break;
            case 1:
            case 2:
                printf("one-two ");
                if (c == 5) continue;
                break;
            default:
                printf("other ");
        }
        printf("|");
    }
    printf("\n");
    int v = 3;
    switch (v) {
        default:
            printf("default\n");
        case 1:
            printf("one\n");
            break;
        case 2:
            printf("two\n");
    }
    int x = 10;
    int y = x > 5 ? x < 20 ? 1 : 2 : 3;
    printf("%d\n", y);
    int z = (x = 4, x * 2);
    printf("%d %d\n", x, z);
    int w = 0;
    w || printf("short-circuit or\n");
    w && printf("never\n");
    !w && printf("not w\n");
    for (;;) {
        if (++w == 3) break;
    }
    printf("w=%d\n", w);
    return 0;
}
