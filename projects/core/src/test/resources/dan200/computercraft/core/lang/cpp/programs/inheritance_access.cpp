#include <iostream>
class Base {
public:
    int pub = 1;
    void hello() const { std::cout << "hello from Base\n"; }
    void overloaded(int) const { std::cout << "Base int\n"; }
protected:
    int prot = 2;
private:
    int priv = 3;
public:
    int getPriv() const { return priv; }
};
class Derived : public Base {
public:
    using Base::overloaded;
    void overloaded(double) const { std::cout << "Derived double\n"; }
    int sum() const { return pub + prot + getPriv(); }
};
class Hidden : private Base {
public:
    using Base::hello;
    int peek() const { return prot * 10; }
};
struct Point {
    int x, y;
};
struct Point3 : Point {
    int z;
};
int main() {
    Derived d;
    std::cout << d.sum() << "\n";
    d.overloaded(1);
    d.overloaded(1.5);
    Hidden h;
    h.hello();
    std::cout << h.peek() << "\n";
    Point3 p{{1, 2}, 3};
    Point& base = p;
    std::cout << base.x << base.y << p.z << "\n";
    return 0;
}
