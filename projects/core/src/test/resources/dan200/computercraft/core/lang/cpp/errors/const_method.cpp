struct Counter {
    int n = 0;
    void bump() { n++; }
};
int main() {
    const Counter c;
    c.bump();
    return 0;
}
