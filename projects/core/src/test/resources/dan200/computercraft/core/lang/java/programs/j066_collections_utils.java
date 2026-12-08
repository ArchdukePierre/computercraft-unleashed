import java.util.*;

public class Main {
    public static void main(String[] args) {
        List<Integer> list = new ArrayList<>(List.of(5, 3, 9, 1, 7, 3));
        Collections.sort(list);
        System.out.println(list + " " + Collections.binarySearch(list, 7) + " " + Collections.binarySearch(list, 4));
        Collections.reverse(list);
        System.out.println(list + " " + Collections.max(list) + " " + Collections.min(list) + " " + Collections.frequency(list, 3));
        Collections.swap(list, 0, 5);
        System.out.println(list + " " + Collections.nCopies(3, "ab") + " " + Collections.emptyList() + " " + Collections.singletonList(9));
        Collections.shuffle(list, new Random(42));
        System.out.println(list);
        Collections.rotate(list, 2);
        System.out.println(list);
        List<Integer> un = Collections.unmodifiableList(list);
        try {
            un.add(1);
        } catch (UnsupportedOperationException e) {
            System.out.println("unsupported");
        }
        try {
            List.of(1, 2).set(0, 5);
        } catch (UnsupportedOperationException e) {
            System.out.println("immutable");
        }
        List<String> words = new ArrayList<>(List.of("delta", "Alpha", "charlie", "Bravo"));
        words.sort(String.CASE_INSENSITIVE_ORDER);
        System.out.println(words);
        words.sort(Comparator.comparing(String::length).thenComparing(Comparator.naturalOrder()));
        System.out.println(words);
        words.sort(Collections.reverseOrder());
        System.out.println(words);
        words.removeIf(w -> w.length() > 5);
        words.replaceAll(String::toUpperCase);
        System.out.println(words + " " + words.contains("DELTA") + " " + words.indexOf("BRAVO"));
        Integer[] boxed = {3, 1, 2};
        Arrays.sort(boxed, Collections.reverseOrder());
        System.out.println(Arrays.toString(boxed) + " " + Arrays.asList(boxed) + " " + Arrays.asList(1, 2, 3).subList(1, 3));
        int[] arr = {9, 4, 7, 1};
        int[] copy = Arrays.copyOfRange(arr, 1, 3);
        Arrays.sort(arr);
        System.out.println(Arrays.toString(arr) + " " + Arrays.toString(copy) + " " + Arrays.binarySearch(arr, 7) + " " + Arrays.equals(copy, new int[]{4, 7}));
        int[][] grid = {{1, 2}, {3, 4}};
        System.out.println(Arrays.deepToString(grid) + " " + Arrays.hashCode(new int[]{1, 2}) + " " + List.of(1, 2).hashCode() + " " + Arrays.stream(arr).sum());
        char[] cs = "hello".toCharArray();
        Arrays.sort(cs);
        System.out.println(new String(cs) + " " + Arrays.toString(Arrays.copyOf(cs, 7)).length());
    }
}
