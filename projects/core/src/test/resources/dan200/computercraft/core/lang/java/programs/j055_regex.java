import java.util.*;
import java.util.regex.*;

public class Main {
    public static void main(String[] args) {
        Pattern p = Pattern.compile("(\\w+)@(\\w+)\\.com");
        Matcher m = p.matcher("contact: alice@example.com, bob@test.com; nobody@nowhere.org");
        while (m.find()) System.out.println(m.group() + " user=" + m.group(1) + " host=" + m.group(2) + " at " + m.start() + "-" + m.end());
        System.out.println("2024-01-15".matches("\\d{4}-\\d{2}-\\d{2}") + " " + Pattern.matches("[a-c]+", "abcab"));
        System.out.println("a1b2c3".replaceAll("\\d", "#") + " " + "hello world".replaceAll("(\\w+) (\\w+)", "$2 $1") + " " + "x".replaceAll("", "-"));
        System.out.println(Arrays.toString("one, two;three  four".split("[,;\\s]+")));
        Matcher dates = Pattern.compile("(?<year>\\d{4})-(?<month>\\d{2})").matcher("Due 2023-07 and 2024-12");
        while (dates.find()) System.out.println(dates.group("month") + "/" + dates.group("year"));
        Pattern ci = Pattern.compile("hello", Pattern.CASE_INSENSITIVE);
        System.out.println(ci.matcher("Say HeLLo").find() + " " + ci.matcher("bye").find());
        Matcher full = Pattern.compile("(\\d+)([a-z]*)").matcher("123abc");
        System.out.println(full.matches() + " " + full.group(1) + " " + full.group(2) + " " + full.groupCount());
        System.out.println("aaa".replaceAll("a*", "X") + " " + "abc".replaceAll("b?", "_"));
        System.out.println("The  rain in   Spain".replaceAll(" +", " ") + " | " + "CamelCaseString".replaceAll("([A-Z])", "_$1").toLowerCase());
        System.out.println(Pattern.compile(",").splitAsStream("a,b,c").toList() + " " + Pattern.quote("1.5") + " " + "1.5".matches(Pattern.quote("1.5")));
        Matcher greedy = Pattern.compile("<.+>").matcher("<a><b>");
        Matcher lazy = Pattern.compile("<.+?>").matcher("<a><b>");
        greedy.find();
        lazy.find();
        System.out.println(greedy.group() + " " + lazy.group());
        System.out.println("price: $45.99, tax: $3.50".replaceAll("\\$(\\d+)\\.(\\d+)", "$1 dollars $2 cents"));
        StringBuilder sb = new StringBuilder();
        Matcher words = Pattern.compile("\\b(\\w)(\\w*)\\b").matcher("make each word title case");
        while (words.find()) words.appendReplacement(sb, words.group(1).toUpperCase() + words.group(2));
        words.appendTail(sb);
        System.out.println(sb);
        System.out.println("tel: 555-1234 or 555-9876".replaceFirst("\\d{3}-\\d{4}", "XXX-XXXX"));
        System.out.println(Pattern.compile("^\\s*#").matcher("   # comment").find() + " " + "abcabc".lastIndexOf("bc") + " " + "a+b".split("\\+").length);
        Matcher back = Pattern.compile("(\\w)\\1").matcher("hello bookkeeper");
        List<String> doubles = new ArrayList<>();
        while (back.find()) doubles.add(back.group());
        System.out.println(doubles);
        System.out.println("A1B2".chars().filter(Character::isDigit).map(c -> c - '0').sum() + " " + "x-y_z".split("[-_]").length);
    }
}
