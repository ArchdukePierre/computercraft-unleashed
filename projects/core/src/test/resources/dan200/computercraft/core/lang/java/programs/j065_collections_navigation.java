import java.util.*;

public class Main {
    public static void main(String[] args) {
        TreeMap<Integer, String> tm = new TreeMap<>();
        for (int i = 10; i <= 50; i += 10) tm.put(i, "v" + i);
        System.out.println(tm.firstKey() + " " + tm.lastKey() + " " + tm.floorKey(25) + " " + tm.ceilingKey(25) + " " + tm.higherKey(30) + " " + tm.lowerKey(10));
        System.out.println(tm.headMap(30) + " " + tm.tailMap(30) + " " + tm.subMap(20, 40) + " " + tm.descendingMap());
        System.out.println(tm.firstEntry().getValue() + " " + tm.pollFirstEntry() + " " + tm.pollLastEntry() + " " + tm);
        TreeSet<String> ts = new TreeSet<>(List.of("pear", "apple", "fig", "kiwi", "banana"));
        System.out.println(ts + " " + ts.first() + " " + ts.last() + " " + ts.ceiling("c") + " " + ts.floor("c") + " " + ts.headSet("fig") + " " + ts.tailSet("fig"));
        System.out.println(ts.descendingSet() + " " + ts.pollFirst() + " " + ts.size());
        ArrayDeque<Integer> dq = new ArrayDeque<>();
        dq.push(1); dq.push(2); dq.offerLast(3); dq.offerFirst(0);
        System.out.println(dq + " " + dq.peekFirst() + " " + dq.peekLast() + " " + dq.pop() + " " + dq.pollLast() + " " + dq);
        PriorityQueue<int[]> pq = new PriorityQueue<>((a, b) -> a[1] != b[1] ? Integer.compare(a[1], b[1]) : Integer.compare(b[0], a[0]));
        int[][] items = {{1, 5}, {2, 3}, {3, 5}, {4, 1}, {5, 3}};
        for (int[] it : items) pq.add(it);
        StringBuilder sb = new StringBuilder();
        while (!pq.isEmpty()) { int[] x = pq.poll(); sb.append(x[0]).append(':').append(x[1]).append(' '); }
        System.out.println(sb.toString().trim());
        LinkedList<String> ll = new LinkedList<>(List.of("b", "c"));
        ll.addFirst("a"); ll.addLast("d"); ll.add(2, "x");
        System.out.println(ll + " " + ll.getFirst() + " " + ll.getLast() + " " + ll.removeFirst() + " " + ll.indexOf("x") + " " + ll);
        ListIterator<String> it = ll.listIterator();
        while (it.hasNext()) { String s = it.next(); if (s.equals("x")) it.set("X"); else if (s.equals("c")) it.remove(); }
        System.out.println(ll);
        Map<String, Integer> lhm = new LinkedHashMap<>();
        lhm.put("z", 1); lhm.put("a", 2); lhm.put("m", 3); lhm.put("z", 4);
        System.out.println(lhm + " " + lhm.keySet() + " " + lhm.values() + " " + lhm.getOrDefault("q", -1));
        Iterator<Map.Entry<String, Integer>> ei = lhm.entrySet().iterator();
        while (ei.hasNext()) if (ei.next().getValue() % 2 == 0) ei.remove();
        System.out.println(lhm);
    }
}
