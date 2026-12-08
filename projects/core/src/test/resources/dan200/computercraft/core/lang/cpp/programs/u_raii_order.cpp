#include <cstdio>
#include <vector>
#include <string>
struct Tracer {
    std::string name;
    explicit Tracer(std::string n) : name(std::move(n)) { std::printf("ctor %s\n", name.c_str()); }
    Tracer(const Tracer& o) : name(o.name + "'") { std::printf("copy %s\n", name.c_str()); }
    Tracer(Tracer&& o) noexcept : name(std::move(o.name)) { o.name = "moved-from"; std::printf("move %s\n", name.c_str()); }
    ~Tracer() { std::printf("dtor %s\n", name.c_str()); }
};
static Tracer make(const char* n) { return Tracer(n); }
static void take(Tracer t) { std::printf("take %s\n", t.name.c_str()); }
struct Holder {
    Tracer a{"member-a"};
    Tracer b{"member-b"};
    Holder() { std::printf("Holder body\n"); }
    ~Holder() { std::printf("~Holder body\n"); }
};
int main() {
    Tracer outer("outer");
    {
        Tracer inner("inner");
        std::printf("in block\n");
    }
    Tracer m = make("made");
    take(Tracer("temp"));
    std::printf("%zu\n", Tracer("full-expr").name.size());
    {
        Holder h;
    }
    std::vector<Tracer> v;
    v.reserve(4);
    v.emplace_back("e1");
    v.push_back(Tracer("p2"));
    std::printf("vector has %zu\n", v.size());
    v.pop_back();
    std::printf("end of main\n");
}
