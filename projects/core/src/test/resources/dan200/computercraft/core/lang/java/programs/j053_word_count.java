import java.util.*;
import java.util.stream.*;

public class Main {
    public static void main(String[] args) {
        String text = """
            It was the best of times, it was the worst of times, it was the age of wisdom,
            it was the age of foolishness, it was the epoch of belief, it was the epoch of
            incredulity, it was the season of Light, it was the season of Darkness.""";
        String[] words = text.toLowerCase().split("[^a-z]+");
        Map<String, Integer> counts = new HashMap<>();
        for (String w : words) {
            if (w.isEmpty()) continue;
            counts.merge(w, 1, Integer::sum);
        }
        System.out.println(counts);
        Map<String, Integer> sorted = new TreeMap<>(counts);
        System.out.println(sorted);
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(counts.entrySet());
        entries.sort(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));
        for (int i = 0; i < 5; i++) System.out.println(entries.get(i).getKey() + ": " + entries.get(i).getValue());
        Map<Integer, List<String>> byLength = counts.keySet().stream().collect(Collectors.groupingBy(String::length, TreeMap::new, Collectors.toList()));
        byLength.values().forEach(Collections::sort);
        System.out.println(byLength);
        Set<Character> letters = new TreeSet<>();
        for (char c : text.toCharArray()) if (Character.isLetter(c)) letters.add(Character.toLowerCase(c));
        System.out.println(letters.size() + " " + letters);
        Map<Character, Long> freq = text.chars().filter(Character::isLetter).mapToObj(c -> (char) Character.toLowerCase(c))
            .collect(Collectors.groupingBy(c -> c, LinkedHashMap::new, Collectors.counting()));
        System.out.println(freq);
        String longest = Arrays.stream(words).max(Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder())).orElse("");
        System.out.println(longest);
        HashSet<String> unique = new HashSet<>(Arrays.asList(words));
        System.out.println(unique.size() + " " + unique.contains("wisdom"));
        LinkedHashSet<String> order = new LinkedHashSet<>(Arrays.asList(words));
        System.out.println(order);
    }
}
