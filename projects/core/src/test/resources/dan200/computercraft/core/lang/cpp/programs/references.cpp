#include <iostream>
#include <string>
#include <utility>
void inc(int& x) { ++x; }
int& pick(int& a, int& b, bool first) { return first ? a : b; }
std::string describe(const std::string&) { return "lvalue"; }
std::string describe(std::string&&) { return "rvalue"; }
template <class T> std::string relay(T&& t) { return describe(std::forward<T>(t)); }
struct Holder {
    int& ref;
    explicit Holder(int& r) : ref(r) {}
};
int main() {
    int a = 1, b = 2;
    inc(a);
    pick(a, b, false) = 20;
    int& r = a;
    r *= 10;
    std::cout << a << " " << b << "\n";
    std::string s = "x";
    std::cout << describe(s) << " " << describe(std::string("y")) << " " << relay(s) << " " << relay(std::string("z")) << " " << relay(std::move(s)) << "\n";
    const int& cr = 5 + 4;
    std::cout << cr << "\n";
    Holder h(b);
    h.ref = 99;
    std::cout << b << "\n";
    int arr[3] = {1, 2, 3};
    int (&ar)[3] = arr;
    ar[1] = 7;
    for (int& x : arr) x *= 2;
    std::cout << arr[0] << arr[1] << arr[2] << "\n";
    return 0;
}
