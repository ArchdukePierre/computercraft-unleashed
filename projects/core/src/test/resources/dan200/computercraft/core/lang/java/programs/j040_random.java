import java.util.*;

public class Main {
    public static void main(String[] args) {
        Random r = new Random(42);
        for (int i = 0; i < 5; i++) System.out.print(r.nextInt(100) + " ");
        System.out.println();
        System.out.println(r.nextInt());
        System.out.println(r.nextLong());
        System.out.println(r.nextDouble());
        System.out.println(r.nextBoolean());
        System.out.println(r.nextFloat());
        System.out.println(r.nextGaussian());
        System.out.println(r.nextInt(1, 7));
        Random r2 = new Random(12345L);
        int[] counts = new int[6];
        for (int i = 0; i < 600; i++) counts[r2.nextInt(6)]++;
        System.out.println(Arrays.toString(counts));
        Random r3 = new Random(-7);
        System.out.println(r3.nextInt(1000) + " " + r3.nextInt(1 << 20) + " " + r3.nextLong());
        Random a = new Random(99), b = new Random(99);
        System.out.println(a.nextInt() == b.nextInt());
        List<String> deck = new ArrayList<>(List.of("A", "B", "C", "D", "E"));
        Collections.shuffle(deck, new Random(7));
        System.out.println(deck);
        Random r4 = new Random(0);
        System.out.println(r4.nextDouble() + " " + r4.nextInt(10));
    }
}
