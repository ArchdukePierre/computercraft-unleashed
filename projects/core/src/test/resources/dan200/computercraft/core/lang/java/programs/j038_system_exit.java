public class Main {
    public static void main(String[] args) {
        System.out.println("before");
        try {
            System.out.println("in try");
            System.exit(0);
        } finally {
            System.out.println("finally should not print");
        }
    }
}
