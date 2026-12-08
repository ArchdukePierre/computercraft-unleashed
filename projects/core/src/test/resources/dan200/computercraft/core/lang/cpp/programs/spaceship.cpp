#include <compare>
#include <cstdio>
#include <string>
#include <vector>
#include <algorithm>

struct Point {
    int x, y;
    auto operator<=>(const Point&) const = default;
};

struct Version {
    int major, minor, patch;
    bool operator==(const Version&) const = default;
    std::strong_ordering operator<=>(const Version& o) const {
        if (auto c = major <=> o.major; c != 0) return c;
        if (auto c = minor <=> o.minor; c != 0) return c;
        return patch <=> o.patch;
    }
};

struct Named {
    std::string name;
    int rank;
    friend bool operator==(const Named&, const Named&) = default;
};

struct D {
    double v;
    auto operator<=>(const D&) const = default;
};

const char* str(std::strong_ordering o) {
    if (o == std::strong_ordering::less) return "less";
    if (o == std::strong_ordering::greater) return "greater";
    return "equal";
}

int main() {
    Point a{1, 2}, b{1, 3}, c{1, 2};
    printf("%d %d %d %d %d %d\n", a < b, a > b, a <= c, a >= b, a == c, a != b);
    printf("%s %s %s\n", str(a <=> b), str(b <=> a), str(a <=> c));
    std::vector<Point> pts = {{3, 1}, {1, 9}, {2, 2}, {1, 1}};
    std::sort(pts.begin(), pts.end());
    for (auto& p : pts) printf("(%d,%d) ", p.x, p.y);
    printf("\n");
    Version v1{1, 2, 3}, v2{1, 10, 0};
    printf("%d %d %d\n", v1 < v2, v1 == v2, v1 == Version{1, 2, 3});
    Named n1{"ann", 1}, n2{"ann", 1}, n3{"bob", 1};
    printf("%d %d\n", n1 == n2, n1 == n3);
    int i = 5;
    auto r = i <=> 7;
    printf("%d %d %d\n", r < 0, r == 0, 0 > r);
    D d1{1.5}, d2{0.0 / 0.0};
    auto pr = d1 <=> d2;
    printf("%d %d %d %d\n", pr < 0, pr > 0, pr == 0, pr == std::partial_ordering::unordered);
    printf("%d %d\n", std::is_lt(1 <=> 2), std::is_gteq(2 <=> 2));
    std::string s1 = "abc", s2 = "abd";
    printf("%d\n", s1 < s2);
    return 0;
}
