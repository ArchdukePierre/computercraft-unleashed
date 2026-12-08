public class Main {
    static int a = init("static field a");
    int x = init("instance field x");

    static {
        System.out.println("static block");
    }

    {
        System.out.println("instance block");
    }

    Main() {
        System.out.println("constructor");
    }

    static int init(String what) {
        System.out.println("init " + what);
        return 1;
    }

    static class Base {
        Base() {
            System.out.println("Base ctor");
            describe();
        }

        void describe() { System.out.println("Base.describe"); }
    }

    static class Derived extends Base {
        int value = 42;

        Derived() {
            super();
            System.out.println("Derived ctor value=" + value);
        }

        @Override
        void describe() { System.out.println("Derived.describe value=" + value); }
    }

    static class Lazy {
        static {
            System.out.println("Lazy loaded");
        }

        static void touch() { System.out.println("touched"); }
    }

    public static void main(String[] args) {
        System.out.println("main start");
        new Main();
        new Derived();
        System.out.println("before lazy");
        Lazy.touch();
        Lazy.touch();
    }
}
