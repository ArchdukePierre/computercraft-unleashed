#include <cstdio>
class Widget {
    static int created;
    static int alive;
    int id;
public:
    inline static const char* label = "widget";
    static constexpr int limit = 3;
    Widget() : id(++created) { ++alive; }
    ~Widget() { --alive; }
    static int count() { return alive; }
    static int total() { return created; }
    int get() const { return id; }
};
int Widget::created = 0;
int Widget::alive = 0;
int next_id() {
    static int n = 100;
    return n++;
}
int main() {
    printf("%s limit=%d\n", Widget::label, Widget::limit);
    Widget a, b;
    {
        Widget c;
        printf("alive=%d total=%d c=%d\n", Widget::count(), Widget::total(), c.get());
    }
    Widget* d = new Widget;
    printf("alive=%d total=%d d=%d\n", Widget::count(), Widget::total(), d->get());
    delete d;
    printf("alive=%d\n", a.count());
    int x = next_id();
    int y = next_id();
    int z = next_id();
    printf("%d %d %d\n", x, y, z);
    return 0;
}
