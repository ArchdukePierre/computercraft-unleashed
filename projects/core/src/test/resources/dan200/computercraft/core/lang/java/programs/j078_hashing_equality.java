import java.util.*;

public class Main {
    static final class Point {
        final int x, y;
        Point(int x, int y) { this.x = x; this.y = y; }
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Point p)) return false;
            return x == p.x && y == p.y;
        }
        @Override public int hashCode() { return Objects.hash(x, y); }
        @Override public String toString() { return "(" + x + "," + y + ")"; }
    }

    public static void main(String[] args) {
        Set<Point> pts = new HashSet<>();
        pts.add(new Point(1, 2));
        pts.add(new Point(1, 2));
        pts.add(new Point(2, 1));
        System.out.println(pts.size() + " " + pts.contains(new Point(2, 1)) + " " + new Point(1, 2).hashCode() + " " + Objects.hash(1, 2, 3));
        Map<Point, String> names = new HashMap<>();
        names.put(new Point(0, 0), "origin");
        System.out.println(names.get(new Point(0, 0)) + " " + names.containsKey(new Point(0, 1)));
        Integer a = 127, b = 127, c = 128, d = 128;
        System.out.println((a == b) + " " + (c == d) + " " + c.equals(d) + " " + Integer.valueOf(5).equals(5L));
        String s1 = "hi", s2 = "hi", s3 = new String("hi");
        System.out.println((s1 == s2) + " " + (s1 == s3) + " " + s1.equals(s3) + " " + (s1 == s3.intern()));
        System.out.println("hello".hashCode() + " " + "".hashCode() + " " + Boolean.hashCode(true) + " " + Long.hashCode(1L << 40) + " " + Double.hashCode(1.5));
        System.out.println(List.of(1, 2, 3).equals(Arrays.asList(1, 2, 3)) + " " + Set.of(1, 2).equals(new HashSet<>(List.of(2, 1))) + " " + Map.of("a", 1).equals(new HashMap<>(Map.of("a", 1))));
        System.out.println(Objects.equals(null, null) + " " + Objects.equals("a", null) + " " + Objects.requireNonNullElse(null, "dflt") + " " + Objects.toString(null) + " " + Objects.isNull(null));
        try {
            Objects.requireNonNull(null, "must not be null");
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        Map<String, List<Integer>> multi = new TreeMap<>();
        String[] keys = {"b", "a", "b", "c", "a", "b"};
        for (int i = 0; i < keys.length; i++) multi.computeIfAbsent(keys[i], k -> new ArrayList<>()).add(i);
        System.out.println(multi);
        Map<String, Integer> wc = new TreeMap<>();
        for (String w : "to be or not to be".split(" ")) wc.merge(w, 1, Integer::sum);
        wc.compute("be", (k, v) -> v == null ? 1 : v * 10);
        wc.computeIfPresent("or", (k, v) -> null);
        wc.putIfAbsent("not", 99);
        System.out.println(wc);
    }
}
