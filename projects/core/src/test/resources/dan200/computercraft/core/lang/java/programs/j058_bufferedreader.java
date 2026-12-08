import java.io.*;
import java.util.*;

public class Main {
    public static void main(String[] args) throws IOException {
        BufferedReader br = new BufferedReader(new InputStreamReader(System.in));
        int n = Integer.parseInt(br.readLine().trim());
        List<int[]> pairs = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            StringTokenizer st = new StringTokenizer(br.readLine());
            pairs.add(new int[]{Integer.parseInt(st.nextToken()), Integer.parseInt(st.nextToken())});
        }
        pairs.sort((a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(b[1], a[1]));
        StringBuilder out = new StringBuilder();
        for (int[] p : pairs) out.append(p[0]).append(' ').append(p[1]).append('\n');
        System.out.print(out);
        String line;
        int lines = 0;
        while ((line = br.readLine()) != null) {
            lines++;
            System.out.println(lines + ": " + new StringBuilder(line).reverse());
        }
        System.out.println("done " + lines);
        PrintWriter pw = new PrintWriter(new BufferedWriter(new OutputStreamWriter(System.out)));
        pw.println("via PrintWriter");
        pw.printf("%d-%s%n", 7, "x");
        pw.flush();
    }
}
