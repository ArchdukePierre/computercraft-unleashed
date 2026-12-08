public class Main {
    public static void main(String[] args) {
        System.out.println(Math.floorDiv(-7, 2) + " " + Math.floorMod(-7, 2) + " " + (-7 / 2) + " " + (-7 % 2) + " " + Math.floorMod(7, -3));
        System.out.println(Math.max(3, 8) + " " + Math.min(-2.5, 1.0) + " " + Math.abs(-4.25) + " " + Math.signum(-3.0) + " " + Math.signum(0.0));
        System.out.println(Math.sqrt(2) + " " + Math.cbrt(27) + " " + Math.pow(2, 10) + " " + Math.pow(2, -2) + " " + Math.hypot(3, 4));
        System.out.println(Math.round(2.5) + " " + Math.round(-2.5) + " " + Math.round(2.4f) + " " + Math.rint(2.5) + " " + Math.rint(3.5));
        System.out.println(Math.ceil(-1.2) + " " + Math.floor(-1.2) + " " + Math.ceil(1.0) + " " + (int) 3.99 + " " + (int) -3.99 + " " + (long) 1e19);
        System.out.println(Math.exp(1) + " " + Math.log(Math.E) + " " + Math.log10(1000) + " " + Math.log(0) + " " + Math.sqrt(-1));
        System.out.println(Math.sin(0) + " " + Math.cos(0) + " " + Math.tan(0) + " " + Math.atan2(1, 1) + " " + Math.toDegrees(Math.PI) + " " + Math.toRadians(180));
        System.out.println(Math.addExact(2, 3) + " " + Math.multiplyExact(1000, 1000) + " " + Math.negateExact(5) + " " + Math.clamp(15, 0, 10));
        try {
            Math.addExact(Integer.MAX_VALUE, 1);
        } catch (ArithmeticException e) {
            System.out.println("caught " + e.getMessage());
        }
        try {
            Math.toIntExact(1L << 40);
        } catch (ArithmeticException e) {
            System.out.println("caught " + e.getMessage());
        }
        System.out.println(1.0 / 0 + " " + -1.0 / 0 + " " + 0.0 / 0 + " " + Double.isNaN(0.0 / 0) + " " + Double.isInfinite(1 / 0.0));
        System.out.println(0.1 + 0.2 + " " + (0.1f + 0.2f) + " " + 1e-7 + " " + 123456789.0 + " " + 1e21 + " " + 100.0 / 3);
        System.out.println(Double.compare(1.5, -0.5) + " " + Double.MAX_VALUE + " " + Double.MIN_VALUE + " " + Float.MAX_VALUE + " " + (float) 1 / 3);
        System.out.println(Math.abs(-7) % 3 + " " + 7 % -3 + " " + -7.5 % 2 + " " + 7.5 % -2 + " " + Math.IEEEremainder(10, 3));
    }
}
