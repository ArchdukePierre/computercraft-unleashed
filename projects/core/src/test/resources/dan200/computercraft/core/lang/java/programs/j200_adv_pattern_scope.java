import java.util.*;

public class Main {
    sealed interface Shape permits Circle, Square {}
    record Circle(double r) implements Shape {}
    record Square(double s) implements Shape {}

    static String describe(Object o) {
        if (!(o instanceof String s)) return "not a string";
        return "string of " + s.length();
    }

    static double area(Shape sh) {
        if (sh instanceof Circle c) return Math.PI * c.r() * c.r();
        if (sh instanceof Square c) return c.s() * c.s();
        return 0;
    }

    public static void main(String[] args) {
        Object o = 42, p = 7, q = "seven";
        if (o instanceof Integer i) System.out.println("o " + i);
        if (p instanceof Integer i) System.out.println("p " + i);
        if (q instanceof Integer i) System.out.println("q " + i);
        else if (q instanceof String i) System.out.println("q string " + i);
        if (o instanceof Integer i && i > 40) System.out.println("big " + i);
        boolean small = p instanceof Integer n && n < 10;
        int n = 3;
        for (int i = 0; i < 2; i++) System.out.println("loop " + i + " " + n + " " + small);
        System.out.println(describe(o) + ", " + describe(q));
        System.out.printf("%.2f %.2f%n", area(new Circle(1)), area(new Square(2)));
        List<Object> things = List.of(1, "two", 3.5, List.of(4));
        for (Object t : things) {
            String d = t instanceof Integer i ? "int " + i : t instanceof String s ? "str " + s : "other " + t;
            System.out.println(d);
        }
        Object cur = List.of("x");
        while (!(cur instanceof String str)) {
            cur = ((List<?>) cur).get(0);
        }
        System.out.println("found " + str);
        String str2 = "after";
        System.out.println(str2);
    }
}
