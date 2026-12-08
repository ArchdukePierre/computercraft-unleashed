#include <stdio.h>
#include <stdlib.h>
typedef struct Node { int val; struct Node *next; } Node;
Node *push(Node *head, int v) {
    Node *n = malloc(sizeof *n);
    n->val = v;
    n->next = head;
    return n;
}
Node *reverse(Node *head) {
    Node *prev = NULL;
    while (head) {
        Node *next = head->next;
        head->next = prev;
        prev = head;
        head = next;
    }
    return prev;
}
Node *insert_sorted(Node *head, int v) {
    Node **pp = &head;
    while (*pp && (*pp)->val < v) pp = &(*pp)->next;
    Node *n = malloc(sizeof(Node));
    n->val = v;
    n->next = *pp;
    *pp = n;
    return head;
}
void print(const Node *n) {
    for (; n; n = n->next) printf("%d ", n->val);
    printf("\n");
}
void free_all(Node *n) {
    while (n) {
        Node *next = n->next;
        free(n);
        n = next;
    }
}
int main(void) {
    Node *list = NULL;
    for (int i = 1; i <= 5; i++) list = push(list, i);
    print(list);
    list = reverse(list);
    print(list);
    Node *sorted = NULL;
    int vals[] = { 5, 1, 4, 2, 3, 0, 9 };
    for (int i = 0; i < 7; i++) sorted = insert_sorted(sorted, vals[i]);
    print(sorted);
    int count = 0;
    for (Node *n = sorted; n; n = n->next) count++;
    printf("count=%d\n", count);
    free_all(list);
    free_all(sorted);
    return 0;
}
