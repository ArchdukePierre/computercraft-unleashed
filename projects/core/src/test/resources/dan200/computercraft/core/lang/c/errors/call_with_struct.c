struct s { int v; };
int f(int x) { return x; }
int main(void) {
    struct s a = { 1 };
    return f(a);
}
