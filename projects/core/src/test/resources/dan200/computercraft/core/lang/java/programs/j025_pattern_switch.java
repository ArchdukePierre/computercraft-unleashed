import java.util.*;

public class Main {
    sealed interface Shape permits Circle, Rect, Tri {}
    record Circle(double r) implements Shape {}
    record Rect(double w, double h) implements Shape {}
    record Tri(double b, double h) implements Shape {}

    static double area(Shape s) {
        return switch (s) {
            case Circle c -> Math.PI * c.r() * c.r();
            case Rect(double w, double h) -> w * h;
            case Tri t when t.b() == 0 -> 0;
            case Tri t -> 0.5 * t.b() * t.h();
        };
    }

    static String describe(Object o) {
        return switch (o) {
            case null -> "null!";
            case Integer i when i > 100 -> "big int " + i;
            case Integer i -> "int " + i;
            case String s -> "string of length " + s.length();
            case int[] arr -> "int array of " + arr.length;
            case List<?> l -> "list " + l.size();
            default -> "something else: " + o;
        };
    }

    record Pair(Object a, Object b) {}

    public static void main(String[] args) {
        List<Shape> shapes = List.of(new Circle(1), new Rect(2, 3), new Tri(4, 5), new Tri(0, 9));
        for (Shape s : shapes) System.out.printf("%s -> %.3f%n", s, area(s));
        Object[] things = {42, 1000, "hello", new int[3], List.of(1, 2), 3.5, null};
        for (Object o : things) System.out.println(describe(o));
        Object p = new Pair(1, "x");
        if (p instanceof Pair(Integer i, String s)) System.out.println("pair " + i + " " + s);
        if (p instanceof Pair(var a, var b) && a instanceof Integer n) System.out.println("n=" + n + " b=" + b);
        Object o = "text";
        if (!(o instanceof String str)) {
            System.out.println("not a string");
            return;
        }
        System.out.println(str.toUpperCase());
    }
}
