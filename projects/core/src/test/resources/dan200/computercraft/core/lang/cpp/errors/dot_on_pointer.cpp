struct S { int v; };
int main() {
    S s{1};
    S* p = &s;
    return p.v;
}
