#include <iostream>
#include <string>
#include <vector>
#include <stdexcept>
template <typename T>
class Stack {
public:
    void push(const T& v) { items_.push_back(v); }
    T pop() {
        if (items_.empty()) throw std::out_of_range("pop from empty stack");
        T v = items_.back();
        items_.pop_back();
        return v;
    }
    bool empty() const { return items_.empty(); }
    std::size_t size() const { return items_.size(); }
private:
    std::vector<T> items_;
};
template <typename T>
const T& largest(const T& a, const T& b) { return a < b ? b : a; }
template <typename T, typename U>
auto multiply(T a, U b) -> decltype(a * b) { return a * b; }
template <typename T>
struct TypeName { static const char* get() { return "unknown"; } };
template <>
struct TypeName<int> { static const char* get() { return "int"; } };
template <>
struct TypeName<double> { static const char* get() { return "double"; } };
template <typename T>
struct TypeName<T*> { static std::string get() { return std::string(TypeName<T>::get()) + "*"; } };
template <int N>
struct Factorial { static constexpr long long value = N * Factorial<N - 1>::value; };
template <>
struct Factorial<0> { static constexpr long long value = 1; };
template <typename T, std::size_t N>
constexpr std::size_t count_of(const T (&)[N]) { return N; }
int main() {
    Stack<std::string> s;
    for (const char* w : {"one", "two", "three"}) s.push(w);
    while (!s.empty()) std::cout << s.pop() << ' ';
    std::cout << '\n';
    try {
        s.pop();
    } catch (const std::out_of_range& e) {
        std::cout << e.what() << '\n';
    }
    std::cout << largest(3, 7) << ' ' << largest(std::string("pear"), std::string("apple")) << ' ' << largest(2.5, -1.0) << '\n';
    std::cout << multiply(3, 2.5) << ' ' << multiply(4, 5) << '\n';
    std::cout << TypeName<int>::get() << ' ' << TypeName<double*>::get() << ' ' << TypeName<int**>::get() << ' ' << TypeName<char>::get() << '\n';
    std::cout << Factorial<10>::value << ' ' << Factorial<20>::value << '\n';
    int arr[7] = {};
    static_assert(count_of(arr) == 7, "count");
    std::cout << count_of(arr) << '\n';
}
