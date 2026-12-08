#include <iostream>
#include <memory>
#include <vector>
#include <string>
struct Shape {
    virtual ~Shape() = default;
    virtual double area() const = 0;
    virtual std::string name() const = 0;
    virtual double perimeter() const { return 0; }
};
struct Rect : Shape {
    double w, h;
    Rect(double w, double h) : w(w), h(h) {}
    double area() const override { return w * h; }
    std::string name() const override { return "rect"; }
    double perimeter() const override { return 2 * (w + h); }
};
struct Circle : Shape {
    double r;
    explicit Circle(double r) : r(r) {}
    double area() const override { return 3.14159 * r * r; }
    std::string name() const override { return "circle"; }
};
struct Square : Rect {
    explicit Square(double s) : Rect(s, s) {}
    std::string name() const override { return "square"; }
};
int main() {
    std::vector<std::unique_ptr<Shape>> shapes;
    shapes.push_back(std::make_unique<Rect>(3, 4));
    shapes.push_back(std::make_unique<Circle>(1.5));
    shapes.push_back(std::make_unique<Square>(2));
    double total = 0;
    for (const auto& s : shapes) {
        std::cout << s->name() << " area=" << s->area() << " perimeter=" << s->perimeter() << "\n";
        total += s->area();
    }
    std::cout << "total=" << total << "\n";
    return 0;
}
