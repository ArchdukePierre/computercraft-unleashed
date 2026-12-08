#include <iostream>
#include <string>
struct Base {
    std::string tag;
    Base() : tag("default") { std::cout << "Base()\n"; }
    explicit Base(std::string t) : tag(std::move(t)) { std::cout << "Base(" << tag << ")\n"; }
    virtual ~Base() { std::cout << "~Base " << tag << '\n'; }
    virtual void hello() const { std::cout << "Base hello " << tag << '\n'; }
    void call_hello() const { hello(); }
};
struct Mid : Base {
    int level;
    Mid() : Mid(1) { std::cout << "Mid() delegated\n"; }
    explicit Mid(int l) : Base("mid"), level(l) { std::cout << "Mid(" << l << ")\n"; }
    ~Mid() override { std::cout << "~Mid " << level << '\n'; }
    void hello() const override { std::cout << "Mid hello " << level << '\n'; }
};
struct Leaf : Mid {
    using Mid::Mid;
    ~Leaf() override { std::cout << "~Leaf\n"; }
    void hello() const override {
        std::cout << "Leaf hello, then ";
        Mid::hello();
    }
};
int main() {
    {
        Leaf leaf(7);
        leaf.call_hello();
        Base& b = leaf;
        b.hello();
    }
    std::cout << "--\n";
    Base* p = new Mid();
    p->call_hello();
    delete p;
    std::cout << "--\n";
    Leaf l2;
    l2.Base::hello();
}
