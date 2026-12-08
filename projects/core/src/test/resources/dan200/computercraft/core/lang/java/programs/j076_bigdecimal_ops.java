import java.math.*;

public class Main {
    public static void main(String[] args) {
        BigInteger a = new BigInteger("123456789012345678901234567890");
        BigInteger b = BigInteger.valueOf(987654321);
        System.out.println(a.add(b) + " " + a.subtract(b) + " " + a.multiply(b));
        System.out.println(a.divide(b) + " " + a.mod(b) + " " + a.remainder(b.negate()) + " " + a.negate().mod(b));
        System.out.println(b.pow(5) + " " + b.gcd(BigInteger.valueOf(123456)) + " " + a.signum() + " " + a.negate().abs().equals(a));
        System.out.println(BigInteger.TWO.pow(100) + " " + BigInteger.ONE.shiftLeft(70) + " " + BigInteger.TEN.compareTo(BigInteger.ONE));
        System.out.println(new BigInteger("ff", 16) + " " + a.toString(16) + " " + BigInteger.valueOf(-255).toString(2) + " " + a.bitLength());
        BigInteger f = BigInteger.ONE;
        for (int i = 2; i <= 30; i++) f = f.multiply(BigInteger.valueOf(i));
        System.out.println(f + " " + f.toString().length() + " " + f.mod(BigInteger.valueOf(1000007)));
        System.out.println(BigInteger.valueOf(97).isProbablePrime(20) + " " + BigInteger.valueOf(91).isProbablePrime(20) + " " + b.modPow(BigInteger.valueOf(3), BigInteger.valueOf(1000)));
        BigDecimal x = new BigDecimal("10.25");
        BigDecimal y = new BigDecimal("3");
        System.out.println(x.add(y) + " " + x.subtract(y) + " " + x.multiply(y) + " " + x.divide(y, 5, RoundingMode.HALF_UP));
        System.out.println(x.setScale(1, RoundingMode.HALF_EVEN) + " " + new BigDecimal("2.345").setScale(2, RoundingMode.HALF_UP) + " " + new BigDecimal("2.345").setScale(2, RoundingMode.DOWN));
        System.out.println(x.compareTo(new BigDecimal("10.250")) + " " + x.equals(new BigDecimal("10.250")) + " " + x.scale() + " " + x.precision() + " " + x.negate());
        System.out.println(new BigDecimal("1.50").stripTrailingZeros() + " " + new BigDecimal("100").stripTrailingZeros().toPlainString() + " " + BigDecimal.valueOf(2.5).toString());
        try {
            BigDecimal.ONE.divide(new BigDecimal("3"));
        } catch (ArithmeticException e) {
            System.out.println(e.getMessage());
        }
    }
}
