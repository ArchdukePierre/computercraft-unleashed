int main() {
    int total = 0;
    auto add = [](int x) { total += x; };
    add(1);
    return total;
}
