import java.util.Arrays;

public class Main {
    public static void main(String[] args) {
        int[] a = {5, 3, 9, 1, 7};
        System.out.println(a.length);
        System.out.println(Arrays.toString(a));
        Arrays.sort(a);
        System.out.println(Arrays.toString(a));
        int[] b = new int[4];
        System.out.println(Arrays.toString(b));
        double[] d = new double[3];
        d[1] = 2.5;
        System.out.println(Arrays.toString(d));
        boolean[] flags = new boolean[2];
        System.out.println(Arrays.toString(flags));
        String[] names = new String[3];
        names[0] = "x";
        System.out.println(Arrays.toString(names));
        char[] cs = {'d', 'a', 'c', 'b'};
        Arrays.sort(cs);
        System.out.println(Arrays.toString(cs));
        int[][] grid = new int[3][4];
        grid[1][2] = 7;
        System.out.println(Arrays.deepToString(grid));
        int[][] jag = {{1}, {2, 3}, {4, 5, 6}};
        for (int[] row : jag) System.out.println(Arrays.toString(row));
        int[] copy = Arrays.copyOf(a, 7);
        System.out.println(Arrays.toString(copy));
        System.out.println(Arrays.toString(Arrays.copyOfRange(a, 1, 3)));
        int[] filled = new int[5];
        Arrays.fill(filled, 9);
        System.out.println(Arrays.toString(filled));
        System.out.println(Arrays.equals(new int[]{1, 2}, new int[]{1, 2}));
        System.out.println(Arrays.binarySearch(a, 7));
        Integer[] boxed = {3, 1, 2};
        Arrays.sort(boxed, (x, y) -> y - x);
        System.out.println(Arrays.toString(boxed));
        System.out.println(Arrays.asList(1, 2, 3));
        System.out.println(Arrays.stream(a).sum());
        int sum = 0;
        for (int v : a) sum += v;
        System.out.println(sum);
        String[] words = {"pear", "apple", "fig"};
        Arrays.sort(words);
        System.out.println(String.join(" ", words));
        long[] ls = {3L, 1L, 2L};
        Arrays.sort(ls);
        System.out.println(Arrays.toString(ls));
    }
}
