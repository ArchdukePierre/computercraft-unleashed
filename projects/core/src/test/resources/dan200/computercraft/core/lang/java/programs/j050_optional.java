import java.util.*;

public class Main {
    static Optional<Integer> parse(String s) {
        try {
            return Optional.of(Integer.parseInt(s));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    public static void main(String[] args) {
        System.out.println(parse("42") + " " + parse("x") + " " + parse("7").get());
        System.out.println(parse("5").map(x -> x * 2).orElse(-1) + " " + parse("z").map(x -> x * 2).orElse(-1));
        System.out.println(parse("5").filter(x -> x > 10).isPresent() + " " + parse("15").filter(x -> x > 10).isPresent());
        System.out.println(parse("3").flatMap(x -> parse(String.valueOf(x + 1))).orElseGet(() -> 0));
        parse("9").ifPresent(x -> System.out.println("got " + x));
        parse("q").ifPresentOrElse(x -> System.out.println("got " + x), () -> System.out.println("nothing"));
        Optional<String> name = Optional.ofNullable(null);
        System.out.println(name.isEmpty() + " " + name.orElse("anon") + " " + name.or(() -> Optional.of("alt")).get());
        try {
            name.get();
        } catch (NoSuchElementException e) {
            System.out.println(e.getMessage());
        }
        try {
            name.orElseThrow(() -> new IllegalStateException("missing name"));
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage());
        }
        try {
            Optional.of((String) null);
        } catch (NullPointerException e) {
            System.out.println("NPE");
        }
        OptionalInt oi = OptionalInt.of(3);
        OptionalDouble od = OptionalDouble.empty();
        System.out.println(oi + " " + od + " " + oi.getAsInt() + " " + od.orElse(1.5) + " " + OptionalLong.of(9L));
        System.out.println(Optional.of("x").equals(Optional.of("x")) + " " + Optional.empty().equals(Optional.empty()) + " " + Optional.of(List.of(1)).stream().count());
        List<Optional<String>> opts = List.of(Optional.of("a"), Optional.empty(), Optional.of("c"));
        System.out.println(opts.stream().flatMap(Optional::stream).toList());
        System.out.println(Objects.requireNonNullElse(null, "default") + " " + Objects.toString(null, "nil") + " " + Objects.isNull(null) + " " + Objects.equals(null, null));
        try {
            Objects.requireNonNull(null, "value is required");
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }
        System.out.println(Objects.hash(1, "a", null) + " " + Objects.hashCode(null) + " " + Objects.compare("a", "b", Comparator.naturalOrder()));
    }
}
