import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class Main {
    static int shared = 0;

    static synchronized void bump() { shared++; }

    public static void main(String[] args) throws Exception {
        List<Thread> threads = new ArrayList<>();
        for (int t = 0; t < 4; t++) {
            Thread th = new Thread(() -> { for (int i = 0; i < 1000; i++) bump(); });
            threads.add(th);
            th.start();
        }
        for (Thread th : threads) th.join();
        System.out.println(shared);
        AtomicInteger ai = new AtomicInteger();
        AtomicLong al = new AtomicLong(10);
        Thread a = new Thread(() -> { for (int i = 0; i < 500; i++) ai.incrementAndGet(); });
        Thread b = new Thread(() -> { for (int i = 0; i < 500; i++) ai.addAndGet(2); });
        a.start(); b.start(); a.join(); b.join();
        System.out.println(ai.get() + " " + al.getAndAdd(5) + " " + al.get() + " " + ai.compareAndSet(1500, 7) + " " + ai);
        ExecutorService pool = Executors.newFixedThreadPool(3);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            final int n = i;
            futures.add(pool.submit(() -> n * n));
        }
        int sum = 0;
        for (Future<Integer> f : futures) sum += f.get();
        pool.shutdown();
        System.out.println(sum + " " + pool.isShutdown());
        ConcurrentHashMap<String, Integer> chm = new ConcurrentHashMap<>();
        chm.merge("k", 1, Integer::sum);
        chm.merge("k", 1, Integer::sum);
        System.out.println(chm);
        CompletableFuture<String> cf = CompletableFuture.supplyAsync(() -> "async").thenApply(s -> s + "!");
        System.out.println(cf.get());
        Thread named = new Thread(() -> System.out.println("in " + Thread.currentThread().getName()), "worker-1");
        named.start();
        named.join();
        System.out.println("done");
    }
}
