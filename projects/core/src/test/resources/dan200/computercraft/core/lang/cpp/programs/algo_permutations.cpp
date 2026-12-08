#include <algorithm>
#include <iostream>
#include <string>
#include <vector>
int main() {
    std::string s = "abc";
    do {
        std::cout << s << " ";
    } while (std::next_permutation(s.begin(), s.end()));
    std::cout << "\n";
    std::vector<int> v = {3, 2, 1};
    std::prev_permutation(v.begin(), v.end());
    for (int x : v) std::cout << x;
    std::cout << "\n";
    int count = 0;
    std::vector<int> w = {1, 2, 3, 4};
    do {
        count++;
    } while (std::next_permutation(w.begin(), w.end()));
    std::cout << count << "\n";
    std::string t = "hello world";
    std::cout << std::count(t.begin(), t.end(), 'o') << " " << (std::search(t.begin(), t.end(), s.begin(), s.begin() + 1) - t.begin()) << "\n";
    std::vector<int> a = {1, 2, 3, 4, 5}, b = {3, 4, 5, 6, 7}, out;
    std::set_intersection(a.begin(), a.end(), b.begin(), b.end(), std::back_inserter(out));
    for (int x : out) std::cout << x;
    out.clear();
    std::set_union(a.begin(), a.end(), b.begin(), b.end(), std::back_inserter(out));
    std::cout << " " << out.size();
    out.clear();
    std::set_difference(a.begin(), a.end(), b.begin(), b.end(), std::back_inserter(out));
    std::cout << " " << out[0] << out[1] << "\n";
    std::vector<int> merged(10);
    std::merge(a.begin(), a.end(), b.begin(), b.end(), merged.begin());
    for (int x : merged) std::cout << x;
    std::cout << "\n";
    return 0;
}
