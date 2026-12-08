#include <cstdio>
#include <string>
int main() {
    std::string a = "hello";
    std::string b(" world");
    std::string c = a + b;
    printf("%s %zu %zu\n", c.c_str(), c.size(), c.capacity());
    c += "!!!";
    c.push_back('?');
    printf("%s %zu\n", c.c_str(), c.capacity());
    printf("find=%zu rfind=%zu sub=%s\n", c.find("wor"), c.rfind('l'), c.substr(6, 5).c_str());
    std::string d = c;
    d[0] = 'H';
    printf("%s %s %d %d\n", c.c_str(), d.c_str(), c == d, c < d);
    std::string e;
    for (int i = 0; i < 20; i++) { e += char('a' + i); }
    printf("%s %zu %zu\n", e.c_str(), e.size(), e.capacity());
    printf("%s %d\n", std::to_string(42).c_str(), std::stoi("123") + 1);
    std::string f = std::move(e);
    printf("[%s] [%s]\n", e.c_str(), f.c_str());
    for (char ch : std::string("abc")) printf("%c-", ch);
    printf("\n");
    return 0;
}
