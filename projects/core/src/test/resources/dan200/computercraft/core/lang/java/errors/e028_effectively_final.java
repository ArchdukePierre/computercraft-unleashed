public class Main {
    public static void main(String[] args) {
        int counter = 0;
        Runnable r = () -> counter++;
        r.run();
        System.out.println(counter);
    }
}
