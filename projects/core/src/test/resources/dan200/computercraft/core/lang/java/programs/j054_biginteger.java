import java.math.*;

public class Main {
    public static void main(String[] args) {
        BigInteger f = BigInteger.ONE;
        for (int i = 2; i <= 30; i++) f = f.multiply(BigInteger.valueOf(i));
        System.out.println(f);
        BigInteger a = new BigInteger("123456789012345678901234567890");
        BigInteger b = new BigInteger("987654321");
        System.out.println(a.add(b) + " " + a.subtract(b) + " " + a.divide(b) + " " + a.mod(b) + " " + a.remainder(b));
        System.out.println(b.pow(3) + " " + b.negate() + " " + b.negate().abs() + " " + b.signum() + " " + BigInteger.ZERO.signum());
        System.out.println(a.compareTo(b) + " " + b.compareTo(a) + " " + a.equals(new BigInteger("123456789012345678901234567890")) + " " + a.max(b).equals(a));
        System.out.println(BigInteger.valueOf(48).gcd(BigInteger.valueOf(180)) + " " + BigInteger.TWO.shiftLeft(100) + " " + BigInteger.TEN.pow(20).shiftRight(3));
        System.out.println(new BigInteger("-17").divide(BigInteger.valueOf(5)) + " " + new BigInteger("-17").mod(BigInteger.valueOf(5)) + " " + new BigInteger("-17").remainder(BigInteger.valueOf(5)));
        System.out.println(BigInteger.valueOf(255).toString(16) + " " + new BigInteger("ff", 16) + " " + BigInteger.valueOf(10).toString(2) + " " + BigInteger.valueOf(97).isProbablePrime(10));
        BigInteger fib1 = BigInteger.ZERO, fib2 = BigInteger.ONE;
        for (int i = 0; i < 150; i++) {
            BigInteger t = fib1.add(fib2);
            fib1 = fib2;
            fib2 = t;
        }
        System.out.println(fib1);
        System.out.println(BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE) + " " + BigInteger.valueOf(Long.MAX_VALUE).longValue() + " " + new BigInteger("4294967296").intValue());
        System.out.println(BigInteger.valueOf(2).modPow(BigInteger.valueOf(100), BigInteger.valueOf(1000000007)) + " " + BigInteger.valueOf(12).sqrt() + " " + BigInteger.valueOf(6).bitLength() + " " + BigInteger.valueOf(7).bitCount());
        BigDecimal x = new BigDecimal("10.25");
        BigDecimal y = new BigDecimal("3");
        System.out.println(x.add(y) + " " + x.subtract(y) + " " + x.multiply(y) + " " + x.divide(y, 5, RoundingMode.HALF_UP) + " " + x.negate());
        System.out.println(x.setScale(1, RoundingMode.HALF_UP) + " " + x.setScale(1, RoundingMode.HALF_EVEN) + " " + x.setScale(0, RoundingMode.DOWN) + " " + x.scale() + " " + x.precision());
        System.out.println(new BigDecimal("1.10").equals(new BigDecimal("1.1")) + " " + new BigDecimal("1.10").compareTo(new BigDecimal("1.1")) + " " + new BigDecimal("1.10").stripTrailingZeros());
        System.out.println(BigDecimal.valueOf(0.1).add(BigDecimal.valueOf(0.2)) + " " + (0.1 + 0.2) + " " + BigDecimal.valueOf(2.5).doubleValue() + " " + BigDecimal.ONE.divide(BigDecimal.valueOf(8)));
        try {
            BigDecimal.ONE.divide(BigDecimal.valueOf(3));
        } catch (ArithmeticException e) {
            System.out.println(e.getMessage());
        }
        try {
            BigInteger.ONE.divide(BigInteger.ZERO);
        } catch (ArithmeticException e) {
            System.out.println(e.getMessage());
        }
    }
}
