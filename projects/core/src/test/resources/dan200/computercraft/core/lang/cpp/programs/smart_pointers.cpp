#include <iostream>
#include <memory>
#include <vector>
struct Node {
    int v;
    explicit Node(int x) : v(x) { std::cout << "make " << v << "\n"; }
    ~Node() { std::cout << "free " << v << "\n"; }
};
std::unique_ptr<Node> create(int v) { return std::make_unique<Node>(v); }
int main() {
    {
        auto a = create(1);
        auto b = std::move(a);
        std::cout << (a == nullptr) << " " << b->v << "\n";
        b.reset(new Node(2));
        Node* raw = b.release();
        std::cout << raw->v << "\n";
        delete raw;
    }
    std::shared_ptr<Node> s1 = std::make_shared<Node>(3);
    {
        std::shared_ptr<Node> s2 = s1;
        std::cout << "count " << s1.use_count() << "\n";
    }
    std::cout << "count " << s1.use_count() << "\n";
    std::weak_ptr<Node> w = s1;
    if (auto locked = w.lock()) std::cout << "alive " << locked->v << "\n";
    s1.reset();
    std::cout << "expired " << w.expired() << "\n";
    auto deleter = [](Node* n) {
        std::cout << "custom delete " << n->v << "\n";
        delete n;
    };
    {
        std::unique_ptr<Node, decltype(deleter)> u(new Node(4), deleter);
    }
    std::vector<std::shared_ptr<Node>> list;
    list.push_back(std::make_shared<Node>(5));
    list.push_back(list[0]);
    std::cout << list[1].use_count() << "\n";
    std::unique_ptr<int[]> arr(new int[3]{7, 8, 9});
    std::cout << arr[1] << "\n";
    return 0;
}
