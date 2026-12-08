#include <iostream>
#include <memory>
#include <vector>
#include <string>
#include <cmath>
class Shape {
public:
    explicit Shape(std::string name) : name_(std::move(name)) {}
    virtual ~Shape() { std::cout << "~Shape(" << name_ << ")\n"; }
    virtual double area() const = 0;
    virtual double perimeter() const = 0;
    virtual std::string describe() const { return name_ + " with area " + std::to_string(area()); }
    const std::string& name() const { return name_; }
private:
    std::string name_;
};
class Circle : public Shape {
public:
    explicit Circle(double r) : Shape("circle"), r_(r) {}
    double area() const override { return 3.14159265358979 * r_ * r_; }
    double perimeter() const override { return 2 * 3.14159265358979 * r_; }
private:
    double r_;
};
class Rect : public Shape {
public:
    Rect(double w, double h) : Shape("rect"), w_(w), h_(h) {}
    double area() const override { return w_ * h_; }
    double perimeter() const override { return 2 * (w_ + h_); }
    std::string describe() const override { return "rectangle " + std::to_string((int)w_) + "x" + std::to_string((int)h_); }
protected:
    double w_, h_;
};
class Square final : public Rect {
public:
    explicit Square(double s) : Rect(s, s) {}
    std::string describe() const override { return "square, " + Rect::describe(); }
};
int main() {
    std::vector<std::unique_ptr<Shape>> shapes;
    shapes.push_back(std::make_unique<Circle>(1.5));
    shapes.push_back(std::make_unique<Rect>(3, 4));
    shapes.push_back(std::make_unique<Square>(2));
    double total = 0;
    for (const auto& s : shapes) {
        std::cout << s->describe() << " | perimeter " << s->perimeter() << '\n';
        total += s->area();
    }
    std::cout << "total area " << total << '\n';
    Shape& ref = *shapes[2];
    std::cout << ref.name() << ' ' << ref.area() << '\n';
    shapes.erase(shapes.begin());
    std::cout << "erased first, " << shapes.size() << " left\n";
}
