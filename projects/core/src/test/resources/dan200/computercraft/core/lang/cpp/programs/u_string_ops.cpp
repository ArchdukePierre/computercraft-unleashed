#include <iostream>
#include <string>
#include <algorithm>
#include <cctype>
int main() {
    std::string s = "The quick brown fox jumps over the lazy dog";
    std::cout << s.size() << ' ' << s.find("fox") << ' ' << s.rfind("o") << ' ' << (s.find("cat") == std::string::npos) << '\n';
    std::cout << s.substr(4, 5) << '|' << s.substr(40) << '|' << s.find_first_of("aeiou") << ' ' << s.find_last_not_of("dog") << '\n';
    std::string t = s;
    t.replace(t.find("quick"), 5, "slow");
    t.insert(0, ">> ");
    t.erase(t.size() - 4);
    std::cout << t << '\n';
    std::string up = s;
    std::transform(up.begin(), up.end(), up.begin(), [](unsigned char c) { return std::toupper(c); });
    std::cout << up << '\n';
    std::string no_spaces = s;
    no_spaces.erase(std::remove(no_spaces.begin(), no_spaces.end(), ' '), no_spaces.end());
    std::cout << no_spaces << ' ' << no_spaces.length() << '\n';
    std::string rev(s.rbegin(), s.rend());
    std::cout << rev.substr(0, 9) << '\n';
    std::cout << std::count(s.begin(), s.end(), 'o') << ' ' << s.compare("The") << ' ' << s.compare(0, 3, "The") << '\n';
    std::string a = "abc", b = "abd";
    std::cout << (a < b) << (a == "abc") << (a + b) << ' ' << a.append(3, '!') << ' ' << a.back() << a.front() << '\n';
    std::string num = std::to_string(42) + "/" + std::to_string(-7) + "/" + std::to_string(2.5);
    std::cout << num << ' ' << std::stoi("123abc") << ' ' << std::stod("6.02e23") << ' ' << std::stol("-99") << '\n';
    std::string padded = "7";
    padded.insert(padded.begin(), 3 - padded.size(), '0');
    std::cout << padded << ' ' << std::string(5, '-') << ' ' << s.starts_with("The") << s.ends_with("cat") << '\n';
    std::string trimmed = "   spaced out   ";
    trimmed.erase(0, trimmed.find_first_not_of(' '));
    trimmed.erase(trimmed.find_last_not_of(' ') + 1);
    std::cout << '[' << trimmed << "]\n";
}
