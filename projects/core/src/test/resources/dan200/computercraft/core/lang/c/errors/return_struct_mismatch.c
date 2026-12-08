struct a { int x; };
struct b { int x; };
struct a f(void) {
    struct b v = { 1 };
    return v;
}
int main(void) { return 0; }
