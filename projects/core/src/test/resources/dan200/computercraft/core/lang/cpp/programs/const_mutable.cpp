#include <cstdio>
class Cache {
    int value;
    mutable int hits = 0;
    mutable bool computed = false;
    mutable int result = 0;
public:
    explicit Cache(int v) : value(v) {}
    int get() const {
        ++hits;
        if (!computed) {
            result = value * value;
            computed = true;
        }
        return result;
    }
    int hitCount() const { return hits; }
    void set(int v) {
        value = v;
        computed = false;
    }
    int& ref() { return value; }
    const int& ref() const { return value; }
};
int main() {
    const Cache c(7);
    int first = c.get();
    int second = c.get();
    printf("%d %d %d\n", first, second, c.hitCount());
    Cache m(3);
    m.ref() = 5;
    printf("%d %d\n", m.get(), m.ref());
    m.set(6);
    const Cache& cr = m;
    printf("%d %d\n", cr.get(), cr.ref());
    return 0;
}
