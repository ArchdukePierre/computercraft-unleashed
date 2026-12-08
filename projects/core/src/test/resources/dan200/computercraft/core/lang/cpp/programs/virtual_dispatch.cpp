#include <cstdio>
struct Animal {
    Animal() { printf("Animal ctor sees %s\n", kind()); }
    virtual ~Animal() {}
    virtual const char* kind() const { return "animal"; }
    virtual int legs() const { return 0; }
    void describe() const { printf("%s with %d legs\n", kind(), legs()); }
};
struct Dog : Animal {
    const char* kind() const override { return "dog"; }
    int legs() const override { return 4; }
};
struct Bird final : Animal {
    const char* kind() const override { return "bird"; }
    int legs() const override { return 2; }
};
struct Puppy : Dog {
    const char* kind() const override { return "puppy"; }
};
void show(const Animal& a) { a.describe(); }
int main() {
    Dog d;
    Bird b;
    Puppy p;
    Animal* zoo[] = {&d, &b, &p};
    for (Animal* a : zoo) a->describe();
    show(p);
    Animal& r = d;
    printf("%s %s\n", r.kind(), r.Animal::kind());
    return 0;
}
