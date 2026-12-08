import java.util.*;
import java.util.function.*;

public class Main {
    static class Memo<K, V> {
        private final Map<K, V> cache = new HashMap<>();
        private final Function<K, V> fn;
        int hits, misses;
        Memo(Function<K, V> fn) { this.fn = fn; }
        V get(K key) {
            if (cache.containsKey(key)) { hits++; return cache.get(key); }
            misses++;
            V v = fn.apply(key);
            cache.put(key, v);
            return v;
        }
    }

    public static void main(String[] args) {
        Memo<Integer, Long> sq = new Memo<>(x -> (long) x * x);
        long sum = 0;
        for (int i = 0; i < 20; i++) sum += sq.get(i % 7);
        System.out.println(sum + " hits=" + sq.hits + " misses=" + sq.misses);
        Map<Integer, Long> fibMemo = new HashMap<>();
        Function<Integer, Long>[] fib = new Function[1];
        fib[0] = n -> {
            if (n < 2) return (long) n;
            Long c = fibMemo.get(n);
            if (c != null) return c;
            long v = fib[0].apply(n - 1) + fib[0].apply(n - 2);
            fibMemo.put(n, v);
            return v;
        };
        System.out.println(fib[0].apply(80) + " " + fibMemo.size());
    }
}
