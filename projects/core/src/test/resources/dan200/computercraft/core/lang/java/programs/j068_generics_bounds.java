import java.util.*;
import java.util.function.*;

public class Main {
    static class Box<T extends Comparable<T>> {
        private final List<T> items = new ArrayList<>();
        void add(T t) { items.add(t); }
        T max() {
            T best = items.get(0);
            for (T t : items) if (t.compareTo(best) > 0) best = t;
            return best;
        }
    }

    interface Shape { double area(); default String describe() { return getClass().getSimpleName() + " " + String.format("%.2f", area()); } }
    record Circle(double r) implements Shape { public double area() { return Math.PI * r * r; } }
    record Rect(double w, double h) implements Shape { public double area() { return w * h; } }

    static double total(List<? extends Shape> shapes) {
        double sum = 0;
        for (Shape s : shapes) sum += s.area();
        return sum;
    }

    static <T> void fill(List<? super T> target, T value, int n) {
        for (int i = 0; i < n; i++) target.add(value);
    }

    static <K, V extends Comparable<V>> K argMax(Map<K, V> map) {
        K best = null;
        V bestV = null;
        for (Map.Entry<K, V> e : map.entrySet()) {
            if (bestV == null || e.getValue().compareTo(bestV) > 0) { best = e.getKey(); bestV = e.getValue(); }
        }
        return best;
    }

    static <T, R> List<R> mapAll(List<T> in, Function<? super T, ? extends R> f) {
        List<R> out = new ArrayList<>();
        for (T t : in) out.add(f.apply(t));
        return out;
    }

    public static void main(String[] args) {
        Box<String> b = new Box<>();
        b.add("pear"); b.add("zucchini"); b.add("apple");
        System.out.println(b.max());
        Box<Integer> bi = new Box<>();
        for (int i : new int[]{4, 9, 2}) bi.add(i);
        System.out.println(bi.max());
        List<Shape> shapes = List.of(new Circle(1), new Rect(2, 3));
        System.out.printf("%.3f%n", total(shapes));
        for (Shape s : shapes) System.out.println(s.describe() + " " + s);
        List<Object> objs = new ArrayList<>();
        fill(objs, "x", 3);
        System.out.println(objs);
        Map<String, Integer> scores = new HashMap<>(Map.of("ann", 3, "bob", 9, "cid", 5));
        System.out.println(argMax(scores));
        System.out.println(mapAll(List.of(1, 2, 3), x -> "n" + x));
        BiFunction<Integer, Integer, Integer> add = Integer::sum;
        Function<Integer, Integer> twice = x -> x * 2;
        System.out.println(add.andThen(twice).apply(3, 4) + " " + twice.compose(twice).apply(5) + " " + Function.<Integer>identity().apply(9));
        Supplier<List<String>> sup = ArrayList::new;
        List<String> fresh = sup.get();
        fresh.add("new");
        System.out.println(fresh);
        Predicate<String> empty = String::isEmpty;
        System.out.println(empty.negate().test("a") + " " + empty.or(s -> s.startsWith("z")).test("zz") + " " + empty.and(s -> true).test(""));
        UnaryOperator<String> up = String::toUpperCase;
        BinaryOperator<Integer> mx = BinaryOperator.maxBy(Comparator.naturalOrder());
        System.out.println(up.apply("abc") + " " + mx.apply(3, 8));
    }
}
