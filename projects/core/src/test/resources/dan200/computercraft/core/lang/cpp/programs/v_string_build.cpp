#include <iostream>
#include <numeric>
#include <sstream>
#include <string>
#include <vector>
#include <algorithm>
static std::string join(const std::vector<std::string>& parts, const std::string& sep) {
    if (parts.empty()) return "";
    return std::accumulate(std::next(parts.begin()), parts.end(), parts[0],
                           [&](std::string acc, const std::string& s) { return std::move(acc) + sep + s; });
}
static std::vector<std::string> split(const std::string& s, char delim) {
    std::vector<std::string> out;
    std::string cur;
    for (char c : s) {
        if (c == delim) {
            out.push_back(cur);
            cur.clear();
        } else {
            cur += c;
        }
    }
    out.push_back(cur);
    return out;
}
int main() {
    auto parts = split("a,b,,c,", ',');
    std::cout << parts.size() << " [" << join(parts, "|") << "]\n";
    std::string s;
    for (int i = 0; i < 5; i++) s.append(std::to_string(i)).push_back(';');
    std::cout << s << ' ' << s.length() << '\n';
    std::string caesar = "Hello, World";
    std::transform(caesar.begin(), caesar.end(), caesar.begin(), [](char c) -> char {
        if (c >= 'a' && c <= 'z') return static_cast<char>('a' + (c - 'a' + 3) % 26);
        if (c >= 'A' && c <= 'Z') return static_cast<char>('A' + (c - 'A' + 3) % 26);
        return c;
    });
    std::cout << caesar << '\n';
    std::ostringstream os;
    for (int i = 1; i <= 3; i++) os << i << (i < 3 ? "-" : "");
    std::cout << os.str() << ' ' << std::string(3, 'z') + "!" << '\n';
    std::string text = "one two three two one";
    std::size_t count = 0;
    for (auto pos = text.find("two"); pos != std::string::npos; pos = text.find("two", pos + 1)) count++;
    std::cout << count << ' ' << text.replace(text.find("three"), 5, "3") << '\n';
}
