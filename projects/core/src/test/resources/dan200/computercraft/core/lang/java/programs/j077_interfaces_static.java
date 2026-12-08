import java.util.*;

public class Main {
    interface Greeter {
        String name();
        default String greet() { return "Hello, " + name() + suffix(); }
        private String suffix() { return "!"; }
        static Greeter of(String n) { return () -> n; }
    }

    interface Counter {
        int count();
        default Counter plus(Counter other) { return () -> count() + other.count(); }
    }

    static abstract class Animal implements Comparable<Animal> {
        protected final String name;
        Animal(String name) { this.name = name; }
        abstract String sound();
        public String toString() { return name + " says " + sound(); }
        public int compareTo(Animal o) { return name.compareTo(o.name); }
    }

    static class Dog extends Animal {
        Dog(String n) { super(n); }
        String sound() { return "woof"; }
    }

    static class Puppy extends Dog {
        Puppy(String n) { super(n + " jr"); }
        @Override String sound() { return super.sound() + "!"; }
    }

    static class Cat extends Animal {
        Cat(String n) { super(n); }
        String sound() { return "meow"; }
    }

    public static void main(String[] args) {
        System.out.println(Greeter.of("Ada").greet());
        Greeter g = new Greeter() {
            public String name() { return "anon"; }
            public String greet() { return "Hi " + name(); }
        };
        System.out.println(g.greet());
        Counter one = () -> 1;
        Counter three = one.plus(one).plus(one);
        System.out.println(three.count());
        List<Animal> zoo = new ArrayList<>(List.of(new Dog("rex"), new Cat("tom"), new Puppy("rex"), new Cat("ann")));
        Collections.sort(zoo);
        System.out.println(zoo);
        for (Animal a : zoo) {
            String kind = a instanceof Puppy ? "puppy" : a instanceof Dog ? "dog" : "cat";
            System.out.print(kind + " ");
        }
        System.out.println();
        Animal a = zoo.get(0);
        System.out.println(a.getClass().getSimpleName() + " " + (a instanceof Comparable) + " " + a.getClass().getName());
        Object o = new int[]{1};
        System.out.println(o instanceof int[] ? "int array" : "other");
    }
}
