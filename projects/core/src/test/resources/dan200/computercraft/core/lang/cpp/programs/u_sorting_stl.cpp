#include <iostream>
#include <vector>
#include <string>
#include <algorithm>
#include <functional>
struct Employee {
    std::string name;
    std::string dept;
    int salary;
};
int main() {
    std::vector<Employee> staff = {
        {"Ana", "eng", 120}, {"Raj", "ops", 90}, {"Li", "eng", 135}, {"Tom", "ops", 90},
        {"Eve", "eng", 120}, {"Sam", "hr", 70}, {"Kim", "hr", 85},
    };
    std::stable_sort(staff.begin(), staff.end(), [](const Employee& a, const Employee& b) { return a.salary > b.salary; });
    for (const auto& e : staff) std::cout << e.name << '(' << e.salary << ") ";
    std::cout << '\n';
    std::stable_sort(staff.begin(), staff.end(), [](const auto& a, const auto& b) { return a.dept < b.dept; });
    for (const auto& e : staff) std::cout << e.dept << ':' << e.name << ' ';
    std::cout << '\n';
    std::vector<int> v = {9, 4, 7, 1, 8, 2, 6, 3, 5};
    std::sort(v.begin(), v.end(), std::greater<int>());
    for (int x : v) std::cout << x;
    std::cout << '\n';
    std::partial_sort(v.begin(), v.begin() + 3, v.end());
    std::cout << v[0] << v[1] << v[2] << '\n';
    std::sort(v.begin(), v.end());
    std::cout << std::is_sorted(v.begin(), v.end()) << ' ' << *std::max_element(v.begin(), v.end()) << '\n';
    std::vector<std::string> words = {"banana", "Apple", "cherry", "apple", "Banana"};
    std::sort(words.begin(), words.end(), [](const std::string& a, const std::string& b) {
        std::string la = a, lb = b;
        std::transform(la.begin(), la.end(), la.begin(), ::tolower);
        std::transform(lb.begin(), lb.end(), lb.begin(), ::tolower);
        return la != lb ? la < lb : a < b;
    });
    for (const auto& w : words) std::cout << w << ' ';
    std::cout << '\n';
}
