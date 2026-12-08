public class Main {
    static void risky() throws Exception {
        throw new Exception("boom");
    }

    public static void main(String[] args) {
        risky();
    }
}
