import java.util.*;
import java.util.stream.*;

public class Main {
    public static void main(String[] args) {
        String text = "It was the best of times, it was the worst of times, it was the age of wisdom, "
            + "it was the age of foolishness, it was the epoch of belief, it was the epoch of incredulity";
        Map<String, Integer> freq = new HashMap<>();
        for (String w : text.toLowerCase().split("[^a-z]+")) {
            if (w.isEmpty()) continue;
            freq.merge(w, 1, Integer::sum);
        }
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(freq.entrySet());
        entries.sort(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));
        System.out.println(entries.subList(0, 6));
        System.out.println(freq.size() + " " + freq.get("was") + " " + freq.getOrDefault("dickens", 0));
        Map<Integer, List<String>> byLength = freq.keySet().stream().sorted()
            .collect(Collectors.groupingBy(String::length, TreeMap::new, Collectors.toList()));
        System.out.println(byLength);
        Map<Character, Long> initials = freq.keySet().stream()
            .collect(Collectors.groupingBy(w -> w.charAt(0), TreeMap::new, Collectors.counting()));
        System.out.println(initials);
        String longest = freq.keySet().stream().max(Comparator.comparingInt(String::length).thenComparing(Comparator.reverseOrder())).orElse("");
        System.out.println(longest + " " + freq.values().stream().mapToInt(Integer::intValue).sum());
        TreeMap<String, Integer> sorted = new TreeMap<>(freq);
        System.out.println(sorted.firstKey() + " " + sorted.lastKey() + " " + sorted.headMap("c").keySet());
        System.out.println(Arrays.stream(text.split(", ")).map(s -> s.split(" ").length).collect(Collectors.toList()));
    }
}
