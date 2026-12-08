public class Main {
    public static void main(String[] args) {
        for (int i = 1; i <= 15; i++) {
            if (i % 15 == 0) System.out.println("FizzBuzz");
            else if (i % 3 == 0) System.out.println("Fizz");
            else if (i % 5 == 0) System.out.println("Buzz");
            else System.out.println(i);
        }
        int n = 0;
        while (n < 3) {
            System.out.println("while " + n);
            n++;
        }
        do {
            System.out.println("do " + n);
            n--;
        } while (n > 1);
        outer:
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                if (j == 2) continue outer;
                if (i == 2) break outer;
                System.out.println(i + "," + j);
            }
        }
        int total = 0;
        for (int i = 10; i > 0; i -= 3) total += i;
        System.out.println(total);
        for (int i = 0, j = 10; i < j; i++, j--) System.out.print(i + j + " ");
        System.out.println();
        int k = 5;
        int r = k > 3 ? k * 2 : k / 2;
        System.out.println(r);
        boolean flag = false;
        System.out.println(!flag && k > 2 || k < 0);
    }
}
