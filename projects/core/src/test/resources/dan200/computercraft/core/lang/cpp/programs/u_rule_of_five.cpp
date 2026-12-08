#include <iostream>
#include <cstring>
#include <utility>
class Buffer {
public:
    explicit Buffer(const char* s) : size_(std::strlen(s)), data_(new char[size_ + 1]) {
        std::memcpy(data_, s, size_ + 1);
        std::cout << "construct " << data_ << '\n';
    }
    Buffer(const Buffer& o) : size_(o.size_), data_(new char[o.size_ + 1]) {
        std::memcpy(data_, o.data_, size_ + 1);
        std::cout << "copy " << data_ << '\n';
    }
    Buffer(Buffer&& o) noexcept : size_(std::exchange(o.size_, 0)), data_(std::exchange(o.data_, nullptr)) {
        std::cout << "move " << data_ << '\n';
    }
    Buffer& operator=(const Buffer& o) {
        std::cout << "copy-assign " << o.data_ << '\n';
        if (this != &o) {
            Buffer tmp(o);
            swap(tmp);
        }
        return *this;
    }
    Buffer& operator=(Buffer&& o) noexcept {
        std::cout << "move-assign " << (o.data_ ? o.data_ : "null") << '\n';
        Buffer tmp(std::move(o));
        swap(tmp);
        return *this;
    }
    ~Buffer() {
        std::cout << "destroy " << (data_ ? data_ : "(empty)") << '\n';
        delete[] data_;
    }
    void swap(Buffer& o) noexcept {
        std::swap(size_, o.size_);
        std::swap(data_, o.data_);
    }
    std::size_t size() const { return size_; }
    const char* c_str() const { return data_ ? data_ : ""; }
private:
    std::size_t size_;
    char* data_;
};
int main() {
    Buffer a("alpha");
    Buffer b = a;
    Buffer c(std::move(a));
    std::cout << "a=" << a.size() << " b=" << b.c_str() << " c=" << c.c_str() << '\n';
    Buffer d("delta");
    d = b;
    d = Buffer("echo");
    b = std::move(c);
    std::cout << "b=" << b.c_str() << " c=" << c.size() << " d=" << d.c_str() << '\n';
}
