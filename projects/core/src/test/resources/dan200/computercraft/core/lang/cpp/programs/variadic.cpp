#include <iostream>
#include <string>
void print() { std::cout << "\n"; }
template <class T, class... Rest> void print(const T& first, const Rest&... rest) {
    std::cout << first;
    if (sizeof...(rest) > 0) std::cout << ", ";
    print(rest...);
}
template <class... T> auto sum(T... xs) { return (xs + ... + 0); }
template <class... T> bool all(T... xs) { return (... && xs); }
template <class... T> int count(T...) { return sizeof...(T); }
template <class F, class... A> auto call(F f, A... a) { return f(a...); }
template <class... T> void each(T... xs) { ((std::cout << "[" << xs << "]"), ...); std::cout << "\n"; }
int main() {
    print(1, "two", 3.5, std::string("four"), 'c');
    std::cout << sum(1, 2, 3, 4) << " " << sum(1.5, 2) << " " << sum() << "\n";
    std::cout << all(true, 1, 2) << all(true, 0) << " " << count() << count(1, 'a', "b") << "\n";
    std::cout << call([](int a, int b) { return a * b; }, 6, 7) << "\n";
    each(1, 2.5, "x");
    return 0;
}
