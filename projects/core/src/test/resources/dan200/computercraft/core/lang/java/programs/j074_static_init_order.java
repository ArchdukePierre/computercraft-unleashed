public class Main {
    static int counter = 0;
    static final int A = next("A");
    static int B;
    static { B = next("static block"); }
    int inst = next("instance field");
    { next("instance block"); }

    Main() { next("constructor"); }
    Main(int x) { this(); next("constructor(int) " + x); }

    static int next(String what) {
        counter++;
        System.out.println(counter + " " + what);
        return counter;
    }

    static class Holder {
        static final String VALUE;
        static { VALUE = "lazy " + next("Holder init"); }
    }

    static class Base {
        Base() { System.out.println("Base sees " + describe()); }
        String describe() { return "base"; }
    }

    static class Derived extends Base {
        String name = "derived";
        Derived() { super(); System.out.println("Derived " + name); }
        @Override String describe() { return "derived name=" + name; }
    }

    public static void main(String[] args) {
        System.out.println("main " + A + " " + B);
        new Main(5);
        System.out.println(Holder.VALUE);
        System.out.println(Holder.VALUE);
        new Derived();
        int x = 5;
        x += x++ + ++x;
        System.out.println(x);
        int y = 10;
        y = y++ + y--;
        System.out.println(y);
        int[] arr = {1, 2, 3};
        int i = 0;
        arr[i] = i = 2;
        System.out.println(java.util.Arrays.toString(arr) + " " + i);
    }
}
