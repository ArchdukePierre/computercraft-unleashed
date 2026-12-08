public class Main {
    public static void main(String[] args) {
        outer:
        for (int i = 0; i < 5; i++) {
            for (int j = 0; j < 5; j++) {
                if (j == 3) continue outer;
                if (i == 3) break outer;
                System.out.print(i + "" + j + " ");
            }
        }
        System.out.println();
        int n = 0;
        search:
        while (true) {
            n++;
            for (int k = 2; k < n; k++) {
                if (n % k == 0) continue search;
            }
            if (n > 20) break;
            System.out.print(n + " ");
        }
        System.out.println();
        block:
        {
            System.out.println("in block");
            if (n > 0) break block;
            System.out.println("not printed");
        }
        int count = 0;
        do {
            count += 3;
        } while (count < 10);
        System.out.println(count);
        int i = 10;
        while (i-- > 0) {
            if (i % 2 == 0) continue;
            if (i < 4) break;
            System.out.print(i + ",");
        }
        System.out.println();
        for (int a = 0, b = 10; a < b; a += 3, b -= 2) System.out.print("(" + a + "," + b + ")");
        System.out.println();
        int[][] grid = {{1, 2, 3}, {4, -5, 6}, {7, 8, 9}};
        int found = -1;
        scan:
        for (int[] row : grid) {
            for (int v : row) {
                if (v < 0) {
                    found = v;
                    break scan;
                }
            }
        }
        System.out.println("found " + found);
        for (;;) {
            if (++count > 15) break;
        }
        System.out.println(count);
        loop:
        for (int x = 0; x < 3; x++) {
            switch (x) {
                case 0:
                    System.out.println("zero");
                    continue loop;
                case 1:
                    System.out.println("one");
                    break loop;
                default:
                    System.out.println("never");
            }
        }
    }
}
