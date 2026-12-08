// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang.java;

final class JavaStubsStream {
    private JavaStubsStream() {
    }

    static final String SOURCE = """
        package java.util.stream;

        import java.util.*;
        import java.util.function.*;

        public interface BaseStream<T, S extends BaseStream<T, S>> extends AutoCloseable {
            Iterator<T> iterator();
            S parallel();
            S sequential();
            S unordered();
            boolean isParallel();
            S onClose(Runnable r);
            void close();
        }

        public interface Stream<T> extends BaseStream<T, Stream<T>> {
            Stream<T> filter(Predicate<? super T> p);
            <R> Stream<R> map(Function<? super T, ? extends R> f);
            IntStream mapToInt(ToIntFunction<? super T> f);
            LongStream mapToLong(ToLongFunction<? super T> f);
            DoubleStream mapToDouble(ToDoubleFunction<? super T> f);
            <R> Stream<R> flatMap(Function<? super T, ? extends Stream<? extends R>> f);
            @N("flatMap") IntStream flatMapToInt(Function<? super T, ? extends IntStream> f);
            @N("flatMap") DoubleStream flatMapToDouble(Function<? super T, ? extends DoubleStream> f);
            <R> Stream<R> mapMulti(BiConsumer<? super T, ? super Consumer<R>> mapper);
            Stream<T> distinct();
            Stream<T> sorted();
            @N("sortedCmp") Stream<T> sorted(Comparator<? super T> c);
            Stream<T> peek(Consumer<? super T> action);
            Stream<T> limit(long n);
            Stream<T> skip(long n);
            Stream<T> takeWhile(Predicate<? super T> p);
            Stream<T> dropWhile(Predicate<? super T> p);
            void forEach(Consumer<? super T> action);
            @N("forEach") void forEachOrdered(Consumer<? super T> action);
            Object[] toArray();
            @N("toArrayF") <A> A[] toArray(IntFunction<A[]> gen);
            @N("reduceIdentity") T reduce(T identity, BinaryOperator<T> op);
            Optional<T> reduce(BinaryOperator<T> op);
            @N("reduce3") <U> U reduce(U identity, BiFunction<U, ? super T, U> acc, BinaryOperator<U> combiner);
            <R, A> R collect(Collector<? super T, A, R> collector);
            @N("collect3") <R> R collect(Supplier<R> supplier, BiConsumer<R, ? super T> acc, BiConsumer<R, R> combiner);
            List<T> toList();
            Optional<T> min(Comparator<? super T> c);
            Optional<T> max(Comparator<? super T> c);
            long count();
            boolean anyMatch(Predicate<? super T> p);
            boolean allMatch(Predicate<? super T> p);
            boolean noneMatch(Predicate<? super T> p);
            Optional<T> findFirst();
            @N("findFirst") Optional<T> findAny();
            @L("J.Stream.of($1)") static <T> Stream<T> of(T... values);
            @L("J.Stream.of({n=1, [0]=$1})") static <T> Stream<T> of(T value);
            @L("J.Stream.ofNullable($1)") static <T> Stream<T> ofNullable(T value);
            @L("J.Stream.empty()") static <T> Stream<T> empty();
            @L("J.Stream.iterate($1, $2)") static <T> Stream<T> iterate(T seed, UnaryOperator<T> f);
            @L("J.Stream.iterate3($1, $2, $3)") static <T> Stream<T> iterate(T seed, Predicate<? super T> hasNext, UnaryOperator<T> next);
            @L("J.Stream.generate($1)") static <T> Stream<T> generate(Supplier<? extends T> s);
            @L("J.Stream.concat($1, $2)") static <T> Stream<T> concat(Stream<? extends T> a, Stream<? extends T> b);
        }

        public interface IntStream extends BaseStream<Integer, IntStream> {
            IntStream filter(IntPredicate p);
            IntStream map(IntUnaryOperator f);
            <U> Stream<U> mapToObj(IntFunction<? extends U> f);
            LongStream mapToLong(IntToLongFunction f);
            DoubleStream mapToDouble(IntToDoubleFunction f);
            IntStream flatMap(IntFunction<? extends IntStream> f);
            IntStream distinct();
            IntStream sorted();
            IntStream peek(IntConsumer action);
            IntStream limit(long n);
            IntStream skip(long n);
            IntStream takeWhile(IntPredicate p);
            IntStream dropWhile(IntPredicate p);
            void forEach(IntConsumer action);
            @N("forEach") void forEachOrdered(IntConsumer action);
            @N("toArrayI") int[] toArray();
            @N("reduceIdentity") int reduce(int identity, IntBinaryOperator op);
            @N("reduceI") OptionalInt reduce(IntBinaryOperator op);
            @N("collect3") <R> R collect(Supplier<R> supplier, ObjIntConsumer<R> acc, BiConsumer<R, R> combiner);
            @N("sumI") int sum();
            @N("minI") OptionalInt min();
            @N("maxI") OptionalInt max();
            long count();
            OptionalDouble average();
            @N("summaryI") IntSummaryStatistics summaryStatistics();
            boolean anyMatch(IntPredicate p);
            boolean allMatch(IntPredicate p);
            boolean noneMatch(IntPredicate p);
            @N("findFirstI") OptionalInt findFirst();
            @N("findFirstI") OptionalInt findAny();
            @N("asSame") LongStream asLongStream();
            @N("asSame") DoubleStream asDoubleStream();
            @N("asSame") Stream<Integer> boxed();
            @L("J.Stream.range($1, $2)") static IntStream range(int from, int to);
            @L("J.Stream.range($1, $2 + 1)") static IntStream rangeClosed(int from, int to);
            @L("J.Stream.of($1)") static IntStream of(int... values);
            @L("J.Stream.of({n=1, [0]=$1})") static IntStream of(int value);
            @L("J.Stream.empty()") static IntStream empty();
            @L("J.Stream.iterate($1, $2)") static IntStream iterate(int seed, IntUnaryOperator f);
            @L("J.Stream.iterate3($1, $2, $3)") static IntStream iterate(int seed, IntPredicate hasNext, IntUnaryOperator next);
            @L("J.Stream.generate($1)") static IntStream generate(IntSupplier s);
            @L("J.Stream.concat($1, $2)") static IntStream concat(IntStream a, IntStream b);
        }

        public interface LongStream extends BaseStream<Long, LongStream> {
            LongStream filter(LongPredicate p);
            LongStream map(LongUnaryOperator f);
            <U> Stream<U> mapToObj(LongFunction<? extends U> f);
            IntStream mapToInt(LongToIntFunction f);
            DoubleStream mapToDouble(LongToDoubleFunction f);
            LongStream distinct();
            LongStream sorted();
            LongStream peek(LongConsumer action);
            LongStream limit(long n);
            LongStream skip(long n);
            LongStream takeWhile(LongPredicate p);
            void forEach(LongConsumer action);
            @N("toArrayI") long[] toArray();
            @N("reduceIdentityL") long reduce(long identity, LongBinaryOperator op);
            @N("reduceI") OptionalLong reduce(LongBinaryOperator op);
            @N("sumL") long sum();
            @N("minL") OptionalLong min();
            @N("maxL") OptionalLong max();
            long count();
            @N("averageL") OptionalDouble average();
            @N("summaryL") LongSummaryStatistics summaryStatistics();
            boolean anyMatch(LongPredicate p);
            boolean allMatch(LongPredicate p);
            boolean noneMatch(LongPredicate p);
            @N("findFirstL") OptionalLong findFirst();
            @N("boxedL") Stream<Long> boxed();
            @N("asDoubleL") DoubleStream asDoubleStream();
            @L("J.Stream.rangeL($1, $2, false)") static LongStream range(long from, long to);
            @L("J.Stream.rangeL($1, $2, true)") static LongStream rangeClosed(long from, long to);
            @L("J.Stream.of($1)") static LongStream of(long... values);
            @L("J.Stream.iterate($1, $2)") static LongStream iterate(long seed, LongUnaryOperator f);
            @L("J.Stream.empty()") static LongStream empty();
        }

        public interface DoubleStream extends BaseStream<Double, DoubleStream> {
            DoubleStream filter(DoublePredicate p);
            DoubleStream map(DoubleUnaryOperator f);
            <U> Stream<U> mapToObj(DoubleFunction<? extends U> f);
            IntStream mapToInt(DoubleToIntFunction f);
            LongStream mapToLong(DoubleToLongFunction f);
            DoubleStream distinct();
            DoubleStream sorted();
            DoubleStream peek(DoubleConsumer action);
            DoubleStream limit(long n);
            DoubleStream skip(long n);
            void forEach(DoubleConsumer action);
            @N("toArrayI") double[] toArray();
            @N("reduceIdentity") double reduce(double identity, DoubleBinaryOperator op);
            @N("reduceD") OptionalDouble reduce(DoubleBinaryOperator op);
            @N("sumD") double sum();
            @N("minD") OptionalDouble min();
            @N("maxD") OptionalDouble max();
            long count();
            OptionalDouble average();
            @N("summaryD") DoubleSummaryStatistics summaryStatistics();
            boolean anyMatch(DoublePredicate p);
            boolean allMatch(DoublePredicate p);
            boolean noneMatch(DoublePredicate p);
            @N("findFirstD") OptionalDouble findFirst();
            @N("boxedD") Stream<Double> boxed();
            @L("J.Stream.of($1)") static DoubleStream of(double... values);
            @L("J.Stream.iterate($1, $2)") static DoubleStream iterate(double seed, DoubleUnaryOperator f);
            @L("J.Stream.generate($1)") static DoubleStream generate(DoubleSupplier s);
            @L("J.Stream.empty()") static DoubleStream empty();
        }

        public interface Collector<T, A, R> {
        }

        public final class Collectors {
            @L("J.Collectors.toList()") public static <T> Collector<T, ?, List<T>> toList();
            @L("J.Collectors.toUnmodifiableList()") public static <T> Collector<T, ?, List<T>> toUnmodifiableList();
            @L("J.Collectors.toSet()") public static <T> Collector<T, ?, Set<T>> toSet();
            @L("J.Collectors.toUnmodifiableSet()") public static <T> Collector<T, ?, Set<T>> toUnmodifiableSet();
            @L("J.Collectors.toCollection($1)") public static <T, C extends Collection<T>> Collector<T, ?, C> toCollection(Supplier<C> factory);
            @L("J.Collectors.toMap($1, $2, nil, nil)") public static <T, K, U> Collector<T, ?, Map<K, U>> toMap(Function<? super T, ? extends K> k, Function<? super T, ? extends U> v);
            @L("J.Collectors.toMap($1, $2, $3, nil)") public static <T, K, U> Collector<T, ?, Map<K, U>> toMap(Function<? super T, ? extends K> k, Function<? super T, ? extends U> v, BinaryOperator<U> merge);
            @L("J.Collectors.toMap($1, $2, $3, $4)") public static <T, K, U, M extends Map<K, U>> Collector<T, ?, M> toMap(Function<? super T, ? extends K> k, Function<? super T, ? extends U> v, BinaryOperator<U> merge, Supplier<M> factory);
            @L("J.Collectors.toMap($1, $2, nil, nil)") public static <T, K, U> Collector<T, ?, Map<K, U>> toUnmodifiableMap(Function<? super T, ? extends K> k, Function<? super T, ? extends U> v);
            @L("J.Collectors.joining('', '', '')") public static Collector<CharSequence, ?, String> joining();
            @L("J.Collectors.joining($1, '', '')") public static Collector<CharSequence, ?, String> joining(CharSequence delim);
            @L("J.Collectors.joining($1, $2, $3)") public static Collector<CharSequence, ?, String> joining(CharSequence delim, CharSequence prefix, CharSequence suffix);
            @L("J.Collectors.groupingBy($1, nil, nil)") public static <T, K> Collector<T, ?, Map<K, List<T>>> groupingBy(Function<? super T, ? extends K> f);
            @L("J.Collectors.groupingBy($1, nil, $2)") public static <T, K, A, D> Collector<T, ?, Map<K, D>> groupingBy(Function<? super T, ? extends K> f, Collector<? super T, A, D> downstream);
            @L("J.Collectors.groupingBy($1, $2, $3)") public static <T, K, D, A, M extends Map<K, D>> Collector<T, ?, M> groupingBy(Function<? super T, ? extends K> f, Supplier<M> factory, Collector<? super T, A, D> downstream);
            @L("J.Collectors.partitioningBy($1, nil)") public static <T> Collector<T, ?, Map<Boolean, List<T>>> partitioningBy(Predicate<? super T> p);
            @L("J.Collectors.partitioningBy($1, $2)") public static <T, D, A> Collector<T, ?, Map<Boolean, D>> partitioningBy(Predicate<? super T> p, Collector<? super T, A, D> downstream);
            @L("J.Collectors.counting()") public static <T> Collector<T, ?, Long> counting();
            @L("J.Collectors.summingInt($1)") public static <T> Collector<T, ?, Integer> summingInt(ToIntFunction<? super T> f);
            @L("J.Collectors.summingLong($1)") public static <T> Collector<T, ?, Long> summingLong(ToLongFunction<? super T> f);
            @L("J.Collectors.summingDouble($1)") public static <T> Collector<T, ?, Double> summingDouble(ToDoubleFunction<? super T> f);
            @L("J.Collectors.averaging($1)") public static <T> Collector<T, ?, Double> averagingInt(ToIntFunction<? super T> f);
            @L("J.Collectors.averaging($1)") public static <T> Collector<T, ?, Double> averagingLong(ToLongFunction<? super T> f);
            @L("J.Collectors.averaging($1)") public static <T> Collector<T, ?, Double> averagingDouble(ToDoubleFunction<? super T> f);
            @L("J.Collectors.mapping($1, $2)") public static <T, U, A, R> Collector<T, ?, R> mapping(Function<? super T, ? extends U> f, Collector<? super U, A, R> downstream);
            @L("J.Collectors.filtering($1, $2)") public static <T, A, R> Collector<T, ?, R> filtering(Predicate<? super T> p, Collector<? super T, A, R> downstream);
            @L("J.Collectors.flatMapping($1, $2)") public static <T, U, A, R> Collector<T, ?, R> flatMapping(Function<? super T, ? extends Stream<? extends U>> f, Collector<? super U, A, R> downstream);
            @L("J.Collectors.minBy($1)") public static <T> Collector<T, ?, Optional<T>> minBy(Comparator<? super T> c);
            @L("J.Collectors.maxBy($1)") public static <T> Collector<T, ?, Optional<T>> maxBy(Comparator<? super T> c);
            @L("J.Collectors.reducing($1, $2)") public static <T> Collector<T, ?, T> reducing(T identity, BinaryOperator<T> op);
            @L("J.Collectors.reducing1($1)") public static <T> Collector<T, ?, Optional<T>> reducing(BinaryOperator<T> op);
            @L("J.Collectors.reducing3($1, $2, $3)") public static <T, U> Collector<T, ?, U> reducing(U identity, Function<? super T, ? extends U> mapper, BinaryOperator<U> op);
            @L("J.Collectors.collectingAndThen($1, $2)") public static <T, A, R, RR> Collector<T, A, RR> collectingAndThen(Collector<T, A, R> downstream, Function<R, RR> finisher);
            @L("J.Collectors.summarizing($1, 'I')") public static <T> Collector<T, ?, IntSummaryStatistics> summarizingInt(ToIntFunction<? super T> f);
            @L("J.Collectors.summarizing($1, 'J')") public static <T> Collector<T, ?, LongSummaryStatistics> summarizingLong(ToLongFunction<? super T> f);
            @L("J.Collectors.summarizing($1, 'D')") public static <T> Collector<T, ?, DoubleSummaryStatistics> summarizingDouble(ToDoubleFunction<? super T> f);
            @L("J.Collectors.teeing($1, $2, $3)") public static <T, R1, R2, R> Collector<T, ?, R> teeing(Collector<? super T, ?, R1> a, Collector<? super T, ?, R2> b, BiFunction<? super R1, ? super R2, R> merger);
        }
        """;

    static final String STATS = """
        package java.util;

        import java.util.function.*;

        public class IntSummaryStatistics implements IntConsumer {
            public IntSummaryStatistics();
            public void accept(int value);
            public long getCount();
            @N("getSumL") public long getSum();
            public int getMin();
            public int getMax();
            public double getAverage();
            public String toString();
        }
        public class LongSummaryStatistics implements LongConsumer {
            public LongSummaryStatistics();
            public void accept(long value);
            public long getCount();
            @N("getSumL") public long getSum();
            public long getMin();
            public long getMax();
            public double getAverage();
            public String toString();
        }
        public class DoubleSummaryStatistics implements DoubleConsumer {
            public DoubleSummaryStatistics();
            public void accept(double value);
            public long getCount();
            public double getSum();
            public double getMin();
            public double getMax();
            public double getAverage();
            public String toString();
        }
        """;
}
