public class Main {
    static void level2(int x) {
        if (x > 1) throw new IllegalStateException("bad state " + x);
    }

    static void level1(int x) {
        try {
            level2(x);
        } catch (IllegalStateException e) {
            throw new RuntimeException("wrapped", e);
        }
    }

    public static void main(String[] args) {
        try {
            level1(5);
        } catch (RuntimeException e) {
            System.out.println("caught " + e.getMessage() + " cause=" + e.getCause().getMessage());
            e.printStackTrace();
        }
        Exception plain = new Exception("plain");
        plain.printStackTrace();
        StackTraceElement[] trace = new Throwable().getStackTrace();
        System.out.println(trace[0].getMethodName() + " " + trace[0].getLineNumber() + " " + trace[0].getClassName());
        System.err.println("to stderr");
        System.out.println("end");
    }
}
