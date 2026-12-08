#include <iostream>
#include <deque>
#include <list>
#include <forward_list>
#include <stack>
#include <queue>
#include <string>
#include <vector>

struct Task {
    int pri;
    std::string name;
    bool operator<(const Task& o) const { return pri < o.pri; }
};

int main() {
    std::deque<int> d;
    for (int i = 0; i < 300; i++) {
        if (i % 2) d.push_back(i);
        else d.push_front(i);
    }
    std::cout << d.size() << " " << d.front() << " " << d.back() << " " << d[150] << " " << d.at(7) << "\n";
    long s = 0;
    for (int x : d) s += x;
    std::cout << s << "\n";
    while (d.size() > 5) {
        d.pop_front();
        d.pop_back();
    }
    for (auto it = d.begin(); it != d.end(); ++it) std::cout << *it << " ";
    std::cout << "\n";
    d.insert(d.begin() + 2, 1000);
    d.erase(d.begin());
    for (int x : d) std::cout << x << " ";
    std::cout << "| " << (d.end() - d.begin()) << "\n";
    try {
        d.at(99);
    } catch (const std::out_of_range& e) {
        std::cout << e.what() << "\n";
    }
    std::list<std::string> l = {"pear", "apple", "fig", "kiwi", "apple"};
    l.push_front("zucchini");
    l.sort();
    for (auto& x : l) std::cout << x << " ";
    std::cout << "\n";
    l.unique();
    l.remove("fig");
    l.reverse();
    for (auto& x : l) std::cout << x << " ";
    std::cout << l.size() << "\n";
    std::list<int> a = {1, 4, 9}, b = {2, 3, 10};
    a.merge(b);
    for (int x : a) std::cout << x << " ";
    std::cout << b.size() << "\n";
    auto it = a.begin();
    std::advance(it, 2);
    a.splice(a.begin(), a, it);
    for (int x : a) std::cout << x << " ";
    std::cout << "\n";
    std::forward_list<int> f = {5, 3, 8, 1};
    f.push_front(9);
    f.sort();
    for (int x : f) std::cout << x << " ";
    f.reverse();
    f.remove_if([](int x) { return x % 2 == 0; });
    for (int x : f) std::cout << x << " ";
    std::cout << "\n";
    std::stack<int> st;
    for (int i = 1; i <= 5; i++) st.push(i * i);
    while (!st.empty()) {
        std::cout << st.top() << " ";
        st.pop();
    }
    std::cout << "\n";
    std::queue<std::string> q;
    q.push("a");
    q.push("b");
    q.emplace("c");
    std::cout << q.front() << q.back() << q.size() << "\n";
    q.pop();
    std::cout << q.front() << "\n";
    std::priority_queue<int> pq;
    for (int x : {5, 1, 8, 3, 9, 2}) pq.push(x);
    while (!pq.empty()) {
        std::cout << pq.top() << " ";
        pq.pop();
    }
    std::cout << "\n";
    std::priority_queue<int, std::vector<int>, std::greater<int>> mn;
    for (int x : {5, 1, 8, 3, 9, 2}) mn.push(x);
    while (!mn.empty()) {
        std::cout << mn.top() << " ";
        mn.pop();
    }
    std::cout << "\n";
    std::priority_queue<Task> tasks;
    tasks.push({2, "write"});
    tasks.push({5, "test"});
    tasks.push({1, "sleep"});
    while (!tasks.empty()) {
        std::cout << tasks.top().name << " ";
        tasks.pop();
    }
    std::cout << "\n";
    return 0;
}
