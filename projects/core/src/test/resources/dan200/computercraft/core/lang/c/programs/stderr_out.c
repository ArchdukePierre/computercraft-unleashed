// clang-skip: standard error is compared by hand.
#include <stdio.h>
int main(void) {
    printf("to stdout\n");
    fprintf(stderr, "to stderr %d\n", 1);
    fputs("partial ", stderr);
    fputs("line\n", stderr);
    printf("more stdout\n");
    perror("perror test");
    return 0;
}
