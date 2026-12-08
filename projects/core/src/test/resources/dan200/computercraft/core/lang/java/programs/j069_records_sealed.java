import java.util.*;

public class Main {
    sealed interface Expr permits Num, Add, Mul, Neg {}
    record Num(int value) implements Expr {}
    record Add(Expr left, Expr right) implements Expr {}
    record Mul(Expr left, Expr right) implements Expr {}
    record Neg(Expr inner) implements Expr {}

    static int eval(Expr e) {
        return switch (e) {
            case Num n -> n.value();
            case Add a -> eval(a.left()) + eval(a.right());
            case Mul m -> eval(m.left()) * eval(m.right());
            case Neg(Expr inner) -> -eval(inner);
        };
    }

    static String show(Expr e) {
        return switch (e) {
            case Num(int v) when v < 0 -> "(" + v + ")";
            case Num(int v) -> String.valueOf(v);
            case Add(Expr l, Expr r) -> "(" + show(l) + " + " + show(r) + ")";
            case Mul(Expr l, Expr r) -> show(l) + " * " + show(r);
            case Neg n -> "-" + show(n.inner());
        };
    }

    record Range(int lo, int hi) {
        Range {
            if (lo > hi) throw new IllegalArgumentException("lo > hi: " + lo + " " + hi);
        }
        int length() { return hi - lo; }
        static Range of(int a, int b) { return new Range(Math.min(a, b), Math.max(a, b)); }
    }

    record Pair<A, B>(A first, B second) {
        Pair<B, A> swap() { return new Pair<>(second, first); }
    }

    public static void main(String[] args) {
        Expr e = new Add(new Num(2), new Mul(new Num(3), new Neg(new Num(-4))));
        System.out.println(eval(e) + " " + show(e));
        System.out.println(e);
        System.out.println(new Num(5).equals(new Num(5)) + " " + (new Num(5).hashCode() == new Num(5).hashCode()) + " " + new Num(5).equals(new Num(6)));
        System.out.println(Range.of(9, 3) + " " + Range.of(9, 3).length());
        try {
            new Range(5, 1);
        } catch (IllegalArgumentException ex) {
            System.out.println(ex.getMessage());
        }
        Pair<String, Integer> p = new Pair<>("a", 1);
        System.out.println(p + " " + p.swap() + " " + p.swap().first());
        Set<Pair<Integer, Integer>> seen = new HashSet<>();
        seen.add(new Pair<>(1, 2));
        seen.add(new Pair<>(1, 2));
        seen.add(new Pair<>(2, 1));
        System.out.println(seen.size() + " " + seen.contains(new Pair<>(2, 1)));
        Object o = new Range(1, 4);
        if (o instanceof Range(int lo, int hi) && hi > lo) System.out.println("range " + lo + ".." + hi);
        if (o instanceof Range r) System.out.println(r.length());
    }
}
