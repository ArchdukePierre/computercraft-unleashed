#include <iostream>
#include <iomanip>
#include <sstream>
#include <string>
int main() {
    std::cout << "Hello, world!" << std::endl;
    int x = 42; double d = 3.14159265; char c = 'Z'; bool b = true;
    std::cout << x << ' ' << d << ' ' << c << ' ' << b << '\n';
    std::cout << std::boolalpha << b << " " << std::fixed << std::setprecision(2) << d << std::endl;
    std::cout << std::setw(8) << 42 << "|" << std::left << std::setw(6) << "ab" << "|" << std::endl;
    std::cout << std::hex << 255 << " " << std::showbase << 255 << std::dec << " " << -17 << std::endl;
    std::cout << std::scientific << 12345.678 << std::endl;
    std::cout.unsetf(std::ios::floatfield);
    std::cout << 1e20 << " " << 0.1 << " " << 100.0 << " " << 1.0/3 << std::endl;
    std::string s = "abc";
    std::cout << s << " " << s.size() << std::endl;
    std::ostringstream os;
    os << "x=" << x << ", d=" << std::setprecision(3) << d;
    std::cout << os.str() << std::endl;
    std::istringstream is("10 20 hello 2.5");
    int a, bb; std::string w; double dd;
    is >> a >> bb >> w >> dd;
    std::cout << a + bb << " " << w << " " << dd * 2 << std::endl;
    std::stringstream ss;
    ss << 7 << ' ' << 8;
    int p, q; ss >> p >> q;
    std::cout << p * q << std::endl;
    std::cerr << "to stderr" << std::endl;
    return 0;
}
