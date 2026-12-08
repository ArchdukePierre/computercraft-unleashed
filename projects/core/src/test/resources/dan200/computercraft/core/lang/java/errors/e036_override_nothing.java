public class Main {
    static class Animal {
        String sound() { return "..."; }
    }

    static class Dog extends Animal {
        @Override
        String sounds() { return "woof"; }
    }

    public static void main(String[] args) {
        System.out.println(new Dog().sound());
    }
}
