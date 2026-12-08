import java.util.*;

public class Main {
    enum Op {
        ADD("+") { int apply(int a, int b) { return a + b; } },
        SUB("-") { int apply(int a, int b) { return a - b; } },
        MUL("*") { int apply(int a, int b) { return a * b; } };

        private final String symbol;
        Op(String symbol) { this.symbol = symbol; }
        abstract int apply(int a, int b);
        String symbol() { return symbol; }
    }

    enum Planet { MERCURY, VENUS, EARTH, MARS }

    public static void main(String[] args) {
        for (Op op : Op.values()) System.out.println(op + " " + op.symbol() + " " + op.apply(7, 3) + " " + op.ordinal() + " " + op.name());
        System.out.println(Op.valueOf("MUL").apply(6, 7));
        try {
            Op.valueOf("DIV");
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
        EnumMap<Planet, Integer> moons = new EnumMap<>(Planet.class);
        moons.put(Planet.MARS, 2);
        moons.put(Planet.EARTH, 1);
        moons.put(Planet.MERCURY, 0);
        System.out.println(moons);
        EnumSet<Planet> inner = EnumSet.of(Planet.VENUS, Planet.MERCURY);
        System.out.println(inner + " " + EnumSet.complementOf(inner) + " " + EnumSet.allOf(Planet.class).size());
        System.out.println(Planet.EARTH.compareTo(Planet.MARS) + " " + Planet.valueOf("VENUS").ordinal());
        switch (Planet.MARS) {
            case EARTH -> System.out.println("home");
            case MARS -> System.out.println("red");
            default -> System.out.println("other");
        }
        String kind = switch (Planet.VENUS) {
            case MERCURY, VENUS -> "inner";
            case EARTH, MARS -> "rocky";
        };
        System.out.println(kind);
    }
}
