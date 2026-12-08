#include <iostream>
#include <queue>
#include <string>
#include <vector>
struct Task {
    int priority;
    std::string name;
    bool operator<(const Task& o) const { return priority < o.priority; }
};
struct ByName {
    bool operator()(const Task& a, const Task& b) const { return a.name > b.name; }
};
int main() {
    std::priority_queue<Task> pq;
    pq.push({3, "write"});
    pq.push({9, "deploy"});
    pq.push({1, "rest"});
    pq.push({5, "test"});
    while (!pq.empty()) {
        std::cout << pq.top().priority << ':' << pq.top().name << ' ';
        pq.pop();
    }
    std::cout << '\n';
    std::priority_queue<Task, std::vector<Task>, ByName> byname;
    for (auto t : {Task{1, "delta"}, Task{2, "alpha"}, Task{3, "charlie"}, Task{4, "bravo"}}) byname.push(t);
    while (!byname.empty()) {
        std::cout << byname.top().name << ' ';
        byname.pop();
    }
    std::cout << '\n';
    auto cmp = [](int a, int b) { return (a % 10) > (b % 10); };
    std::priority_queue<int, std::vector<int>, decltype(cmp)> lastdigit(cmp);
    for (int x : {41, 17, 93, 25, 60}) lastdigit.push(x);
    while (!lastdigit.empty()) {
        std::cout << lastdigit.top() << ' ';
        lastdigit.pop();
    }
    std::cout << '\n';
}
