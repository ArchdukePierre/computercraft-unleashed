import java.util.*;

public class Main {
    static int[][] multiply(int[][] a, int[][] b) {
        int n = a.length, m = b[0].length, k = b.length;
        int[][] c = new int[n][m];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < m; j++)
                for (int x = 0; x < k; x++)
                    c[i][j] += a[i][x] * b[x][j];
        return c;
    }

    static int[][] transpose(int[][] a) {
        int[][] t = new int[a[0].length][a.length];
        for (int i = 0; i < a.length; i++)
            for (int j = 0; j < a[0].length; j++)
                t[j][i] = a[i][j];
        return t;
    }

    static long determinant(long[][] m) {
        int n = m.length;
        if (n == 1) return m[0][0];
        if (n == 2) return m[0][0] * m[1][1] - m[0][1] * m[1][0];
        long det = 0;
        for (int c = 0; c < n; c++) {
            long[][] sub = new long[n - 1][n - 1];
            for (int i = 1; i < n; i++) {
                int col = 0;
                for (int j = 0; j < n; j++) {
                    if (j == c) continue;
                    sub[i - 1][col++] = m[i][j];
                }
            }
            det += (c % 2 == 0 ? 1 : -1) * m[0][c] * determinant(sub);
        }
        return det;
    }

    public static void main(String[] args) {
        int[][] a = {{1, 2, 3}, {4, 5, 6}};
        int[][] b = {{7, 8}, {9, 10}, {11, 12}};
        System.out.println(Arrays.deepToString(multiply(a, b)) + " " + Arrays.deepToString(transpose(a)));
        long[][] m = {{2, -3, 1}, {2, 0, -1}, {1, 4, 5}};
        System.out.println(determinant(m) + " " + determinant(new long[][]{{1, 2, 3, 4}, {5, 6, 7, 8}, {2, 6, 4, 8}, {3, 1, 1, 2}}));
        char[][] board = new char[3][3];
        for (char[] row : board) Arrays.fill(row, '.');
        board[1][1] = 'X';
        board[0][2] = 'O';
        for (char[] row : board) System.out.println(new String(row));
        int[][] jagged = new int[4][];
        for (int i = 0; i < jagged.length; i++) {
            jagged[i] = new int[i + 1];
            jagged[i][0] = jagged[i][i] = 1;
            for (int j = 1; j < i; j++) jagged[i][j] = jagged[i - 1][j - 1] + jagged[i - 1][j];
        }
        System.out.println(Arrays.deepToString(jagged));
        int[][][] cube = new int[2][3][4];
        cube[1][2][3] = 7;
        System.out.println(cube.length + " " + cube[0].length + " " + cube[0][0].length + " " + cube[1][2][3] + " " + Arrays.stream(cube[1][2]).sum());
        String[][] names = {{"a", "b"}, {"c"}};
        System.out.println(Arrays.deepToString(names) + " " + names[1].length + " " + Arrays.toString(names[0]));
        int[][] grid = new int[5][5];
        int r = 0, c = 0, dr = 0, dc = 1;
        for (int v = 1; v <= 25; v++) {
            grid[r][c] = v;
            int nr = r + dr, nc = c + dc;
            if (nr < 0 || nr >= 5 || nc < 0 || nc >= 5 || grid[nr][nc] != 0) {
                int t = dr; dr = dc; dc = -t;
                nr = r + dr; nc = c + dc;
            }
            r = nr; c = nc;
        }
        for (int[] row : grid) {
            StringBuilder sb = new StringBuilder();
            for (int v : row) sb.append(String.format("%3d", v));
            System.out.println(sb);
        }
    }
}
