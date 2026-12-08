struct Base {
    virtual void run() {}
};
struct Derived : Base {
    void run(int) override {}
};
int main() { return 0; }
