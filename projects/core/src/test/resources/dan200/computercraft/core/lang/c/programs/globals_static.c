#include <stdio.h>
int counter = 10;
static int hidden;
int arr[5] = { 1, 2, 3 };
const char *names[] = { "zero", "one", "two" };
char message[] = "global";
double ratio = 0.75;
int matrix[2][3] = { { 1, 2, 3 }, { 4, 5, 6 } };
struct { int a; double b; } pair = { 7, 1.5 };
int *ptr_to_arr = &arr[1];
int next_id(void) {
    static int id = 100;
    return id++;
}
void bump(void) { counter++; hidden += 2; }
int main(void) {
    bump();
    bump();
    printf("%d %d\n", counter, hidden);
    int id1 = next_id();
    int id2 = next_id();
    int id3 = next_id();
    printf("%d %d %d\n", id1, id2, id3);
    printf("%d %d %d %d\n", arr[0], arr[2], arr[3], arr[4]);
    printf("%s %s\n", names[1], names[2]);
    printf("%s %zu\n", message, sizeof message);
    printf("%.2f\n", ratio);
    printf("%d %d\n", matrix[1][2], matrix[0][1]);
    printf("%d %.1f\n", pair.a, pair.b);
    printf("%d\n", *ptr_to_arr);
    *ptr_to_arr = 42;
    printf("%d\n", arr[1]);
    return 0;
}
