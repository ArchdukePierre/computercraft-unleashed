public class Main {
    static class Point {
        private final int x;
        private final int y;

        Point(int x, int y) {
            this.x = x;
            this.y = y;
        }

        int getX() { return x; }
        int getY() { return y; }

        double distance(Point other) {
            int dx = x - other.x, dy = y - other.y;
            return Math.sqrt(dx * dx + dy * dy);
        }

        @Override
        public String toString() {
            return "(" + x + ", " + y + ")";
        }
    }

    static class Counter {
        static int instances = 0;
        int value;

        Counter() {
            this(10);
        }

        Counter(int start) {
            value = start;
            instances++;
        }

        void increment() { value++; }
    }

    public static void main(String[] args) {
        Point p = new Point(3, 4);
        Point q = new Point(0, 0);
        System.out.println(p);
        System.out.println(p.distance(q));
        System.out.println(p.getX() + p.getY());
        Counter c1 = new Counter();
        Counter c2 = new Counter(5);
        c1.increment();
        c2.increment();
        c2.increment();
        System.out.println(c1.value + " " + c2.value + " " + Counter.instances);
        System.out.println("Point: " + p);
    }
}
