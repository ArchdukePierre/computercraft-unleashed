struct point { int x, y; };
int main(void) {
    struct point p = { 1, 2 };
    struct point *q = &p;
    return q.x;
}
