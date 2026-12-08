public class Main {
    interface Greeter {
        String greet(String name);
        void reset();
    }

    static class Polite implements Greeter {
        public String greet(String name) { return "Hello " + name; }
    }

    public static void main(String[] args) {
        System.out.println(new Polite().greet("Ann"));
    }
}
