import java.util.*;

public class Main {
    public static void main(String[] args) {
        Map<String, Integer> m = new HashMap<>();
        String[] words = {"zebra", "apple", "mango", "kiwi", "banana", "cherry", "date", "elderberry", "fig", "grape",
            "honeydew", "lemon", "lime", "nectarine", "orange", "papaya", "quince", "raspberry", "strawberry", "tangerine"};
        for (int i = 0; i < words.length; i++) m.put(words[i], i);
        System.out.println(m);
        Set<Integer> s = new HashSet<>();
        for (int i = 0; i < 50; i++) s.add(i * 37 % 101);
        System.out.println(s);
        Map<Integer, String> neg = new HashMap<>();
        for (int i = -5; i <= 5; i++) neg.put(i * 1000, "v" + i);
        System.out.println(neg);
        Set<Double> ds = new HashSet<>(List.of(1.5, 2.25, -3.0, 100.125));
        System.out.println(ds);
        Set<Long> ls = new HashSet<>(List.of(5L, -5L, 1L << 40, 123456789012L));
        System.out.println(ls);
        Set<Character> cs = new HashSet<>();
        for (char c : "the quick brown fox".toCharArray()) cs.add(c);
        System.out.println(cs);
        Set<Boolean> bs = new HashSet<>(List.of(true, false));
        System.out.println(bs);
        Map<String, Integer> big = new HashMap<>();
        for (int i = 0; i < 100; i++) big.put("key" + i, i);
        System.out.println(big.keySet());
        Set<String> removed = new HashSet<>(big.keySet());
        removed.removeIf(k -> k.endsWith("3"));
        System.out.println(removed.size());
    }
}
