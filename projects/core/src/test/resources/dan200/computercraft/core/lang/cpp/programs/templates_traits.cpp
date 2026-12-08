#include <iostream>
#include <type_traits>
#include <string>
#include <vector>
template <class T> std::string kind() {
    if constexpr (std::is_same_v<T, bool>) return "bool";
    else if constexpr (std::is_integral_v<T>) return std::is_signed_v<T> ? "signed" : "unsigned";
    else if constexpr (std::is_floating_point_v<T>) return "float";
    else if constexpr (std::is_pointer_v<T>) return "pointer";
    else if constexpr (std::is_class_v<T>) return "class";
    else return "other";
}
template <class T, class = std::enable_if_t<std::is_arithmetic_v<T>>> T twice(T x) { return x * 2; }
std::string twice(const std::string& s) { return s + s; }
struct Base {};
struct Derived : Base {};
int main() {
    std::cout << kind<int>() << " " << kind<unsigned>() << " " << kind<bool>() << " " << kind<double>() << " " << kind<int*>() << " " << kind<std::string>() << "\n";
    std::cout << twice(21) << " " << twice(1.5) << " " << twice(std::string("ab")) << "\n";
    std::cout << std::is_base_of_v<Base, Derived> << std::is_base_of_v<Derived, Base> << std::is_convertible_v<Derived*, Base*> << std::is_same_v<std::remove_const_t<const int>, int>
              << std::is_reference_v<int&> << std::is_const_v<const int> << "\n";
    std::cout << sizeof(std::conditional_t<true, char, double>) << sizeof(std::make_unsigned_t<int>) << std::is_same_v<std::decay_t<int[3]>, int*> << "\n";
    std::cout << std::is_default_constructible_v<std::vector<int>> << std::is_trivially_copyable_v<int> << std::is_trivially_copyable_v<std::string> << std::is_empty_v<Base> << "\n";
    return 0;
}
