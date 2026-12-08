import java.util.*;

public class Main {
    static class AppException extends Exception {
        final int code;
        AppException(String msg, int code, Throwable cause) {
            super(msg, cause);
            this.code = code;
        }
    }

    static class Resource implements AutoCloseable {
        final String name;
        Resource(String name) { this.name = name; System.out.println("open " + name); }
        @Override public void close() throws Exception {
            System.out.println("close " + name);
            if (name.equals("bad")) throw new IllegalStateException("close failed " + name);
        }
    }

    static int parse(String s) throws AppException {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            throw new AppException("bad number", 7, e);
        }
    }

    static String order() {
        StringBuilder sb = new StringBuilder();
        try {
            sb.append("try ");
            throw new RuntimeException("x");
        } catch (RuntimeException e) {
            sb.append("catch ");
            return sb.append("return").toString();
        } finally {
            sb.append(" finally");
            System.out.println("finally ran: " + sb);
        }
    }

    public static void main(String[] args) {
        try {
            System.out.println(parse("12"));
            System.out.println(parse("1x"));
        } catch (AppException e) {
            System.out.println(e.getMessage() + " " + e.code + " " + e.getCause().getClass().getName() + " " + e.getCause().getMessage());
        }
        System.out.println(order());
        try (Resource a = new Resource("a"); Resource b = new Resource("bad")) {
            System.out.println("body");
            throw new RuntimeException("body failed");
        } catch (Exception e) {
            System.out.println(e.getMessage() + " suppressed=" + e.getSuppressed().length + " " + e.getSuppressed()[0].getMessage());
        }
        try {
            Object o = "str";
            Integer i = (Integer) o;
        } catch (ClassCastException | NullPointerException e) {
            System.out.println("multi " + e.getClass().getSimpleName());
        }
        try {
            int[] a = new int[2];
            a[2] = 1;
        } catch (ArrayIndexOutOfBoundsException e) {
            System.out.println(e.getMessage());
        }
        try {
            List<Integer> l = new ArrayList<>();
            l.get(0);
        } catch (IndexOutOfBoundsException e) {
            System.out.println(e.getMessage());
        }
        try {
            Iterator<Integer> it = new ArrayList<Integer>().iterator();
            it.next();
        } catch (NoSuchElementException e) {
            System.out.println("no such element");
        }
        try {
            List<Integer> l = new ArrayList<>(List.of(1, 2, 3));
            for (Integer x : l) if (x == 2) l.remove(x);
        } catch (ConcurrentModificationException e) {
            System.out.println("concurrent modification");
        }
        RuntimeException r = new IllegalArgumentException("outer", new ArithmeticException("inner"));
        System.out.println(r + " | " + r.getCause() + " | " + new RuntimeException().getMessage());
    }
}
