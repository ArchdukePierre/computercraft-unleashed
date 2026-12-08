public class Main {
    public static void main(String[] args) {
        String s = "Hello, World";
        System.out.println(s.length());
        System.out.println(s.charAt(4));
        System.out.println(s.indexOf("o"));
        System.out.println(s.lastIndexOf('o'));
        System.out.println(s.substring(7));
        System.out.println(s.substring(0, 5));
        System.out.println(s.toUpperCase());
        System.out.println(s.toLowerCase());
        System.out.println(s.contains("World"));
        System.out.println(s.startsWith("Hell"));
        System.out.println(s.endsWith("x"));
        System.out.println(s.replace('l', 'L'));
        System.out.println(s.replace("World", "Java"));
        System.out.println("  trim me  ".trim() + "|");
        System.out.println("a,b,,c,".split(",").length);
        for (String part : "one two  three".split(" ")) System.out.println("[" + part + "]");
        System.out.println(String.join("-", "a", "b", "c"));
        System.out.println("abc".compareTo("abd"));
        System.out.println("apple".compareTo("banana"));
        System.out.println("a".compareTo("abc"));
        System.out.println("hello".equals("hello"));
        System.out.println("Hello".equalsIgnoreCase("hELLO"));
        System.out.println("ab".repeat(3));
        System.out.println("".isEmpty() + " " + "  ".isBlank());
        System.out.println(String.valueOf(42) + String.valueOf(true) + String.valueOf('c') + String.valueOf(1.5));
        char[] cs = s.toCharArray();
        System.out.println(cs.length + " " + cs[0]);
        System.out.println(new String(cs, 0, 5));
        System.out.println("x".concat("y"));
        System.out.println("Mississippi".indexOf("ss", 3));
        System.out.println("hello".chars().filter(ch -> ch == 'l').count());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) sb.append(i).append(',');
        sb.setLength(sb.length() - 1);
        System.out.println(sb);
        System.out.println(sb.reverse());
        System.out.println(new StringBuilder("abcdef").insert(3, "XYZ").deleteCharAt(0).toString());
        System.out.println("tab\there" + " quote\" backslash\\");
    }
}
