import java.util.*;

public class Main {
    static int counter = 0;
    static int next() { counter += 10; return 1; }
    static class Box { int v; Box(int v) { this.v = v; } }
    static int[] data = {1, 2, 3};
    static int[] pick(String why) { System.out.println("pick " + why); return data; }
    static int at(int i) { System.out.println("index " + i); return i; }

    public static void main(String[] args) {
        counter = 5;
        counter += next();
        System.out.println(counter);
        Box b = new Box(3), b2 = new Box(7);
        Box cur = b;
        cur.v += (cur = b2).v;
        System.out.println(b.v + " " + b2.v);
        int[] arr = {1, 2, 3};
        int k = 1;
        arr[k] += k++ * 10;
        System.out.println(Arrays.toString(arr) + " " + k);
        pick("target")[at(0)] = at(2) + pick("value")[at(1)];
        System.out.println(Arrays.toString(data));
        pick("compound")[at(1)] *= at(3);
        System.out.println(Arrays.toString(data));
        String s = "a";
        s += s += "b";
        System.out.println(s);
        int i = 0;
        int[] seq = new int[4];
        seq[i++] = seq[i++] = i;
        System.out.println(Arrays.toString(seq) + " " + i);
        long total = 1;
        total *= total + (total = 5);
        System.out.println(total);
        List<Integer> list = new ArrayList<>(List.of(1, 2, 3));
        int j = 0;
        list.set(j, j = 2);
        System.out.println(list + " " + j);
    }
}
