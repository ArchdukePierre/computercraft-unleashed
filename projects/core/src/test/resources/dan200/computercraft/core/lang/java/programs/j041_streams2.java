import java.util.*;
import java.util.stream.*;

public class Main {
    record Person(String name, int age, String city) {}

    public static void main(String[] args) {
        List<Person> people = List.of(
            new Person("Ann", 34, "Oslo"), new Person("Bob", 25, "Rome"), new Person("Cid", 41, "Oslo"),
            new Person("Dee", 25, "Paris"), new Person("Eve", 38, "Rome"), new Person("Fay", 19, "Paris"));
        System.out.println(people.stream().filter(p -> p.age() > 30).map(Person::name).collect(Collectors.toList()));
        System.out.println(people.stream().mapToInt(Person::age).sum() + " " + people.stream().mapToInt(Person::age).average().getAsDouble());
        Map<String, Long> byCity = people.stream().collect(Collectors.groupingBy(Person::city, TreeMap::new, Collectors.counting()));
        System.out.println(byCity);
        Map<Integer, String> byAge = people.stream().collect(Collectors.groupingBy(Person::age, TreeMap::new, Collectors.mapping(Person::name, Collectors.joining("/"))));
        System.out.println(byAge);
        System.out.println(people.stream().collect(Collectors.partitioningBy(p -> p.age() >= 30, Collectors.mapping(Person::name, Collectors.toList()))));
        System.out.println(people.stream().sorted(Comparator.comparingInt(Person::age).thenComparing(Person::name, Comparator.reverseOrder())).map(Person::name).toList());
        System.out.println(people.stream().max(Comparator.comparingInt(Person::age)).map(Person::name).orElse("none"));
        System.out.println(people.stream().map(Person::city).distinct().sorted().collect(Collectors.joining(", ", "[", "]")));
        System.out.println(people.stream().anyMatch(p -> p.city().equals("Rome")) + " " + people.stream().allMatch(p -> p.age() > 18) + " " + people.stream().noneMatch(p -> p.age() > 50));
        Map<String, Integer> ages = people.stream().collect(Collectors.toMap(Person::name, Person::age, (a, b) -> a, LinkedHashMap::new));
        System.out.println(ages);
        System.out.println(people.stream().collect(Collectors.summingInt(Person::age)) + " " + people.stream().collect(Collectors.averagingInt(Person::age)));
        IntSummaryStatistics st = people.stream().collect(Collectors.summarizingInt(Person::age));
        System.out.println(st);
        System.out.println(st.getMin() + " " + st.getMax() + " " + st.getCount() + " " + st.getSum());
        System.out.println(Stream.iterate(1, x -> x * 3).limit(8).map(String::valueOf).collect(Collectors.joining(",")));
        System.out.println(IntStream.rangeClosed(1, 5).boxed().collect(Collectors.toList()));
        System.out.println(IntStream.range(0, 20).filter(i -> i % 3 == 0).mapToObj(Integer::toString).collect(Collectors.joining(" ")));
        System.out.println(Stream.of("a", "bb", "ccc", "dd").collect(Collectors.groupingBy(String::length)));
        System.out.println(Arrays.stream(new int[]{5, 3, 8, 1}).map(x -> x * x).sorted().boxed().toList());
        System.out.println(Stream.of(List.of(1, 2), List.of(3), List.<Integer>of()).flatMap(List::stream).map(x -> x * 10).toList());
        System.out.println(IntStream.of(3, 1, 4, 1, 5, 9, 2, 6).skip(2).limit(4).max().getAsInt());
        System.out.println(Stream.of("x", "y", "z").reduce("", (a, b) -> a + b) + " " + IntStream.rangeClosed(1, 10).reduce(1, (a, b) -> a * b));
        System.out.println(DoubleStream.of(1.5, 2.5, 3.0).sum() + " " + LongStream.rangeClosed(1, 20).reduce(1L, (a, b) -> a * b));
        System.out.println(Stream.of(5, 2, 7).peek(x -> System.out.print("<" + x + ">")).map(x -> x + 1).collect(Collectors.toList()));
        System.out.println(Stream.of("apple", "banana", "cherry").takeWhile(s -> !s.startsWith("c")).toList() + " " + Stream.of(1, 2, 3, 4, 1).dropWhile(x -> x < 3).toList());
        System.out.println(people.stream().map(Person::name).findFirst().get() + " " + Stream.empty().findAny().isPresent());
        System.out.println(IntStream.rangeClosed(1, 4).mapToObj(i -> "*".repeat(i)).collect(Collectors.joining("\n")));
        Map<Boolean, Long> evens = IntStream.rangeClosed(1, 9).boxed().collect(Collectors.partitioningBy(i -> i % 2 == 0, Collectors.counting()));
        System.out.println(evens);
        System.out.println(Stream.of("b", "a", "c").sorted(Comparator.reverseOrder()).toList() + " " + Stream.of(3, 1, 2).count());
        List<List<Integer>> nested = List.of(List.of(1, 2, 3), List.of(4, 5), List.of(6));
        System.out.println(nested.stream().mapToInt(List::size).sum() + " " + nested.stream().flatMapToInt(l -> l.stream().mapToInt(Integer::intValue)).sum());
        System.out.println(Collectors.class.getSimpleName());
    }
}
