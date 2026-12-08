import java.util.*;

public class Main {
    static class Point {
        final int x, y;

        Point(int x, int y) { this.x = x; this.y = y; }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Point)) return false;
            Point p = (Point) o;
            return x == p.x && y == p.y;
        }

        @Override
        public int hashCode() { return Objects.hash(x, y); }

        @Override
        public String toString() { return "P(" + x + "," + y + ")"; }
    }

    static class Employee implements Comparable<Employee> {
        String name;
        double salary;

        Employee(String name, double salary) { this.name = name; this.salary = salary; }

        public int compareTo(Employee o) { return name.compareTo(o.name); }

        public String toString() { return name + ":" + salary; }
    }

    public static void main(String[] args) {
        Set<Point> pts = new HashSet<>();
        pts.add(new Point(1, 2));
        pts.add(new Point(1, 2));
        pts.add(new Point(2, 1));
        pts.add(new Point(0, 0));
        System.out.println(pts.size() + " " + pts.contains(new Point(2, 1)));
        System.out.println(pts);
        Map<Point, String> names = new HashMap<>();
        names.put(new Point(5, 5), "center");
        System.out.println(names.get(new Point(5, 5)));
        System.out.println(new Point(3, 4).hashCode() + " " + Objects.hash(3, 4) + " " + Arrays.hashCode(new int[]{3, 4}));
        List<Employee> staff = new ArrayList<>(List.of(new Employee("Zoe", 5000), new Employee("Adam", 7000.5), new Employee("Mia", 6000)));
        Collections.sort(staff);
        System.out.println(staff);
        staff.sort(Comparator.comparingDouble(e -> -e.salary));
        System.out.println(staff);
        System.out.println("abc".hashCode() + " " + Integer.valueOf(42).hashCode() + " " + Boolean.TRUE.hashCode() + " " + Character.valueOf('A').hashCode());
        System.out.println(Double.valueOf(1.5).hashCode() + " " + Long.valueOf(1L << 40).hashCode() + " " + "".hashCode());
        System.out.println(List.of(1, 2, 3).hashCode() + " " + Set.of(1, 2, 3).hashCode() + " " + Map.of("a", 1).hashCode());
        System.out.println(new Point(1, 2).equals(new Point(1, 2)) + " " + new Point(1, 2).equals("x"));
    }
}
