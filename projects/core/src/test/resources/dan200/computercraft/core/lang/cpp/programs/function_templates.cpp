#include <iostream>
#include <string>
template <class T> T biggest(T a, T b) { return a > b ? a : b; }
template <> const char* biggest<const char*>(const char* a, const char* b) { return std::string(a) > std::string(b) ? a : b; }
template <class T, class U> auto add(T a, U b) -> decltype(a + b) { return a + b; }
template <class T> void show(T x) { std::cout << "generic " << x << "\n"; }
void show(int x) { std::cout << "int " << x << "\n"; }
template <class T> void show(T* p) { std::cout << "pointer " << *p << "\n"; }
template <class T, int N> int length(T (&)[N]) { return N; }
template <class T = int> T zero() { return T(); }
int main() {
    std::cout << biggest(3, 7) << " " << biggest(2.5, 1.5) << " " << biggest<std::string>("pear", "apple") << " " << biggest("ant", "bee") << "\n";
    std::cout << add(1, 2.5) << " " << add(std::string("a"), "b") << "\n";
    int v = 5;
    show(v);
    show(2.5);
    show(&v);
    show<int>(7);
    double arr[4] = {};
    std::cout << length(arr) << " " << zero() << " " << zero<double>() << "\n";
    return 0;
}
