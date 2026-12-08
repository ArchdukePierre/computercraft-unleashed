public class Main {
    public static void main(String[] args) {
        int max = Integer.MAX_VALUE;
        System.out.println(max + 1);
        System.out.println(Integer.MIN_VALUE - 1);
        System.out.println(max * 2);
        System.out.println(max * max);
        int x = 123456789;
        System.out.println(x * 31);
        System.out.println(x * x);
        long l = Long.MAX_VALUE;
        System.out.println(l);
        System.out.println(l + 1);
        System.out.println(Long.MIN_VALUE);
        System.out.println(l * 2);
        long big = 1L << 62;
        System.out.println(big);
        System.out.println(big * 3);
        System.out.println(Integer.MIN_VALUE / -1);
        System.out.println(Math.abs(Integer.MIN_VALUE));
        int h = 0;
        for (char c : "hello world".toCharArray()) {
            h = 31 * h + c;
        }
        System.out.println(h);
        System.out.println("hello world".hashCode());
        long fnv = 0xcbf29ce484222325L;
        for (char c : "abc".toCharArray()) {
            fnv ^= c;
            fnv *= 0x100000001b3L;
        }
        System.out.println(fnv);
    }
}
