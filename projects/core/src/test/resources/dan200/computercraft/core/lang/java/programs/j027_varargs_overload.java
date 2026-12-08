public class Main {
    static int sum(int... nums) {
        int s = 0;
        for (int n : nums) s += n;
        return s;
    }

    static String join(String sep, Object... parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(sep);
            sb.append(parts[i]);
        }
        return sb.toString();
    }

    static void show(int x) { System.out.println("int " + x); }
    static void show(long x) { System.out.println("long " + x); }
    static void show(double x) { System.out.println("double " + x); }
    static void show(Integer x) { System.out.println("Integer " + x); }
    static void show(Object x) { System.out.println("Object " + x); }
    static void show(String x) { System.out.println("String " + x); }
    static void show(char x) { System.out.println("char " + x); }

    static void pick(Object o) { System.out.println("pick Object"); }
    static void pick(int... xs) { System.out.println("pick varargs " + xs.length); }

    public static void main(String[] args) {
        System.out.println(sum());
        System.out.println(sum(1));
        System.out.println(sum(1, 2, 3, 4));
        System.out.println(sum(new int[]{5, 5}));
        System.out.println(join(", ", "a", 1, 2.5, true, 'c'));
        show(1);
        show(1L);
        show(1.0f);
        show('x');
        show("s");
        show(Integer.valueOf(3));
        byte b = 4;
        show(b);
        short sh = 5;
        show(sh);
        show(new StringBuilder("sb"));
        pick(5);
        pick();
        pick(1, 2);
        System.out.println(String.format("%s-%s", "x", "y"));
        System.out.println(Math.max(3, 7L));
        System.out.println(Math.max(2.5, 1));
    }
}
