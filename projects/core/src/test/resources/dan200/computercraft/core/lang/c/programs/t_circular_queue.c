#include <stdio.h>
#include <stdbool.h>
#define CAP 5
typedef struct { int items[CAP]; int head, tail, size; } Queue;
static bool enqueue(Queue *q, int v) {
    if (q->size == CAP) return false;
    q->items[q->tail] = v;
    q->tail = (q->tail + 1) % CAP;
    q->size++;
    return true;
}
static bool dequeue(Queue *q, int *out) {
    if (q->size == 0) return false;
    *out = q->items[q->head];
    q->head = (q->head + 1) % CAP;
    q->size--;
    return true;
}
int main(void) {
    Queue q = { .head = 0 };
    for (int i = 1; i <= 7; i++) printf("enqueue %d: %s\n", i, enqueue(&q, i * 10) ? "ok" : "full");
    int v;
    for (int i = 0; i < 3; i++) if (dequeue(&q, &v)) printf("got %d\n", v);
    for (int i = 8; i <= 9; i++) enqueue(&q, i * 10);
    while (dequeue(&q, &v)) printf("%d ", v);
    printf("\nempty %d head %d tail %d\n", q.size == 0, q.head, q.tail);
    return 0;
}
