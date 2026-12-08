#include <iostream>
#include <sstream>
#include <iomanip>
#include <string>
#include <vector>
int main() {
    std::istringstream in("ff 1A 0x10 17 -5");
    int a, b, c, d, e;
    in >> std::hex >> a >> b >> c >> std::oct >> d >> std::dec >> e;
    std::cout << a << ' ' << b << ' ' << c << ' ' << d << ' ' << e << '\n';
    std::istringstream words("alpha  beta\tgamma\n delta");
    std::vector<std::string> ws;
    for (std::string w; words >> w;) ws.push_back(w);
    std::cout << ws.size() << ' ' << ws.back() << '\n';
    std::istringstream chars("a b");
    char x, y, z;
    chars >> x >> y;
    std::cout << x << y << ' ' << chars.eof() << '\n';
    std::istringstream nows("a b");
    nows >> std::noskipws >> x >> y >> z;
    std::cout << '[' << x << y << z << "]\n";
    std::istringstream nums("3.25 1e3 -0.5 nan?");
    double p, q, r;
    nums >> p >> q >> r;
    std::cout << p + q + r << ' ' << nums.good() << '\n';
    std::ostringstream out;
    out << std::setw(6) << std::setfill('.') << std::left << "ab" << '|' << std::right << std::setw(4) << 7;
    std::cout << out.str() << '\n';
    std::string line = "  padded line  ";
    std::istringstream ls(line);
    std::string first;
    ls >> std::ws;
    std::getline(ls, first);
    std::cout << '[' << first << "]\n";
}
