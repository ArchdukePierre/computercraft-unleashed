public class Main {
    public static void main(String[] args) {
        String s = "  Hello, World! Hello!  ";
        System.out.println("[" + s.trim() + "] [" + s.strip() + "] [" + s.stripLeading() + "] [" + s.stripTrailing() + "]");
        String t = s.trim();
        System.out.println(t.length() + " " + t.indexOf("Hello") + " " + t.lastIndexOf("Hello") + " " + t.indexOf('o', 5) + " " + t.indexOf("xyz"));
        System.out.println(t.toUpperCase() + " " + t.toLowerCase());
        System.out.println(t.replace('l', 'L') + " | " + t.replace("Hello", "Bye") + " | " + t.replaceFirst("l+", "_") + " | " + t.replaceAll("[aeiou]", "*"));
        System.out.println(t.contains("World") + " " + t.startsWith("Hello") + " " + t.endsWith("!") + " " + t.startsWith("World", 7));
        System.out.println(t.substring(7) + " | " + t.substring(7, 12) + " | " + t.charAt(4) + " | " + t.codePointAt(0));
        System.out.println(String.join("-", "a", "b", "c") + " " + String.join("+", java.util.List.of("x", "y")));
        System.out.println("a,b,,c,".split(",").length + " " + "a,b,,c,".split(",", -1).length + " " + java.util.Arrays.toString("a1b22c333".split("\\d+")));
        System.out.println(java.util.Arrays.toString("one  two   three".split("\\s+")) + " " + java.util.Arrays.toString("a.b.c".split("\\.", 2)));
        System.out.println("abc".compareTo("abd") + " " + "b".compareTo("a") + " " + "apple".compareTo("app") + " " + "ABC".compareToIgnoreCase("abc") + " " + "Abc".equalsIgnoreCase("aBC"));
        System.out.println("ha".repeat(3) + " " + "".isEmpty() + " " + "  ".isBlank() + " " + " x ".isBlank());
        System.out.println(String.valueOf(3.5) + String.valueOf(true) + String.valueOf('c') + String.valueOf(42L) + String.valueOf(new char[]{'h', 'i'}));
        char[] cs = "hello".toCharArray();
        java.util.Arrays.sort(cs);
        System.out.println(new String(cs) + " " + String.valueOf(cs, 1, 3) + " " + new String(cs, 0, 2));
        System.out.println("Mississippi".chars().filter(c -> c == 's').count() + " " + "abc".chars().sum());
        System.out.println("tEsT".toUpperCase().equals("TEST") + " " + "x".concat("y").concat("z"));
        StringBuilder rev = new StringBuilder("racecar").reverse();
        System.out.println(rev + " " + rev.toString().equals("racecar"));
        System.out.println("%d items cost $%.2f".formatted(3, 9.5) + " " + String.format("%s", (Object) null));
        System.out.println("line1\nline2\nline3".lines().count() + " " + "  indent".indent(2).replace("\n", "|"));
        System.out.println("a-b-c".lastIndexOf('-') + " " + "hello".indexOf("") + " " + "".length());
        System.out.println("Java".matches("J.*a") + " " + "123".matches("\\d+") + " " + "12a".matches("\\d+"));
        String multi = "The quick brown fox";
        StringBuilder acr = new StringBuilder();
        for (String w : multi.split(" ")) acr.append(w.charAt(0));
        System.out.println(acr.toString().toUpperCase());
        System.out.println("hello world".substring(0, 1).toUpperCase() + "hello world".substring(1));
        String a = "hello";
        String b = "hel" + "lo";
        String c = new String("hello");
        String d = c.intern();
        System.out.println((a == b) + " " + (a == c) + " " + a.equals(c) + " " + (a == d));
        System.out.println("abc".contentEquals(new StringBuilder("abc")) + " " + "AbC".chars().map(Character::toLowerCase).mapToObj(ch -> String.valueOf((char) ch)).reduce("", String::concat));
        System.out.println("x=" + 1 + 2 + " " + (1 + 2) + "=y " + 'a' + 'b' + " " + ('a' + 'b') + " " + 1.0f + " " + 10L + " " + (char) 65);
        System.out.println("tab\there" + " quote\"s" + " back\\slash" + " uniA");
    }
}
