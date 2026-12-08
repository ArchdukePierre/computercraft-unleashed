public class Main {
    public static void main(String[] args) {
        outer:
        for (int i = 0; i < 5; i++) {
            for (int j = 0; j < 5; j++) {
                if (j == 3) continue outer;
                if (i == 3) break outer;
                System.out.print(i * 10 + j + " ");
            }
        }
        System.out.println();
        int found = -1;
        search:
        for (int a = 1; a < 20; a++) {
            for (int b = a; b < 20; b++) {
                for (int c = b; c < 30; c++) {
                    if (a * a + b * b == c * c && a + b + c == 24) {
                        found = a * 100 + b * 10 + c;
                        break search;
                    }
                }
            }
        }
        System.out.println(found);
        int n = 0;
        loop:
        while (true) {
            n++;
            switch (n % 4) {
                case 0: continue loop;
                case 3: if (n > 10) break loop;
                default: System.out.print(n + ",");
            }
        }
        System.out.println(" n=" + n);
        block: {
            if (n > 5) break block;
            System.out.println("not printed");
        }
        int k = 0;
        do {
            k += 3;
            if (k % 2 == 0) continue;
            System.out.print(k + " ");
        } while (k < 20);
        System.out.println();
        for (int i = 0, j = 10; i < j; i += 2, j -= 3) System.out.print("(" + i + "," + j + ")");
        System.out.println();
        int total = 0;
        for (int i = 10; i >= 0; i -= 4) total += i;
        for (long l = 1; l < 1_000_000_000_000L; l *= 10) total++;
        System.out.println(total);
    }
}
