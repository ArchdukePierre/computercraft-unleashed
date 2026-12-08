public class Main {
    static long gcd(long a, long b) { return b == 0 ? a : gcd(b, a % b); }
    static long modpow(long b, long e, long m) {
        long r = 1;
        b %= m;
        while (e > 0) {
            if ((e & 1) == 1) r = r * b % m;
            b = b * b % m;
            e >>= 1;
        }
        return r;
    }

    public static void main(String[] args) {
        long big = 9_007_199_254_740_993L;
        System.out.println(big + " " + (big + 1) + " " + (big * 2) + " " + (big / 7) + " " + (big % 1000));
        long f = 1;
        for (int i = 1; i <= 20; i++) f *= i;
        System.out.println(f + " " + (f * 21) + " " + Long.MAX_VALUE / f);
        System.out.println(gcd(1_234_567_890_123L, 9_876_543_210L) + " " + modpow(2, 62, 1_000_000_007L) + " " + modpow(3, 1_000_000L, 998_244_353L));
        long x = 0x7FFF_FFFF_FFFF_FFFFL;
        System.out.println((x >> 33) + " " + (x >>> 60) + " " + (-x >> 62) + " " + (-1L >>> 1) + " " + (1L << 63) + " " + ((1L << 63) - 1));
        System.out.println(Long.MIN_VALUE / -1 + " " + Long.MIN_VALUE % -1 + " " + Math.abs(Long.MIN_VALUE) + " " + (-Long.MIN_VALUE));
        long h = 1125899906842597L;
        for (char c : "hash me".toCharArray()) h = 31 * h + c;
        System.out.println(h + " " + Long.hashCode(h) + " " + (int) h + " " + (short) h + " " + (byte) h);
        System.out.println(Long.toString(255L, 2) + " " + Long.parseLong("7fffffff", 16) + " " + Long.highestOneBit(1000L));
        System.out.println((double) Long.MAX_VALUE + " " + (long) 1e18 + " " + (long) -1e19 + " " + (long) Double.NaN + " " + (int) 3e10);
        long a = 123456789L, b = 987654321L;
        System.out.println(a * b + " " + Long.compareUnsigned(-1L, 1L) + " " + Long.toUnsignedString(-1L));
        System.out.println(Long.divideUnsigned(-1L, 10) + " " + Long.remainderUnsigned(-1L, 10) + " " + Long.signum(-7L) + " " + Long.sum(3L, 4L));
    }
}
