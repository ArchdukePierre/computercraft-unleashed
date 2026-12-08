#include <iostream>
#include <string>
template <class T, int Cap = 8> class Stack {
    T items[Cap];
    int n = 0;
public:
    bool push(const T& v) {
        if (n == Cap) return false;
        items[n++] = v;
        return true;
    }
    T pop() { return items[--n]; }
    bool empty() const { return n == 0; }
    int size() const { return n; }
    static constexpr int capacity() { return Cap; }
};
template <class T> struct Box {
    T value;
    std::string kind() const { return "value"; }
};
template <class T> struct Box<T*> {
    T* value;
    std::string kind() const { return "pointer"; }
};
template <> struct Box<bool> {
    bool value;
    std::string kind() const { return "bool"; }
};
template <class K, class V> struct Pair {
    K key;
    V val;
    template <class U> Pair<K, U> with(U u) const { return {key, u}; }
};
int main() {
    Stack<int, 3> s;
    for (int i = 1; i <= 5; i++) std::cout << s.push(i * 10);
    std::cout << " size=" << s.size() << " cap=" << Stack<int, 3>::capacity() << "\n";
    while (!s.empty()) std::cout << s.pop() << " ";
    std::cout << "\n";
    Stack<std::string> names;
    names.push("x");
    names.push("y");
    std::cout << names.pop() << names.pop() << " " << Stack<char>::capacity() << "\n";
    int k = 3;
    Box<int> a{1};
    Box<int*> b{&k};
    Box<bool> c{true};
    std::cout << a.kind() << " " << b.kind() << " " << c.kind() << " " << *b.value << "\n";
    Pair<std::string, int> p{"age", 30};
    auto q = p.with(2.5);
    std::cout << q.key << " " << q.val << "\n";
    return 0;
}
