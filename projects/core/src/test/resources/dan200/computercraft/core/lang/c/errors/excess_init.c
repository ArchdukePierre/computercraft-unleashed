int main(void) {
    int a[2] = { 1, 2, 3 };
    struct { int x; } s = { 1, 2 };
    return a[0] + s.x;
}
