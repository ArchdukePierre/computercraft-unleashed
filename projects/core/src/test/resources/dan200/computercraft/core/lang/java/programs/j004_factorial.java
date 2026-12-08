public class Main {
    static long factorial(int n) {
        return n <= 1 ? 1 : n * factorial(n - 1);
    }

    static int fib(int n) {
        int a = 0, b = 1;
        for (int i = 0; i < n; i++) {
            int t = a + b;
            a = b;
            b = t;
        }
        return a;
    }

    public static void main(String[] args) {
        for (int i = 0; i <= 25; i++) {
            System.out.println(i + "! = " + factorial(i));
        }
        System.out.println(fib(46));
        System.out.println(fib(47));
        long sum = 0;
        for (int i = 1; i <= 100000; i++) sum += (long) i * i;
        System.out.println(sum);
    }
}
