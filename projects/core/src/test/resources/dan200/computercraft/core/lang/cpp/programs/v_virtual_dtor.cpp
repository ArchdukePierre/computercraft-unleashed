#include <iostream>
#include <memory>
#include <vector>
struct Base {
    Base() { std::cout << "Base()\n"; }
    virtual ~Base() { std::cout << "~Base()\n"; }
    virtual void hello() const = 0;
};
struct Mid : Base {
    int* data;
    Mid() : data(new int[4]{1, 2, 3, 4}) { std::cout << "Mid()\n"; }
    ~Mid() override {
        std::cout << "~Mid() sum " << data[0] + data[1] + data[2] + data[3] << '\n';
        delete[] data;
    }
};
struct Leaf final : Mid {
    Leaf() { std::cout << "Leaf()\n"; }
    ~Leaf() override { std::cout << "~Leaf()\n"; }
    void hello() const override { std::cout << "hello from Leaf\n"; }
};
int main() {
    Base* b = new Leaf();
    b->hello();
    delete b;
    std::cout << "--\n";
    std::vector<std::unique_ptr<Base>> v;
    v.push_back(std::make_unique<Leaf>());
    v.push_back(std::make_unique<Leaf>());
    v.erase(v.begin());
    std::cout << "erased one\n";
    v.clear();
    std::cout << "cleared\n";
    std::shared_ptr<Base> s = std::make_shared<Leaf>();
    std::shared_ptr<Base> s2 = s;
    s.reset();
    std::cout << "one owner left\n";
}
