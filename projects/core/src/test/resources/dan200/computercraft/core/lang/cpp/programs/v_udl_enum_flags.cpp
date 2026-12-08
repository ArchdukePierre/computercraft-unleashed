#include <iostream>
#include <string>
constexpr unsigned long long operator""_kb(unsigned long long v) { return v * 1024; }
constexpr long double operator""_deg(long double v) { return v * 3.14159265358979L / 180; }
std::string operator""_shout(const char* s, std::size_t n) { return std::string(s, n) + "!"; }
enum class Perm : unsigned { None = 0, Read = 1, Write = 2, Exec = 4 };
constexpr Perm operator|(Perm a, Perm b) { return Perm(unsigned(a) | unsigned(b)); }
constexpr Perm operator&(Perm a, Perm b) { return Perm(unsigned(a) & unsigned(b)); }
constexpr bool any(Perm p) { return p != Perm::None; }
int main() {
    std::cout << 4_kb << ' ' << static_cast<double>(180.0_deg) << ' ' << "hey"_shout << '\n';
    Perm p = Perm::Read | Perm::Exec;
    std::cout << unsigned(p) << ' ' << any(p & Perm::Write) << any(p & Perm::Exec) << '\n';
    using namespace std::string_literals;
    auto s = "abc"s + "def";
    std::cout << s << ' ' << s.size() << '\n';
}
