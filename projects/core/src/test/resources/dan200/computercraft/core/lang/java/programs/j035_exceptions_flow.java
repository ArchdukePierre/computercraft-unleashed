public class Main {
    static int count = 0;

    static int tricky() {
        int x = 1;
        try {
            x = 2;
            return x;
        } finally {
            x = 3;
            System.out.println("finally x=" + x);
        }
    }

    @SuppressWarnings("finally")
    static int override() {
        try {
            throw new RuntimeException("lost");
        } finally {
            return 42;
        }
    }

    static void level3(int n) {
        if (n == 0) throw new UnsupportedOperationException("deep failure");
        level3(n - 1);
    }

    static void retry() {
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                count++;
                if (attempt < 3) throw new RuntimeException("attempt " + attempt);
                System.out.println("succeeded on " + attempt);
                break;
            } catch (RuntimeException e) {
                System.out.println("retry after " + e.getMessage());
                continue;
            } finally {
                System.out.println("cleanup " + attempt);
            }
        }
    }

    public static void main(String[] args) {
        System.out.println(tricky());
        System.out.println(override());
        try {
            level3(3);
        } catch (UnsupportedOperationException e) {
            System.out.println(e);
        }
        retry();
        System.out.println("count " + count);
        outer:
        for (int i = 0; i < 3; i++) {
            try {
                if (i == 1) break outer;
                System.out.println("i=" + i);
            } finally {
                System.out.println("leaving " + i);
            }
        }
        try {
            throw new Error("custom error");
        } catch (Throwable t) {
            System.out.println(t.getClass().getName() + ": " + t.getMessage());
        }
        try {
            Object o = null;
            o.toString();
        } catch (Exception e) {
            System.out.println(e.getClass().getSimpleName());
        }
        Exception chained = new Exception("top", new RuntimeException("middle", new IllegalArgumentException("root")));
        Throwable t = chained;
        while (t != null) {
            System.out.println("-> " + t);
            t = t.getCause();
        }
    }
}
