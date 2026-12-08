import java.util.*;

public class Main {
    record Point(int x, int y) {
        Point {
            if (x < 0 || y < 0) throw new IllegalArgumentException("negative: " + x + "," + y);
        }

        Point(int v) { this(v, v); }

        double dist() { return Math.sqrt(x * x + y * y); }

        static Point origin() { return new Point(0, 0); }

        Point plus(Point o) { return new Point(x + o.x, y + o.y()); }
    }

    record Range(int lo, int hi) implements Comparable<Range> {
        public int compareTo(Range o) { return Integer.compare(hi - lo, o.hi - o.lo); }
    }

    record Named<T>(String name, T value) {}

    record Line(Point from, Point to) {
        double length() {
            int dx = to.x() - from.x(), dy = to.y() - from.y();
            return Math.sqrt(dx * dx + dy * dy);
        }
    }

    record Money(long cents) {
        @Override
        public String toString() { return String.format("$%d.%02d", cents / 100, cents % 100); }
    }

    record Tags(List<String> tags, double[] values) {}

    public static void main(String[] args) {
        Point p = new Point(3, 4);
        System.out.println(p + " " + p.x() + " " + p.dist() + " " + new Point(2) + " " + Point.origin());
        System.out.println(p.equals(new Point(3, 4)) + " " + (p == new Point(3, 4)) + " " + (p.hashCode() == new Point(3, 4).hashCode()));
        System.out.println(p.plus(new Point(1, 1)));
        try {
            new Point(-1, 2);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
        List<Range> ranges = new ArrayList<>(List.of(new Range(0, 10), new Range(5, 7), new Range(1, 4)));
        Collections.sort(ranges);
        System.out.println(ranges);
        Named<Integer> n = new Named<>("count", 42);
        Named<List<String>> nl = new Named<>("list", List.of("a"));
        System.out.println(n + " " + nl + " " + n.value() * 2);
        Line line = new Line(new Point(0, 0), new Point(3, 4));
        System.out.println(line + " " + line.length());
        System.out.println(new Money(12345) + " " + new Money(7));
        Set<Point> set = new HashSet<>(List.of(new Point(1, 1), new Point(1, 1), new Point(2, 2)));
        System.out.println(set.size());
        Map<Point, String> map = new TreeMap<>(Comparator.comparingInt(Point::x).thenComparingInt(Point::y));
        map.put(new Point(2, 1), "b");
        map.put(new Point(1, 5), "a");
        map.put(new Point(2, 0), "c");
        System.out.println(map);
        Tags t = new Tags(List.of("x", "y"), new double[]{1.5});
        System.out.println(t.tags() + " " + t.values()[0] + " " + t.toString().startsWith("Tags[tags=[x, y], values=[D@"));
        Object o = line;
        if (o instanceof Line(Point(var x1, var y1), Point to) && to.x() > x1) {
            System.out.println("from " + x1 + "," + y1 + " to " + to);
        }
        record Local(String s, int n) {}
        System.out.println(new Local("loc", 1));
        System.out.println(new Point(1, 2).hashCode() + " " + new Named<>("a", null).hashCode() + " " + new Money(5).hashCode());
    }
}
