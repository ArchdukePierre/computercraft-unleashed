public class Main {
    public static void main(String[] args) {
        System.out.println(String.format("|%5d|%-5d|%05d|", 42, 42, 42));
        System.out.println(String.format("|%8.3f|%-8.2f|%.0f|", Math.PI, Math.E, 2.5));
        System.out.println(String.format("|%10s|%-10s|%.3s|", "right", "left", "truncate"));
        System.out.println(String.format("%,d %,.2f", 1234567890, 9876543.21));
        System.out.println(String.format("%x %X %o %c %b %%", 255, 255, 8, 'Z', true));
        System.out.println(String.format("%e %.2e %g", 12345.678, 0.000123, 0.5));
        System.out.println(String.format("%+d %+d % d", 5, -5, 5));
        System.out.println(String.format("%s %s %s", 1, 2.0, null));
        System.out.println(String.format("%2$s %1$s %1$s", "a", "b"));
        System.out.printf("Name: %-10s Age: %3d%n", "Bob", 30);
        System.out.printf("Total: $%.2f%n", 1234.5);
        System.out.println(String.format("%08.2f|%-+10.1f|", -3.5, 2.25));
        System.out.println(String.format("%d%%", 50));
        System.out.println("pi=%.4f e=%.4f".formatted(Math.PI, Math.E));
        System.out.println(String.format("%5.1f%%", 12.345));
        System.out.println(String.format("[%3c][%-3c]", 'x', 'y'));
        System.out.println(String.format("%d %d", Long.MAX_VALUE, (byte) -3));
        System.out.println(String.format("%.3f %.3f %.3f", 0.0005, 0.0015, 1e-10));
        System.out.println(String.format("%S %B", "shout", false));
        System.out.println(String.format("%10.4e|", 123.456));
        System.out.println(String.format("%h", "hello"));
        double[] vals = {0, 1, -1, 0.1, 100.5, 1e7, 1e-7, 123456789.0};
        for (double v : vals) System.out.print(String.format("%g ", v));
        System.out.println();
    }
}
