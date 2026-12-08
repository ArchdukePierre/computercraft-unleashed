import java.util.Scanner;

public class Main {
    public static void main(String[] args) {
        Scanner sc = new Scanner(System.in);
        int n = sc.nextInt();
        long sum = 0;
        int max = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            int v = sc.nextInt();
            sum += v;
            max = Math.max(max, v);
        }
        sc.nextLine();
        String name = sc.nextLine();
        double d = sc.nextDouble();
        String word = sc.next();
        boolean b = sc.nextBoolean();
        System.out.println("sum=" + sum + " max=" + max);
        System.out.println("name=[" + name + "] d=" + d + " word=" + word + " b=" + b);
        while (sc.hasNextInt()) System.out.print(sc.nextInt() * 2 + " ");
        System.out.println();
        System.out.println(sc.hasNext() + " " + sc.next() + " " + sc.hasNextLine());
        sc.nextLine();
        while (sc.hasNextLine()) {
            String line = sc.nextLine();
            System.out.println("line: '" + line + "' words=" + (line.isBlank() ? 0 : line.trim().split("\\s+").length));
        }
        sc.close();
    }
}
