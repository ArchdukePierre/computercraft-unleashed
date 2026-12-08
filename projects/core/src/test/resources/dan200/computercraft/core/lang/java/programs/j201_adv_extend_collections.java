import java.util.*;

public class Main {
    static class Lru<K, V> extends LinkedHashMap<K, V> {
        private final int cap;

        Lru(int cap) {
            super(16, 0.75f, true);
            this.cap = cap;
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
            if (size() > cap) System.out.println("evict " + eldest.getKey() + "=" + eldest.getValue());
            return size() > cap;
        }
    }

    static class CountingList extends ArrayList<String> {
        int adds = 0;

        @Override
        public boolean add(String s) {
            adds++;
            return super.add(s.toUpperCase());
        }

        String joined() { return String.join("+", this); }
    }

    static class Squares extends AbstractList<Integer> {
        public Integer get(int i) { return i * i; }
        public int size() { return 5; }
    }

    static class Counter extends HashMap<String, Integer> {
        void inc(String k) { merge(k, 1, Integer::sum); }
    }

    static class Bag extends TreeSet<Integer> {
        int total() {
            int t = 0;
            for (int x : this) t += x;
            return t;
        }
    }

    public static void main(String[] args) {
        Lru<String, Integer> lru = new Lru<>(3);
        lru.put("a", 1);
        lru.put("b", 2);
        lru.put("c", 3);
        lru.get("a");
        lru.put("d", 4);
        System.out.println(lru);
        System.out.println(lru.size() + " " + lru.containsKey("b") + " " + lru.keySet());
        CountingList cl = new CountingList();
        cl.add("x");
        cl.add("y");
        cl.addAll(List.of("p", "q"));
        System.out.println(cl + " " + cl.size() + " " + cl.adds + " " + cl.joined() + " " + cl.get(0));
        Squares sq = new Squares();
        System.out.println(sq + " " + sq.contains(16) + " " + sq.indexOf(9) + " " + sq.subList(1, 3));
        for (int v : sq) System.out.print(v + ";");
        System.out.println();
        Counter c = new Counter();
        for (String w : "a b a c b a".split(" ")) c.inc(w);
        System.out.println(c + " " + c.get("a"));
        Bag b = new Bag();
        b.addAll(List.of(5, 1, 3, 1));
        System.out.println(b + " " + b.total() + " " + b.first());
        Map<String, Integer> asMap = lru;
        System.out.println(asMap.getOrDefault("zz", 0));
    }
}
