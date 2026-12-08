import java.util.*;
import java.util.function.*;

public class Main {
    interface Stack<T> extends Iterable<T> {
        void push(T t);
        T pop();
        T peek();
        int size();
        default boolean isEmpty() { return size() == 0; }
        default void pushAll(Collection<? extends T> items) { for (T t : items) push(t); }
    }

    static class ArrayStack<T> implements Stack<T> {
        private Object[] data = new Object[2];
        private int n;
        public void push(T t) {
            if (n == data.length) data = Arrays.copyOf(data, n * 2);
            data[n++] = t;
        }
        @SuppressWarnings("unchecked")
        public T pop() {
            if (n == 0) throw new RuntimeException("empty stack");
            T t = (T) data[--n];
            data[n] = null;
            return t;
        }
        @SuppressWarnings("unchecked")
        public T peek() { return n == 0 ? null : (T) data[n - 1]; }
        public int size() { return n; }
        public Iterator<T> iterator() {
            return new Iterator<T>() {
                int i = n;
                public boolean hasNext() { return i > 0; }
                @SuppressWarnings("unchecked") public T next() { return (T) data[--i]; }
            };
        }
    }

    static int evalRpn(String expr) {
        Stack<Integer> st = new ArrayStack<>();
        Map<String, BinaryOperator<Integer>> ops = Map.of("+", Integer::sum, "-", (a, b) -> a - b, "*", (a, b) -> a * b, "/", (a, b) -> a / b);
        for (String tok : expr.split(" ")) {
            if (ops.containsKey(tok)) {
                int b = st.pop(), a = st.pop();
                st.push(ops.get(tok).apply(a, b));
            } else {
                st.push(Integer.parseInt(tok));
            }
        }
        return st.pop();
    }

    public static void main(String[] args) {
        Stack<String> s = new ArrayStack<>();
        s.pushAll(List.of("a", "b", "c", "d", "e"));
        System.out.println(s.size() + " " + s.peek() + " " + s.isEmpty());
        StringBuilder sb = new StringBuilder();
        for (String x : s) sb.append(x);
        System.out.println(sb + " " + s.pop() + s.pop() + " " + s.size());
        System.out.println(evalRpn("3 4 + 2 *") + " " + evalRpn("5 1 2 + 4 * + 3 -") + " " + evalRpn("2 3 4 * -"));
        try {
            new ArrayStack<Integer>().pop();
        } catch (RuntimeException e) {
            System.out.println(e.getMessage());
        }
        Stack<Integer> nums = new ArrayStack<>();
        for (int i = 0; i < 20; i++) nums.push(i * i);
        int total = 0;
        while (!nums.isEmpty()) total += nums.pop();
        System.out.println(total);
    }
}
