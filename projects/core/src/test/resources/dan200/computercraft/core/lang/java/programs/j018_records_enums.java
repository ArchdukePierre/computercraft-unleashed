import java.util.*;

public class Main {
    record Point(int x, int y) {
        Point {
            if (x < 0) throw new IllegalArgumentException("negative x");
        }

        Point scale(int k) { return new Point(x * k, y * k); }

        static Point origin() { return new Point(0, 0); }
    }

    record Pair<A, B>(A first, B second) {}

    enum Planet {
        MERCURY(3.303e+23, 2.4397e6),
        EARTH(5.976e+24, 6.37814e6);

        private final double mass;
        private final double radius;

        Planet(double mass, double radius) {
            this.mass = mass;
            this.radius = radius;
        }

        double surfaceGravity() {
            return 6.67300E-11 * mass / (radius * radius);
        }
    }

    enum Op {
        ADD("+") {
            int apply(int a, int b) { return a + b; }
        },
        MUL("*") {
            int apply(int a, int b) { return a * b; }
        };

        final String symbol;

        Op(String symbol) { this.symbol = symbol; }

        abstract int apply(int a, int b);
    }

    public static void main(String[] args) {
        Point p = new Point(1, 2);
        System.out.println(p);
        System.out.println(p.x() + " " + p.y());
        System.out.println(p.equals(new Point(1, 2)) + " " + (p == new Point(1, 2)));
        System.out.println(p.hashCode() == new Point(1, 2).hashCode());
        System.out.println(p.scale(3));
        System.out.println(Point.origin());
        Pair<String, Integer> pair = new Pair<>("age", 42);
        System.out.println(pair + " " + pair.first() + " " + pair.second());
        try {
            new Point(-1, 0);
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
        for (Planet pl : Planet.values()) System.out.printf("%s %.2f%n", pl, pl.surfaceGravity());
        System.out.println(Planet.valueOf("EARTH").ordinal());
        System.out.println(Planet.EARTH.compareTo(Planet.MERCURY));
        System.out.println(Planet.EARTH.name());
        for (Op op : Op.values()) System.out.println(op + " " + op.symbol + " " + op.apply(3, 4));
        Map<Op, Integer> em = new EnumMap<>(Op.class);
        em.put(Op.MUL, 2);
        em.put(Op.ADD, 1);
        System.out.println(em);
        Set<Point> set = new HashSet<>();
        set.add(new Point(1, 1));
        set.add(new Point(1, 1));
        System.out.println(set.size());
        record Local(String s, double d) {}
        System.out.println(new Local("x", 1.0));
        try {
            Planet.valueOf("PLUTO");
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
    }
}
