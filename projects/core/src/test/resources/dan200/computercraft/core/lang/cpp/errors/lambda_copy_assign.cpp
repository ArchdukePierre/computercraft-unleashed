int main() {
    int n = 0;
    auto f = [n]() { n++; };
    f();
    return n;
}
