#include <iostream>
#include <deque>
#include <list>
#include <forward_list>
#include <array>
#include <stack>
#include <queue>
template <typename C>
void show(const C& c) {
    for (const auto& x : c) std::cout << x << ' ';
    std::cout << '\n';
}
int main() {
    std::deque<int> dq = {3, 4};
    dq.push_front(2);
    dq.push_front(1);
    dq.push_back(5);
    show(dq);
    dq.pop_front();
    dq.pop_back();
    std::cout << dq.front() << dq.back() << dq[1] << ' ' << dq.size() << '\n';
    std::list<int> lst = {5, 1, 4, 2, 3};
    lst.sort();
    show(lst);
    lst.remove_if([](int x) { return x % 2 == 0; });
    lst.push_front(0);
    auto it = lst.begin();
    std::advance(it, 2);
    lst.insert(it, 9);
    show(lst);
    lst.reverse();
    show(lst);
    std::list<int> other = {7, 8};
    lst.splice(lst.end(), other);
    std::cout << lst.size() << ' ' << other.size() << '\n';
    lst.unique();
    std::forward_list<int> fl = {3, 1, 2};
    fl.push_front(4);
    fl.sort();
    show(fl);
    std::array<int, 5> arr = {5, 4, 3, 2, 1};
    std::cout << arr.size() << ' ' << arr.front() << arr.back() << ' ' << arr.at(2) << '\n';
    arr.fill(7);
    show(arr);
    std::stack<int> st;
    for (int i = 1; i <= 4; i++) st.push(i * i);
    while (!st.empty()) { std::cout << st.top() << ' '; st.pop(); }
    std::cout << '\n';
    std::queue<std::string> q;
    q.push("first");
    q.push("second");
    q.push("third");
    std::cout << q.front() << ' ' << q.back() << ' ' << q.size() << '\n';
    q.pop();
    std::cout << q.front() << '\n';
}
