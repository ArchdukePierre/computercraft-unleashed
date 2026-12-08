struct Shape {
    virtual double area() const = 0;
    virtual ~Shape() {}
};
int main() {
    Shape* s = new Shape();
    delete s;
}
