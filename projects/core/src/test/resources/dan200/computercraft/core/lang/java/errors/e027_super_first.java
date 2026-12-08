public class Main {
    static class Base {
        Base(int x) { }
    }

    static class Child extends Base {
        Child() {
            System.out.println("child");
            super(1);
        }
    }

    public static void main(String[] args) {
        new Child();
    }
}
