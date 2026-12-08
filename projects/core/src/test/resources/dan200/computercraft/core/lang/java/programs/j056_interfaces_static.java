import java.util.*;
import java.util.function.*;

public class Main {
    interface Validator<T> {
        boolean validate(T t);

        default Validator<T> and(Validator<T> other) { return t -> validate(t) && other.validate(t); }

        default Validator<T> negate() { return t -> !validate(t); }

        static <T> Validator<T> not(Validator<T> v) { return v.negate(); }

        static Validator<String> nonEmpty() { return s -> !s.isEmpty(); }
    }

    interface Greeting {
        String PREFIX = "Hello, ";

        String name();

        default String greet() { return PREFIX + name() + "!"; }
    }

    interface Animal {
        default String sound() { return "..."; }
    }

    interface Loud extends Animal {
        @Override
        default String sound() { return Animal.super.sound().toUpperCase() + "!!"; }
    }

    static class Dog implements Loud {
        public String sound() { return "Woof " + Loud.super.sound(); }
    }

    @FunctionalInterface
    interface TriFunction<A, B, C, R> {
        R apply(A a, B b, C c);
    }

    public static void main(String[] args) {
        Validator<String> longEnough = s -> s.length() >= 3;
        Validator<String> v = Validator.nonEmpty().and(longEnough);
        System.out.println(v.validate("") + " " + v.validate("ab") + " " + v.validate("abc") + " " + Validator.not(v).validate("ab"));
        Greeting g = () -> "Ann";
        System.out.println(g.greet() + " " + Greeting.PREFIX.length());
        System.out.println(new Dog().sound());
        TriFunction<Integer, Integer, Integer, Integer> sum3 = (a, b, c) -> a + b + c;
        System.out.println(sum3.apply(1, 2, 3));
        Function<Integer, Function<Integer, Integer>> curried = a -> b -> a * b;
        System.out.println(curried.apply(6).apply(7));
        BinaryOperator<Integer> maxOp = BinaryOperator.maxBy(Comparator.naturalOrder());
        System.out.println(maxOp.apply(3, 9) + " " + BinaryOperator.<String>minBy(Comparator.comparing(String::length)).apply("aaa", "b"));
        Predicate<Integer> even = x -> x % 2 == 0;
        Predicate<Integer> pos = x -> x > 0;
        System.out.println(even.and(pos).test(4) + " " + even.or(pos).test(-3) + " " + even.negate().test(3) + " " + Predicate.not(even).test(2) + " " + Predicate.isEqual("a").test("a"));
        Function<Integer, Integer> inc = x -> x + 1, dbl = x -> x * 2;
        System.out.println(inc.compose(dbl).apply(5) + " " + inc.andThen(dbl).apply(5) + " " + Function.<Integer>identity().apply(9));
        Supplier<Double> rnd = () -> 4.0;
        Consumer<String> printer = s -> System.out.print("[" + s + "]");
        printer.andThen(s -> System.out.println("{" + s + "}")).accept("x");
        BiConsumer<String, Integer> bc = (s, n) -> System.out.println(s.repeat(n));
        bc.accept("ab", 3);
        IntBinaryOperator gcd = new IntBinaryOperator() {
            public int applyAsInt(int a, int b) { return b == 0 ? a : applyAsInt(b, a % b); }
        };
        System.out.println(gcd.applyAsInt(84, 36) + " " + rnd.get());
        IntPredicate odd = i -> i % 2 == 1;
        IntUnaryOperator sq = i -> i * i;
        ToIntFunction<String> len = String::length;
        IntFunction<String> stars = "*"::repeat;
        System.out.println(odd.test(3) + " " + sq.applyAsInt(12) + " " + len.applyAsInt("hello") + " " + stars.apply(4) + " " + sq.andThen(i -> i + 1).applyAsInt(3));
        Runnable r = () -> System.out.println("run!");
        r.run();
        Comparator<String> byLen = Comparator.comparingInt(String::length);
        List<String> ws = new ArrayList<>(List.of("ccc", "a", "bb", "dd"));
        ws.sort(byLen.reversed().thenComparing(Comparator.naturalOrder()));
        System.out.println(ws);
        ws.sort(Comparator.nullsFirst(Comparator.<String>naturalOrder()));
        System.out.println(ws);
    }
}
