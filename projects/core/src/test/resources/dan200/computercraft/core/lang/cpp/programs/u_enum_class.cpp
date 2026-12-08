#include <iostream>
#include <cstdint>
#include <string>
enum class Color : std::uint8_t { Red = 1, Green = 2, Blue = 4 };
enum class Level { Low, Medium, High };
enum Legacy { A = 10, B, C };
constexpr Color operator|(Color a, Color b) { return static_cast<Color>(static_cast<std::uint8_t>(a) | static_cast<std::uint8_t>(b)); }
constexpr bool has(Color set, Color c) { return (static_cast<std::uint8_t>(set) & static_cast<std::uint8_t>(c)) != 0; }
static std::string name(Level l) {
    switch (l) {
    case Level::Low: return "low";
    case Level::Medium: return "medium";
    case Level::High: return "high";
    }
    return "?";
}
int main() {
    Color mix = Color::Red | Color::Blue;
    std::cout << static_cast<int>(mix) << ' ' << has(mix, Color::Blue) << has(mix, Color::Green) << ' ' << sizeof(Color) << '\n';
    for (int i = 0; i < 3; i++) std::cout << name(static_cast<Level>(i)) << ' ';
    std::cout << '\n';
    Level l = Level::High;
    std::cout << (l > Level::Low) << ' ' << static_cast<int>(l) << '\n';
    int legacy = B + C;
    std::cout << legacy << ' ' << A << '\n';
    using enum Level;
    std::cout << name(Medium) << '\n';
}
