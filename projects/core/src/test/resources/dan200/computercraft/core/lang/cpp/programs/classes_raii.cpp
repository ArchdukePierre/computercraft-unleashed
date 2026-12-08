#include <cstdio>
struct Tracker {
    int id;
    Tracker(int i) : id(i) { printf("ctor %d\n", id); }
    Tracker(const Tracker& o) : id(o.id + 100) { printf("copy %d\n", id); }
    ~Tracker() { printf("dtor %d\n", id); }
    int get() const { return id; }
};
Tracker make(int i) { Tracker t(i); return t; }
void byValue(Tracker t) { printf("byValue %d\n", t.get()); }
void byRef(const Tracker& t) { printf("byRef %d\n", t.get()); }
class Shape { public: virtual ~Shape() { printf("~Shape\n"); } virtual double area() const = 0; virtual const char* name() const { return "shape"; } };
class Circle : public Shape { double r; public: Circle(double r) : r(r) {} ~Circle() { printf("~Circle\n"); } double area() const override { return 3.0 * r * r; } const char* name() const override { return "circle"; } };
class Sq : public Shape { double s; public: Sq(double s) : s(s) {} double area() const override { return s * s; } };
int main() {
    Tracker a(1);
    {
        Tracker b(2);
        printf("inner %d\n", b.get());
    }
    Tracker c = make(3);
    byValue(c);
    byRef(c);
    Shape* shapes[2] = { new Circle(1.0), new Sq(2.0) };
    for (int i = 0; i < 2; i++) printf("%s %.1f\n", shapes[i]->name(), shapes[i]->area());
    for (auto s : shapes) delete s;
    int& r = a.id;
    r = 42;
    printf("a.id = %d\n", a.get());
    return 0;
}
