#include <sstream>
#include <cstdio>
int main() {
    std::istringstream is("10 20");
    int a = -1;
    is >> a;
    printf("a=%d state=%u\n", a, is.rdstate());
    int b = 0;
    is >> b;
    printf("b=%d eof=%d\n", b, (int)is.eof());
    is >> b;
    printf("fail=%d b=%d\n", (int)is.fail(), b);
    return 0;
}
