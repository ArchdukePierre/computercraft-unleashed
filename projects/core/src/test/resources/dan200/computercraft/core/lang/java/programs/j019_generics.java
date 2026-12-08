import java.util.*;

public class Main {
    static class Box<T extends Comparable<T>> {
        private T value;

        Box(T value) { this.value = value; }

        T get() { return value; }

        boolean isBigger(Box<T> other) { return value.compareTo(other.value) > 0; }
    }

    static <T extends Comparable<T>> T maxOf(List<T> list) {
        T best = list.get(0);
        for (T t : list) if (t.compareTo(best) > 0) best = t;
        return best;
    }

    static <T> void swap(T[] arr, int i, int j) {
        T t = arr[i];
        arr[i] = arr[j];
        arr[j] = t;
    }

    static double sum(List<? extends Number> nums) {
        double s = 0;
        for (Number n : nums) s += n.doubleValue();
        return s;
    }

    static class Stack<E> {
        private final List<E> items = new ArrayList<>();

        void push(E e) { items.add(e); }

        E pop() {
            if (items.isEmpty()) throw new RuntimeException("empty");
            return items.remove(items.size() - 1);
        }

        boolean isEmpty() { return items.isEmpty(); }
    }

    public static void main(String[] args) {
        Box<Integer> a = new Box<>(5);
        Box<Integer> b = new Box<>(3);
        System.out.println(a.isBigger(b) + " " + a.get());
        System.out.println(maxOf(List.of(3, 9, 2)));
        System.out.println(maxOf(List.of("pear", "zoo", "apple")));
        String[] arr = {"a", "b", "c"};
        swap(arr, 0, 2);
        System.out.println(Arrays.toString(arr));
        System.out.println(sum(List.of(1, 2.5, 3L)));
        Stack<String> st = new Stack<>();
        st.push("x");
        st.push("y");
        while (!st.isEmpty()) System.out.println(st.pop());
        Map<String, List<Integer>> map = new TreeMap<>();
        map.put("a", new ArrayList<>(List.of(1)));
        map.get("a").add(2);
        System.out.println(map);
        List<Double> ds = new ArrayList<>();
        ds.add(1.0);
        ds.add(2.5);
        double total = 0;
        for (double d : ds) total += d;
        System.out.println(ds + " " + total);
        Integer x = 127, y = 127, p = 128, q = 128;
        System.out.println((x == y) + " " + (p == q) + " " + p.equals(q));
        List<Integer> li = new ArrayList<>();
        for (int i = 0; i < 5; i++) li.add(i * i);
        int s = 0;
        for (Integer v : li) s += v;
        System.out.println(s);
    }
}
