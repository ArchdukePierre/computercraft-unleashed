struct Animal {
    virtual const char* sound() const = 0;
};
struct Dog : Animal {};
int main() {
    Dog d;
    return 0;
}
