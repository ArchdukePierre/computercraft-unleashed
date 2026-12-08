public class Main {
    private int counter = 100;
    private static int shared = 7;

    class Inner {
        int read() { return counter + shared; }
        void bump() { counter++; }
    }

    static class Nested {
        String hello() { return "nested " + shared; }
    }

    interface Visitor {
        void visit(String s);
    }

    void run() {
        Inner in = new Inner();
        in.bump();
        System.out.println(in.read());
        Inner other = this.new Inner();
        other.bump();
        System.out.println(counter);
        int local = 5;
        Visitor v = new Visitor() {
            int calls = 0;

            @Override
            public void visit(String s) {
                calls++;
                System.out.println("visit " + s + " " + local + " " + counter + " calls=" + calls);
            }
        };
        v.visit("a");
        v.visit("b");
        class Helper {
            int twice(int x) { return 2 * x + local; }
        }
        Helper h = new Helper();
        System.out.println(h.twice(10));
        Runnable r = () -> System.out.println("lambda sees " + counter);
        r.run();
    }

    public static void main(String[] args) {
        new Main().run();
        System.out.println(new Nested().hello());
        Main m = new Main();
        Main.Inner i = m.new Inner();
        System.out.println(i.read());
    }
}
