struct V { int x; };
int main() {
    V a{1}, b{2};
    V c = a + b;
    return c.x;
}
