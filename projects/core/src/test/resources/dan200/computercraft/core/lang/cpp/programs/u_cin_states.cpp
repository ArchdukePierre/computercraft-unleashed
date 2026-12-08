#include <iostream>
#include <string>
int main() {
    int a, b;
    std::cin >> a >> b;
    std::cout << "sum " << a + b << '\n';
    std::string word;
    std::cin >> word;
    std::cout << "word " << word << '\n';
    std::string rest;
    std::getline(std::cin, rest);
    std::cout << "rest [" << rest << "]\n";
    std::string line;
    std::getline(std::cin, line);
    std::cout << "line [" << line << "]\n";
    int bad;
    if (!(std::cin >> bad)) {
        std::cout << "failed " << std::cin.fail() << ' ' << std::cin.eof() << '\n';
        std::cin.clear();
        std::string junk;
        std::cin >> junk;
        std::cout << "junk " << junk << '\n';
    }
    double d;
    char c;
    std::cin >> d >> c;
    std::cout << d << ' ' << c << '\n';
    int count = 0, x;
    while (std::cin >> x) count += x;
    std::cout << "total " << count << ' ' << std::cin.eof() << '\n';
}
