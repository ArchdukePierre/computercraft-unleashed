import java.util.*;
import java.util.function.*;

public class Main {
    static class Box<T extends Comparable<T>> {
        private T value;

        Box(T value) { this.value = value; }

        T get() { return value; }

        boolean isBigger(Box<T> other) { return value.compareTo(other.value) > 0; }
    }

    static class Pair<A, B> {
        final A first;
        final B second;

        Pair(A first, B second) {
            this.first = first;
            this.second = second;
        }

        <C> Pair<A, C> withSecond(C c) { return new Pair<>(first, c); }

        Pair<B, A> swap() { return new Pair<>(second, first); }

        @Override
        public String toString() { return "(" + first + ", " + second + ")"; }
    }

    static <T extends Comparable<? super T>> T max(List<? extends T> list) {
        T best = list.get(0);
        for (T t : list) if (t.compareTo(best) > 0) best = t;
        return best;
    }

    static double sum(Collection<? extends Number> nums) {
        double s = 0;
        for (Number n : nums) s += n.doubleValue();
        return s;
    }

    static void fill(List<? super Integer> list, int n) {
        for (int i = 0; i < n; i++) list.add(i);
    }

    static <T, R> List<R> mapAll(List<T> in, Function<? super T, ? extends R> f) {
        List<R> out = new ArrayList<>();
        for (T t : in) out.add(f.apply(t));
        return out;
    }

    @SafeVarargs
    static <T> List<T> listOf(T... items) {
        return new ArrayList<>(Arrays.asList(items));
    }

    static <K, V extends Comparable<V>> K argMax(Map<K, V> map) {
        K best = null;
        V bv = null;
        for (Map.Entry<K, V> e : map.entrySet()) {
            if (bv == null || e.getValue().compareTo(bv) > 0) {
                best = e.getKey();
                bv = e.getValue();
            }
        }
        return best;
    }

    interface Shape { double area(); }

    static class Node<T> implements Iterable<T> {
        T val;
        Node<T> next;

        Node(T val, Node<T> next) {
            this.val = val;
            this.next = next;
        }

        public Iterator<T> iterator() {
            return new Iterator<>() {
                Node<T> cur = Node.this;

                public boolean hasNext() { return cur != null; }

                public T next() {
                    T v = cur.val;
                    cur = cur.next;
                    return v;
                }
            };
        }
    }

    public static void main(String[] args) {
        Box<Integer> b1 = new Box<>(5), b2 = new Box<>(9);
        System.out.println(b1.isBigger(b2) + " " + b2.isBigger(b1) + " " + new Box<>("pear").get());
        Pair<String, Integer> p = new Pair<>("x", 1);
        System.out.println(p + " " + p.swap() + " " + p.withSecond(List.of(1, 2)));
        System.out.println(max(List.of(3, 9, 2)) + " " + max(List.of("kiwi", "apple", "zebra")));
        System.out.println(sum(List.of(1, 2.5, 3L)) + " " + sum(Set.of(10)));
        List<Number> nums = new ArrayList<>();
        fill(nums, 4);
        List<Object> objs = new ArrayList<>();
        fill(objs, 2);
        System.out.println(nums + " " + objs);
        System.out.println(mapAll(List.of("a", "bb", "ccc"), String::length) + " " + mapAll(List.of(1, 2), x -> x * 1.5));
        List<String> ls = listOf("q", "w", "e");
        ls.add("r");
        System.out.println(ls + " " + listOf(1, 2, 3).size() + " " + listOf().isEmpty());
        Map<String, Integer> scores = new HashMap<>(Map.of("ann", 3, "bob", 7, "cid", 5));
        System.out.println(argMax(scores));
        Node<String> chain = new Node<>("a", new Node<>("b", new Node<>("c", null)));
        for (String s : chain) System.out.print(s);
        System.out.println();
        Shape sq = () -> 4.0;
        List<Shape> shapes = List.of(sq, () -> 2.5);
        System.out.println(shapes.stream().mapToDouble(Shape::area).sum());
        Map<String, List<Integer>> multi = new TreeMap<>();
        multi.computeIfAbsent("odd", k -> new ArrayList<>()).add(1);
        multi.computeIfAbsent("even", k -> new ArrayList<>()).add(2);
        multi.computeIfAbsent("odd", k -> new ArrayList<>()).add(3);
        System.out.println(multi);
        BiFunction<Integer, Integer, Integer> add = Integer::sum;
        Function<Integer, Integer> twice = add.andThen(x -> x * 2).apply(1, 2) > 5 ? x -> x : x -> x * 2;
        System.out.println(twice.apply(10));
        Supplier<List<String>> sup = ArrayList::new;
        List<String> fresh = sup.get();
        fresh.add("new");
        System.out.println(fresh);
        UnaryOperator<String> up = String::toUpperCase;
        System.out.println(up.andThen(s -> s + "!").apply("hey"));
        Optional<Pair<String, Integer>> op = Optional.of(p);
        System.out.println(op.map(pp -> pp.first).orElse("?"));
    }
}
