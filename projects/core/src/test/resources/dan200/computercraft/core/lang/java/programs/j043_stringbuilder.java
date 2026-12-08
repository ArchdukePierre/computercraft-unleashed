public class Main {
    public static void main(String[] args) {
        StringBuilder sb = new StringBuilder();
        sb.append("abc").append(1).append('x').append(2.5).append(true).append(10L).append((Object) null).append(new char[]{'!', '?'});
        System.out.println(sb + " " + sb.length());
        sb.insert(0, "START-").insert(3, 99);
        System.out.println(sb);
        sb.delete(0, 6);
        System.out.println(sb);
        sb.deleteCharAt(0);
        System.out.println(sb + " " + sb.charAt(2) + " " + sb.indexOf("x") + " " + sb.lastIndexOf("e"));
        sb.setCharAt(0, 'Z');
        sb.replace(1, 3, "[REPL]");
        System.out.println(sb);
        sb.setLength(5);
        System.out.println(sb + "|" + sb.length());
        sb.reverse();
        System.out.println(sb);
        StringBuilder s2 = new StringBuilder("hello world");
        System.out.println(s2.substring(6) + " " + s2.substring(0, 5) + " " + s2.toString().toUpperCase());
        StringBuilder table = new StringBuilder();
        for (int i = 1; i <= 3; i++) {
            for (int j = 1; j <= 3; j++) table.append(String.format("%4d", i * j));
            table.append('\n');
        }
        System.out.print(table);
        StringBuilder empty = new StringBuilder(100);
        System.out.println("[" + empty + "] " + empty.isEmpty() + " " + empty.length());
        StringBuilder chain = new StringBuilder("a");
        for (int i = 0; i < 5; i++) chain.append(chain.length());
        System.out.println(chain);
        System.out.println(new StringBuilder("abc").compareTo(new StringBuilder("abd")) + " " + new StringBuilder("x").equals(new StringBuilder("x")));
        StringBuffer buf = new StringBuffer("buffer");
        buf.append('!').insert(0, '>');
        System.out.println(buf + " " + buf.length());
        StringBuilder codes = new StringBuilder();
        "AZ".chars().forEach(c -> codes.append(c).append(' '));
        System.out.println(codes.toString().trim());
        StringBuilder nums = new StringBuilder();
        nums.append(1).append('+').append(2).append('=').append(1 + 2);
        System.out.println(nums);
        char[] dst = new char[3];
        new StringBuilder("abcdef").getChars(1, 4, dst, 0);
        System.out.println(new String(dst));
    }
}
