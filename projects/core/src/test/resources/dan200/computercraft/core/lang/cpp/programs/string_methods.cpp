#include <iostream>
#include <string>
int main() {
    std::string s = "The quick brown fox";
    std::cout << s.size() << " " << s.find("quick") << " " << s.find('z') << " " << (s.find('z') == std::string::npos) << "\n";
    std::cout << s.substr(4, 5) << "|" << s.substr(16) << "\n";
    s.replace(4, 5, "slow");
    std::cout << s << "\n";
    s.insert(0, ">> ");
    s.append(" jumps");
    s += '!';
    std::cout << s << "\n";
    s.erase(0, 3);
    std::cout << s << " " << s.front() << s.back() << "\n";
    std::string t = "abc";
    std::cout << t.compare("abd") << " " << (t < "abd") << " " << (t == "abc") << " " << t.rfind('c') << "\n";
    std::cout << std::to_string(42) << " " << std::to_string(-7) << " " << std::stoi("123") + 1 << " " << std::stod("2.5") * 2 << "\n";
    std::string upper;
    for (char c : t) upper += (char)(c - 32);
    std::cout << upper << " " << std::string(3, '*') << " " << t + "-" + upper << "\n";
    std::cout << s.find_first_of("aeiou") << " " << s.find_last_not_of("!") << " " << s.starts_with("slow") << s.ends_with("!") << "\n";
    return 0;
}
