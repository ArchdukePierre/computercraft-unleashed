// clang-skip: exit statuses are compared by hand.
#include <stdio.h>
#include <stdlib.h>
static void bye(void) { printf("bye from atexit\n"); }
static void first(void) { printf("registered second, runs first\n"); }
int main(void) {
    atexit(bye);
    atexit(first);
    printf("exiting with 3\n");
    exit(3);
    printf("never\n");
}
