public class Main {
    public static void main(String[] args) {
        System.out.println(String.format("[%5d] [%-5d] [%05d] [%+d] [%,d] [%x] [%X] [%o]", 42, 42, 42, 42, 1234567, 255, 255, 8));
        System.out.println(String.format("[%8.3f] [%-8.2f] [%.0f] [%e] [%.2e] [%g] [%,.2f]", Math.PI, Math.E, 2.5, 12345.678, 0.000123, 0.0001, 9876543.21));
        System.out.println(String.format("[%s] [%10s] [%-10s] [%.3s] [%S] [%c] [%b] [%%] [%n]", "str", "right", "left", "truncate", "up", 'z', true).trim());
        System.out.println(String.format("%2$s %1$s %2$s", "a", "b") + " " + String.format("%h", "hi") + " " + String.format("%08.3f", -3.14159));
        System.out.println(String.format("%d%%", 50) + " " + String.format("%5s|%-5s|", null, "x") + " " + String.format("%,d", -1234567890123L));
        System.out.println(String.format("%.1f %.1f %.1f %.1f", 0.05, 0.15, 0.25, 0.35) + " " + String.format("%.2f", 1.005) + " " + String.format("%.3f", 2.0005));
        System.out.printf("%-6s|%6.2f|%3d%n", "name", 3.14159, 7);
        System.out.println(String.format("%x %x", -1, -1L) + " " + String.format("%o", -8) + " " + String.format("%s %s", 1.0f, 100.0));
        System.out.println("%d items".formatted(3) + " " + String.valueOf((Object) null) + " " + Double.toString(1e-5) + " " + Float.toString(1.1f));
        System.out.println(Integer.toString(-0) + " " + Double.toString(-1.5) + " " + (0.0 == -0.0) + " " + Long.toString(Long.MIN_VALUE, 16));
    }
}
