#include <cstdio>
struct Part {
    const char* name;
    Part(const char* n) : name(n) { printf("Part(%s)\n", name); }
    ~Part() { printf("~Part(%s)\n", name); }
};
struct Base {
    Part p{"base-member"};
    Base() { printf("Base()\n"); }
    virtual ~Base() { printf("~Base()\n"); }
};
struct Mixin {
    Mixin() { printf("Mixin()\n"); }
    ~Mixin() { printf("~Mixin()\n"); }
};
struct Derived : Base, Mixin {
    Part a{"a"};
    Part b;
    Derived() : b("b") { printf("Derived()\n"); }
    ~Derived() override { printf("~Derived()\n"); }
};
int main() {
    {
        Derived d;
        printf("-- in scope\n");
    }
    printf("-- heap\n");
    Base* p = new Derived;
    delete p;
    printf("-- array\n");
    Part* arr = new Part[2]{"x", "y"};
    delete[] arr;
    static Part s("static");
    printf("-- end of main\n");
    return 0;
}
