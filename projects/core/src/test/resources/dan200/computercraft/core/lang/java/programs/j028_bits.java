public class Main {
    public static void main(String[] args) {
        int a = 0b1011, b = 0x0F;
        System.out.println(a & b);
        System.out.println(a | 0x30);
        System.out.println(a ^ b);
        System.out.println(~a);
        System.out.println(1 << 10);
        System.out.println(1 << 31);
        System.out.println(1 << 32);
        System.out.println(-16 >> 2);
        System.out.println(-16 >>> 28);
        System.out.println(-1 >>> 1);
        System.out.println(Integer.toBinaryString(42));
        System.out.println(Integer.toBinaryString(-1));
        System.out.println(Integer.toHexString(255) + " " + Integer.toHexString(-255));
        System.out.println(Integer.toOctalString(64));
        System.out.println(Integer.bitCount(255) + " " + Integer.numberOfTrailingZeros(8) + " " + Integer.numberOfLeadingZeros(1));
        System.out.println(Integer.highestOneBit(100) + " " + Integer.reverse(1) + " " + Integer.parseInt("ff", 16) + " " + Integer.parseInt("-101", 2));
        System.out.println(Integer.toString(255, 16) + " " + Integer.toString(-255, 2));
        long l = 1L << 40;
        System.out.println(l + " " + (l >> 3) + " " + (l | 1));
        System.out.println(Long.toBinaryString(5L) + " " + Long.toHexString(-1L));
        System.out.println(Long.numberOfTrailingZeros(l) + " " + Long.bitCount(-1L));
        int x = 5;
        x <<= 2;
        x |= 1;
        x ^= 0xFF;
        x >>= 1;
        System.out.println(x);
        int flags = 0;
        flags |= 1 << 3;
        flags |= 1 << 5;
        System.out.println((flags & (1 << 3)) != 0);
        System.out.println(Integer.MAX_VALUE >> 1);
        byte bb = (byte) 0xF0;
        System.out.println(bb + " " + (bb >> 2) + " " + (bb >>> 28) + " " + (bb & 0xFF));
        char ch = 'A';
        System.out.println((char) (ch | 0x20));
        System.out.println(Long.MAX_VALUE >>> 60);
        System.out.println(-1L >>> 32);
        System.out.println(0x7fffffffffffffffL & 0xff00L);
    }
}
