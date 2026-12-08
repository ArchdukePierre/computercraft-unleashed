#include <iostream>
#include <sstream>
#include <string>
#include <vector>
int main() {
    std::stringstream ss;
    ss << "x=" << 10 << ", y=" << 2.5;
    std::cout << ss.str() << "\n";
    std::istringstream in("10 20 30 forty 50");
    int a;
    std::vector<int> nums;
    while (in >> a) nums.push_back(a);
    std::cout << nums.size() << " " << in.fail() << "\n";
    in.clear();
    std::string word;
    in >> word;
    std::cout << word << "\n";
    std::istringstream lines("first line\nsecond line\nthird");
    std::string line;
    int count = 0;
    while (std::getline(lines, line)) std::cout << ++count << ":" << line << "\n";
    std::istringstream csv("a,b,,c");
    std::string field;
    while (std::getline(csv, field, ',')) std::cout << "[" << field << "]";
    std::cout << "\n";
    std::ostringstream os;
    os << std::hex << 48879;
    std::cout << os.str() << "\n";
    return 0;
}
