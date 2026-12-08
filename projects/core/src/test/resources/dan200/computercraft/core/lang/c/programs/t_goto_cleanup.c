#include <stdio.h>
#include <stdlib.h>
static int process(int fail_at) {
    int rc = -1;
    char *a = NULL, *b = NULL, *c = NULL;
    a = malloc(16);
    if (!a || fail_at == 1) goto out;
    b = malloc(16);
    if (!b || fail_at == 2) goto free_a;
    c = malloc(16);
    if (!c || fail_at == 3) goto free_b;
    rc = 0;
    free(c);
free_b:
    free(b);
free_a:
    free(a);
out:
    printf("fail_at %d -> rc %d\n", fail_at, rc);
    return rc;
}
int main(void) {
    for (int i = 0; i <= 3; i++) process(i);
    int i = 0;
loop:
    if (i < 3) {
        printf("i=%d\n", i);
        i++;
        goto loop;
    }
    for (int x = 0; x < 3; x++)
        for (int y = 0; y < 3; y++)
            if (x * y == 2) {
                printf("found %d %d\n", x, y);
                goto done;
            }
done:
    return 0;
}
