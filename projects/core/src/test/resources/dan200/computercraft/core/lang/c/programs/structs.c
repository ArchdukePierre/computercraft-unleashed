#include <stdio.h>
#include <string.h>
struct inner { int a; char b; };
struct outer {
    char tag;
    struct inner in;
    double d;
    int arr[3];
    struct inner list[2];
};
typedef struct node {
    int value;
    struct node *next;
} node;
struct inner make(int a, char b) {
    struct inner r;
    r.a = a;
    r.b = b;
    return r;
}
int total(struct outer o) {
    o.arr[0] = 1000;
    return o.in.a + o.arr[0] + o.arr[1] + o.arr[2];
}
int main(void) {
    struct outer o = { 'x', { 7, 'y' }, 2.5, { 1, 2, 3 }, { { 10, 'p' }, { 20, 'q' } } };
    printf("%c %d %c %.1f %d %d %c\n", o.tag, o.in.a, o.in.b, o.d, o.arr[2], o.list[1].a, o.list[0].b);
    printf("%zu %zu %zu\n", sizeof(struct inner), sizeof(struct outer), sizeof(node));
    struct outer copy = o;
    copy.arr[1] = 99;
    copy.in.a = 8;
    printf("%d %d %d %d\n", o.arr[1], copy.arr[1], o.in.a, copy.in.a);
    printf("%d %d\n", total(o), o.arr[0]);
    struct inner m = make(5, 'z');
    printf("%d %c\n", m.a, m.b);
    printf("%d\n", make(9, 'w').a);
    node n3 = { 3, NULL };
    node n2 = { 2, &n3 };
    node n1 = { 1, &n2 };
    for (node *p = &n1; p; p = p->next) printf("%d ", p->value);
    printf("\n");
    struct outer *po = &o;
    po->in.b = 'Q';
    (*po).d = 9.75;
    printf("%c %.2f\n", o.in.b, o.d);
    struct inner arr[3] = { { 1, 'a' }, { 2, 'b' } };
    printf("%d %c %d\n", arr[1].a, arr[1].b, arr[2].a);
    struct { int x, y; } anon = { 3, 4 };
    printf("%d\n", anon.x * anon.y);
    memset(&o, 0, sizeof o);
    printf("%d %d %.1f\n", o.in.a, o.arr[2], o.d);
    return 0;
}
