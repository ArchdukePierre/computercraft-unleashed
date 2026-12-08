#include <iostream>
#include <string>
struct Printable {
    virtual ~Printable() = default;
    virtual std::string print() const = 0;
};
struct Serializable {
    virtual ~Serializable() = default;
    virtual std::string serialize() const { return "{}"; }
    int version = 1;
};
class Document : public Printable, public Serializable {
public:
    explicit Document(std::string t) : title_(std::move(t)) { version = 3; }
    std::string print() const override { return "Document: " + title_; }
    std::string serialize() const override { return "{\"title\":\"" + title_ + "\"}"; }
private:
    std::string title_;
};
static void show(const Printable& p) { std::cout << p.print() << '\n'; }
static void save(const Serializable& s) { std::cout << s.serialize() << " v" << s.version << '\n'; }
int main() {
    Document d("report");
    show(d);
    save(d);
    Serializable* s = &d;
    Printable* p = &d;
    std::cout << (dynamic_cast<Document*>(s) == &d) << ' ' << (dynamic_cast<Printable*>(s) == p) << '\n';
    Printable* back = dynamic_cast<Printable*>(s);
    std::cout << back->print() << '\n';
    Serializable plain;
    std::cout << (dynamic_cast<Document*>(&plain) == nullptr) << ' ' << plain.serialize() << '\n';
    try {
        Serializable& ref = plain;
        (void)dynamic_cast<Document&>(ref);
    } catch (const std::bad_cast&) {
        std::cout << "bad_cast\n";
    }
}
