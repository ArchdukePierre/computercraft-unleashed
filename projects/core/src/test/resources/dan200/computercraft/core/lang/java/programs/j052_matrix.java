public class Main {
    static int[][] multiply(int[][] a, int[][] b) {
        int n = a.length, m = b[0].length, k = b.length;
        int[][] c = new int[n][m];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < m; j++) {
                int s = 0;
                for (int x = 0; x < k; x++) s += a[i][x] * b[x][j];
                c[i][j] = s;
            }
        return c;
    }

    static int[][] transpose(int[][] a) {
        int[][] t = new int[a[0].length][a.length];
        for (int i = 0; i < a.length; i++)
            for (int j = 0; j < a[0].length; j++) t[j][i] = a[i][j];
        return t;
    }

    static long det(long[][] m) {
        int n = m.length;
        if (n == 1) return m[0][0];
        long d = 0;
        for (int c = 0; c < n; c++) {
            long[][] sub = new long[n - 1][n - 1];
            for (int i = 1; i < n; i++) {
                int cc = 0;
                for (int j = 0; j < n; j++) {
                    if (j == c) continue;
                    sub[i - 1][cc++] = m[i][j];
                }
            }
            d += (c % 2 == 0 ? 1 : -1) * m[0][c] * det(sub);
        }
        return d;
    }

    static void print(int[][] m) {
        for (int[] row : m) {
            StringBuilder sb = new StringBuilder();
            for (int v : row) sb.append(String.format("%5d", v));
            System.out.println(sb);
        }
    }

    public static void main(String[] args) {
        int[][] a = {{1, 2, 3}, {4, 5, 6}};
        int[][] b = {{7, 8}, {9, 10}, {11, 12}};
        print(multiply(a, b));
        print(transpose(a));
        System.out.println(det(new long[][]{{2, -3, 1}, {2, 0, -1}, {1, 4, 5}}));
        int[][] jag = new int[4][];
        for (int i = 0; i < jag.length; i++) {
            jag[i] = new int[i + 1];
            jag[i][0] = jag[i][i] = 1;
            for (int j = 1; j < i; j++) jag[i][j] = jag[i - 1][j - 1] + jag[i - 1][j];
        }
        for (int[] row : jag) System.out.println(java.util.Arrays.toString(row));
        double[][] id = new double[3][3];
        for (int i = 0; i < 3; i++) id[i][i] = 1;
        System.out.println(java.util.Arrays.deepToString(id));
        char[][] board = new char[3][3];
        for (char[] row : board) java.util.Arrays.fill(row, '.');
        board[1][1] = 'X';
        board[0][2] = 'O';
        for (char[] row : board) System.out.println(new String(row));
        int[][][] cube = new int[2][3][4];
        cube[1][2][3] = 7;
        System.out.println(cube.length + " " + cube[0].length + " " + cube[0][0].length + " " + cube[1][2][3]);
        String[][] names = {{"a", "b"}, {"c"}};
        System.out.println(java.util.Arrays.deepToString(names) + " " + names[1].length);
        int[][] spiral = new int[4][4];
        int val = 1, top = 0, bottom = 3, left = 0, right = 3;
        while (val <= 16) {
            for (int i = left; i <= right; i++) spiral[top][i] = val++;
            top++;
            for (int i = top; i <= bottom; i++) spiral[i][right] = val++;
            right--;
            for (int i = right; i >= left; i--) spiral[bottom][i] = val++;
            bottom--;
            for (int i = bottom; i >= top; i--) spiral[i][left] = val++;
            left++;
        }
        print(spiral);
    }
}
