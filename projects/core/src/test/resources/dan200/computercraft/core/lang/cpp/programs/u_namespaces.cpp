#include <iostream>
#include <string>
namespace geometry {
const double PI = 3.14159;
namespace shapes {
struct Circle {
    double r;
    double area() const { return PI * r * r; }
};
}
double circumference(const shapes::Circle& c) { return 2 * PI * c.r; }
inline namespace v2 {
int version() { return 2; }
}
}
namespace util::text {
std::string shout(std::string s) {
    for (auto& c : s) c = static_cast<char>(c >= 'a' && c <= 'z' ? c - 32 : c);
    return s + "!";
}
}
namespace {
int hidden_counter = 0;
void bump() { ++hidden_counter; }
}
namespace geo = geometry;
int version() { return 1; }
int main() {
    geometry::shapes::Circle c{2};
    std::cout << c.area() << ' ' << geometry::circumference(c) << '\n';
    using geometry::shapes::Circle;
    Circle d{1};
    std::cout << geo::circumference(d) << ' ' << geo::version() << ' ' << geometry::v2::version() << ' ' << ::version() << '\n';
    std::cout << util::text::shout("hello") << '\n';
    {
        using namespace util::text;
        std::cout << shout("inner") << '\n';
    }
    bump();
    bump();
    std::cout << hidden_counter << '\n';
}
