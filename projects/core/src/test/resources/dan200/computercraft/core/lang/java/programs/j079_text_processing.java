import java.util.*;
import java.util.stream.*;

public class Main {
    public static void main(String[] args) {
        String text = """
            The quick brown fox
            jumps over the lazy dog.
              Indented line
            Last line""";
        String[] lines = text.split("\n");
        System.out.println(lines.length + " " + lines[2] + "|" + text.lines().count());
        Map<Character, Integer> vowels = new TreeMap<>();
        for (char c : text.toLowerCase().toCharArray()) if ("aeiou".indexOf(c) >= 0) vowels.merge(c, 1, Integer::sum);
        System.out.println(vowels);
        String words = Arrays.stream(text.split("\\s+")).map(w -> w.replaceAll("[^A-Za-z]", "")).filter(w -> !w.isEmpty())
            .map(String::toLowerCase).distinct().sorted(Comparator.comparing(String::length).reversed().thenComparing(w -> w)).limit(5)
            .collect(Collectors.joining(" "));
        System.out.println(words);
        String csv = "name,age,city\nann,30,oslo\nbob,25,rome\n";
        List<Map<String, String>> rows = new ArrayList<>();
        String[] all = csv.split("\n");
        String[] header = all[0].split(",");
        for (int i = 1; i < all.length; i++) {
            String[] parts = all[i].split(",");
            Map<String, String> row = new LinkedHashMap<>();
            for (int j = 0; j < header.length; j++) row.put(header[j], parts[j]);
            rows.add(row);
        }
        System.out.println(rows);
        String pal = "A man, a plan, a canal: Panama";
        String clean = pal.toLowerCase().replaceAll("[^a-z]", "");
        System.out.println(clean.equals(new StringBuilder(clean).reverse().toString()) + " " + clean.length());
        System.out.println(String.join(",", "a:b:c".split(":", 2)) + " " + "x1y22z333".split("\\d+").length + " " + Arrays.toString("2024-01-15".split("-")));
        StringBuilder acr = new StringBuilder();
        for (String w : "portable network graphics".split(" ")) acr.append(Character.toUpperCase(w.charAt(0)));
        System.out.println(acr + " " + "%s-%s".formatted("a", "b") + " " + "tab\tsep".indexOf('\t') + " " + "CamelCaseString".replaceAll("([A-Z])", "_$1").toLowerCase());
    }
}
