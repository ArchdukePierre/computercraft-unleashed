#include <iostream>
#include <string>
#include <type_traits>
#include <vector>
template <typename T, typename Alloc = std::allocator<T>>
class Ring {
public:
    explicit Ring(std::size_t n) : data_(n), head_(0), size_(0) {}
    void push(const T& v) {
        data_[(head_ + size_) % data_.size()] = v;
        if (size_ < data_.size()) ++size_;
        else head_ = (head_ + 1) % data_.size();
    }
    template <typename F>
    void each(F f) const {
        for (std::size_t i = 0; i < size_; i++) f(data_[(head_ + i) % data_.size()]);
    }
    std::size_t size() const { return size_; }
    static constexpr const char* kind = "ring";
private:
    std::vector<T, Alloc> data_;
    std::size_t head_, size_;
};
template <typename T>
std::string describe(const T& v) {
    if constexpr (std::is_integral_v<T>) return "int:" + std::to_string(v);
    else if constexpr (std::is_floating_point_v<T>) return "float:" + std::to_string(v);
    else return "other:" + std::string(v);
}
template <typename T>
struct Counter {
    static int created;
    Counter() { ++created; }
};
template <typename T>
int Counter<T>::created = 0;
template <typename... Ts>
struct TypeList {
    static constexpr std::size_t size = sizeof...(Ts);
};
int main() {
    Ring<int> r(3);
    for (int i = 1; i <= 5; i++) r.push(i * 10);
    r.each([](int x) { std::cout << x << ' '; });
    std::cout << r.size() << ' ' << Ring<int>::kind << '\n';
    std::cout << describe(42) << ' ' << describe(2.5) << ' ' << describe("text") << '\n';
    Counter<int> a, b;
    Counter<double> c;
    std::cout << Counter<int>::created << Counter<double>::created << Counter<char>::created << '\n';
    std::cout << TypeList<int, char, double>::size << TypeList<>::size << '\n';
    std::pair p(1, 2.5);
    std::vector v{1, 2, 3};
    std::cout << p.first + p.second << ' ' << v.size() << '\n';
}
