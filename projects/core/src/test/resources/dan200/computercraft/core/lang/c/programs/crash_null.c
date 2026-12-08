// clang-skip: crashes are compared by hand.
#include <stdio.h>
struct node { int value; struct node *next; };
int main(void) {
    struct node *n = NULL;
    printf("before\n");
    printf("%d\n", n->value);
    printf("after\n");
    return 0;
}
