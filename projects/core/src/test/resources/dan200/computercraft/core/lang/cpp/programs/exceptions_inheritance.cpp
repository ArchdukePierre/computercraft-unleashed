#include <cstdio>
struct Guard { const char* n; Guard(const char* n) : n(n) { printf("enter %s\n", n); } ~Guard() { printf("leave %s\n", n); } };
struct MyErr { int code; };
struct Base { virtual ~Base() {} virtual const char* what() const { return "base"; } };
struct Derived : Base { const char* what() const override { return "derived"; } };
int risky(int x) {
    Guard g("risky");
    if (x > 2) throw MyErr{x};
    if (x == 2) throw Derived();
    return x * 10;
}
struct A { int a = 1; virtual void hi() { printf("A::hi %d\n", a); } virtual ~A() = default; };
struct B { int b = 2; virtual void hey() { printf("B::hey %d\n", b); } virtual ~B() = default; };
struct C : A, B { int c = 3; void hey() override { printf("C::hey %d %d %d\n", a, b, c); } };
int main() {
    for (int i = 1; i <= 4; i++) {
        try {
            Guard g("loop");
            printf("result %d\n", risky(i));
        } catch (const MyErr& e) {
            printf("caught MyErr %d\n", e.code);
        } catch (const Base& b) {
            printf("caught %s\n", b.what());
        }
    }
    try {
        try { throw 42; }
        catch (int v) { printf("inner %d\n", v); throw; }
    } catch (int v) { printf("outer %d\n", v); }
    try { throw "text"; } catch (const char* s) { printf("str %s\n", s); }
    try { throw 3.5; } catch (...) { printf("anything\n"); }
    C c;
    B* pb = &c;
    pb->hey();
    A* pa = &c;
    pa->hi();
    printf("%d\n", dynamic_cast<C*>(pb) == &c);
    printf("%d\n", dynamic_cast<A*>(pb) == pa);
    B bb;
    printf("%d\n", dynamic_cast<C*>(&bb) == nullptr);
    printf("sizes %d %d %d\n", (int)sizeof(A), (int)sizeof(B), (int)sizeof(C));
    return 0;
}
