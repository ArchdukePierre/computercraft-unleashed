public class Main {
    public static void main(String[] args) {
        StringBuilder sb = new StringBuilder("hello world");
        sb.insert(0, ">> ").append('!').append(42).append(1.5).append(true);
        System.out.println(sb);
        sb.setCharAt(3, 'H');
        sb.deleteCharAt(sb.length() - 1);
        sb.delete(0, 3);
        System.out.println(sb + " " + sb.length() + " " + sb.indexOf("o") + " " + sb.lastIndexOf("o") + " " + sb.charAt(4));
        sb.replace(0, 5, "HOWDY");
        System.out.println(sb);
        System.out.println(new StringBuilder("racecar").reverse() + " " + new StringBuilder("abc").reverse());
        StringBuilder num = new StringBuilder();
        for (int i = 0; i < 5; i++) num.append(i).append(i < 4 ? "," : "");
        System.out.println(num + " " + num.substring(2) + " " + num.substring(2, 5));
        sb.setLength(5);
        System.out.println("[" + sb + "]");
        String s = "  Mixed Case\tText  ";
        System.out.println("[" + s.trim() + "] [" + s.strip() + "] [" + s.stripLeading() + "] [" + s.stripTrailing() + "]");
        System.out.println("abc".repeat(3) + " " + "".isEmpty() + " " + "  ".isBlank() + " " + "a,b,,c".split(",").length);
        System.out.println(String.join("|", "x", "y", "z") + " " + "Hello".chars().sum() + " " + "banana".indexOf('n', 3));
        System.out.println("Apple".compareTo("Banana") + " " + "apple".compareToIgnoreCase("APPLE") + " " + "b".compareTo("a"));
        System.out.println("mississippi".replace("ss", "SS") + " " + "a-b-c".replaceAll("-", "+") + " " + "aaa".replaceFirst("a", "b"));
        System.out.println("Title".toUpperCase() + " " + "Title".toLowerCase() + " " + "x".equals("x") + " " + "X".equalsIgnoreCase("x"));
        System.out.println("hello".startsWith("he") + " " + "hello".endsWith("lo") + " " + "hello".contains("ell") + " " + "hello".matches("h.*o"));
        System.out.println(String.valueOf(new char[]{'a', 'b'}) + " " + "abc".toCharArray().length + " " + String.valueOf(3.0f) + " " + "x".concat("y"));
    }
}
