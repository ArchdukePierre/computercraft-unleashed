import java.util.*;

public class Main {
    record User(String name, Optional<String> email) {}

    static Optional<User> find(List<User> users, String name) {
        return users.stream().filter(u -> u.name().equals(name)).findFirst();
    }

    public static void main(String[] args) {
        List<User> users = List.of(new User("ann", Optional.of("ann@x.org")), new User("bob", Optional.empty()));
        System.out.println(find(users, "ann").flatMap(User::email).orElse("none"));
        System.out.println(find(users, "bob").flatMap(User::email).orElse("none"));
        System.out.println(find(users, "cid").map(User::name).orElseGet(() -> "missing"));
        System.out.println(find(users, "ann").isPresent() + " " + find(users, "zed").isEmpty());
        Optional<String> o = Optional.of("value");
        System.out.println(o.filter(s -> s.startsWith("v")).map(String::length).orElse(-1) + " " + o.filter(s -> s.isEmpty()).isPresent());
        System.out.println(Optional.ofNullable(null).or(() -> Optional.of("alt")).get() + " " + o + " " + Optional.empty());
        find(users, "ann").ifPresent(u -> System.out.println("found " + u.name()));
        find(users, "nobody").ifPresentOrElse(u -> System.out.println("found"), () -> System.out.println("not found"));
        try {
            Optional.empty().orElseThrow();
        } catch (NoSuchElementException e) {
            System.out.println(e.getMessage());
        }
        try {
            find(users, "x").orElseThrow(() -> new IllegalStateException("no x"));
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage());
        }
        OptionalInt max = java.util.stream.IntStream.of(3, 9, 4).max();
        OptionalDouble avg = java.util.stream.IntStream.empty().average();
        System.out.println(max.getAsInt() + " " + avg.isPresent() + " " + avg.orElse(0.5) + " " + max);
        System.out.println(Optional.of(5).stream().count() + " " + Optional.of("a").equals(Optional.of("a")));
    }
}
