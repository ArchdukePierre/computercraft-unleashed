import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class Main {
    static int shared = 0;

    static synchronized void bump() { shared++; }

    public static void main(String[] args) throws Exception {
        Thread t1 = new Thread(() -> {
            for (int i = 0; i < 3; i++) bump();
        });
        Thread t2 = new Thread(() -> {
            for (int i = 0; i < 4; i++) bump();
        }, "worker-2");
        t1.start();
        t2.start();
        t1.join();
        t2.join();
        System.out.println("shared=" + shared + " " + t2.getName());
        AtomicInteger counter = new AtomicInteger();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Thread t = new Thread(counter::incrementAndGet);
            threads.add(t);
            t.start();
        }
        for (Thread t : threads) t.join();
        System.out.println("counter=" + counter.get());
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<Integer> f = pool.submit(() -> 6 * 7);
        System.out.println("future=" + f.get());
        List<Callable<String>> tasks = List.of(() -> "a", () -> "b", () -> "c");
        StringBuilder sb = new StringBuilder();
        for (Future<String> r : pool.invokeAll(tasks)) sb.append(r.get());
        System.out.println(sb);
        pool.shutdown();
        System.out.println(pool.awaitTermination(1, TimeUnit.SECONDS) + " " + pool.isShutdown());
        AtomicLong al = new AtomicLong(10);
        al.addAndGet(5);
        System.out.println(al.get() + " " + al.compareAndSet(15, 20) + " " + al);
        ConcurrentHashMap<String, Integer> chm = new ConcurrentHashMap<>();
        chm.merge("k", 1, Integer::sum);
        chm.merge("k", 1, Integer::sum);
        System.out.println(chm);
        Object lock = new Object();
        synchronized (lock) {
            System.out.println("in synchronized block");
        }
        Thread.sleep(10);
        CompletableFuture<String> cf = CompletableFuture.supplyAsync(() -> "async").thenApply(String::toUpperCase);
        System.out.println(cf.get());
        CountDownLatch latch = new CountDownLatch(2);
        new Thread(latch::countDown).start();
        new Thread(latch::countDown).start();
        latch.await();
        System.out.println("latch done " + latch.getCount());
    }
}
