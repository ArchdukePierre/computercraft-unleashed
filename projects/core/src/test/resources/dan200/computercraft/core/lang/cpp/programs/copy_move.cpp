#include <cstdio>
#include <utility>
#include <cstring>
class Buffer {
    char* data;
    size_t len;
public:
    explicit Buffer(const char* s) : data(new char[strlen(s) + 1]), len(strlen(s)) {
        strcpy(data, s);
        printf("ctor %s\n", data);
    }
    Buffer(const Buffer& o) : data(new char[o.len + 1]), len(o.len) {
        strcpy(data, o.data);
        printf("copy %s\n", data);
    }
    Buffer(Buffer&& o) noexcept : data(o.data), len(o.len) {
        o.data = nullptr;
        o.len = 0;
        printf("move %s\n", data);
    }
    Buffer& operator=(const Buffer& o) {
        if (this != &o) {
            Buffer tmp(o);
            std::swap(data, tmp.data);
            std::swap(len, tmp.len);
        }
        printf("copy-assign %s\n", data);
        return *this;
    }
    Buffer& operator=(Buffer&& o) noexcept {
        std::swap(data, o.data);
        std::swap(len, o.len);
        printf("move-assign %s\n", data);
        return *this;
    }
    ~Buffer() {
        printf("dtor %s\n", data ? data : "(empty)");
        delete[] data;
    }
    const char* str() const { return data ? data : ""; }
};
Buffer make(const char* s) { return Buffer(s); }
int main() {
    Buffer a("alpha");
    Buffer b = a;
    Buffer c = std::move(a);
    printf("a='%s' b='%s' c='%s'\n", a.str(), b.str(), c.str());
    Buffer d = make("delta");
    d = b;
    d = make("echo");
    printf("d='%s'\n", d.str());
    return 0;
}
