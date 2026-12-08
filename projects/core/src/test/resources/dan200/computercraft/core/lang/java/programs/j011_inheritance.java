public class Main {
    static abstract class Shape {
        protected String name;

        Shape(String name) {
            this.name = name;
        }

        abstract double area();

        public String describe() {
            return name + " with area " + String.format("%.2f", area());
        }
    }

    static class Circle extends Shape {
        double r;

        Circle(double r) {
            super("Circle");
            this.r = r;
        }

        @Override
        double area() { return Math.PI * r * r; }
    }

    static class Rect extends Shape {
        double w, h;

        Rect(double w, double h) {
            super("Rect");
            this.w = w;
            this.h = h;
        }

        @Override
        double area() { return w * h; }

        @Override
        public String describe() {
            return "A rectangle! " + super.describe();
        }
    }

    static class Square extends Rect {
        Square(double s) {
            super(s, s);
            name = "Square";
        }
    }

    interface Greeter {
        String greet(String who);

        default String greetAll() {
            return greet("everyone");
        }

        static Greeter polite() {
            return who -> "Good day, " + who;
        }
    }

    static class Animal {
        String sound() { return "..."; }
        public String toString() { return getClass().getSimpleName() + " says " + sound(); }
    }

    static class Dog extends Animal {
        @Override
        String sound() { return "Woof"; }
    }

    static class Cat extends Animal {
        @Override
        String sound() { return "Meow"; }
    }

    public static void main(String[] args) {
        Shape[] shapes = {new Circle(1), new Rect(2, 3), new Square(2)};
        for (Shape s : shapes) System.out.println(s.describe());
        Greeter g = who -> "Hi " + who;
        System.out.println(g.greet("Bob"));
        System.out.println(g.greetAll());
        System.out.println(Greeter.polite().greetAll());
        Animal[] zoo = {new Dog(), new Cat(), new Animal()};
        for (Animal a : zoo) System.out.println(a);
        System.out.println(shapes[2] instanceof Rect);
        System.out.println(shapes[0] instanceof Rect);
        Object o = shapes[1];
        if (o instanceof Rect r && r.w > 1) System.out.println("wide rect " + r.w);
    }
}
