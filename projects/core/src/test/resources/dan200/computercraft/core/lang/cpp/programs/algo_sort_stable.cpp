#include <algorithm>
#include <iostream>
#include <string>
#include <vector>
struct Person {
    std::string name;
    int age;
};
int main() {
    std::vector<Person> people = {{"ann", 30}, {"bob", 25}, {"cat", 30}, {"dan", 25}, {"eve", 35}, {"fay", 30}};
    std::stable_sort(people.begin(), people.end(), [](const Person& a, const Person& b) { return a.age < b.age; });
    for (auto& p : people) std::cout << p.name << p.age << " ";
    std::cout << "\n";
    std::sort(people.begin(), people.end(), [](const Person& a, const Person& b) { return a.name > b.name; });
    for (auto& p : people) std::cout << p.name << " ";
    std::cout << "\n";
    std::vector<int> v = {5, 9, 1, 7, 3, 8, 2, 6, 4, 0};
    std::partial_sort(v.begin(), v.begin() + 3, v.end());
    std::cout << v[0] << v[1] << v[2] << "\n";
    std::nth_element(v.begin(), v.begin() + 5, v.end());
    std::cout << v[5] << "\n";
    auto p = std::partition(v.begin(), v.end(), [](int x) { return x % 2 == 0; });
    std::cout << (p - v.begin()) << " " << std::is_partitioned(v.begin(), v.end(), [](int x) { return x % 2 == 0; }) << "\n";
    std::sort(v.begin(), v.end(), std::greater<int>());
    std::cout << std::is_sorted(v.begin(), v.end(), std::greater<int>()) << " " << v.front() << v.back() << "\n";
    std::vector<std::string> words = {"pear", "fig", "apple", "kiwi", "banana"};
    std::sort(words.begin(), words.end(), [](const std::string& a, const std::string& b) {
        return a.size() != b.size() ? a.size() < b.size() : a < b;
    });
    for (auto& w : words) std::cout << w << " ";
    std::cout << "\n";
    return 0;
}
