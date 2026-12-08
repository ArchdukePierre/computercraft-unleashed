#include <cstdio>
#include <cstdint>
enum class Color : uint8_t { Red = 1, Green = 2, Blue = 4 };
enum class Dir { North, East, South, West };
enum Legacy { A, B = 5, C };
Color operator|(Color a, Color b) { return Color(uint8_t(a) | uint8_t(b)); }
const char* name(Dir d) {
    switch (d) {
        case Dir::North: return "N";
        case Dir::East: return "E";
        case Dir::South: return "S";
        case Dir::West: return "W";
    }
    return "?";
}
Dir turn(Dir d) { return Dir((int(d) + 1) % 4); }
int main() {
    Color c = Color::Red | Color::Blue;
    printf("%d %zu\n", (int)c, sizeof(Color));
    Dir d = Dir::West;
    for (int i = 0; i < 5; i++) {
        printf("%s ", name(d));
        d = turn(d);
    }
    printf("\n%d %d %d %d\n", A, B, C, A + C);
    printf("%d\n", Dir::South > Dir::North);
    using enum Dir;
    printf("%s\n", name(East));
    return 0;
}
