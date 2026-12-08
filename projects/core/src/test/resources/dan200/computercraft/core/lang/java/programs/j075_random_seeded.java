import java.util.*;
import java.util.stream.*;

public class Main {
    public static void main(String[] args) {
        Random r = new Random(12345);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) sb.append(r.nextInt(100)).append(' ');
        System.out.println(sb.toString().trim());
        System.out.println(r.nextInt() + " " + r.nextLong() + " " + r.nextBoolean() + " " + r.nextDouble() + " " + r.nextFloat());
        System.out.println(r.nextInt(5, 10) + " " + r.nextGaussian());
        Random r2 = new Random(7);
        int[] counts = new int[6];
        for (int i = 0; i < 600; i++) counts[r2.nextInt(6)]++;
        System.out.println(Arrays.toString(counts));
        System.out.println(new Random(99).ints(5, 0, 10).boxed().collect(Collectors.toList()));
        System.out.println(new Random(1).doubles(2).mapToObj(d -> String.format("%.4f", d)).collect(Collectors.joining(",")));
        List<Integer> deck = IntStream.rangeClosed(1, 10).boxed().collect(Collectors.toList());
        Collections.shuffle(deck, new Random(2024));
        System.out.println(deck);
        byte[] bytes = new byte[6];
        new Random(5).nextBytes(bytes);
        System.out.println(Arrays.toString(bytes));
    }
}
