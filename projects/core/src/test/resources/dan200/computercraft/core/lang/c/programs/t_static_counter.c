#include <stdio.h>
static int next_id(void) {
    static int id = 100;
    return id++;
}
static int calls(void) {
    static int n;
    return ++n;
}
static int depth_sum(int n) {
    static int max_depth = 0;
    if (n > max_depth) max_depth = n;
    if (n == 0) return max_depth;
    return depth_sum(n - 1);
}
int counter = 5;
static void bump(void) { counter += 10; }
int main(void) {
    for (int i = 0; i < 3; i++) printf("%d ", next_id());
    printf("\n");
    for (int i = 0; i < 4; i++) calls();
    printf("%d %d\n", calls(), depth_sum(7));
    bump();
    bump();
    printf("%d\n", counter);
    {
        int counter = 1;
        printf("inner %d\n", counter);
    }
    printf("outer %d\n", counter);
    return 0;
}
