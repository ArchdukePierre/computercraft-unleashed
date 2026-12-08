public class Main {
    public static void main(String[] args) {
        int[] values = {0, 1, -1, 42, 255, 1024, Integer.MAX_VALUE, Integer.MIN_VALUE, -12345};
        for (int v : values) {
            System.out.println(v + " " + Integer.toBinaryString(v) + " " + Integer.toHexString(v) + " " + Integer.toOctalString(v)
                + " " + Integer.bitCount(v) + " " + Integer.highestOneBit(v) + " " + Integer.lowestOneBit(v)
                + " " + Integer.numberOfLeadingZeros(v) + " " + Integer.numberOfTrailingZeros(v));
        }
        System.out.println(Integer.reverse(1) + " " + Integer.reverseBytes(0x12345678) + " " + Integer.rotateLeft(0x80000001, 1) + " " + Integer.rotateRight(1, 1));
        System.out.println(Integer.parseInt("-ff", 16) + " " + Integer.parseInt("1010", 2) + " " + Integer.valueOf("077") + " " + Integer.toString(255, 36));
        System.out.println(Integer.signum(-9) + " " + Integer.compare(3, 7) + " " + Integer.max(3, 9) + " " + Integer.sum(2, 3));
        System.out.println(Long.toBinaryString(5L) + " " + Long.toHexString(-1L) + " " + Long.bitCount(-1L) + " " + Long.numberOfTrailingZeros(64L));
        System.out.println(Integer.MAX_VALUE + 1 + " " + (Integer.MIN_VALUE - 1) + " " + Math.abs(Integer.MIN_VALUE) + " " + (-Integer.MIN_VALUE));
        System.out.println((5 >> 1) + " " + (-5 >> 1) + " " + (-5 >>> 28) + " " + (1 << 33) + " " + (1L << 33) + " " + (~7));
        System.out.println(Integer.toUnsignedString(-1) + " " + Integer.divideUnsigned(-1, 2) + " " + Integer.remainderUnsigned(-1, 3) + " " + Integer.compareUnsigned(-1, 1));
        System.out.println(Long.MAX_VALUE + " " + Long.MIN_VALUE + " " + (Long.MAX_VALUE + 1) + " " + Long.parseLong("-9223372036854775808"));
        System.out.println(Short.MAX_VALUE + " " + (short) 40000 + " " + (byte) 200 + " " + (char) 65 + " " + (int) 'z' + " " + Byte.MIN_VALUE);
    }
}
