import java.util.*;

public class Main {
    interface Shape extends Comparable<Shape> {
        double area();

        default String label() { return getClass().getSimpleName() + "(" + String.format("%.1f", area()) + ")"; }

        @Override
        default int compareTo(Shape o) { return Double.compare(area(), o.area()); }
    }

    record Circle(double r) implements Shape {
        public double area() { return Math.PI * r * r; }
    }

    record Square(double s) implements Shape {
        public double area() { return s * s; }
    }

    interface Stack<T> extends Iterable<T> {
        void push(T t);
        T pop();
        boolean isEmpty();
    }

    static class ArrayStack<T> implements Stack<T> {
        private final List<T> data = new ArrayList<>();

        public void push(T t) { data.add(t); }

        public T pop() { return data.remove(data.size() - 1); }

        public boolean isEmpty() { return data.isEmpty(); }

        public Iterator<T> iterator() {
            return new Iterator<T>() {
                int i = data.size() - 1;

                public boolean hasNext() { return i >= 0; }

                public T next() { return data.get(i--); }
            };
        }
    }

    public static void main(String[] args) {
        List<Shape> shapes = new ArrayList<>(List.of(new Circle(1), new Square(3), new Square(1), new Circle(0.5)));
        Collections.sort(shapes);
        for (Shape s : shapes) System.out.println(s.label());
        System.out.println(Collections.max(shapes).label());
        Stack<String> st = new ArrayStack<>();
        st.push("a");
        st.push("b");
        st.push("c");
        for (String s : st) System.out.print(s + " ");
        System.out.println();
        System.out.println(st.pop() + st.pop());
        TreeSet<Shape> sorted = new TreeSet<>(shapes);
        System.out.println(sorted.first().label() + " .. " + sorted.last().label());
    }
}
