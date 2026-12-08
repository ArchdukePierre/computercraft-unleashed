import java.util.*;
import java.util.function.*;

public class Main {
    static class Countdown implements Iterable<Integer> {
        private final int from;
        Countdown(int from) { this.from = from; }
        public Iterator<Integer> iterator() {
            return new Iterator<>() {
                int cur = from;
                public boolean hasNext() { return cur > 0; }
                public Integer next() {
                    if (cur <= 0) throw new NoSuchElementException();
                    return cur--;
                }
            };
        }
    }

    static class Matrix {
        final int[][] cells;
        Matrix(int n) { cells = new int[n][n]; }
        Matrix set(int r, int c, int v) { cells[r][c] = v; return this; }
        Matrix times(Matrix o) {
            int n = cells.length;
            Matrix m = new Matrix(n);
            for (int i = 0; i < n; i++)
                for (int j = 0; j < n; j++) {
                    int s = 0;
                    for (int k = 0; k < n; k++) s += cells[i][k] * o.cells[k][j];
                    m.cells[i][j] = s;
                }
            return m;
        }
        @Override public String toString() { return Arrays.deepToString(cells); }
    }

    public static void main(String[] args) {
        for (int x : new Countdown(4)) System.out.print(x + " ");
        System.out.println();
        Iterator<Integer> it = new Countdown(1).iterator();
        it.next();
        try { it.next(); } catch (NoSuchElementException e) { System.out.println("done"); }
        List<Integer> collected = new ArrayList<>();
        new Countdown(3).forEach(collected::add);
        System.out.println(collected);
        Matrix a = new Matrix(2).set(0, 0, 1).set(0, 1, 2).set(1, 0, 3).set(1, 1, 4);
        System.out.println(a.times(a) + " " + a.times(a).times(a));
        Runnable r = () -> System.out.println("run");
        r.run();
        int[] counter = {0};
        IntSupplier next = () -> ++counter[0];
        System.out.println(next.getAsInt() + next.getAsInt() + next.getAsInt() + " " + counter[0]);
        IntBinaryOperator gcd = new IntBinaryOperator() {
            public int applyAsInt(int x, int y) { return y == 0 ? x : applyAsInt(y, x % y); }
        };
        System.out.println(gcd.applyAsInt(84, 36) + " " + gcd.applyAsInt(17, 5));
        Comparator<String> byLen = new Comparator<>() {
            @Override public int compare(String x, String y) { return x.length() - y.length(); }
        };
        List<String> ws = new ArrayList<>(List.of("ccc", "a", "bb"));
        ws.sort(byLen.reversed());
        System.out.println(ws);
    }
}
