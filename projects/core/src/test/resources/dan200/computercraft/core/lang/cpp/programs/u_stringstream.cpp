#include <iostream>
#include <sstream>
#include <string>
#include <vector>
#include <iomanip>
int main() {
    std::istringstream in("10 20 abc 30 4.5 end");
    int x;
    std::vector<int> nums;
    while (true) {
        if (in >> x) {
            nums.push_back(x);
        } else if (in.eof()) {
            break;
        } else {
            in.clear();
            std::string skip;
            in >> skip;
            std::cout << "skipped " << skip << '\n';
        }
    }
    for (int n : nums) std::cout << n << ' ';
    std::cout << '\n';
    std::stringstream ss;
    ss << "pi=" << std::fixed << std::setprecision(2) << 3.14159 << ";e=" << 2.71828;
    std::cout << ss.str() << '\n';
    std::string line = "name:Ada;age:36;lang:C++";
    std::istringstream fields(line);
    std::string field;
    while (std::getline(fields, field, ';')) {
        auto colon = field.find(':');
        std::cout << '[' << field.substr(0, colon) << "]=[" << field.substr(colon + 1) << "] ";
    }
    std::cout << '\n';
    std::ostringstream os;
    os << std::setw(4) << 7 << std::hex << 255 << std::dec << ' ' << true << ' ' << 'c';
    std::cout << '"' << os.str() << "\" " << os.str().size() << '\n';
    std::istringstream lines("first line\nsecond line\n\nfourth");
    int n = 0;
    for (std::string l; std::getline(lines, l);) std::cout << ++n << ":" << l << '|';
    std::cout << '\n';
    double d;
    std::istringstream bad("3.5x");
    bad >> d;
    char rest;
    bad >> rest;
    std::cout << d << ' ' << rest << ' ' << bad.good() << '\n';
}
