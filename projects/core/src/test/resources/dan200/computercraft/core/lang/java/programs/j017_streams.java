import java.util.*;
import java.util.stream.*;

public class Main {
    record Person(String name, int age, String city) {}

    public static void main(String[] args) {
        List<Integer> nums = List.of(5, 2, 8, 1, 9, 3, 7, 4, 6);
        System.out.println(nums.stream().filter(n -> n % 2 == 0).collect(Collectors.toList()));
        System.out.println(nums.stream().map(n -> n * n).sorted().toList());
        System.out.println(nums.stream().mapToInt(Integer::intValue).sum());
        System.out.println(nums.stream().reduce(0, Integer::sum));
        System.out.println(nums.stream().max(Integer::compare).get());
        System.out.println(nums.stream().count());
        System.out.println(IntStream.range(0, 5).boxed().collect(Collectors.toList()));
        System.out.println(IntStream.rangeClosed(1, 5).map(x -> x * 2).sum());
        System.out.println(IntStream.of(3, 1, 2).average().getAsDouble());
        System.out.println(Stream.of("a", "bb", "ccc").collect(Collectors.joining(", ", "[", "]")));
        List<Person> people = List.of(
            new Person("Ann", 34, "Paris"),
            new Person("Bob", 25, "London"),
            new Person("Cid", 41, "Paris"),
            new Person("Dee", 25, "Rome"));
        System.out.println(people.stream().map(Person::name).collect(Collectors.joining("/")));
        System.out.println(people.stream().collect(Collectors.groupingBy(Person::city, Collectors.counting())));
        System.out.println(people.stream().collect(Collectors.groupingBy(Person::age)));
        System.out.println(people.stream().collect(Collectors.partitioningBy(p -> p.age() > 30)));
        System.out.println(people.stream().mapToInt(Person::age).average().orElse(0));
        System.out.println(people.stream().sorted(Comparator.comparingInt(Person::age).thenComparing(Person::name)).map(Person::name).toList());
        System.out.println(people.stream().anyMatch(p -> p.city().equals("Rome")) + " " + people.stream().allMatch(p -> p.age() > 20));
        System.out.println(people.stream().collect(Collectors.toMap(Person::name, Person::age)));
        Optional<Person> oldest = people.stream().max(Comparator.comparingInt(Person::age));
        System.out.println(oldest.map(Person::name).orElse("none"));
        System.out.println(Stream.iterate(1, x -> x * 2).limit(10).collect(Collectors.toList()));
        System.out.println(Stream.of("x", "y", "x", "z", "y").distinct().collect(Collectors.toList()));
        System.out.println(Arrays.stream(new String[]{"b", "a", "c"}).sorted(Comparator.reverseOrder()).toList());
        List<List<Integer>> nested = List.of(List.of(1, 2), List.of(3), List.of(4, 5, 6));
        System.out.println(nested.stream().flatMap(List::stream).map(x -> x * 10).toList());
        Stream.of("one", "two", "three").peek(s -> System.out.println("peek " + s)).map(String::length).forEach(System.out::println);
        System.out.println(IntStream.range(0, 20).skip(5).limit(3).boxed().toList());
        System.out.println(people.stream().collect(Collectors.summingInt(Person::age)));
        System.out.println(people.stream().collect(Collectors.averagingInt(Person::age)));
        System.out.println(Stream.of(1.5, 2.5).mapToDouble(Double::doubleValue).sum());
        System.out.println(DoubleStream.of(1.0, 2.0, 4.0).average().getAsDouble());
        System.out.println(IntStream.range(0, 10).filter(i -> i % 3 == 0).mapToObj(Integer::toString).collect(Collectors.joining(",")));
    }
}
