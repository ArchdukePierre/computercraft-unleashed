import java.util.*;
import java.util.function.*;

public class Main {
    public static void main(String[] args) {
        Function<Integer, Integer> square = x -> x * x;
        Function<Integer, Integer> plusOne = x -> x + 1;
        System.out.println(square.apply(5));
        System.out.println(square.andThen(plusOne).apply(5));
        System.out.println(square.compose(plusOne).apply(5));
        BiFunction<Integer, Integer, Integer> add = (a, b) -> a + b;
        System.out.println(add.apply(2, 3));
        Supplier<String> sup = () -> "supplied";
        System.out.println(sup.get());
        Consumer<String> printer = s -> System.out.println("consumed " + s);
        printer.accept("x");
        Predicate<String> empty = String::isEmpty;
        System.out.println(empty.test("") + " " + empty.negate().test(""));
        UnaryOperator<String> upper = String::toUpperCase;
        System.out.println(upper.apply("shout"));
        BinaryOperator<Integer> mul = (a, b) -> a * b;
        System.out.println(mul.apply(6, 7));
        IntBinaryOperator max = Math::max;
        System.out.println(max.applyAsInt(3, 9));
        List<String> names = new ArrayList<>(List.of("Charlie", "alice", "Bob"));
        names.sort(String.CASE_INSENSITIVE_ORDER);
        System.out.println(names);
        names.sort(Comparator.comparing(String::length).thenComparing(Comparator.reverseOrder()));
        System.out.println(names);
        names.forEach(n -> System.out.print(n + ";"));
        System.out.println();
        Runnable r = () -> System.out.println("running");
        r.run();
        int base = 10;
        Function<Integer, Integer> addBase = v -> v + base;
        System.out.println(addBase.apply(5));
        Comparator<String> byLen = (a, b) -> Integer.compare(a.length(), b.length());
        System.out.println(byLen.compare("aa", "b"));
        Map<String, Function<Double, Double>> ops = new LinkedHashMap<>();
        ops.put("double", v -> v * 2);
        ops.put("half", v -> v / 2);
        for (var e : ops.entrySet()) System.out.println(e.getKey() + " " + e.getValue().apply(3.0));
        Supplier<List<String>> listMaker = ArrayList::new;
        List<String> made = listMaker.get();
        made.add("new");
        System.out.println(made);
        Function<String, Integer> parse = Integer::parseInt;
        System.out.println(parse.apply("123") + 1);
        BiPredicate<String, Integer> longer = (s, n) -> s.length() > n;
        System.out.println(longer.test("hello", 3));
    }
}
