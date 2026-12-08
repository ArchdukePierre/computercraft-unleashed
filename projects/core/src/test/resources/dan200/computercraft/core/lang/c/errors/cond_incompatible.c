struct s { int v; };
int main(void) {
    struct s a = { 1 };
    int x = 1 ? a : 2;
    return x;
}
