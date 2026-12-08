public class Main {
    public static void main(String[] args) {
        System.out.println(Math.abs(-5) + " " + Math.abs(-2.5) + " " + Math.abs(-7L));
        System.out.println(Math.max(3, 9) + " " + Math.min(-1, 4) + " " + Math.max(1.5, 1.25));
        System.out.println(Math.pow(2, 10) + " " + Math.pow(2, 0.5) + " " + Math.pow(10, -2));
        System.out.println(Math.sqrt(144) + " " + Math.cbrt(27) + " " + Math.sqrt(-1));
        System.out.println(Math.floor(-2.5) + " " + Math.ceil(-2.5) + " " + Math.round(-2.5) + " " + Math.rint(2.5) + " " + Math.rint(3.5));
        System.out.println(Math.floor(2.7) + " " + Math.ceil(2.1) + " " + Math.round(2.7) + " " + Math.round(2.4));
        System.out.println(Math.hypot(3, 4) + " " + Math.signum(-3.2) + " " + Math.signum(0.0));
        System.out.printf("%.6f %.6f %.6f%n", Math.sin(Math.PI / 6), Math.cos(Math.PI / 3), Math.tan(Math.PI / 4));
        System.out.printf("%.6f %.6f %.6f%n", Math.asin(1), Math.acos(0), Math.atan2(1, 1));
        System.out.printf("%.6f %.6f %.6f%n", Math.exp(1), Math.log(Math.E), Math.log10(1000));
        System.out.println(Math.toDegrees(Math.PI) + " " + Math.toRadians(180));
        System.out.println(Math.floorDiv(-7, 2) + " " + Math.floorMod(-7, 2) + " " + (-7 / 2) + " " + (-7 % 2));
        System.out.println(Math.floorMod(7, -3) + " " + Math.floorDiv(7, -3));
        try {
            Math.addExact(Integer.MAX_VALUE, 1);
        } catch (ArithmeticException e) {
            System.out.println(e.getMessage());
        }
        try {
            Math.multiplyExact(1L << 62, 4L);
        } catch (ArithmeticException e) {
            System.out.println(e.getMessage());
        }
        System.out.println(Math.toIntExact(42L));
        System.out.println(Integer.MAX_VALUE + " " + Integer.MIN_VALUE + " " + Long.MAX_VALUE + " " + Long.MIN_VALUE);
        System.out.println(Double.MAX_VALUE + " " + Double.MIN_VALUE + " " + Float.MAX_VALUE);
        System.out.println(Short.MAX_VALUE + " " + Byte.MIN_VALUE + " " + (int) Character.MAX_VALUE);
        System.out.println(Double.isNaN(0.0 / 0) + " " + Double.isInfinite(1 / 0.0) + " " + Double.compare(1.5, 2.5));
        System.out.println(Integer.compare(5, 3) + " " + Integer.signum(-9) + " " + Integer.sum(2, 3) + " " + Integer.max(4, 8));
        System.out.println(Long.parseLong("-9223372036854775808") + " " + Double.parseDouble("3.25e2") + " " + Integer.valueOf("77"));
        System.out.println(Double.toString(5) + " " + Integer.toString(5) + " " + Long.toString(5L) + " " + Boolean.parseBoolean("TRUE"));
        System.out.println((int) Math.signum(-5.0) + " " + Math.abs(Integer.MIN_VALUE) + " " + Math.abs(-0.0));
        System.out.println(Math.round(0.49999999999999994) + " " + Math.round(1.5) + " " + Math.round(-1.5));
        System.out.println(5 / 2 + " " + 5 / 2.0 + " " + (double) 5 / 2 + " " + (double) (5 / 2));
    }
}
