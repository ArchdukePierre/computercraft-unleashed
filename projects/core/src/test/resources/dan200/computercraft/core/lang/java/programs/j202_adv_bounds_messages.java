public class Main {
    static void t(Runnable r) {
        try {
            r.run();
            System.out.println("no exception");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    public static void main(String[] args) {
        StringBuilder sb = new StringBuilder("abc");
        t(() -> "abc".substring(5));
        t(() -> "abc".substring(-1));
        t(() -> "abc".substring(2, 1));
        t(() -> "abc".substring(1, 9));
        t(() -> "abc".subSequence(2, 1));
        t(() -> "abc".charAt(-1));
        t(() -> sb.substring(2, 1));
        t(() -> sb.substring(4));
        t(() -> sb.charAt(10));
        t(() -> sb.deleteCharAt(10));
        t(() -> sb.insert(10, "x"));
        t(() -> sb.setCharAt(5, 'x'));
        t(() -> sb.delete(5, 6));
        t(() -> sb.replace(4, 5, "x"));
        t(() -> Integer.parseInt(null));
        t(() -> new String(new char[] {'a', 'b'}, 1, 5));
    }
}
