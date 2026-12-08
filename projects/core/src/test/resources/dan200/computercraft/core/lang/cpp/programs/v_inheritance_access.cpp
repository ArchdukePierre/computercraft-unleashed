#include <iostream>
#include <string>
class Animal {
public:
    explicit Animal(std::string name) : name_(std::move(name)) {}
    virtual ~Animal() = default;
    std::string speak() const { return name_ + " says " + sound(); }
    virtual int legs() const { return 4; }
protected:
    virtual std::string sound() const = 0;
    const std::string& name() const { return name_; }
private:
    std::string name_;
};
class Dog : public Animal {
public:
    using Animal::Animal;
protected:
    std::string sound() const override { return "woof"; }
};
class Bird : public Animal {
public:
    explicit Bird(std::string n) : Animal(std::move(n)) {}
    int legs() const override { return 2; }
    std::string fly() const { return name() + " flies"; }
protected:
    std::string sound() const override { return "tweet"; }
};
class Puppy : public Dog {
public:
    Puppy() : Dog("puppy") {}
protected:
    std::string sound() const override { return "yip " + Dog::sound(); }
};
int main() {
    Dog d("rex");
    Bird b("tweety");
    Puppy p;
    const Animal* zoo[] = {&d, &b, &p};
    int legs = 0;
    for (const Animal* a : zoo) {
        std::cout << a->speak() << '\n';
        legs += a->legs();
    }
    std::cout << "legs " << legs << ' ' << b.fly() << '\n';
}
