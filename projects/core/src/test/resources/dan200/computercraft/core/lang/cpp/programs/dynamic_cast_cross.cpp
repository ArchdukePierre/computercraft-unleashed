#include <cstdio>
struct A { int a = 1; virtual ~A() = default; };
struct B { int b = 2; virtual ~B() = default; };
struct C : A, B { int c = 3; };
int main() {
    C c;
    B* pb = &c;
    A* r = dynamic_cast<A*>(pb);
    printf("%d\n", r == (A*)&c);
    B bb;
    C* q = dynamic_cast<C*>(&bb);
    printf("%d\n", q == nullptr);
    return 0;
}
