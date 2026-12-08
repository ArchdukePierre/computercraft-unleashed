import java.util.*;

public class Main {
    enum Planet {
        MERCURY(3.303e+23, 2.4397e6), EARTH(5.976e+24, 6.37814e6), JUPITER(1.9e+27, 7.1492e7);

        private final double mass;
        private final double radius;

        Planet(double mass, double radius) {
            this.mass = mass;
            this.radius = radius;
        }

        double surfaceGravity() { return 6.67300E-11 * mass / (radius * radius); }
    }

    enum Op {
        ADD("+") {
            int apply(int a, int b) { return a + b; }
        },
        MUL("*") {
            int apply(int a, int b) { return a * b; }
        };

        final String sym;

        Op(String sym) { this.sym = sym; }

        abstract int apply(int a, int b);
    }

    enum Level { LOW, MEDIUM, HIGH;
        Level next() { return values()[(ordinal() + 1) % values().length]; }
    }

    interface Describable { String describe(); }

    enum Coin implements Describable {
        PENNY(1), DIME(10);

        private final int cents;

        Coin(int cents) { this.cents = cents; }

        public String describe() { return name().toLowerCase() + "=" + cents; }
    }

    public static void main(String[] args) {
        for (Planet p : Planet.values()) System.out.printf("%s %.2f%n", p, p.surfaceGravity());
        for (Op op : Op.values()) System.out.println(op + " " + op.sym + " " + op.apply(6, 7) + " " + op.getClass() + " " + op.getDeclaringClass().getSimpleName());
        Level l = Level.HIGH;
        System.out.println(l.next() + " " + Level.valueOf("MEDIUM").ordinal() + " " + l.compareTo(Level.LOW) + " " + Level.LOW.name());
        try {
            Level.valueOf("NONE");
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
        EnumMap<Level, Integer> counts = new EnumMap<>(Level.class);
        counts.put(Level.HIGH, 3);
        counts.put(Level.LOW, 1);
        System.out.println(counts + " " + counts.containsKey(Level.MEDIUM));
        EnumSet<Level> set = EnumSet.of(Level.HIGH, Level.LOW);
        System.out.println(set + " " + EnumSet.allOf(Level.class) + " " + EnumSet.noneOf(Level.class) + " " + EnumSet.complementOf(set));
        System.out.println(EnumSet.range(Level.LOW, Level.MEDIUM));
        for (Coin c : Coin.values()) System.out.println(c.describe());
        Map<Level, String> hm = new HashMap<>();
        hm.put(Level.MEDIUM, "m");
        System.out.println(hm.get(Level.MEDIUM) + " " + (Level.LOW == Level.valueOf("LOW")) + " " + Level.HIGH.equals(Level.HIGH));
        switch (l) {
            case LOW -> System.out.println("low");
            case MEDIUM, HIGH -> System.out.println("not low");
        }
        List<Level> sorted = new ArrayList<>(List.of(Level.HIGH, Level.LOW, Level.MEDIUM, Level.LOW));
        Collections.sort(sorted);
        System.out.println(sorted);
        System.out.println(Arrays.toString(Level.values()) + " " + Level.values().length);
    }
}
