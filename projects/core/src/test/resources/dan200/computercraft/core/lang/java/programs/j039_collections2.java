import java.util.*;

public class Main {
    public static void main(String[] args) {
        PriorityQueue<Integer> pq = new PriorityQueue<>();
        for (int v : new int[]{5, 1, 8, 3, 9, 2, 7}) pq.add(v);
        System.out.println(pq);
        StringBuilder sb = new StringBuilder();
        while (!pq.isEmpty()) sb.append(pq.poll()).append(' ');
        System.out.println(sb);
        PriorityQueue<String> maxq = new PriorityQueue<>(Comparator.reverseOrder());
        maxq.addAll(List.of("pear", "apple", "zebra", "mango"));
        System.out.println(maxq.peek() + " " + maxq.size() + " " + maxq);
        Deque<Integer> dq = new ArrayDeque<>();
        dq.offerFirst(1);
        dq.offerLast(2);
        dq.addFirst(0);
        dq.addLast(3);
        System.out.println(dq + " " + dq.peekFirst() + " " + dq.peekLast() + " " + dq.pollLast() + " " + dq);
        Stack<String> stack = new Stack<>();
        stack.push("a");
        stack.push("b");
        stack.push("c");
        System.out.println(stack + " " + stack.peek() + " " + stack.search("a") + " " + stack.pop() + " " + stack);
        LinkedList<Integer> ll = new LinkedList<>(List.of(1, 2, 3));
        ll.addFirst(0);
        ll.addLast(4);
        ll.add(2, 99);
        System.out.println(ll + " " + ll.getFirst() + " " + ll.getLast() + " " + ll.removeFirst() + " " + ll.indexOf(99));
        TreeMap<Integer, String> tm = new TreeMap<>();
        for (int i = 10; i >= 1; i -= 2) tm.put(i, "v" + i);
        System.out.println(tm + " first=" + tm.firstKey() + " last=" + tm.lastKey());
        System.out.println(tm.floorKey(5) + " " + tm.ceilingKey(5) + " " + tm.lowerKey(2) + " " + tm.higherKey(10));
        System.out.println(tm.headMap(6) + " " + tm.tailMap(6) + " " + tm.subMap(3, 9));
        System.out.println(tm.descendingMap() + " " + tm.firstEntry() + " " + tm.pollFirstEntry() + " " + tm);
        TreeSet<String> ts = new TreeSet<>(Comparator.comparing(String::length).thenComparing(Comparator.naturalOrder()));
        ts.addAll(List.of("ccc", "a", "bb", "aa", "b", "dddd"));
        System.out.println(ts + " " + ts.first() + " " + ts.ceiling("ab") + " " + ts.headSet("bb") + " " + ts.descendingSet());
        List<Integer> nums = new ArrayList<>(List.of(1, 2, 3, 4, 5, 6, 7, 8));
        Collections.shuffle(nums, new Random(42));
        System.out.println(nums);
        Collections.swap(nums, 0, 7);
        System.out.println(nums + " freq=" + Collections.frequency(List.of(1, 2, 1, 1), 1));
        System.out.println(Collections.nCopies(3, "ab") + " " + Collections.emptyList() + " " + Collections.singletonList(5));
        List<Integer> unmod = Collections.unmodifiableList(nums);
        try {
            unmod.add(9);
        } catch (UnsupportedOperationException e) {
            System.out.println("unmodifiable!");
        }
        try {
            List.of(1, 2).set(0, 5);
        } catch (UnsupportedOperationException e) {
            System.out.println("immutable!");
        }
        Iterator<Integer> it = nums.iterator();
        while (it.hasNext()) if (it.next() % 2 == 0) it.remove();
        System.out.println(nums);
        ListIterator<Integer> li = nums.listIterator();
        while (li.hasNext()) {
            int v = li.next();
            li.set(v * 10);
        }
        System.out.println(nums);
        nums.removeIf(v -> v > 40);
        nums.replaceAll(v -> v + 1);
        System.out.println(nums);
        Map<String, Integer> scores = new TreeMap<>(Map.of("b", 2, "a", 1, "c", 3));
        scores.replaceAll((k, v) -> v * 100);
        scores.putIfAbsent("d", 4);
        scores.computeIfPresent("a", (k, v) -> v + 1);
        scores.compute("e", (k, v) -> v == null ? 5 : v + 1);
        System.out.println(scores);
        try {
            for (Integer n : nums) if (n > 0) nums.add(0);
        } catch (ConcurrentModificationException e) {
            System.out.println("CME");
        }
    }
}
