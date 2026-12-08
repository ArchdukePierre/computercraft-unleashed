public class Main {
    public static void main(String[] args) {
        Other o = new Other();
        System.out.println(o.secret);
    }
}

class Other {
    private int secret = 42;
}
