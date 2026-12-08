#include <cstdio>
namespace geo {
const double pi = 3.14;
namespace shapes {
double circle(double r) { return pi * r * r; }
}
inline namespace v2 {
int version() { return 2; }
}
namespace v1 {
int version() { return 1; }
}
}
namespace {
int hidden() { return 42; }
}
namespace alias = geo::shapes;
namespace geo {
double square(double s) { return s * s; }
}
int value = 1;
namespace inner {
int value = 2;
int both() { return value * 10 + ::value; }
}
int main() {
    printf("%.2f %.2f %d %d %d\n", geo::shapes::circle(1), alias::circle(2), geo::version(), geo::v1::version(), hidden());
    using namespace geo;
    printf("%.1f %d\n", square(3), inner::both());
    using geo::shapes::circle;
    printf("%.2f\n", circle(1));
    return 0;
}
