import java.util.*;

public class Main {
    record Customer(int id, int arrival, int service) {}

    public static void main(String[] args) {
        Random rnd = new Random(31);
        List<Customer> customers = new ArrayList<>();
        int t = 0;
        for (int i = 1; i <= 12; i++) {
            t += rnd.nextInt(4);
            customers.add(new Customer(i, t, 1 + rnd.nextInt(5)));
        }
        Queue<Customer> line = new ArrayDeque<>();
        int clock = 0, idx = 0, busyUntil = 0, served = 0;
        long totalWait = 0;
        Customer current = null;
        StringBuilder log = new StringBuilder();
        while (served < customers.size()) {
            while (idx < customers.size() && customers.get(idx).arrival() <= clock) line.add(customers.get(idx++));
            if (current != null && clock >= busyUntil) {
                log.append("t").append(clock).append(":done").append(current.id()).append(' ');
                current = null;
                served++;
            }
            if (current == null && !line.isEmpty()) {
                current = line.poll();
                totalWait += clock - current.arrival();
                busyUntil = clock + current.service();
                log.append("t").append(clock).append(":start").append(current.id()).append(' ');
            }
            clock++;
        }
        System.out.println(customers);
        System.out.println(log.toString().trim());
        System.out.printf("served=%d clock=%d avgWait=%.3f%n", served, clock, (double) totalWait / served);
        PriorityQueue<Integer> heap = new PriorityQueue<>(Comparator.reverseOrder());
        for (int i = 0; i < 10; i++) heap.offer(rnd.nextInt(100));
        List<Integer> top3 = new ArrayList<>();
        for (int i = 0; i < 3; i++) top3.add(heap.poll());
        System.out.println(top3 + " " + heap.size() + " " + heap.peek());
    }
}
