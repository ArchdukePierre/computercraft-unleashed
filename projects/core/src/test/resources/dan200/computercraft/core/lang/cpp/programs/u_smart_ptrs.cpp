#include <iostream>
#include <memory>
#include <string>
#include <vector>
struct Node {
    std::string name;
    std::vector<std::shared_ptr<Node>> children;
    std::weak_ptr<Node> parent;
    explicit Node(std::string n) : name(std::move(n)) { std::cout << "+" << name << ' '; }
    ~Node() { std::cout << "-" << name << ' '; }
};
struct Resource {
    int id;
    explicit Resource(int i) : id(i) { std::cout << "open " << id << '\n'; }
    ~Resource() { std::cout << "close " << id << '\n'; }
};
static std::unique_ptr<Resource> open_resource(int id) { return std::make_unique<Resource>(id); }
int main() {
    {
        auto root = std::make_shared<Node>("root");
        auto child = std::make_shared<Node>("child");
        child->parent = root;
        root->children.push_back(child);
        root->children.push_back(std::make_shared<Node>("leaf"));
        std::cout << "\nroot uses " << root.use_count() << ", child uses " << child.use_count() << '\n';
        if (auto p = child->parent.lock()) std::cout << "parent of child is " << p->name << '\n';
        child.reset();
        std::cout << "after reset: " << root->children[0].use_count() << '\n';
    }
    std::cout << '\n';
    auto r1 = open_resource(1);
    auto r2 = std::move(r1);
    std::cout << (r1 == nullptr) << ' ' << r2->id << '\n';
    r2.reset(new Resource(2));
    Resource* raw = r2.release();
    std::cout << "released " << raw->id << '\n';
    delete raw;
    std::weak_ptr<int> w;
    {
        auto sp = std::make_shared<int>(99);
        w = sp;
        std::cout << w.expired() << ' ' << *w.lock() << ' ' << w.use_count() << '\n';
    }
    std::cout << w.expired() << ' ' << (w.lock() == nullptr) << '\n';
    std::shared_ptr<Resource> shared = std::make_shared<Resource>(3);
    std::vector<std::shared_ptr<Resource>> holders(3, shared);
    std::cout << shared.use_count() << '\n';
    holders.clear();
    std::cout << shared.use_count() << '\n';
    std::unique_ptr<int[]> arr(new int[5]{1, 2, 3, 4, 5});
    std::cout << arr[2] + arr[4] << '\n';
}
