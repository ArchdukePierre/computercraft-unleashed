struct S { int v; };
int main() {
    S s{1};
    return s->v;
}
