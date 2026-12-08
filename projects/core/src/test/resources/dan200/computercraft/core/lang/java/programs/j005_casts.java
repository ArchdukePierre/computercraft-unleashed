public class Main {
    public static void main(String[] args) {
        double d = 3.99;
        System.out.println((int) d);
        System.out.println((int) -3.99);
        System.out.println((long) 1e19);
        System.out.println((int) 1e10);
        System.out.println((int) Double.NaN);
        System.out.println((byte) 200);
        System.out.println((short) 70000);
        System.out.println((char) 65);
        System.out.println((int) 'Z');
        System.out.println((char) ('a' + 2));
        char c = 'x';
        c += 1;
        System.out.println(c);
        c++;
        System.out.println(c);
        System.out.println(c + 1);
        System.out.println((float) 0.1);
        System.out.println((double) (float) 0.1);
        float f = 1.1f;
        System.out.println(f * 3);
        System.out.println(f + 0.1);
        byte b = 10;
        b += 120;
        System.out.println(b);
        int i = 'a' + 'b';
        System.out.println(i);
        System.out.println("" + 'a' + 'b');
        System.out.println('a' + 'b' + "");
        long l = 123456789012L;
        System.out.println((int) l);
        System.out.println((double) l);
        System.out.println(1 / 2 * 3.0);
        System.out.println(Math.round(2.5) + " " + Math.round(-2.5) + " " + Math.round(2.4f));
    }
}
