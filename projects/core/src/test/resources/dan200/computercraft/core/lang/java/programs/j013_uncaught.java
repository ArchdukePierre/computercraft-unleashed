public class Main {
    static int compute(int x) {
        return 100 / x;
    }

    public static void main(String[] args) {
        System.out.println("start");
        System.out.println(compute(5));
        System.out.println(compute(0));
    }
}
